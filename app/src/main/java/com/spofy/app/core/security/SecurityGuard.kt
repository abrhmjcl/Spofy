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

    fun isSafeRemoteHttpsUrl(rawUrl: String?, resolveDns: Boolean = false): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        val allowlisted = ALLOWED_REMOTE_DOMAINS.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
        if (host == "localhost" || isIpLiteralHost(host)) return false
        if (!allowlisted) return false
        if (resolveDns) {
            val isPrivate = runCatching {
                val addr = InetAddress.getByName(host)
                addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress
            }.getOrDefault(false)
            if (isPrivate) return false
        }
        return true
    }

    fun isAllowedStreamUri(rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return false
        val lower = rawUri.trim().lowercase()
        return when {
            lower.startsWith("https://") -> isSafeRemoteHttpsUrl(rawUri, resolveDns = false)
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

    private fun isIpLiteralHost(host: String): Boolean {
        val unbracketed = host.removePrefix("[").removeSuffix("]")
        return IPV4_PATTERN.matches(unbracketed) || unbracketed.contains(':')
    }
}
