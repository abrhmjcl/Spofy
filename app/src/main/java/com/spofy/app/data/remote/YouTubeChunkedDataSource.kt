package com.spofy.app.data.remote

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.spofy.app.core.security.SecurityGuard
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

class StreamForbiddenException(
    val offset: Long,
    val httpCode: Int
) : IOException("Server audio memutus stream (HTTP $httpCode pada offset $offset)")

/**
 * YouTube CDN (`googlevideo.com`) with `c=VISIONOS` rejects open-ended downloads and out-of-order
 * forward Range jumps with HTTP 403, while continuous sequential chunk reads succeed to EOF.
 *
 * - For downloads/Studio: [YouTubeChunkedDownloader] streams sequentially with adaptive chunk size.
 * - For Media3 playback: [YouTubeChunkedDataSource] reads via [RollingGoogleVideoBuffer], which
 *   downloads strictly sequentially `0 -> EOF` in a background worker into a small LRU temp cache
 *   so ExoPlayer's pause/resume, load-control re-opens, and random seeks never trigger forward-jump 403s.
 */
object YouTubeChunkedDownloader {
    const val CHUNK_SIZE_BYTES = 262_144L // 256 KiB startup chunk
    val ADAPTIVE_CHUNK_SIZES = longArrayOf(262_144L, 131_072L, 65_536L)
    private val STEADY_CHUNK_SIZES = longArrayOf(524_288L, 262_144L, 131_072L)

    internal fun normalizeHost(rawHost: String?): String =
        rawHost?.trimEnd('.')?.lowercase(Locale.ROOT).orEmpty()

    internal fun isGoogleVideoHost(rawHost: String?): Boolean {
        val host = normalizeHost(rawHost)
        return host == "googlevideo.com" || host.endsWith(".googlevideo.com")
    }

    fun isGoogleVideoUri(uriString: String): Boolean {
        val host = runCatching { URI(uriString).host }.getOrNull()
        return isGoogleVideoHost(host)
    }

    fun parseClenParam(uriString: String): Long? = runCatching {
        Uri.parse(uriString).getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
    }.getOrNull()

