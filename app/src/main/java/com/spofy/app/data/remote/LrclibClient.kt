package com.spofy.app.data.remote

import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.SyncTier
import com.spofy.app.ui.lyrics.LrcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

data class RemoteLyricResult(
    val syncTier: SyncTier,
    val rawContent: String,
    val origin: LyricOrigin
)

/**
 * LRCLIB client (https://lrclib.net) with mandatory User-Agent and HTTP 429 Retry-After backoff.
 */
class LrclibClient(private val client: OkHttpClient) {

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): RemoteLyricResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(title)
        val cleanArtist = artist.trim()
            .takeUnless {
                it.equals("Unknown Artist", ignoreCase = true) ||
                    it.equals("<unknown>", ignoreCase = true)
            }
            .orEmpty()
        if (cleanTitle.isBlank()) return@withContext null

        val durationSec = (durationMs / 1000L).coerceAtLeast(0L)
        if (durationSec > 0L && cleanArtist.isNotBlank()) {
            val getUrlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", cleanTitle)
                .addQueryParameter("artist_name", cleanArtist)
                .addQueryParameter("duration", durationSec.toString())
            if (album.isNotBlank()) {
                getUrlBuilder.addQueryParameter("album_name", album.trim())
            }
            val directJson = executeGetJson(getUrlBuilder.build().toString())
            if (directJson != null) {
                parseLyricObject(directJson)?.let { return@withContext it }
            }
        }

        val searchQuery = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", searchQuery)
            .build()
            .toString()
        val arrJson = executeGetJsonArray(searchUrl) ?: return@withContext null

        val candidates = mutableListOf<Pair<Double, RemoteLyricResult>>()
        var firstPlainFallback: RemoteLyricResult? = null
        val targetSec = durationSec.toDouble()

        for (i in 0 until minOf(arrJson.length(), 10)) {
            val item = arrJson.optJSONObject(i) ?: continue
            val parsed = parseLyricObject(item) ?: continue
            if (parsed.syncTier == SyncTier.LINE || parsed.syncTier == SyncTier.WORD) {
                val itemDur = item.optDouble("duration", -1.0)
                val diff = if (targetSec > 0.0 && itemDur > 0.0) kotlin.math.abs(itemDur - targetSec) else i.toDouble()
                candidates.add(diff to parsed)
            } else if (firstPlainFallback == null) {
                firstPlainFallback = parsed
            }
        }
        candidates.minByOrNull { it.first }?.second ?: firstPlainFallback
    }

    private fun parseLyricObject(obj: JSONObject): RemoteLyricResult? {
        if (obj.optBoolean("instrumental", false)) return null
        val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val raw = synced ?: plain ?: return null
        if (raw.toByteArray(Charsets.UTF_8).size > LrcParser.MAX_LYRIC_BYTES) return null
        val parsed = runCatching { LrcParser.parse(raw) }.getOrNull() ?: return null
        if (parsed.tier == SyncTier.NONE) return null
        return RemoteLyricResult(
            syncTier = parsed.tier,
            rawContent = raw,
            origin = LyricOrigin.LRCLIB
        )
    }

    private suspend fun executeGetJson(url: String): JSONObject? {
        val body = executeWithBackoff(url) ?: return null
        return runCatching { JSONObject(body) }.getOrNull()
    }

    private suspend fun executeGetJsonArray(url: String): JSONArray? {
        val body = executeWithBackoff(url) ?: return null
        return runCatching { JSONArray(body) }.getOrNull()
    }

    private suspend fun executeWithBackoff(url: String): String? {
        var attempt = 0
        while (attempt < 2) {
            attempt++
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 429) {
                        val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L) ?: 2L
                        delay(retrySec * 1000L + Random.nextLong(100L, 400L))
                        return@use
                    }
                    if (!resp.isSuccessful) return null
                    val body = resp.body ?: return null
                    if (body.contentLength() > MAX_BODY_BYTES.toLong()) return null
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    body.byteStream().use { input ->
                        while (true) {
                            val r = input.read(buf, 0, minOf(buf.size, MAX_BODY_BYTES - total + 1))
                            if (r == -1) break
                            total += r
                            if (total > MAX_BODY_BYTES) return null
                            out.write(buf, 0, r)
                        }
                    }
                    return out.toString(Charsets.UTF_8.name())
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }

    private fun cleanTrackTitle(raw: String): String =
        raw.replace(Regex("""\s*\((?:Official|Lyrics|Lyric|Audio|MV|Music Video|HD|4K|Visualizer)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[(?:Official|Lyrics|Lyric|Audio|MV|Music Video|HD|4K|Visualizer)[^\]]*\]""", RegexOption.IGNORE_CASE), "")
            .trim()

    companion object {
        const val USER_AGENT = "Spofy-Android/2.0 (https://github.com/abrhmjcl/Spofy)"
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
    }
}
