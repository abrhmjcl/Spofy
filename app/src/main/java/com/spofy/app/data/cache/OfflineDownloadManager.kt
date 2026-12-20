package com.spofy.app.data.cache

import android.content.Context
import android.media.MediaExtractor
import android.os.StatFs
import android.util.Log
import com.spofy.app.data.db.OfflineAssetEntity
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.data.remote.YouTubeMusicClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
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

    suspend fun downloadAndPinTrack(
        track: TrackEntity,
        maxQuotaBytes: Long,
        isPinned: Boolean = true
    ): DownloadResult = withContext(Dispatchers.IO) {
        val mutex = trackLocks.computeIfAbsent(track.id) { Mutex() }
        mutex.withLock {
            downloadAndPinTrackLocked(track, maxQuotaBytes, isPinned)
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
            File(existing.localCachePath).let { it.exists() && it.length() > 0L }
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
                ytMusicClient.resolveAudioStream(track.externalId)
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
        try {
            val downloadOk = run {
                val copiedFromBuffer = YouTubeChunkedDownloader.tryCopyCachedBuffer(resolved.streamUrl, partFile) &&
                    partFile.length() > 0L && verifyMediaHeader(partFile)
                if (copiedFromBuffer) {
                    true
                } else {
                    val firstUrl = resolved.streamUrl
                    val firstTry = try {
                        YouTubeChunkedDownloader.downloadToFile(okHttpClient, firstUrl, partFile)
                        partFile.length() > 0L && verifyMediaHeader(partFile)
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
                                preferM4a = true,
                                forceRefresh = true,
                                excludeUrl = firstUrl
                            )
                            YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                            partFile.length() > 0L && verifyMediaHeader(partFile)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Throwable) {
                            lastErrorMsg = err.message
                            Log.e("SpofyOffline", "M4A fallback download failed for ${track.id}: ${err.message}", err)
                            false
                        }
                    }
                }
            }

            val partSize = partFile.length()
            if (!downloadOk || !partFile.exists() || partSize <= 0L) {
                dao.upsertOfflineAsset(
                    OfflineAssetEntity(
                        trackId = track.id,
                        localCachePath = finalFile.absolutePath,
                        fileSizeBytes = 0L,
                        probeOk = false,
                        isPinned = isPinned,
                        status = OfflineStatus.FAILED,
                        lastAccessedMs = System.currentTimeMillis()
                    )
                )
                return DownloadResult.Failure(
                    if (lastErrorMsg?.contains("403") == true || lastErrorMsg?.contains("memutus", ignoreCase = true) == true) {
                        "Server audio menolak unduhan penuh (HTTP 403). Coba lagu lain atau tunggu sebentar."
                    } else {
                        "Unduhan offline gagal${lastErrorMsg?.let { ": $it" } ?: ". Coba lagi."}"
                    }
                )
            }

            val actualQuotaOk = cacheManager.ensurePinQuotaOrEvictLru(
                incomingBytes = partSize,
                maxQuotaBytes = maxQuotaBytes,
                freeDiskBytes = getFreeBytes()
            )
            if (!actualQuotaOk) {
                dao.upsertOfflineAsset(
                    OfflineAssetEntity(
                        trackId = track.id,
                        localCachePath = finalFile.absolutePath,
                        fileSizeBytes = 0L,
                        probeOk = false,
                        isPinned = isPinned,
                        status = OfflineStatus.FAILED,
                        lastAccessedMs = System.currentTimeMillis()
                    )
                )
                return DownloadResult.Failure("Penyimpanan tidak cukup untuk menyimpan file hasil unduhan.")
            }

            val renamed = partFile.renameTo(finalFile)
            if (!renamed) {
                val backupFile = File(finalFile.parentFile, "${finalFile.name}.bak")
                val hadExisting = finalFile.exists()
                if (hadExisting) finalFile.renameTo(backupFile)
                try {
                    partFile.copyTo(finalFile, overwrite = true)
                    if (backupFile.exists()) backupFile.delete()
                } catch (io: Throwable) {
                    if (hadExisting && backupFile.exists() && !finalFile.exists()) {
                        backupFile.renameTo(finalFile)
                    }
                    throw io
                }
            }

            val finalSize = finalFile.length()
            if (finalSize <= 0L) {
                finalFile.delete()
                return DownloadResult.Failure("File hasil unduhan kosong.")
            }
            dao.upsertTracks(
                listOf(
                    track.copy(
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
            return DownloadResult.Success(finalFile.absolutePath, finalSize)
        } finally {
            if (partFile.exists()) partFile.delete()
        }
    }

    suspend fun deleteCachedAsset(trackId: String) = withContext(Dispatchers.IO) {
        val asset = dao.getOfflineAsset(trackId)
        if (asset != null) {
            File(asset.localCachePath).delete()
        }
        dao.deleteOfflineAsset(trackId)
    }

    suspend fun clearUnpinnedCache() = withContext(Dispatchers.IO) {
        val evictable = dao.getEvictableLruAssets()
        evictable.forEach { File(it.localCachePath).delete() }
        dao.deleteUnpinnedOfflineAssets()
    }

    fun getFreeBytes(): Long = runCatching {
        val stat = StatFs(cacheRoot.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    private fun verifyMediaHeader(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            extractor.trackCount > 0
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }
}