    fun parseContentRangeTotal(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank()) return null
        val slashIdx = contentRange.lastIndexOf('/')
        if (slashIdx < 0 || slashIdx >= contentRange.lastIndex) return null
        return contentRange.substring(slashIdx + 1).trim().toLongOrNull()?.takeIf { it > 0L }
    }

    data class ChunkResult(val bytes: ByteArray, val learnedTotal: Long?, val requestedSize: Long)

    internal fun contentRangeStartsAt(contentRange: String?, expectedOffset: Long): Boolean {
        if (contentRange.isNullOrBlank()) return false
        val m = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE).matchEntire(contentRange.trim())
            ?: return false
        val start = m.groupValues[1].toLongOrNull() ?: return false
        val end = m.groupValues[2].toLongOrNull() ?: return false
        return start == expectedOffset && end >= start
    }

    internal fun isNonRetryableRangeError(io: IOException): Boolean {
        val msg = io.message ?: return false
        return msg.startsWith("Server ignored Range") || msg.startsWith("Mismatched Content-Range")
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(min(maxBytes, 64 * 1024))
        val buf = ByteArray(16 * 1024)
        var remaining = maxBytes
        var zeroReads = 0
        while (remaining > 0) {
            val read = stream.read(buf, 0, min(buf.size, remaining))
            if (read < 0) break
            if (read == 0) {
                if (++zeroReads >= 8) break
                continue
            }
            zeroReads = 0
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun parseRetryAfterMs(headerVal: String?, fallbackMs: Long): Long {
        val sec = headerVal?.trim()?.toLongOrNull() ?: return fallbackMs
        return (sec.coerceIn(1L, 5L)) * 1000L
    }

    fun fetchAdaptiveChunk(
        okHttpClient: OkHttpClient,
        url: String,
        offset: Long,
        totalBytesKnown: Long?
    ): ChunkResult {
        val sizesToTry = if (offset == 0L) ADAPTIVE_CHUNK_SIZES else STEADY_CHUNK_SIZES
        var lastError: IOException? = null
        var lastCode = 0
        var forbiddenCount = 0

        for (chunkSize in sizesToTry) {
            val endInclusive = if (totalBytesKnown != null) {
                min(offset + chunkSize - 1L, totalBytesKnown - 1L)
            } else {
                offset + chunkSize - 1L
            }
            val requestedSize = (endInclusive - offset + 1L).coerceAtLeast(1L)
            var rateLimitedBreak = false
            for (attempt in 0 until 4) {
                var trySmallerChunk = false
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Range", "bytes=$offset-$endInclusive")
                        .header("Connection", "keep-alive")
                        .build()

                    okHttpClient.newCall(req).execute().use { resp ->
                        if (resp.code == 206 || (resp.code == 200 && offset == 0L)) {
                            val contentRange = resp.header("Content-Range")
                            if (resp.code == 206 && !contentRangeStartsAt(contentRange, offset)) {
                                throw IOException("Mismatched Content-Range '$contentRange' at offset $offset")
                            }
                            val learnedTotal = totalBytesKnown ?: when {
                                resp.code == 206 -> parseContentRangeTotal(contentRange)
                                else -> resp.body?.contentLength()?.takeIf { it > 0L }
                            }
                            val bodyStream = resp.body?.byteStream()
                                ?: return ChunkResult(ByteArray(0), learnedTotal, requestedSize)
                            val cap = min(requestedSize, 4L * 1024L * 1024L).toInt()
                            val bytes = readBounded(bodyStream, cap)
                            return ChunkResult(bytes, learnedTotal, requestedSize)
                        }
                        lastCode = resp.code
                        Log.w("SpofyStream", "FAIL off=$offset req=$chunkSize code=${resp.code} proto=${resp.protocol} try=$attempt")
                        when (resp.code) {
                            200 -> throw IOException("Server ignored Range header at offset $offset (HTTP 200)")
                            403 -> {
                                forbiddenCount++
                                lastError = StreamForbiddenException(offset, 403)
                                if (forbiddenCount >= 2) throw lastError!!
                                trySmallerChunk = true
                            }
                            429 -> {
                                val waitMs = parseRetryAfterMs(resp.header("Retry-After"), 1_200L * (attempt + 1))
                                lastError = IOException("HTTP 429 rate limited at $offset-$endInclusive")
                                if (attempt < 2) {
                                    runCatching { Thread.sleep(waitMs) }
                                } else {
                                    rateLimitedBreak = true
                                }
                            }
                            404, 410 -> trySmallerChunk = true
                            else -> lastError = IOException("HTTP ${resp.code} at range $offset-$endInclusive")
                        }
                    }
                } catch (sfe: StreamForbiddenException) {
                    throw sfe
                } catch (io: IOException) {
                    lastError = io
                    Log.w("SpofyStream", "IO glitch off=$offset req=$chunkSize try=$attempt: ${io.message}")
                    if (isNonRetryableRangeError(io)) throw io
                }
                if (trySmallerChunk || rateLimitedBreak) break
                if (lastCode != 429 && attempt < 2) {
                    runCatching { Thread.sleep(160L * (attempt + 1)) }
                }
            }
            if (rateLimitedBreak) break
        }
        if (lastCode == 403) throw StreamForbiddenException(offset, 403)
        throw (lastError ?: IOException("GoogleVideo chunk HTTP $lastCode at $offset"))
    }

    fun tryCopyCachedBuffer(url: String, outFile: File): Boolean {
        return RollingStreamManager.tryCopyCompletedBuffer(url, outFile)
    }

    fun prewarmStream(context: Context, okHttpClient: OkHttpClient, url: String) {
        if (SecurityGuard.isSafeRemoteHttpsUrl(url) && isGoogleVideoUri(url)) {
            runCatching { RollingStreamManager.acquire(context, url, okHttpClient, isPrewarm = true) }
        }
    }

    fun invalidateUrl(url: String?) {
        if (!url.isNullOrBlank()) {
            RollingStreamManager.invalidate(url)
        }
    }

    fun downloadToFile(okHttpClient: OkHttpClient, url: String, outFile: File) {
        if (!SecurityGuard.isSafeRemoteHttpsUrl(url)) {
            throw IOException("Blocked untrusted download URI")
        }
        val knownTotal = parseClenParam(url)
        val isGoogleVideo = isGoogleVideoUri(url)

        if (!isGoogleVideo) {
            val req = Request.Builder().url(url).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response body")
                val expectedLen = body.contentLength().takeIf { it > 0L }
                FileOutputStream(outFile).use { out -> body.byteStream().copyTo(out, 32 * 1024) }
                if (expectedLen != null && outFile.length() != expectedLen) {
                    throw EOFException("Incomplete download: ${outFile.length()} / $expectedLen bytes")
                }
            }
            return
        }

        var offset = 0L
        var totalBytes = knownTotal
        FileOutputStream(outFile).use { out ->
            while (totalBytes == null || offset < totalBytes) {
                val chunk = fetchAdaptiveChunk(okHttpClient, url, offset, totalBytes)
                if (totalBytes == null && chunk.learnedTotal != null) {
                    totalBytes = chunk.learnedTotal
                }
                if (chunk.bytes.isEmpty()) {
                    if (totalBytes == null) break
                    throw EOFException("Unexpected empty chunk at offset $offset")
                }
                out.write(chunk.bytes)
                offset += chunk.bytes.size.toLong()
            }
        }
        if (totalBytes != null && outFile.length() != totalBytes) {
            throw EOFException("Incomplete download: ${outFile.length()} / $totalBytes bytes")
        }
    }
}

