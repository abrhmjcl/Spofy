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

    fun isSafeRemoteHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        if (host == "localhost" || isIpLiteralOrPrivateHost(host)) return false
        return ALLOWED_REMOTE_DOMAINS.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    fun isAllowedStreamUri(rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return false
        val lower = rawUri.trim().lowercase()
        return when {
            lower.startsWith("https://") -> isSafeRemoteHttpsUrl(rawUri)
            lower.startsWith("content://") || lower.startsWith("file://") -> true
            else -> false
        }
    }

    fun isWithinDirectory(baseDir: File, candidateFile: File): Boolean {
        return runCatching {
            val baseCanonical = baseDir.canonicalPath
            val targetCanonical = candidateFile.canonicalPath
            targetCanonical == baseCanonical || targetCanonical.startsWith(baseCanonical + File.separator)
        }.getOrDefault(false)
    }

    private fun isIpLiteralOrPrivateHost(host: String): Boolean {
        val unbracketed = host.removePrefix("[").removeSuffix("]")
        val ipv4Pattern = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        if (ipv4Pattern.matches(unbracketed) || unbracketed.contains(':')) {
            return true
        }
        return runCatching {
            val addr = InetAddress.getByName(unbracketed)
            addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress
        }.getOrDefault(false)
    }
}
