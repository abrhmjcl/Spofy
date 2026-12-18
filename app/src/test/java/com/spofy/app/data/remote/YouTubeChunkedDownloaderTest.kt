package com.spofy.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeChunkedDownloaderTest {
    @Test
    fun `parseContentRangeTotal extracts stream byte size cleanly`() {
        assertEquals(3_614_812L, YouTubeChunkedDownloader.parseContentRangeTotal("bytes 0-262143/3614812"))
        assertEquals(4_134_479L, YouTubeChunkedDownloader.parseContentRangeTotal("bytes 262144-524287/4134479"))
        assertNull(YouTubeChunkedDownloader.parseContentRangeTotal("bytes 0-262143/*"))
        assertNull(YouTubeChunkedDownloader.parseContentRangeTotal(null))
    }
}
