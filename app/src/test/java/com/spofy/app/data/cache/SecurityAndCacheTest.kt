package com.spofy.app.data.cache

import com.spofy.app.audio.network.ChunkedRangeDataSource
import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.escapeSqlLike
import com.spofy.app.ui.lyrics.LrcParser
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.nio.file.Files

class SecurityAndCacheTest {
    @Test
    fun `path traversal and illegal characters are rejected with 422_INVALID_FILENAME`() {
        val res = OfflineCacheManager.validateExportFilename("../../Music/Mix:Malam*01")
        assertTrue(res is FilenameValidationResult.Invalid)
        assertEquals("422_INVALID_FILENAME", (res as FilenameValidationResult.Invalid).code)

        val ok = OfflineCacheManager.validateExportFilename("Mix Malam 01")
        assertTrue(ok is FilenameValidationResult.Valid)
        assertEquals("Mix Malam 01", (ok as FilenameValidationResult.Valid).sanitizedName)

        assertTrue(OfflineCacheManager.validateExportFilename(".") is FilenameValidationResult.Invalid)
        assertTrue(OfflineCacheManager.validateExportFilename("Bad\nName") is FilenameValidationResult.Invalid)
    }

    @Test
    fun `export filename rejects reserved names, leading or trailing dots and spaces, bidi overrides, and UTF-8 overflow`() {
        val reserved = listOf(
            "CON", "con", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "CLOCK$",
            "conin$.wav", "COM1", "COM9", "LPT1", "LPT9", "CON.mix", "nul.foo.bar", "COM1 .wav"
        )
        for (name in reserved) {
            assertTrue("Expected invalid reserved name: $name", OfflineCacheManager.validateExportFilename(name) is FilenameValidationResult.Invalid)
        }
        assertTrue(OfflineCacheManager.validateExportFilename("CON1") is FilenameValidationResult.Valid)
        assertTrue(OfflineCacheManager.validateExportFilename("CONSOLE") is FilenameValidationResult.Valid)

        val dotsAndSpaces = listOf(".nomedia", "mix.", "mix..wav", ".wav", "..mix", " lead", "trail ", "   ")
        for (name in dotsAndSpaces) {
            assertTrue("Expected invalid dot/space name: '$name'", OfflineCacheManager.validateExportFilename(name) is FilenameValidationResult.Invalid)
        }

        val controlAndSpoof = listOf(
            "\u202EMix",
            "Mix\u200B",
            "\uFEFFMix",
            "Mix\u2028Line",
            "Mix\u2029Para",
            "Mix\u0085Ctrl",
            "Mix\uFF0FDir",
            "Mix\uFF3CDir",
            "mix\uFF1A1",
            "\uFF2E\uFF35\uFF2C",
            "\uFF2E\uFF35\uFF2C.wav"
        )
        for (name in controlAndSpoof) {
            assertTrue("Expected invalid control/bidi/fullwidth name", OfflineCacheManager.validateExportFilename(name) is FilenameValidationResult.Invalid)
        }

        val wavStripped = OfflineCacheManager.validateExportFilename("mix.wav")
        assertTrue(wavStripped is FilenameValidationResult.Valid)
        assertEquals("mix", (wavStripped as FilenameValidationResult.Valid).sanitizedName)
        val wavUpperStripped = OfflineCacheManager.validateExportFilename("Mix Malam.WAV")
        assertTrue(wavUpperStripped is FilenameValidationResult.Valid)
        assertEquals("Mix Malam", (wavUpperStripped as FilenameValidationResult.Valid).sanitizedName)

        // 60 CJK chars = 180 UTF-8 bytes (allowed); 61 = 183 bytes (rejected)
        assertTrue(OfflineCacheManager.validateExportFilename("\u4E2D".repeat(60)) is FilenameValidationResult.Valid)
        assertTrue(OfflineCacheManager.validateExportFilename("\u4E2D".repeat(61)) is FilenameValidationResult.Invalid)
        // 46 supplementary emoji = 92 UTF-16 chars (<= 100) but 184 UTF-8 bytes (> 180)
        assertTrue(OfflineCacheManager.validateExportFilename("\uD83C\uDFB5".repeat(46)) is FilenameValidationResult.Invalid)
    }

