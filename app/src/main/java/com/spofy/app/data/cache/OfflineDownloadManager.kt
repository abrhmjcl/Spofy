package com.spofy.app.data.cache

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.StatFs
import android.util.Log
import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.data.db.OfflineAssetEntity
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.data.remote.YouTubeMusicClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class DownloadResult {
    data class Success(val path: String, val sizeBytes: Long) : DownloadResult()
    data class Failure(val message: String) : DownloadResult()
}

class OfflineDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val dao: SpofyDao,
    private val ytMusicClient: YouTubeMusicClient
) {
    private val cacheRoot = File(context.filesDir, "offline_cache").apply { mkdirs() }
    private val cacheManager = OfflineCacheManager(cacheRoot, dao)
    private val trackLocks = ConcurrentHashMap<String, Mutex>()
    private val opGate = Mutex()
    private var activeDownloads = 0

    suspend fun downloadAndPinTrack(
        track: TrackEntity,
        maxQuotaBytes: Long,
        isPinned: Boolean = true
    ): DownloadResult = withContext(Dispatchers.IO) {
        val mutex = trackLocks.computeIfAbsent(track.id) { Mutex() }
        try {
            mutex.withLock {
                downloadAndPinTrackLocked(track, maxQuotaBytes, isPinned)
            }
        } finally {
            if (trackLocks.size > 256 && !mutex.isLocked) {
                trackLocks.remove(track.id, mutex)
            }
        }
    }

    private suspend fun downloadAndPinTrackLocked(
        track: TrackEntity,
        maxQuotaBytes: Long,
        isPinned: Boolean
    ): DownloadResult {
        val existing = dao.getOfflineAsset(track.id)
        if (existing != null &&
            existing.status == OfflineStatus.CACHED_VERIFIED &&
            File(existing.localCachePath).let {
                SecurityGuard.isWithinDirectory(cacheRoot, it) && it.exists() && it.length() > 0L
            }
        ) {
            dao.upsertOfflineAsset(
                existing.copy(
                    isPinned = isPinned || existing.isPinned,
                    lastAccessedMs = System.currentTimeMillis()
                )
            )
            return DownloadResult.Success(existing.localCachePath, existing.fileSizeBytes)
        }

        val reusedOrResolved = try {
            val now = System.currentTimeMillis()
            val canReuse = track.streamOrUri.startsWith("https://") &&
                track.streamOrUri.contains("googlevideo.com") &&
                (track.streamExpiresAtMs ?: 0L) > now + 60_000L
            if (canReuse) {
                com.spofy.app.data.remote.ResolvedAudioStream(
                    streamUrl = track.streamOrUri,
                    codec = track.codec,
                    bitrateKbps = track.bitrateKbps.takeIf { it > 0 } ?: 160,
                    sampleRateHz = track.sampleRateHz.takeIf { it > 0 } ?: 48_000,
                    expiresAtMs = track.streamExpiresAtMs ?: (now + 5L * 3600L * 1000L)
                )
            } else {
                ytMusicClient.resolveAudioStream(
                    videoIdOrUrl = track.externalId,
                    fallbackTitle = track.title,
                    fallbackArtist = track.artist,
                    fallbackDurationMs = track.durationMs
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return DownloadResult.Failure("Gagal mengambil URL audio: ${t.message}")
        }
        var resolved = reusedOrResolved

        val estimatedBytes = ((track.durationMs / 1000L).coerceAtLeast(30L) *
            (resolved.bitrateKbps * 1000L / 8L)).coerceAtLeast(512L * 1024L)
        val freeDiskBytes = getFreeBytes()

        val hasQuota = cacheManager.ensurePinQuotaOrEvictLru(
            incomingBytes = estimatedBytes,
            maxQuotaBytes = maxQuotaBytes,
            freeDiskBytes = freeDiskBytes
        )
        if (!hasQuota) {
            return DownloadResult.Failure(
                "Penyimpanan tidak cukup. Naikkan kuota cache atau lepas pin lagu lain."
            )
        }

        val finalFile = cacheManager.resolveTwoLevelCacheFile(track.id)
        val partFile = File(finalFile.parentFile, "${finalFile.name}.${UUID.randomUUID()}.part")
        partFile.parentFile?.mkdirs()

        opGate.withLock { activeDownloads++ }
        var markedTerminal = false
        try {
            dao.upsertOfflineAsset(
                OfflineAssetEntity(
                    trackId = track.id,
                    localCachePath = finalFile.absolutePath,
                    fileSizeBytes = 0L,
                    probeOk = false,
                    isPinned = isPinned,
                    status = OfflineStatus.DOWNLOADING,
                    lastAccessedMs = System.currentTimeMillis()
                )
            )

            var lastErrorMsg: String? = null
            val downloadOk = run {
                val copiedFromBuffer = YouTubeChunkedDownloader.tryCopyCachedBuffer(resolved.streamUrl, partFile) &&
                    partFile.length() > 0L && verifyMediaHeader(partFile, track.durationMs)
                if (copiedFromBuffer) {
                    true
                } else {
                    val firstUrl = resolved.streamUrl
                    val firstTry = try {
                        YouTubeChunkedDownloader.downloadToFile(okHttpClient, firstUrl, partFile)
                        partFile.length() > 0L && verifyMediaHeader(partFile, track.durationMs)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (err: Throwable) {
                        lastErrorMsg = err.message
                        Log.w("SpofyOffline", "Primary download failed for ${track.id}: ${err.message}")
                        false
                    }

                    if (firstTry) {
                        true
                    } else {
                        partFile.delete()
                        try {
                            resolved = ytMusicClient.resolveAudioStream(
                                videoIdOrUrl = track.externalId,
                                preferM4a = false,
                                forceRefresh = true,
                                excludeUrl = firstUrl,
                                fallbackTitle = track.title,
                                fallbackArtist = track.artist,
                                fallbackDurationMs = track.durationMs
                            )
                            YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                            partFile.length() > 0L && verifyMediaHeader(partFile, track.durationMs)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Throwable) {
                            lastErrorMsg = err.message
                            Log.e("SpofyOffline", "OPUS fallback download failed for ${track.id}: ${err.message}", err)
                            false
                        }
                    }
                }
            }

            val partSize = partFile.length()
            if (!downloadOk || !partFile.exists() || partSize <= 0L) {
                markAssetFailed(track.id, finalFile.absolutePath, isPinned)
                markedTerminal = true
                return DownloadResult.Failure(
                    if (lastErrorMsg?.contains("403") == true || lastErrorMsg?.contains("memutus", ignoreCase = true) == true) {
                        "Lagu belum bisa disimpan offline. Coba lagi nanti."
                    } else {
                        "Unduhan offline gagal${lastErrorMsg?.let { ": $it" } ?: ". Coba lagi."}"
                    }
                )
            }

            // partFile is already written under cacheRoot, so add partSize back to avoid double-counting against free disk space.
            val currentFree = getFreeBytes()
            val adjustedFreeBytes = if (Long.MAX_VALUE - currentFree < partSize) Long.MAX_VALUE else currentFree + partSize
            val actualQuotaOk = cacheManager.ensurePinQuotaOrEvictLru(
                incomingBytes = partSize,
                maxQuotaBytes = maxQuotaBytes,
                freeDiskBytes = adjustedFreeBytes
            )
            if (!actualQuotaOk) {
                markAssetFailed(track.id, finalFile.absolutePath, isPinned)
                markedTerminal = true
                return DownloadResult.Failure("Penyimpanan tidak cukup untuk menyimpan file hasil unduhan.")
            }

            val renamed = partFile.renameTo(finalFile)
            val backupFile = File(finalFile.parentFile, "${finalFile.name}.bak")
            var backedUp = false
            if (!renamed) {
                val hadExisting = finalFile.exists()
                backedUp = hadExisting && finalFile.renameTo(backupFile)
                if (hadExisting && !backedUp) {
                    throw IOException("Tidak dapat mencadangkan file cache lama sebelum mengganti.")
                }
                try {
                    partFile.copyTo(finalFile, overwrite = true)
                    if (finalFile.length() <= 0L) {
                        throw IOException("File hasil unduhan kosong setelah disalin.")
                    }
                    if (backupFile.exists()) backupFile.delete()
                } catch (io: Throwable) {
                    if (finalFile.exists()) finalFile.delete()
                    if (backedUp && backupFile.exists()) {
                        backupFile.renameTo(finalFile)
                    }
                    throw io
                }
            }

            val finalSize = finalFile.length()
            if (finalSize <= 0L) {
                finalFile.delete()
                if (backedUp && backupFile.exists()) {
                    backupFile.renameTo(finalFile)
                }
                markAssetFailed(track.id, finalFile.absolutePath, isPinned)
                markedTerminal = true
                return DownloadResult.Failure("File hasil unduhan kosong.")
            }
            dao.upsertTracksPreservingMeta(
                listOf(
                    track.copy(
                        streamOrUri = resolved.streamUrl,
                        codec = resolved.codec,
                        bitrateKbps = resolved.bitrateKbps,
                        sampleRateHz = resolved.sampleRateHz,
                        streamExpiresAtMs = resolved.expiresAtMs
                    )
                )
            )
            dao.upsertOfflineAsset(
                OfflineAssetEntity(
                    trackId = track.id,
                    localCachePath = finalFile.absolutePath,
                    fileSizeBytes = finalSize,
                    probeOk = true,
                    isPinned = isPinned,
                    status = OfflineStatus.CACHED_VERIFIED,
                    lastAccessedMs = System.currentTimeMillis()
                )
            )
            markedTerminal = true
            return DownloadResult.Success(finalFile.absolutePath, finalSize)
        } finally {
            if (partFile.exists()) partFile.delete()
            withContext(NonCancellable) {
                if (!markedTerminal) {
                    runCatching { markAssetFailed(track.id, finalFile.absolutePath, isPinned) }
                }
                opGate.withLock { activeDownloads = (activeDownloads - 1).coerceAtLeast(0) }
            }
        }
    }

    private suspend fun markAssetFailed(trackId: String, localPath: String, isPinned: Boolean) {
        dao.upsertOfflineAsset(
            OfflineAssetEntity(
                trackId = trackId,
                localCachePath = localPath,
                fileSizeBytes = 0L,
                probeOk = false,
                isPinned = isPinned,
                status = OfflineStatus.FAILED,
                lastAccessedMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCachedAsset(trackId: String) = withContext(Dispatchers.IO) {
        val mutex = trackLocks.computeIfAbsent(trackId) { Mutex() }
        mutex.withLock {
            val asset = dao.getOfflineAsset(trackId)
            if (asset != null) {
                val target = File(asset.localCachePath)
                if (SecurityGuard.isWithinDirectory(cacheRoot, target)) {
                    target.delete()
                }
            }
            dao.deleteOfflineAsset(trackId)
        }
    }

    suspend fun setPinned(trackId: String, isPinned: Boolean) = withContext(Dispatchers.IO) {
        val mutex = trackLocks.computeIfAbsent(trackId) { Mutex() }
        mutex.withLock {
            dao.setOfflineAssetPinned(trackId, isPinned)
        }
    }

    suspend fun clearUnpinnedCache() = withContext(Dispatchers.IO) {
        val candidates = dao.getNonPinnedRemovableAssets()
        candidates.forEach { entry ->
            val mutex = trackLocks.computeIfAbsent(entry.trackId) { Mutex() }
            mutex.withLock {
                val current = dao.getOfflineAsset(entry.trackId)
                if (current != null &&
                    !current.isPinned &&
                    current.status != OfflineStatus.DOWNLOADING &&
                    current.status != OfflineStatus.QUEUED
                ) {
                    val target = File(current.localCachePath)
                    if (!SecurityGuard.isWithinDirectory(cacheRoot, target)) {
                        dao.deleteOfflineAsset(entry.trackId)
                        return@withLock
                    }
                    if (!target.exists() || target.delete()) {
                        dao.deleteOfflineAsset(entry.trackId)
                    }
                }
            }
        }
    }

    fun getFreeBytes(): Long = runCatching {
        val stat = StatFs(cacheRoot.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    private fun verifyMediaHeader(file: File, expectedDurationMs: Long = 0L): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    audioIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioIdx < 0 || audioFormat == null) return false
            extractor.selectTrack(audioIdx)
            // Opus in WebM legitimately carries negative initial PTS (pre-skip); only -1L indicates no sample.
            if (extractor.sampleTime == -1L) return false
            if (expectedDurationMs >= 20_000L && audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                val durMs = audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000L
                if (durMs > 0L && durMs < (expectedDurationMs * 0.50).toLong()) {
                    return false
                }
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }
}
