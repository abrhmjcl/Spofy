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
import com.spofy.app.core.security.SecurityGuard
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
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

    fun isGoogleVideoUri(uriString: String): Boolean {
        val host = runCatching { Uri.parse(uriString).host?.lowercase() }.getOrNull().orEmpty()
        return host.endsWith("googlevideo.com")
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

    fun fetchAdaptiveChunk(
        okHttpClient: OkHttpClient,
        url: String,
        offset: Long,
        totalBytesKnown: Long?
    ): Pair<ByteArray, Long?> {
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
            for (attempt in 0 until 3) {
                var trySmallerChunk = false
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Range", "bytes=$offset-$endInclusive")
                        .header("Connection", "keep-alive")
                        .build()

                    okHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful || resp.code == 206) {
                            val learnedTotal = totalBytesKnown ?: parseContentRangeTotal(resp.header("Content-Range"))
                            val bytes = resp.body?.bytes() ?: ByteArray(0)
                            return bytes to learnedTotal
                        }
                        lastCode = resp.code
                        Log.w("SpofyStream", "FAIL off=$offset req=$chunkSize code=${resp.code} proto=${resp.protocol} try=$attempt")
                        if (resp.code == 403) {
                            forbiddenCount++
                            lastError = StreamForbiddenException(offset, 403)
                            // 2nd consecutive 403 means hard CDN byte-cap (e.g., 1 MiB cutoff): fail fast for M4A fallback
                            if (forbiddenCount >= 2 || (offset >= 1_048_576L && forbiddenCount >= 2)) {
                                throw lastError!!
                            }
                            trySmallerChunk = true
                        } else if (resp.code == 404 || resp.code == 410) {
                            trySmallerChunk = true
                        } else {
                            lastError = IOException("HTTP ${resp.code} at range $offset-$endInclusive")
                        }
                    }
                } catch (sfe: StreamForbiddenException) {
                    throw sfe
                } catch (io: IOException) {
                    lastError = io
                    Log.w("SpofyStream", "IO glitch off=$offset req=$chunkSize try=$attempt: ${io.message}")
                }
                if (trySmallerChunk) break
                if (attempt < 2) {
                    runCatching { Thread.sleep(160L * (attempt + 1)) }
                }
            }
        }
        if (lastCode == 403) throw StreamForbiddenException(offset, 403)
        throw (lastError ?: IOException("GoogleVideo chunk HTTP $lastCode at $offset"))
    }

    fun tryCopyCachedBuffer(url: String, outFile: File): Boolean {
        return RollingStreamManager.tryCopyCompletedBuffer(url, outFile)
    }

    fun prewarmStream(context: Context, okHttpClient: OkHttpClient, url: String) {
        if (SecurityGuard.isSafeRemoteHttpsUrl(url) && isGoogleVideoUri(url)) {
            runCatching { RollingStreamManager.acquire(context, url, okHttpClient) }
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
                val stream = resp.body?.byteStream() ?: error("Empty response body")
                FileOutputStream(outFile).use { out -> stream.copyTo(out, 32 * 1024) }
            }
            return
        }

        var offset = 0L
        var totalBytes = knownTotal
        FileOutputStream(outFile).use { out ->
            while (totalBytes == null || offset < totalBytes) {
                val (bytes, learnedTotal) = fetchAdaptiveChunk(okHttpClient, url, offset, totalBytes)
                if (totalBytes == null && learnedTotal != null) {
                    totalBytes = learnedTotal
                }
                if (bytes.isEmpty()) {
                    if (totalBytes == null) break
                    throw EOFException("Unexpected empty chunk at offset $offset")
                }
                out.write(bytes)
                offset += bytes.size.toLong()
                if (totalBytes == null && bytes.size.toLong() < CHUNK_SIZE_BYTES) {
                    break
                }
            }
        }
    }
}

