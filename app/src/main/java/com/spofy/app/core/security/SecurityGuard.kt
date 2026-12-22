package com.spofy.app.core.security

import java.io.File
import java.net.InetAddress
import java.net.URI
import java.util.Locale

/**
 * Centralized application security guards:
 * - Strict HTTPS + domain allowlist against SSRF / open redirects on dynamically resolved audio/lyric URLs
 * - IP literal & loopback / link-local / private network rejection
 * - Canonical path sandboxing inside permitted app storage directories
 */
object SecurityGuard {

    private val IPV4_PATTERN = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    private val EXACT_REMOTE_HOSTS = setOf(
        "lrclib.net",
        "api.mymemory.translated.net"
    )

    private val ALLOWED_REMOTE_DOMAINS = setOf(
        "googlevideo.com",
        "youtube.com",
        "youtu.be",
        "ytimg.com",
        "ggpht.com",
        "googleusercontent.com",
        "googleapis.com"
    )

    private val ALLOWED_CONTENT_AUTHORITIES = setOf(
        "media",
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents",
        "com.android.providers.media.documents"
    )

    fun isSafeRemoteHttpsUrl(rawUrl: String?, resolveDns: Boolean = false): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (containsNullByte(trimmed)) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null || uri.userInfo != null) return false
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        val allowlisted = host in EXACT_REMOTE_HOSTS || ALLOWED_REMOTE_DOMAINS.any { domain ->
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
        val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return false
        return when (scheme) {
            "https" -> isSafeRemoteHttpsUrl(trimmed, resolveDns = false)
            "content" -> {
                if (parsed.rawUserInfo != null || parsed.userInfo != null) return false
                if (parsed.port != -1) return false
                val authority = parsed.authority?.lowercase(Locale.ROOT) ?: return false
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
                bytes[1].toInt() and 0xFF,
                bytes[2].toInt() and 0xFF
            )
            16 -> {
                fun u8(index: Int): Int = bytes[index].toInt() and 0xFF
                val b0 = u8(0)
                val b1 = u8(1)
                val b2 = u8(2)
                val b3 = u8(3)
                // IPv6 ULA fc00::/7
                if ((b0 and 0xFE) == 0xFC) return true
                // 6to4 2002::/16
                if (b0 == 0x20 && b1 == 0x02) return true
                // Teredo 2001:0000::/32
                if (b0 == 0x20 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) return true
                // IPv6 documentation 2001:db8::/32
                if (b0 == 0x20 && b1 == 0x01 && b2 == 0x0D && b3 == 0xB8) return true
                // NAT64 well-known 64:ff9b::/96 and local-use 64:ff9b:1::/48
                if (b0 == 0x00 && b1 == 0x64 && b2 == 0xFF && b3 == 0x9B) {
                    val isNat64LocalUse = u8(4) == 0x00 && u8(5) == 0x01
                    val isNat64WellKnown = (4 until 12).all { u8(it) == 0 }
                    if (isNat64LocalUse || isNat64WellKnown) return true
                }
                val firstTenZero = (0 until 10).all { u8(it) == 0 }
                // Deprecated IPv4-compatible IPv6 ::/96 (:: and ::1 already caught above)
                if (firstTenZero && u8(10) == 0 && u8(11) == 0) return true
                // IPv4-mapped IPv6 ::ffff:0:0/96
                if (firstTenZero && u8(10) == 0xFF && u8(11) == 0xFF) {
                    isPrivateOrReservedIpv4(u8(12), u8(13), u8(14))
                } else {
                    false
                }
            }
            else -> true
        }
    }

    private fun isPrivateOrReservedIpv4(b0: Int, b1: Int, b2: Int): Boolean {
        if (b0 == 0) return true // 0.0.0.0/8
        if (b0 == 100 && (b1 and 0xC0) == 64) return true // CGNAT 100.64.0.0/10
        if (b0 == 192 && b1 == 0 && b2 == 0) return true // IETF protocol assignments 192.0.0.0/24
        if (b0 == 192 && b1 == 0 && b2 == 2) return true // TEST-NET-1 192.0.2.0/24
        if (b0 == 198 && (b1 and 0xFE) == 18) return true // Benchmarking 198.18.0.0/15
        if (b0 == 198 && b1 == 51 && b2 == 100) return true // TEST-NET-2 198.51.100.0/24
        if (b0 == 203 && b1 == 0 && b2 == 113) return true // TEST-NET-3 203.0.113.0/24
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
