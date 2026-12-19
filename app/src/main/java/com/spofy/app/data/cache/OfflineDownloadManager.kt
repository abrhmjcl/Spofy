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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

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

    suspend fun downloadAndPinTrack(
        track: TrackEntity,
        maxQuotaBytes: Long,
        isPinned: Boolean = true
    ): DownloadResult = withContext(Dispatchers.IO) {
        val existing = dao.getOfflineAsset(track.id)
        if (existing != null && existing.status == OfflineStatus.CACHED_VERIFIED && File(existing.localCachePath).exists()) {
            dao.upsertOfflineAsset(
                existing.copy(
                    isPinned = isPinned || existing.isPinned,
                    lastAccessedMs = System.currentTimeMillis()
                )
            )
            return@withContext DownloadResult.Success(existing.localCachePath, existing.fileSizeBytes)
        }

        val reusedOrResolved = runCatching {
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
        }.getOrElse { return@withContext DownloadResult.Failure("Gagal mengambil URL audio: ${it.message}") }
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
            return@withContext DownloadResult.Failure(
                "Penyimpanan tidak cukup. Naikkan kuota cache atau lepas pin lagu lain."
            )
        }

        val finalFile = cacheManager.resolveTwoLevelCacheFile(track.id)
        val partFile = File(finalFile.parentFile, "${finalFile.name}.part")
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
        val downloadOk = run {
            val copiedFromBuffer = YouTubeChunkedDownloader.tryCopyCachedBuffer(resolved.streamUrl, partFile) &&
                verifyMediaHeader(partFile)
            if (copiedFromBuffer) {
                true
            } else {
                val firstUrl = resolved.streamUrl
                val firstTry = runCatching {
                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, firstUrl, partFile)
                    verifyMediaHeader(partFile)
                }.onFailure { err ->
                    lastErrorMsg = err.message
                    Log.w("SpofyOffline", "Primary download failed for ${track.id}: ${err.message}")
                }.getOrDefault(false)

                if (firstTry) {
                    true
                } else {
                    partFile.delete()
                    runCatching {
                        resolved = ytMusicClient.resolveAudioStream(
                            videoIdOrUrl = track.externalId,
                            preferM4a = true,
                            forceRefresh = true,
                            excludeUrl = firstUrl
                        )
                        YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                        verifyMediaHeader(partFile)
                    }.onFailure { err ->
                        lastErrorMsg = err.message
                        Log.e("SpofyOffline", "M4A fallback download failed for ${track.id}: ${err.message}", err)
                    }.getOrDefault(false)
                }
            }
        }

        if (!downloadOk || !partFile.exists() || partFile.length() == 0L) {
            partFile.delete()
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
            return@withContext DownloadResult.Failure(
                if (lastErrorMsg?.contains("403") == true || lastErrorMsg?.contains("memutus", ignoreCase = true) == true) {
                    "Server audio menolak unduhan penuh (HTTP 403). Coba lagu lain atau tunggu sebentar."
                } else {
                    "Unduhan offline gagal${lastErrorMsg?.let { ": $it" } ?: ". Coba lagi."}"
                }
            )
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        val finalSize = finalFile.length()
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
        DownloadResult.Success(finalFile.absolutePath, finalSize)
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