    @Test
    fun `lrc parser supports multi-timestamp, offset tag, and elrc leading text`() {
        val raw = "[offset:100]\n[00:10.00][01:00.00]Chorus\n[00:20.00]Hello <00:20.50>world"
        val parsed = LrcParser.parse(raw)
        assertEquals(SyncTier.WORD, parsed.tier)
        assertEquals(3, parsed.lines.size)
        assertEquals(9_900L, parsed.lines[0].startMs)
        assertEquals("Chorus", parsed.lines[0].text)
        assertEquals("Hello world", parsed.lines[1].text)
        assertEquals(59_900L, parsed.lines[2].startMs)
    }

    @Test
    fun `sql LIKE wildcards are escaped`() {
        assertEquals("""100\%\_mix\\""", escapeSqlLike("""100%_mix\"""))
    }

    @Test
    fun `lrc parser handles elrc word sync and rejects over 512 KB`() {
        val elrc = "\uFEFF[00:12.50]<00:12.50>Hello <00:13.00>World"
        val parsed = LrcParser.parse(elrc)
        assertEquals(SyncTier.WORD, parsed.tier)
        assertEquals(1, parsed.lines.size)
        assertEquals(2, parsed.lines[0].words.size)

        val oversized = "a".repeat(LrcParser.MAX_LYRIC_BYTES + 1)
        var threw = false
        try {
            LrcParser.parse(oversized)
        } catch (e: IllegalArgumentException) {
            threw = e.message == "413_LYRIC_TOO_LARGE"
        }
        assertTrue(threw)
    }

    @Test
    fun `chunked range data source sends 512 KB Range header`() {
        val server = MockWebServer()
        val payload = ByteArray(16) { it.toByte() }
        server.enqueue(MockResponse().setResponseCode(206).setBody(okio.Buffer().write(payload)))
        server.start()
        try {
            val ds = ChunkedRangeDataSource(OkHttpClient())
            val result = ds.fetchRange(server.url("/audio.flac").toString(), 0L)
            val recorded = server.takeRequest()
            assertEquals("bytes=0-${ChunkedRangeDataSource.DEFAULT_CHUNK_SIZE_BYTES - 1}", recorded.getHeader("Range"))
            assertArrayEquals(payload, result)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `two-level hex cache directory stores under 2-char hex bucket`() {
        val tmpDir = Files.createTempDirectory("spofy_cache_test").toFile()
        try {
            val hexPath = java.security.MessageDigest.getInstance("SHA-256")
                .digest("track-123".toByteArray())
                .joinToString("") { "%02x".format(it) }
            val bucket = java.io.File(tmpDir, hexPath.substring(0, 2))
            bucket.mkdirs()
            val target = java.io.File(bucket, hexPath.substring(2))
            assertEquals(hexPath.substring(0, 2), target.parentFile?.name)
            assertEquals(62, target.name.length)
            assertTrue(SecurityGuard.isWithinDirectory(tmpDir, target))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `security guard enforces https allowlist and blocks SSRF targets`() {
        assertTrue(SecurityGuard.isSafeRemoteHttpsUrl("https://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1900000000"))
        assertTrue(SecurityGuard.isSafeRemoteHttpsUrl("https://lrclib.net/api/get?track_name=Test"))
        assertTrue(SecurityGuard.isSafeRemoteHttpsUrl("https://lrclib.net:443/api/get?track_name=Test"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("http://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://127.0.0.1/admin"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://evil-untrusted-domain.example/audio.mp3"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://user:pass@lrclib.net/api/get"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://@lrclib.net/api/get"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://lrclib.net:8443/api/get"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://lrclib.net/api/get?a=1\u0000b=2"))
        assertFalse(SecurityGuard.isSafeRemoteHttpsUrl("https://lrclib.net/api/get?a=1%00b=2"))
    }

    @Test
    fun `isAllowedStreamUri sandboxes file URIs to allowed roots`() {
        val tmpRoot = Files.createTempDirectory("spofy_allowed").toFile()
        val otherRoot = Files.createTempDirectory("spofy_other").toFile()
        try {
            val allowedFile = File(tmpRoot, "track.m4a")
            val subDir = File(tmpRoot, "subdir").apply { mkdirs() }
            val blockedFile = File(otherRoot, "secret.db")
            assertTrue(SecurityGuard.isAllowedStreamUri(allowedFile.toURI().toString(), listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri(blockedFile.toURI().toString(), listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri(allowedFile.toURI().toString()))

            // Root dir itself and subdirectories must be rejected
            assertFalse(SecurityGuard.isWithinDirectory(tmpRoot, tmpRoot))
            assertFalse(SecurityGuard.isAllowedStreamUri(tmpRoot.toURI().toString(), listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri(subDir.toURI().toString(), listOf(tmpRoot)))

            // file:// authority, userInfo, query, fragment, and null byte rejection
            val filePathPart = allowedFile.toURI().rawPath
            assertFalse(SecurityGuard.isAllowedStreamUri("file://evil.host$filePathPart", listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri("file://user@$filePathPart", listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri("file://$filePathPart?query=1", listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri("file://$filePathPart#frag", listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri("file://$filePathPart%00.mp3", listOf(tmpRoot)))
            assertFalse(SecurityGuard.isAllowedStreamUri("file://$filePathPart\u0000.mp3", listOf(tmpRoot)))

            // content:// authority allowlist
            assertTrue(SecurityGuard.isAllowedStreamUri("content://media/external/audio/media/42"))
            assertTrue(SecurityGuard.isAllowedStreamUri("content://com.android.externalstorage.documents/document/primary%3AMusic"))
            assertTrue(SecurityGuard.isAllowedStreamUri("content://com.android.providers.downloads.documents/document/9"))
            assertTrue(SecurityGuard.isAllowedStreamUri("content://com.android.providers.media.documents/document/audio%3A42"))
            assertFalse(SecurityGuard.isAllowedStreamUri("content://com.evil.provider/secret"))
            assertFalse(SecurityGuard.isAllowedStreamUri("content://user@media/external/audio/media/42"))
            assertFalse(SecurityGuard.isAllowedStreamUri("content://media:8080/external/audio/media/42"))
            assertFalse(SecurityGuard.isAllowedStreamUri("content://media/external/audio/media/42%00"))
        } finally {
            tmpRoot.deleteRecursively()
            otherRoot.deleteRecursively()
        }
    }

    @Test
    fun `isPrivateOrReservedAddress flags loopback, link-local, site-local, multicast, CGNAT, and ULA`() {
        val blocked = listOf(
            "0.0.0.0",
            "10.0.0.1",
            "100.64.0.1",
            "100.127.255.254",
            "127.0.0.1",
            "169.254.169.254",
            "172.16.0.1",
            "192.0.0.1",
            "192.0.2.1",
            "192.168.1.1",
            "198.18.0.1",
            "198.51.100.1",
            "203.0.113.1",
            "224.0.0.1",
            "240.0.0.1",
            "::1",
            "::127.0.0.1",
            "fc00::1",
            "fd12:3456::1",
            "fe80::1",
            "64:ff9b::127.0.0.1",
            "64:ff9b:1::1",
            "2002:7f00:0001::",
            "2001:db8::1",
            "::ffff:127.0.0.1"
        )
        for (ip in blocked) {
            assertTrue("Expected blocked IP: $ip", SecurityGuard.isPrivateOrReservedAddress(InetAddress.getByName(ip)))
        }
        val allowed = listOf("8.8.8.8", "142.250.4.100", "100.128.0.1", "::ffff:8.8.8.8", "2001:4860:4860::8888")
        for (ip in allowed) {
            assertFalse("Expected allowed IP: $ip", SecurityGuard.isPrivateOrReservedAddress(InetAddress.getByName(ip)))
        }
    }
}
