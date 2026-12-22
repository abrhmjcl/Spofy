package com.spofy.app.data.remote

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class YouTubeChunkedDownloaderTest {
    @Test
    fun `parseContentRangeTotal extracts stream byte size cleanly`() {
        assertEquals(3_614_812L, YouTubeChunkedDownloader.parseContentRangeTotal("bytes 0-262143/3614812"))
        assertEquals(4_134_479L, YouTubeChunkedDownloader.parseContentRangeTotal("bytes 262144-524287/4134479"))
        assertNull(YouTubeChunkedDownloader.parseContentRangeTotal("bytes 0-262143/*"))
        assertNull(YouTubeChunkedDownloader.parseContentRangeTotal(null))
    }

    @Test
    fun `fetchAdaptiveChunk rejects HTTP 200 when requesting nonzero offset`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("wrong-start"))
        server.start()
        try {
            var threw = false
            try {
                YouTubeChunkedDownloader.fetchAdaptiveChunk(
                    okHttpClient = OkHttpClient(),
                    url = server.url("/videoplayback").toString(),
                    offset = 262_144L,
                    totalBytesKnown = 1_000_000L
                )
            } catch (io: IOException) {
                threw = io.message?.contains("ignored Range") == true
            }
            assertTrue("Expected IOException when HTTP 200 returned for offset > 0", threw)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `isGoogleVideoUri normalizes trailing dot and rejects lookalike suffix`() {
        assertFalse(YouTubeChunkedDownloader.isGoogleVideoUri("https://evilgooglevideo.com/videoplayback"))
        assertFalse(YouTubeChunkedDownloader.isGoogleVideoUri("https://googlevideo.com.evil.com/videoplayback"))
        assertTrue(YouTubeChunkedDownloader.isGoogleVideoUri("https://googlevideo.com./videoplayback"))
        assertTrue(YouTubeChunkedDownloader.isGoogleVideoUri("https://rr2---sn-4g5e6nsz.googlevideo.com./videoplayback?expire=1"))
        assertTrue(YouTubeChunkedDownloader.isGoogleVideoUri("https://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback"))
        assertTrue(YouTubeChunkedDownloader.isGoogleVideoUri("https://GOOGLEVIDEO.COM./videoplayback"))
    }

    @Test
    fun `fetchAdaptiveChunk aborts in 1 request when HTTP 206 misses Content-Range`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(206).setBody("partial-without-range"))
        server.start()
        try {
            var threw = false
            try {
                YouTubeChunkedDownloader.fetchAdaptiveChunk(
                    okHttpClient = OkHttpClient(),
                    url = server.url("/videoplayback").toString(),
                    offset = 0L,
                    totalBytesKnown = 1_000_000L
                )
            } catch (io: IOException) {
                threw = io.message?.startsWith("Mismatched Content-Range") == true
            }
            assertTrue("Expected Mismatched Content-Range IOException", threw)
            assertEquals("Expected immediate abort with 1 request, not 9 retries", 1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `streamNextChunk aborts in 1 request on mismatched Content-Range and keeps downloadedBytes contiguous on retry`() {
        val tmpDir = Files.createTempDirectory("spofy_stream_retry").toFile()
        val bufFile = File(tmpDir, "session.buf")
        val mismatchServer = MockWebServer()
        mismatchServer.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 10-20/100")
                .setBody("wrong-range")
        )
        mismatchServer.start()

        val retryServer = MockWebServer()
        val attempts = AtomicInteger(0)
        val downloadedOnRetry = AtomicLong(-1L)
        lateinit var retrySession: RollingStreamSession
        retryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val n = attempts.incrementAndGet()
                return if (n == 1) {
                    val badChunk = ByteArray(262_144) { 0x41.toByte() }
                    MockResponse()
                        .setResponseCode(206)
                        .setHeader("Content-Range", "bytes 0-262143/262144")
                        .setBody(Buffer().write(badChunk))
                        .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                } else {
                    downloadedOnRetry.set(retrySession.downloadedBytes)
                    val goodChunk = ByteArray(65_536) { 0x42.toByte() }
                    MockResponse()
                        .setResponseCode(206)
                        .setHeader("Content-Range", "bytes 0-65535/65536")
                        .setBody(Buffer().write(goodChunk))
                }
            }
        }
        retryServer.start()

        try {
            val client = OkHttpClient()
            val mismatchSession = RollingStreamSession(
                key = "mismatch",
                url = mismatchServer.url("/videoplayback").toString(),
                file = File(tmpDir, "mismatch.buf"),
                okHttpClient = client
            )
            RandomAccessFile(mismatchSession.file, "rw").use { raf ->
                var threw = false
                try {
                    mismatchSession.streamNextChunk(raf, 0L, 100L, ByteArray(16 * 1024))
                } catch (io: IOException) {
                    threw = io.message?.startsWith("Mismatched Content-Range") == true
                }
                assertTrue(threw)
            }
            assertEquals(1, mismatchServer.requestCount)
            assertEquals(0L, mismatchSession.downloadedBytes)

            retrySession = RollingStreamSession(
                key = "retry",
                url = retryServer.url("/videoplayback").toString(),
                file = bufFile,
                okHttpClient = client
            )
            val result = RandomAccessFile(bufFile, "rw").use { raf ->
                retrySession.streamNextChunk(raf, 0L, null, ByteArray(32 * 1024))
            }
            assertTrue("Expected at least 2 attempts", attempts.get() >= 2)
            assertEquals("downloadedBytes must not advance during failed partial attempt", 0L, downloadedOnRetry.get())
            assertEquals(65_536L, result.first)
            assertEquals(65_536L, retrySession.downloadedBytes)
            assertEquals(65_536L, bufFile.length())
            val stored = bufFile.readBytes()
            assertTrue(stored.all { it == 0x42.toByte() })
        } finally {
            mismatchServer.shutdown()
            retryServer.shutdown()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `contentRangeStartsAt validates exact offset and end byte ordering`() {
        assertTrue(YouTubeChunkedDownloader.contentRangeStartsAt("bytes 0-100/200", 0L))
        assertTrue(YouTubeChunkedDownloader.contentRangeStartsAt("bytes 10-10/*", 10L))
        assertFalse(YouTubeChunkedDownloader.contentRangeStartsAt("bytes 10-9/100", 10L))
        assertFalse(YouTubeChunkedDownloader.contentRangeStartsAt("bytes 0-abc/100", 0L))
        assertFalse(YouTubeChunkedDownloader.contentRangeStartsAt("bytes 0-", 0L))
    }
}