private class RollingStreamSession(
    val key: String,
    private val url: String,
    val file: File,
    private val okHttpClient: OkHttpClient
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

    @Volatile
    private var activeCall: Call? = null

    fun ensureStarted() {
        synchronized(lock) {
            if (started) return
            started = true
        }
        executor.submit { runSequentialDownload() }
    }

    private fun runSequentialDownload() {
        var raf: RandomAccessFile? = null
        val ioBuf = ByteArray(32 * 1024)
        try {
            file.parentFile?.mkdirs()
            raf = RandomAccessFile(file, "rw")
            raf.setLength(0L)
            var offset = 0L

            while (!cancelled) {
                val knownTotal = totalLength
                if (knownTotal != null && offset >= knownTotal) {
                    synchronized(lock) {
                        completed = true
                        lock.notifyAll()
                    }
                    break
                }

                val streamed = streamNextChunk(raf, offset, knownTotal, ioBuf)
                val chunkBytes = streamed.first
                val learnedTotal = streamed.second
                if (chunkBytes <= 0L) {
                    synchronized(lock) {
                        if (totalLength == null && learnedTotal != null) {
                            totalLength = learnedTotal
                        } else if (totalLength == null) {
                            totalLength = offset
                        }
                        completed = true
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
                    if (tot != null && offset >= tot) {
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
            activeCall = null
            runCatching { raf?.close() }
        }
    }

    private fun streamNextChunk(
        raf: RandomAccessFile,
        offset: Long,
        totalBytesKnown: Long?,
        ioBuf: ByteArray
    ): Pair<Long, Long?> {
        val sizesToTry = if (offset == 0L) {
            YouTubeChunkedDownloader.ADAPTIVE_CHUNK_SIZES
        } else {
            longArrayOf(524_288L, 262_144L, 131_072L)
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
            for (attempt in 0 until 3) {
                if (cancelled) throw IOException("Stream cancelled")
                var trySmallerChunk = false
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Range", "bytes=$offset-$endInclusive")
                        .header("Connection", "keep-alive")
                        .build()
                    val call = okHttpClient.newCall(req)
                    activeCall = call
                    call.execute().use { resp ->
                        if (resp.isSuccessful || resp.code == 206) {
                            val learnedTotal = totalBytesKnown
                                ?: YouTubeChunkedDownloader.parseContentRangeTotal(resp.header("Content-Range"))
                            val bodyStream = resp.body?.byteStream() ?: return 0L to learnedTotal
                            var chunkWritten = 0L
                            while (!cancelled) {
                                val read = bodyStream.read(ioBuf)
                                if (read <= 0) break
                                raf.write(ioBuf, 0, read)
                                chunkWritten += read.toLong()
                                synchronized(lock) {
                                    if (totalLength == null && learnedTotal != null) {
                                        totalLength = learnedTotal
                                    }
                                    downloadedBytes = offset + chunkWritten
                                    lock.notifyAll()
                                }
                            }
                            return chunkWritten to learnedTotal
                        }
                        lastCode = resp.code
                        if (resp.code == 403) {
                            forbiddenCount++
                            lastError = StreamForbiddenException(offset, 403)
                            if (forbiddenCount >= 2) throw lastError!!
                            trySmallerChunk = true
                        } else if (resp.code == 404 || resp.code == 410) {
                            trySmallerChunk = true
                        } else {
                            lastError = IOException("HTTP ${resp.code} at range $offset-$endInclusive")
                        }
                    }
                } catch (sfe: StreamForbiddenException) {
                    throw sfe
                } catch (io: IOException) {
                    if (cancelled) throw io
                    lastError = io
                } finally {
                    activeCall = null
                }
                if (trySmallerChunk) break
                if (attempt < 2 && !cancelled) {
                    runCatching { Thread.sleep(140L * (attempt + 1)) }
                }
            }
        }
        if (lastCode == 403) throw StreamForbiddenException(offset, 403)
        throw (lastError ?: IOException("GoogleVideo chunk HTTP $lastCode at $offset"))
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

    private companion object {
        val threadSeq = AtomicInteger(1)
        val executor = ThreadPoolExecutor(
            2,
            2,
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
    }
}

private object RollingStreamManager {
    private const val MAX_SESSIONS = 5
    private const val FAILED_URL_COOLDOWN_MS = 30_000L
    private val sessions = ConcurrentHashMap<String, RollingStreamSession>()
    private val failedUrls = ConcurrentHashMap<String, Long>()
    private val lruOrder = ArrayDeque<String>()

    fun markFailed(key: String) {
        failedUrls[key] = System.currentTimeMillis() + FAILED_URL_COOLDOWN_MS
    }

    fun tryCopyCompletedBuffer(url: String, destFile: File): Boolean {
        val key = sha256Hex(url)
        val existing = sessions[key] ?: return false
        val (_, totalLen, completed) = existing.snapshotState()
        if (!completed || existing.cancelled || existing.failure != null || !existing.file.exists()) {
            return false
        }
        val actualLen = existing.file.length()
        if (actualLen <= 0L || (totalLen != null && actualLen < totalLen)) {
            return false
        }
        return runCatching {
            existing.file.copyTo(destFile, overwrite = true)
            destFile.length() == actualLen
        }.getOrDefault(false)
    }

    fun acquire(
        context: Context,
        url: String,
        okHttpClient: OkHttpClient,
        retainForReader: Boolean = false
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
                existing.ensureStarted()
                return existing
            }
            existing?.cancelAndDelete()

            while (lruOrder.size >= MAX_SESSIONS) {
                val oldestKey = lruOrder.removeFirst()
                sessions.remove(oldestKey)?.cancelAndDelete()
            }

            val file = File(cacheDir, "$key.buf")
            val created = RollingStreamSession(key, url, file, okHttpClient)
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

    override fun createDataSource(): DataSource {
        return YouTubeChunkedDataSource(
            context = context.applicationContext,
            okHttpClient = okHttpClient,
            delegate = defaultFactory.createDataSource()
        )
    }
}

@OptIn(UnstableApi::class)
private class YouTubeChunkedDataSource(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val delegate: DataSource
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
        val host = uri.host?.lowercase().orEmpty()
        val scheme = uri.scheme?.lowercase().orEmpty()
        if ((scheme == "http" || scheme == "https") && !SecurityGuard.isSafeRemoteHttpsUrl(rawUri)) {
            throw IOException("Blocked untrusted remote stream URI")
        }
        val isRemoteGoogleVideo = scheme == "https" && host.endsWith("googlevideo.com")

        if (!isRemoteGoogleVideo) {
            activeDelegate = delegate
            opened = true
            return delegate.open(dataSpec)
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

        val (availBytes, _, isDone) = activeSession.snapshotState()
        val unread = availBytes - readPosition
        if (unread <= 0L) {
            if (isDone) return C.RESULT_END_OF_INPUT
            val err = activeSession.failure
            if (err != null) throw err
            return C.RESULT_END_OF_INPUT
        }

        val maxWanted = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            min(length.toLong(), unread).toInt()
        } else {
            min(min(length.toLong(), unread), bytesRemaining).toInt()
        }
        if (maxWanted <= 0) return C.RESULT_END_OF_INPUT

        val bytesRead = reader.read(buffer, offset, maxWanted)
        if (bytesRead <= 0) return C.RESULT_END_OF_INPUT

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
