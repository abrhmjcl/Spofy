package com.loomplay.app.audio.network

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Spotify-inspired 512 KB HTTP Range chunked streaming data source.
 * Supports Google Drive (drive.readonly), Jamendo FLAC, and Internet Archive.
 */
class ChunkedRangeDataSource(
    private val client: OkHttpClient,
    val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES
) {
    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES = 512 * 1024 // 512 KB
    }

    fun fetchRange(
        url: String,
        offsetBytes: Long,
        lengthBytes: Int = chunkSizeBytes,
        bearerToken: String? = null
    ): ByteArray {
        require(offsetBytes >= 0L) { "offsetBytes must be >= 0" }
        require(lengthBytes > 0) { "lengthBytes must be > 0" }

        val endByte = offsetBytes + lengthBytes - 1
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=$offsetBytes-$endByte")

        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                throw IOException("HTTP ${resp.code} fetching range $offsetBytes-$endByte")
            }
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }
}
