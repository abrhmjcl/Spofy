package com.spofy.app.data.cache

import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.data.db.SpofyDao
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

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
        private const val MAX_FILENAME_CHARS = 100
        private const val MAX_FILENAME_UTF8_BYTES = 180
        private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|]""")
        private val RESERVED_WINDOWS_NAMES = setOf(
            "CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "CLOCK$",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
        )

        private fun invalidFilename(message: String): FilenameValidationResult.Invalid =
            FilenameValidationResult.Invalid("422_INVALID_FILENAME", message)

        private fun hasDisallowedFilenameChar(value: String): Boolean {
            var i = 0
            while (i < value.length) {
                val cp = value.codePointAt(i)
                if (cp == 0xFF0F || cp == 0xFF3C || Character.isISOControl(cp)) return true
                val type = Character.getType(cp).toByte()
                if (type == Character.FORMAT ||
                    type == Character.LINE_SEPARATOR ||
                    type == Character.PARAGRAPH_SEPARATOR
                ) {
                    return true
                }
                i += Character.charCount(cp)
            }
            return false
        }

        /**
         * Validates mix export filename against BR-11 (1..100 chars, <= 180 UTF-8 bytes, no path traversal or reserved/spoofed names).
         * Strips a single trailing `.wav` (case-insensitive) so exports do not end up as `.wav.wav`.
         */
        fun validateExportFilename(rawTitle: String): FilenameValidationResult {
            if (rawTitle.isEmpty()) {
                return invalidFilename("Nama berkas mix tidak boleh kosong.")
            }
            if (rawTitle.first().isWhitespace() || rawTitle.last().isWhitespace()) {
                return invalidFilename("Nama berkas mix tidak boleh diawali atau diakhiri spasi.")
            }
            val stripped = if (rawTitle.endsWith(".wav", ignoreCase = true)) {
                rawTitle.dropLast(4)
            } else {
                rawTitle
            }
            if (stripped.isEmpty()) {
                return invalidFilename("Nama berkas mix tidak boleh kosong.")
            }
            if (stripped.first().isWhitespace() || stripped.last().isWhitespace()) {
                return invalidFilename("Nama berkas mix tidak boleh diawali atau diakhiri spasi.")
            }
            if (stripped.first() == '.' || stripped.last() == '.') {
                return invalidFilename("Nama berkas mix tidak boleh diawali atau diakhiri titik.")
            }
            if (stripped.length > MAX_FILENAME_CHARS ||
                stripped.toByteArray(Charsets.UTF_8).size > MAX_FILENAME_UTF8_BYTES
            ) {
                return invalidFilename("Nama berkas mix maksimal 100 karakter (180 byte UTF-8).")
            }
            val normalizedShadow = Normalizer.normalize(stripped, Normalizer.Form.NFKC)
            if (normalizedShadow.isEmpty() ||
                normalizedShadow.first().isWhitespace() ||
                normalizedShadow.last().isWhitespace()
            ) {
                return invalidFilename("Nama berkas mix tidak boleh diawali atau diakhiri spasi.")
            }
            if (normalizedShadow.first() == '.' || normalizedShadow.last() == '.') {
                return invalidFilename("Nama berkas mix tidak boleh diawali atau diakhiri titik.")
            }
            if (stripped.contains("..") ||
                normalizedShadow.contains("..") ||
                hasDisallowedFilenameChar(stripped) ||
                hasDisallowedFilenameChar(normalizedShadow) ||
                ILLEGAL_FILENAME_CHARS.containsMatchIn(stripped) ||
                ILLEGAL_FILENAME_CHARS.containsMatchIn(normalizedShadow)
            ) {
                return invalidFilename("Nama berkas mix mengandung karakter atau jalur folder yang tidak diizinkan.")
            }
            val rawBaseName = stripped.substringBefore('.').trimEnd(' ').uppercase(Locale.ROOT)
            val shadowBaseName = normalizedShadow.substringBefore('.').trimEnd(' ').uppercase(Locale.ROOT)
            if (rawBaseName in RESERVED_WINDOWS_NAMES || shadowBaseName in RESERVED_WINDOWS_NAMES) {
                return invalidFilename("Nama berkas mix tidak boleh memakai nama perangkat sistem (seperti CON, NUL, atau COM1).")
            }
            return FilenameValidationResult.Valid(stripped)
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
            val target = File(asset.localCachePath)
            if (!SecurityGuard.isWithinDirectory(cacheRootDir, target)) continue
            val deleted = !target.exists() || target.delete()
            if (!deleted) continue
            dao.deleteOfflineAsset(asset.trackId)
            usedBytes = (usedBytes - asset.fileSizeBytes).coerceAtLeast(0L)
        }
        return usedBytes + incomingBytes <= maxQuotaBytes
    }
}