internal class RollingStreamSession(
    val key: String,
    private val url: String,
    val file: File,
    private val okHttpClient: OkHttpClient,
    @Volatile private var isPrewarm: Boolean = false
) {
    private val lock = Object()
    private var activeReaders: Int = 0
    private var deletePending: Boolean = false

    fun retainReader(): Boolean = synchronized(lock) {
        if (cancelled) return false
        activeReaders++
        true
    }

    fun releaseReader() = synchronized(lock) {
        activeReaders = (activeReaders - 1).coerceAtLeast(0)
        if (deletePending && activeReaders == 0) {
            deletePending = false
            runCatching { file.delete() }
        }
    }

    @Volatile
    var totalLength: Long? = YouTubeChunkedDownloader.parseClenParam(url)
        private set

    @Volatile
    var downloadedBytes: Long = 0L
        private set

    @Volatile
    var completed: Boolean = false
        private set

    @Volatile
    var cancelled: Boolean = false
        private set

    @Volatile
    var failure: IOException? = null
        private set

    @Volatile
    var failedAtMs: Long = 0L
        private set

    @Volatile
    private var started: Boolean = false
    private var downloadStartedRunning: Boolean = false
    private var scheduledFuture: java.util.concurrent.Future<*>? = null
    private var workerThread: Thread? = null

    @Volatile
    private var activeCall: Call? = null

    fun ensureStarted() {
        val exec: ThreadPoolExecutor
        synchronized(lock) {
            if (started || cancelled) return
            started = true
            exec = if (isPrewarm) prewarmExecutor else executor
            scheduledFuture = exec.submit { runSequentialDownload() }
        }
    }

    fun promoteFromPrewarm() {
        val resubmitMain: Boolean
        synchronized(lock) {
            if (cancelled || completed || !isPrewarm) return
            isPrewarm = false
            val running = workerThread
            if (running != null) {
                runCatching { running.priority = Thread.NORM_PRIORITY }
                resubmitMain = false
            } else if (!downloadStartedRunning) {
                scheduledFuture?.cancel(false)
                scheduledFuture = null
                started = true
                resubmitMain = true
            } else {
                resubmitMain = false
            }
        }
        if (resubmitMain) {
            synchronized(lock) {
                if (!cancelled && !downloadStartedRunning) {
                    scheduledFuture = executor.submit { runSequentialDownload() }
                }
            }
        }
    }

    private fun runSequentialDownload() {
        synchronized(lock) {
            if (cancelled || downloadStartedRunning) return
            downloadStartedRunning = true
            workerThread = Thread.currentThread()
            if (!isPrewarm) {
                runCatching { workerThread?.priority = Thread.NORM_PRIORITY }
            }
        }
        var raf: RandomAccessFile? = null
        val ioBuf = ByteArray(32 * 1024)
        try {
            file.parentFile?.mkdirs()
            if (cancelled) return
            raf = RandomAccessFile(file, "rw")
            raf.setLength(0L)
            var offset = 0L
            var transientResumeAttempts = 0

            while (!cancelled) {
                val knownTotal = totalLength
                if (knownTotal != null && offset >= knownTotal) {
                    synchronized(lock) {
                        if (!cancelled) completed = true
                        lock.notifyAll()
                    }
                    break
                }

                val streamed = try {
                    streamNextChunk(raf, offset, knownTotal, ioBuf)
                } catch (sfe: StreamForbiddenException) {
                    throw sfe
                } catch (io: IOException) {
                    if (!cancelled &&
                        !YouTubeChunkedDownloader.isNonRetryableRangeError(io) &&
                        transientResumeAttempts < 2
                    ) {
                        transientResumeAttempts++
                        val waitMs = if (transientResumeAttempts == 1) 800L else 1_600L
                        sleepInterruptibly(waitMs)
                        continue
                    }
                    throw io
                }
                transientResumeAttempts = 0
                if (cancelled) break
                val chunkBytes = streamed.first
                val learnedTotal = streamed.second
                if (chunkBytes <= 0L) {
                    synchronized(lock) {
                        if (totalLength == null && learnedTotal != null) {
                            totalLength = learnedTotal
                        }
                        val tot = totalLength
                        if (tot != null && offset < tot) {
                            throw EOFException("Unexpected stream EOF at $offset/$tot")
                        }
                        if (!cancelled) {
                            if (totalLength == null) totalLength = offset
                            completed = true
                        }
                        lock.notifyAll()
                    }
                    break
                }

                offset += chunkBytes
                synchronized(lock) {
                    if (totalLength == null && learnedTotal != null) {
                        totalLength = learnedTotal
                    }
                    downloadedBytes = offset
                    val tot = totalLength
                    if (!cancelled && tot != null && offset >= tot) {
                        completed = true
                    }
                    lock.notifyAll()
                }

                if (completed) break
            }
        } catch (t: Throwable) {
            synchronized(lock) {
                if (!cancelled) {
                    val ioErr = (t as? IOException) ?: IOException(t.message ?: "Stream error", t)
                    failure = ioErr
                    failedAtMs = System.currentTimeMillis()
                    if (ioErr is StreamForbiddenException) {
                        RollingStreamManager.markFailed(key)
                    }
                }
                lock.notifyAll()
            }
        } finally {
            synchronized(lock) {
                activeCall = null
                workerThread = null
                scheduledFuture = null
            }
            runCatching { raf?.close() }
        }
    }

    internal fun streamNextChunk(
        raf: RandomAccessFile,
        offset: Long,
        totalBytesKnown: Long?,
        ioBuf: ByteArray
    ): Pair<Long, Long?> {
        val sizesToTry = if (offset == 0L) {
            YouTubeChunkedDownloader.ADAPTIVE_CHUNK_SIZES
        } else {
            longArrayOf(262_144L, 131_072L, 65_536L)
        }
        var lastError: IOException? = null
        var lastCode = 0
        var forbiddenCount = 0

        for (chunkSize in sizesToTry) {
            val endInclusive = if (totalBytesKnown != null) {
                min(offset + chunkSize - 1L, totalBytesKnown - 1L)
            } else {
                offset + chunkSize - 1L
            }
            val requestedSize = (endInclusive - offset + 1L).coerceAtLeast(1L)
            var rateLimitedBreak = false
            for (attempt in 0 until 4) {
                if (cancelled) throw IOException("Stream cancelled")
                var trySmallerChunk = false
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Range", "bytes=$offset-$endInclusive")
                        .header("Connection", "keep-alive")
                        .build()
                    val call = okHttpClient.newCall(req)
                    synchronized(lock) {
                        if (cancelled) throw IOException("Stream cancelled")
                        activeCall = call
                    }
                    call.execute().use { resp ->
                        if (resp.code == 206 || (resp.code == 200 && offset == 0L)) {
                            val contentRange = resp.header("Content-Range")
                            if (resp.code == 206 && !YouTubeChunkedDownloader.contentRangeStartsAt(contentRange, offset)) {
                                throw IOException("Mismatched Content-Range '$contentRange' at offset $offset")
                            }
                            val learnedTotal = totalBytesKnown ?: when {
                                resp.code == 206 -> YouTubeChunkedDownloader.parseContentRangeTotal(contentRange)
                                else -> resp.body?.contentLength()?.takeIf { it > 0L }
                            }
                            val bodyStream = resp.body?.byteStream() ?: return 0L to learnedTotal
                            raf.seek(offset)
                            val maxChunkRead = min(requestedSize, 4L * 1024L * 1024L)
                            var chunkWritten = 0L
                            var zeroReads = 0
                            while (!cancelled) {
                                val remaining = maxChunkRead - chunkWritten
                                if (remaining <= 0L) break
                                val toRead = min(ioBuf.size.toLong(), remaining).toInt()
                                val read = bodyStream.read(ioBuf, 0, toRead)
                                if (read < 0) break
                                if (read == 0) {
                                    if (++zeroReads >= 8) break
                                    continue
                                }
                                zeroReads = 0
                                raf.write(ioBuf, 0, read)
                                chunkWritten += read.toLong()
                            }
                            if (cancelled) throw IOException("Stream cancelled")
                            val committed = offset + chunkWritten
                            if (raf.length() > committed) {
                                raf.setLength(committed)
                            }
                            synchronized(lock) {
                                if (totalLength == null && learnedTotal != null) {
                                    totalLength = learnedTotal
                                }
                                if (committed > downloadedBytes) {
                                    downloadedBytes = committed
                                }
                                lock.notifyAll()
                            }
                            return chunkWritten to learnedTotal
                        }
                        lastCode = resp.code
                        when (resp.code) {
                            200 -> throw IOException("Server ignored Range header at offset $offset (HTTP 200)")
                            403 -> {
                                forbiddenCount++
                                lastError = StreamForbiddenException(offset, 403)
                                if (forbiddenCount >= 2) throw lastError!!
                                trySmallerChunk = true
                            }
                            429 -> {
                                val retrySec = resp.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 5L)
                                val waitMs = if (retrySec != null) retrySec * 1000L else 1_200L * (attempt + 1)
                                lastError = IOException("HTTP 429 rate limited at $offset-$endInclusive")
                                if (attempt < 2 && !cancelled) {
                                    sleepInterruptibly(waitMs)
                                } else {
                                    rateLimitedBreak = true
                                }
                            }
                            404, 410 -> trySmallerChunk = true
                            else -> lastError = IOException("HTTP ${resp.code} at range $offset-$endInclusive")
                        }
                    }
                } catch (sfe: StreamForbiddenException) {
                    throw sfe
                } catch (io: IOException) {
                    if (cancelled) throw io
                    lastError = io
                    if (YouTubeChunkedDownloader.isNonRetryableRangeError(io)) throw io
                } finally {
                    synchronized(lock) { activeCall = null }
                }
                if (trySmallerChunk || rateLimitedBreak) break
                if (lastCode != 429 && attempt < 3 && !cancelled) {
                    val waitMs = when (attempt) {
                        0 -> 260L
                        1 -> 700L
                        else -> 1_400L
                    }
                    sleepInterruptibly(waitMs)
                }
            }
            if (rateLimitedBreak) break
        }
        if (lastCode == 403) throw StreamForbiddenException(offset, 403)
        throw (lastError ?: IOException("GoogleVideo chunk HTTP $lastCode at $offset"))
    }

    private fun sleepInterruptibly(waitMs: Long) {
        if (waitMs <= 0L) return
        synchronized(lock) {
            if (!cancelled) {
                runCatching { lock.wait(waitMs) }
            }
        }
    }

    fun awaitOffsetAvailable(targetOffset: Long, readerClosed: () -> Boolean) {
        synchronized(lock) {
            while (!cancelled && !readerClosed()) {
                val err = failure
                if (downloadedBytes > targetOffset) return
                if (completed) return
                if (err != null) throw err
                lock.wait(120L)
            }
        }
    }

    fun snapshotState(): Triple<Long, Long?, Boolean> = synchronized(lock) {
        Triple(downloadedBytes, totalLength, completed)
    }

    fun cancelAndDelete() {
        val callToCancel: Call?
        synchronized(lock) {
            cancelled = true
            callToCancel = activeCall
            lock.notifyAll()
            if (activeReaders == 0) {
                runCatching { file.delete() }
            } else {
                deletePending = true
            }
        }
        runCatching { callToCancel?.cancel() }
    }

    fun hasActiveReaders(): Boolean = synchronized(lock) { activeReaders > 0 }

    private companion object {
        val threadSeq = AtomicInteger(1)
        val executor = ThreadPoolExecutor(
            3,
            3,
            30L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(),
            ThreadFactory { r ->
                Thread(r, "spofy-stream-${threadSeq.getAndIncrement()}").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY
                }
            }
        ).apply { allowCoreThreadTimeOut(true) }
        val prewarmExecutor = ThreadPoolExecutor(
            1,
            1,
            20L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(),
            ThreadFactory { r ->
                Thread(r, "spofy-prewarm-${threadSeq.getAndIncrement()}").apply {
                    isDaemon = true
                    priority = Thread.MIN_PRIORITY
                }
            }
        ).apply { allowCoreThreadTimeOut(true) }
    }
}

