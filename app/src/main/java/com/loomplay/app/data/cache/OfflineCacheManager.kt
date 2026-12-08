package com.loomplay.app.data.cache

import com.loomplay.app.data.db.LoomPlayDao
import java.io.File
import java.security.MessageDigest

sealed class FilenameValidationResult {
    data class Valid(val sanitizedName: String) : FilenameValidationResult()
    data class Invalid(val code: String, val message: String) : FilenameValidationResult()
}

/**
 * 2-Level Hex Offline Cache & Storage Guard (FR-09, FR-14, BR-11, Section 4.3).
 * Layout mirrors librespot: <cacheDir>/<first_2_hex>/<remaining_hex>.
 */
class OfflineCacheManager(
    private val cacheRootDir: File,
    private val dao: LoomPlayDao
) {
    companion object {
        private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|]""")

        /**
         * Validates mix export filename against FR-09 (1..100 chars, no path traversal).
         */
        fun validateExportFilename(rawTitle: String): FilenameValidationResult {
            val trimmed = rawTitle.trim()
            if (trimmed.isEmpty() || trimmed.length > 100) {
                return FilenameValidationResult.Invalid(
                    "422_INVALID_FILENAME",
                    "Nama berkas mix harus 1-100 karakter tanpa simbol jalur folder."
                )
            }
            if (trimmed.contains("..") || ILLEGAL_FILENAME_CHARS.containsMatchIn(trimmed)) {
                return FilenameValidationResult.Invalid(
                    "422_INVALID_FILENAME",
                    "Nama berkas mix harus 1-100 karakter tanpa simbol jalur folder."
                )
            }
            return FilenameValidationResult.Valid(trimmed)
        }
    }

    fun resolveTwoLevelCacheFile(trackId: String): File {
        val hex = MessageDigest.getInstance("SHA-256")
            .digest(trackId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val bucketDir = File(cacheRootDir, hex.substring(0, 2))
        if (!bucketDir.exists()) bucketDir.mkdirs()
        return File(bucketDir, hex.substring(2))
    }

    fun hasRenderStorageHeadroom(estimatedOutputBytes: Long, freeDiskBytes: Long): Boolean =
        freeDiskBytes >= (estimatedOutputBytes * 2.5).toLong()

    suspend fun ensurePinQuotaOrEvictLru(
        incomingBytes: Long,
        maxQuotaBytes: Long,
        freeDiskBytes: Long
    ): Boolean {
        if (freeDiskBytes < (incomingBytes * 1.2).toLong()) return false
        var usedBytes = dao.getTotalCacheBytes()
        if (usedBytes + incomingBytes <= maxQuotaBytes) return true

        val evictable = dao.getEvictableLruAssets()
        for (asset in evictable) {
            if (usedBytes + incomingBytes <= maxQuotaBytes) break
            File(asset.localCachePath).delete()
            dao.deleteOfflineAsset(asset.trackId)
            usedBytes -= asset.fileSizeBytes
        }
        return usedBytes + incomingBytes <= maxQuotaBytes
    }
}
