package com.spofy.app.core.security

import java.io.File
import java.net.InetAddress
import java.net.URI

/**
 * Centralized application security guards:
 * - Strict HTTPS + domain allowlist against SSRF / open redirects on dynamically resolved audio/lyric URLs
 * - IP literal & loopback / link-local / private network rejection
 * - Canonical path sandboxing inside permitted app storage directories
 */
object SecurityGuard {

    private val IPV4_PATTERN = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    private val ALLOWED_REMOTE_DOMAINS = setOf(
        "googlevideo.com",
        "youtube.com",
        "youtu.be",
        "ytimg.com",
        "ggpht.com",
        "googleusercontent.com",
        "googleapis.com",
        "lrclib.net"
    )

    private val ALLOWED_CONTENT_AUTHORITIES = setOf(
        "media",
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents"
    )

    fun isSafeRemoteHttpsUrl(rawUrl: String?, resolveDns: Boolean = false): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (containsNullByte(trimmed)) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null || uri.userInfo != null) return false
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        val allowlisted = ALLOWED_REMOTE_DOMAINS.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
        if (host == "localhost" || isIpLiteralHost(host)) return false
        if (!allowlisted) return false
        if (resolveDns) {
            val hasUnsafeAddress = try {
                val addresses = InetAddress.getAllByName(host)
                addresses.isEmpty() || addresses.any { isPrivateOrReservedAddress(it) }
            } catch (_: Exception) {
                true
            }
            if (hasUnsafeAddress) return false
        }
        return true
    }

    fun isAllowedStreamUri(rawUri: String?, allowedFileRoots: List<File> = emptyList()): Boolean {
        if (rawUri.isNullOrBlank()) return false
        val trimmed = rawUri.trim()
        if (containsNullByte(trimmed)) return false
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        return when (scheme) {
            "https" -> isSafeRemoteHttpsUrl(trimmed, resolveDns = false)
            "content" -> {
                if (parsed.rawUserInfo != null || parsed.userInfo != null) return false
                if (parsed.port != -1) return false
                val authority = parsed.authority?.lowercase() ?: return false
                authority in ALLOWED_CONTENT_AUTHORITIES
            }
            "file" -> {
                if (!parsed.rawAuthority.isNullOrEmpty() || !parsed.authority.isNullOrEmpty()) return false
                if (parsed.rawUserInfo != null || parsed.userInfo != null) return false
                if (parsed.rawQuery != null || parsed.query != null) return false
                if (parsed.rawFragment != null || parsed.fragment != null) return false
                val path = parsed.path ?: return false
                if (path.isBlank() || path.contains('\u0000') || allowedFileRoots.isEmpty()) return false
                val target = File(path)
                if (target.isDirectory) return false
                allowedFileRoots.any { root -> isWithinDirectory(root, target) }
            }
            else -> false
        }
    }

    fun isWithinDirectory(baseDir: File, candidateFile: File): Boolean {
        return runCatching {
            val baseCanonical = baseDir.canonicalPath
            val targetCanonical = candidateFile.canonicalPath
            if (targetCanonical == baseCanonical) return@runCatching false
            val prefix = if (baseCanonical.endsWith(File.separator)) baseCanonical else baseCanonical + File.separator
            targetCanonical.startsWith(prefix)
        }.getOrDefault(false)
    }

    fun isPrivateOrReservedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address ?: return true
        return when (bytes.size) {
            4 -> isPrivateOrReservedIpv4(
                bytes[0].toInt() and 0xFF,
                bytes[1].toInt() and 0xFF
            )
            16 -> {
                val b0 = bytes[0].toInt() and 0xFF
                // IPv6 ULA fc00::/7
                if ((b0 and 0xFE) == 0xFC) return true
                // IPv4-mapped IPv6 ::ffff:0:0/96
                val isV4Mapped = (0 until 10).all { bytes[it].toInt() == 0 } &&
                    (bytes[10].toInt() and 0xFF) == 0xFF &&
                    (bytes[11].toInt() and 0xFF) == 0xFF
                if (isV4Mapped) {
                    isPrivateOrReservedIpv4(
                        bytes[12].toInt() and 0xFF,
                        bytes[13].toInt() and 0xFF
                    )
                } else {
                    false
                }
            }
            else -> true
        }
    }

    private fun isPrivateOrReservedIpv4(b0: Int, b1: Int): Boolean {
        if (b0 == 0) return true // 0.0.0.0/8
        if (b0 == 100 && (b1 and 0xC0) == 64) return true // CGNAT 100.64.0.0/10
        if (b0 >= 240) return true // Reserved 240.0.0.0/4 + broadcast
        return false
    }

    private fun containsNullByte(value: String): Boolean =
        value.indexOf('\u0000') >= 0 || value.contains("%00", ignoreCase = true)

    private fun isIpLiteralHost(host: String): Boolean {
        val unbracketed = host.removePrefix("[").removeSuffix("]")
        return IPV4_PATTERN.matches(unbracketed) || unbracketed.contains(':')
    }
}