private object RollingStreamManager {
    private const val MAX_SESSIONS = 5
    private const val FAILED_URL_COOLDOWN_MS = 10_000L
    private val sessionSeq = AtomicLong(1L)
    private val sessions = ConcurrentHashMap<String, RollingStreamSession>()
    private val failedUrls = ConcurrentHashMap<String, Long>()
    private val lruOrder = ArrayDeque<String>()

    fun markFailed(key: String) {
        val now = System.currentTimeMillis()
        if (failedUrls.size > 128) {
            failedUrls.entries.removeIf { it.value <= now }
        }
        failedUrls[key] = now + FAILED_URL_COOLDOWN_MS
    }

    fun invalidate(url: String) {
        val key = sha256Hex(url)
        failedUrls.remove(key)
        synchronized(lruOrder) {
            val existing = sessions[key]
            if (existing != null && (existing.failure != null || existing.cancelled)) {
                lruOrder.remove(key)
                sessions.remove(key)
                existing.cancelAndDelete()
            }
        }
    }

    fun tryCopyCompletedBuffer(url: String, destFile: File): Boolean {
        val key = sha256Hex(url)
        val existing = sessions[key] ?: return false
        val (_, totalLen, completed) = existing.snapshotState()
        if (!completed || existing.cancelled || existing.failure != null || !existing.file.exists()) {
            return false
        }
        if (!existing.retainReader()) return false
        return try {
            val actualLen = existing.file.length()
            if (actualLen <= 0L || (totalLen != null && actualLen < totalLen)) {
                false
            } else {
                runCatching {
                    existing.file.copyTo(destFile, overwrite = true)
                    destFile.length() == actualLen
                }.getOrDefault(false)
            }
        } finally {
            existing.releaseReader()
        }
    }

