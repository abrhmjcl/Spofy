package com.spofy.app.data.cache

import com.spofy.app.data.db.SpofyDao
import java.io.File
import java.security.MessageDigest

sealed class FilenameValidationResult {
    data class Valid(val sanitizedName: String) : FilenameValidationResult()
    data class Invalid(val code: String, val message: String) : FilenameValidationResult()
}

/**
 * 2-Level Hex Offline Cache & Storage Guard (FR-07, FR-11, BR-08, BR-11).
 * Layout: <cacheDir>/<first_2_hex>/<remaining_hex>.
 */
class OfflineCacheManager(
    private val cacheRootDir: File,
    private val dao: SpofyDao
) {
    companion object {
        private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|]""")

        /**
         * Validates mix export filename against BR-11 (1..100 chars, no path traversal).
         */
        fun validateExportFilename(rawTitle: String): FilenameValidationResult {
            val trimmed = rawTitle.trim()
            if (trimmed.isEmpty() || trimmed.length > 100) {
                return FilenameValidationResult.Invalid(
                    "422_INVALID_FILENAME",
                    "Nama berkas mix harus 1-100 karakter tanpa simbol jalur folder."
                )
            }
            if (trimmed == "." || trimmed.contains("..") ||
                trimmed.any { it.code < 0x20 || it.code == 0x7F } ||
                ILLEGAL_FILENAME_CHARS.containsMatchIn(trimmed)
            ) {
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
