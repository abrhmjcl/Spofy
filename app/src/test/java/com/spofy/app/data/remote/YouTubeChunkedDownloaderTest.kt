package com.spofy.app.data.remote

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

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
}