    fun acquire(
        context: Context,
        url: String,
        okHttpClient: OkHttpClient,
        retainForReader: Boolean = false,
        isPrewarm: Boolean = false
    ): RollingStreamSession {
        val key = sha256Hex(url)
        val failUntil = failedUrls[key]
        if (failUntil != null) {
            if (System.currentTimeMillis() < failUntil) {
                throw StreamForbiddenException(0L, 403)
            } else {
                failedUrls.remove(key)
            }
        }
        val cacheDir = File(context.cacheDir, "yt_stream_buf").apply { mkdirs() }

        synchronized(lruOrder) {
            val existing = sessions[key]
            if (existing != null && !existing.cancelled && existing.file.exists() && existing.failure == null) {
                lruOrder.remove(key)
                lruOrder.addLast(key)
                if (retainForReader) existing.retainReader()
                if (!isPrewarm) existing.promoteFromPrewarm()
                existing.ensureStarted()
                return existing
            }
            if (existing != null) {
                lruOrder.remove(key)
                sessions.remove(key)
                existing.cancelAndDelete()
            }

            while (lruOrder.size >= MAX_SESSIONS) {
                val idleKey = lruOrder.firstOrNull { candidate ->
                    sessions[candidate]?.hasActiveReaders() != true
                } ?: break
                lruOrder.remove(idleKey)
                sessions.remove(idleKey)?.cancelAndDelete()
            }

            val file = File(cacheDir, "$key-${sessionSeq.getAndIncrement()}.buf")
            val created = RollingStreamSession(key, url, file, okHttpClient, isPrewarm = isPrewarm)
            if (retainForReader) created.retainReader()
            sessions[key] = created
            lruOrder.addLast(key)
            created.ensureStarted()
            return created
        }
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}

@OptIn(UnstableApi::class)
class YouTubeChunkedDataSourceFactory(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) : DataSource.Factory {
    private val defaultFactory = DefaultDataSource.Factory(context)
    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)

