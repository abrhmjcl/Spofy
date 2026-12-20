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
import org.junit.Assert.assertTrue
import org.junit.Test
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
        assertTrue(!SecurityGuard.isSafeRemoteHttpsUrl("http://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback"))
        assertTrue(!SecurityGuard.isSafeRemoteHttpsUrl("https://127.0.0.1/admin"))
        assertTrue(!SecurityGuard.isSafeRemoteHttpsUrl("https://169.254.169.254/latest/meta-data/"))
        assertTrue(!SecurityGuard.isSafeRemoteHttpsUrl("https://evil-untrusted-domain.example/audio.mp3"))
    }

    @Test
    fun `isAllowedStreamUri sandboxes file URIs to allowed roots`() {
        val tmpRoot = Files.createTempDirectory("spofy_allowed").toFile()
        val otherRoot = Files.createTempDirectory("spofy_other").toFile()
        try {
            val allowedFile = java.io.File(tmpRoot, "track.m4a")
            val blockedFile = java.io.File(otherRoot, "secret.db")
            assertTrue(SecurityGuard.isAllowedStreamUri(allowedFile.toURI().toString(), listOf(tmpRoot)))
            assertTrue(!SecurityGuard.isAllowedStreamUri(blockedFile.toURI().toString(), listOf(tmpRoot)))
            assertTrue(!SecurityGuard.isAllowedStreamUri(allowedFile.toURI().toString()))
        } finally {
            tmpRoot.deleteRecursively()
            otherRoot.deleteRecursively()
        }
    }
}