    override fun createDataSource(): DataSource {
        return YouTubeChunkedDataSource(
            context = context.applicationContext,
            okHttpClient = okHttpClient,
            delegate = defaultFactory.createDataSource(),
            httpDelegate = okHttpDataSourceFactory.createDataSource()
        )
    }
}

@OptIn(UnstableApi::class)
private class YouTubeChunkedDataSource(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val delegate: DataSource,
    private val httpDelegate: DataSource
) : BaseDataSource(/* isNetwork = */ true) {

    private var activeDelegate: DataSource? = null
    private var session: RollingStreamSession? = null
    private var raf: RandomAccessFile? = null
    private var currentUri: Uri? = null
    private var opened = false

    @Volatile
    private var closed = false

    private var readPosition = 0L
    private var bytesRemaining = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        val rawUri = uri.toString()
        val host = YouTubeChunkedDownloader.normalizeHost(uri.host)
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()

        if (scheme == "http" || scheme == "https") {
            if (!SecurityGuard.isSafeRemoteHttpsUrl(rawUri)) {
                throw IOException("Blocked untrusted remote stream URI")
            }
            val isRemoteGoogleVideo = scheme == "https" &&
                YouTubeChunkedDownloader.isGoogleVideoHost(host) &&
                YouTubeChunkedDownloader.isGoogleVideoUri(rawUri)
            if (!isRemoteGoogleVideo) {
                currentUri = uri
                activeDelegate = httpDelegate
                return try {
                    val len = httpDelegate.open(dataSpec)
                    opened = true
                    len
                } catch (t: Throwable) {
                    activeDelegate = null
                    opened = false
                    throw t
                }
            }
        } else {
            val allowedRoots = listOf(
                File(context.filesDir, "offline_cache"),
                File(context.cacheDir, "yt_stream_buf"),
                File(context.cacheDir, "studio_media")
            )
            if (!SecurityGuard.isAllowedStreamUri(rawUri, allowedRoots)) {
                throw IOException("Blocked stream URI")
            }
            currentUri = uri
            activeDelegate = delegate
            return try {
                val len = delegate.open(dataSpec)
                opened = true
                len
            } catch (t: Throwable) {
                activeDelegate = null
                opened = false
                throw t
            }
        }

        closed = false
        activeDelegate = null
        currentUri = uri
        readPosition = dataSpec.position.coerceAtLeast(0L)

        transferInitializing(dataSpec)
        val activeSession = RollingStreamManager.acquire(context, uri.toString(), okHttpClient, retainForReader = true)
        session = activeSession

        try {
            activeSession.awaitOffsetAvailable(readPosition) { closed }
            if (closed) {
                throw IOException("DataSource closed while opening stream")
            }
            if (!activeSession.file.exists()) {
                throw IOException("Stream buffer unavailable")
            }
            raf = RandomAccessFile(activeSession.file, "r")
            raf?.seek(readPosition)
        } catch (t: Throwable) {
            runCatching { raf?.close() }
            raf = null
            activeSession.releaseReader()
            session = null
            throw t
        }
        opened = true
        transferStarted(dataSpec)

        val (_, totalLen, _) = activeSession.snapshotState()
        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalLen != null -> (totalLen - readPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val dlg = activeDelegate
        if (dlg != null) {
            return dlg.read(buffer, offset, length)
        }
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val activeSession = session ?: return C.RESULT_END_OF_INPUT
        val reader = raf ?: return C.RESULT_END_OF_INPUT

        activeSession.awaitOffsetAvailable(readPosition) { closed }
        if (closed) return C.RESULT_END_OF_INPUT

        val (availBytes, totalLen, isDone) = activeSession.snapshotState()
        val unread = availBytes - readPosition
        if (unread <= 0L) {
            if (activeSession.cancelled) throw IOException("Stream session cancelled")
            val err = activeSession.failure
            if (err != null) throw err
            if (isDone) {
                if (totalLen != null && readPosition < totalLen) {
                    throw EOFException("Premature EOF at $readPosition/$totalLen")
                }
                return C.RESULT_END_OF_INPUT
            }
            throw IOException("Stream read stalled before EOF")
        }

        val maxWanted = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            min(length.toLong(), unread).toInt()
        } else {
            min(min(length.toLong(), unread), bytesRemaining).toInt()
        }
        if (maxWanted <= 0) return C.RESULT_END_OF_INPUT

        val bytesRead = reader.read(buffer, offset, maxWanted)
        if (bytesRead < 0) return C.RESULT_END_OF_INPUT
        if (bytesRead == 0) return 0

        readPosition += bytesRead
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead.toLong()
        }
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = activeDelegate?.uri ?: currentUri

    override fun close() {
        closed = true
        val dlg = activeDelegate
        if (dlg != null) {
            activeDelegate = null
            if (opened) {
                opened = false
                dlg.close()
            }
            return
        }
        runCatching { raf?.close() }
        raf = null
        session?.releaseReader()
        session = null
        currentUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
