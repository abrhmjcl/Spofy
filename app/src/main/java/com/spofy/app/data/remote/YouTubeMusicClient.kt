package com.spofy.app.data.remote

import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URI

enum class SearchFilterMode {
    SONGS, ALBUMS, ARTISTS, VIDEOS_REMIX
}

data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val artworkUri: String?,
    val trackCount: Long
)

data class ArtistSummary(
    val id: String,
    val name: String,
    val url: String,
    val artworkUri: String?,
    val subscriberCount: Long
)

data class SearchBundle(
    val tracks: List<TrackEntity> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList()
)

data class ResolvedAudioStream(
    val streamUrl: String,
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val expiresAtMs: Long
)

class YouTubeMusicClient(
    private val okHttpClient: OkHttpClient
) {
    private val downloader = NewPipeDownloaderImpl(okHttpClient)

    @Volatile
    private var currentCountry: String = ""

    @Synchronized
    fun ensureInitialized(region: String = "ID") {
        val countryCode = when (region.uppercase()) {
            "ID" -> "ID"
            "US" -> "US"
            else -> "US"
        }
        if (currentCountry != countryCode) {
            NewPipe.init(downloader, Localization("en", "US"), ContentCountry(countryCode))
            currentCountry = countryCode
        }
    }

    suspend fun fetchChartsAndHome(region: String): List<TrackEntity> = withContext(Dispatchers.IO) {
        ensureInitialized(region)
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()

        val chartTracks = runCatching {
            fetchInnerTubeBrowseTracks(browseId = "FEmusic_charts", countryCode = country)
        }.getOrDefault(emptyList())

        if (chartTracks.size >= 8) {
            return@withContext chartTracks.distinctBy { it.externalId }.take(50)
        }

        val homeTracks = runCatching {
            fetchInnerTubeBrowseTracks(browseId = "FEmusic_home", countryCode = country)
        }.getOrDefault(emptyList())

        val combined = (chartTracks + homeTracks).distinctBy { it.externalId }
        if (combined.size >= 8) {
            return@withContext combined.take(50)
        }

        val fallbackQuery = if (region.uppercase() == "ID") "lagu populer indonesia" else "top hits pop"
        val searchFallback = runCatching {
            search(fallbackQuery, SearchFilterMode.SONGS, region).tracks
        }.getOrDefault(emptyList())

        if (searchFallback.isNotEmpty()) {
            return@withContext (combined + searchFallback).distinctBy { it.externalId }.take(50)
        }

        runCatching {
            val kioskList = ServiceList.YouTube.kioskList
            val extractor = kioskList.getExtractorById("trending_music", null)
            extractor.fetchPage()
            extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
                .filter { it.duration in 30..900 }
                .map { it.toTrackEntity() }
        }.getOrDefault(emptyList()).take(50)
    }

    suspend fun fetchSearchSuggestions(
        query: String,
        region: String = "ID"
    ): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        ensureInitialized(region)
        runCatching {
            ServiceList.YouTube.suggestionExtractor
                .suggestionList(trimmed)
                .filter { it.isNotBlank() }
                .distinct()
                .take(5)
        }.getOrDefault(emptyList())
    }

    suspend fun search(
        query: String,
        filter: SearchFilterMode,
        region: String = "ID"
    ): SearchBundle = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext SearchBundle()
        ensureInitialized(region)

        val contentFilter = when (filter) {
            SearchFilterMode.SONGS -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            SearchFilterMode.ALBUMS -> YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
            SearchFilterMode.ARTISTS -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
            SearchFilterMode.VIDEOS_REMIX -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
        }

        val qh = ServiceList.YouTube.searchQHFactory.fromQuery(trimmed, listOf(contentFilter), "")
        val info = SearchInfo.getInfo(ServiceList.YouTube, qh)
        val now = System.currentTimeMillis()

        val tracks = mutableListOf<TrackEntity>()
        val albums = mutableListOf<AlbumSummary>()
        val artists = mutableListOf<ArtistSummary>()

        for (item in info.relatedItems) {
            when (item) {
                is StreamInfoItem -> {
                    val entity = item.toTrackEntity(now)
                    // Exclude overly short clips or multi-hour mixes on SONGS mode
                    if (filter != SearchFilterMode.SONGS || entity.durationMs <= 0L || entity.durationMs in 30_000L..900_000L) {
                        tracks.add(entity)
                    }
                }
                is PlaylistInfoItem -> {
                    albums.add(
                        AlbumSummary(
                            id = item.url,
                            title = item.name.orEmpty(),
                            artist = item.uploaderName.orEmpty().ifBlank { "Various Artists" },
                            url = item.url,
                            artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                            trackCount = item.streamCount
                        )
                    )
                }
                is ChannelInfoItem -> {
                    artists.add(
                        ArtistSummary(
                            id = item.url,
                            name = item.name.orEmpty(),
                            url = item.url,
                            artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                            subscriberCount = item.subscriberCount
                        )
                    )
                }
            }
        }
        // In SONGS mode, also include top matching verified Artist profile for Spotify-like search layout
        if (filter == SearchFilterMode.SONGS && artists.isEmpty()) {
            runCatching {
                val aQh = ServiceList.YouTube.searchQHFactory.fromQuery(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS),
                    ""
                )
                val aInfo = SearchInfo.getInfo(ServiceList.YouTube, aQh)
                aInfo.relatedItems.filterIsInstance<ChannelInfoItem>().take(2).forEach { item ->
                    artists.add(
                        ArtistSummary(
                            id = item.url,
                            name = item.name.orEmpty(),
                            url = item.url,
                            artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                            subscriberCount = item.subscriberCount
                        )
                    )
                }
            }
        }
        SearchBundle(tracks = tracks, albums = albums, artists = artists)
    }

    suspend fun fetchAlbumOrPlaylistTracks(url: String, region: String = "ID"): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            ensureInitialized(region)
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
            val albumTitle = info.name.orEmpty()
            val albumArt = upgradeArtworkUrl(info.thumbnails.lastOrNull()?.url)
            val now = System.currentTimeMillis()
            info.relatedItems.map { item ->
                item.toTrackEntity(now).let { t ->
                    t.copy(
                        album = t.album.ifBlank { albumTitle },
                        artworkUri = t.artworkUri ?: albumArt
                    )
                }
            }
        }

    suspend fun fetchArtistTracks(
        channelUrl: String,
        artistName: String,
        region: String = "ID"
    ): List<TrackEntity> = withContext(Dispatchers.IO) {
        ensureInitialized(region)
        val fromTabs = runCatching {
            val channel = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
            val tabHandler = channel.tabs.firstOrNull()
            if (tabHandler != null) {
                ChannelTabInfo.getInfo(ServiceList.YouTube, tabHandler).relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toTrackEntity() }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        if (fromTabs.isNotEmpty()) return@withContext fromTabs.take(30)
        if (artistName.isNotBlank()) {
            return@withContext search(artistName, SearchFilterMode.SONGS, region).tracks
        }
        emptyList()
    }

    suspend fun resolveAudioStream(videoIdOrUrl: String, region: String = "ID"): ResolvedAudioStream =
        withContext(Dispatchers.IO) {
            ensureInitialized(region)
            val watchUrl = if (videoIdOrUrl.startsWith("http")) {
                videoIdOrUrl
            } else {
                "https://www.youtube.com/watch?v=$videoIdOrUrl"
            }

            var lastError: Throwable? = null
            for (attempt in 0 until 2) {
                try {
                    val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
                    val best = pickBestAudioStream(streamInfo.audioStreams)
                        ?: throw IllegalStateException("No playable audio stream found for $videoIdOrUrl")
                    val streamUrl = best.content
                    val expiresAtMs = parseExpireMs(streamUrl)
                        ?: (System.currentTimeMillis() + 5L * 3600L * 1000L)
                    val codecLabel = when (best.format) {
                        MediaFormat.WEBMA_OPUS, MediaFormat.OPUS -> "OPUS"
                        MediaFormat.M4A -> "AAC"
                        MediaFormat.MP3 -> "MP3"
                        else -> best.codec?.uppercase()?.take(8) ?: "AUDIO"
                    }
                    val bitrate = best.averageBitrate.takeIf { it > 0 } ?: 128
                    return@withContext ResolvedAudioStream(
                        streamUrl = streamUrl,
                        codec = codecLabel,
                        bitrateKbps = bitrate,
                        sampleRateHz = if (codecLabel == "OPUS") 48_000 else 44_100,
                        expiresAtMs = expiresAtMs
                    )
                } catch (t: Throwable) {
                    lastError = t
                    if (attempt == 0) delay(500L)
                }
            }
            throw (lastError ?: IllegalStateException("Failed to resolve stream"))
        }

    suspend fun fetchYouTubeMusicLyrics(videoId: String, region: String = "ID"): RemoteLyricResult? =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext null
            val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
            val nextPayload = buildWebRemixContext(country).apply {
                put("videoId", videoId)
                put("isAudioOnly", true)
            }
            val nextJson = postInnerTube("next", nextPayload) ?: return@withContext null
            val lyricsBrowseId = findLyricsBrowseId(nextJson) ?: return@withContext null

            val browsePayload = buildWebRemixContext(country).apply {
                put("browseId", lyricsBrowseId)
            }
            val browseJson = postInnerTube("browse", browsePayload) ?: return@withContext null

            // Check timed lyrics renderer first
            val timedLrc = extractTimedLyricsAsLrc(browseJson)
            if (timedLrc != null) {
                return@withContext RemoteLyricResult(
                    syncTier = SyncTier.LINE,
                    rawContent = timedLrc,
                    origin = LyricOrigin.YTMUSIC
                )
            }

            val plainText = extractPlainLyrics(browseJson) ?: return@withContext null
            RemoteLyricResult(
                syncTier = SyncTier.PLAIN,
                rawContent = plainText,
                origin = LyricOrigin.YTMUSIC
            )
        }

    private fun fetchInnerTubeBrowseTracks(browseId: String, countryCode: String): List<TrackEntity> {
        val payload = buildWebRemixContext(countryCode).apply {
            put("browseId", browseId)
        }
        val json = postInnerTube("browse", payload) ?: return emptyList()
        val collected = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        collectTracksRecursively(json, collected, now)
        return collected
    }

    private fun collectTracksRecursively(node: Any?, out: MutableList<TrackEntity>, nowMs: Long) {
        if (out.size >= 60 || node == null) return
        when (node) {
            is JSONObject -> {
                if (node.has("musicResponsiveListItemRenderer")) {
                    parseResponsiveItem(node.getJSONObject("musicResponsiveListItemRenderer"), nowMs)
                        ?.let { out.add(it) }
                } else if (node.has("musicTwoRowItemRenderer")) {
                    parseTwoRowItem(node.getJSONObject("musicTwoRowItemRenderer"), nowMs)
                        ?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectTracksRecursively(node.opt(key), out, nowMs)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectTracksRecursively(node.opt(i), out, nowMs)
                }
            }
        }
    }

    private fun parseResponsiveItem(renderer: JSONObject, nowMs: Long): TrackEntity? {
        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        val watchType = renderer.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optJSONObject("watchEndpointMusicSupportedConfigs")
            ?.optJSONObject("watchEndpointMusicConfig")
            ?.optString("musicVideoType")
            .orEmpty()
        if (watchType == "MUSIC_VIDEO_TYPE_UGC") return null

        val flexCols = renderer.optJSONArray("flexColumns") ?: return null
        val title = extractRunsText(
            flexCols.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
        )
        if (title.isBlank()) return null

        val subtitleRuns = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val artist = subtitleRuns?.optJSONObject(0)?.optString("text").orEmpty()
            .ifBlank { "Unknown Artist" }
        var album = ""
        var durationMs = 0L
        if (subtitleRuns != null) {
            for (i in 1 until subtitleRuns.length()) {
                val text = subtitleRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (text.matches(Regex("""^\d{1,2}:\d{2}(?::\d{2})?$"""))) {
                    durationMs = parseClockDuration(text)
                } else if (text.isNotBlank() && text != "•" && text != "·" &&
                    !text.contains("plays", ignoreCase = true) &&
                    !text.contains("views", ignoreCase = true) &&
                    album.isBlank()
                ) {
                    album = text
                }
            }
        }

        val thumb = extractLastThumbnail(
            renderer.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return TrackEntity(
            id = "ytm:$videoId",
            sourceType = SourceType.YT_MUSIC,
            externalId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            codec = "OPUS",
            sampleRateHz = 48_000,
            bitDepth = 16,
            bitrateKbps = 160,
            isLossless = false,
            streamOrUri = "https://music.youtube.com/watch?v=$videoId",
            artworkUri = upgradeArtworkUrl(thumb),
            updatedAtMs = nowMs
        )
    }

    private fun parseTwoRowItem(renderer: JSONObject, nowMs: Long): TrackEntity? {
        val watchEndpoint = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?: return null
        val videoId = watchEndpoint.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val musicType = watchEndpoint.optJSONObject("watchEndpointMusicSupportedConfigs")
            ?.optJSONObject("watchEndpointMusicConfig")
            ?.optString("musicVideoType")
            .orEmpty()
        if (musicType == "MUSIC_VIDEO_TYPE_UGC") return null

        val title = extractRunsText(renderer.optJSONObject("title"))
        if (title.isBlank()) return null

        val subtitleRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        val artist = subtitleRuns?.optJSONObject(0)?.optString("text").orEmpty()
            .ifBlank { "Unknown Artist" }
        val thumb = extractLastThumbnail(
            renderer.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )

        return TrackEntity(
            id = "ytm:$videoId",
            sourceType = SourceType.YT_MUSIC,
            externalId = videoId,
            title = title,
            artist = artist,
            album = "",
            durationMs = 0L,
            codec = "OPUS",
            sampleRateHz = 48_000,
            bitDepth = 16,
            bitrateKbps = 160,
            isLossless = false,
            streamOrUri = "https://music.youtube.com/watch?v=$videoId",
            artworkUri = upgradeArtworkUrl(thumb),
            updatedAtMs = nowMs
        )
    }

    private fun postInnerTube(endpoint: String, payload: JSONObject): JSONObject? {
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", NewPipeDownloaderImpl.USER_AGENT)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string() ?: return@use null
                JSONObject(raw)
            }
        }.getOrNull()
    }

    private fun buildWebRemixContext(countryCode: String): JSONObject = JSONObject().apply {
        put("context", JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                put("hl", "en")
                put("gl", countryCode)
                put("platform", "DESKTOP")
                put("utcOffsetMinutes", 0)
            })
            put("request", JSONObject().put("useSsl", true))
        })
    }

    private companion object {
        const val WEB_REMIX_CLIENT_VERSION = "1.20250401.01.00"
    }

    private fun findLyricsBrowseId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                if (node.has("tabRenderer")) {
                    val tab = node.getJSONObject("tabRenderer")
                    if (tab.optString("title").equals("Lyrics", ignoreCase = true)) {
                        val id = tab.optJSONObject("endpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId")
                        if (!id.isNullOrBlank()) return id
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findLyricsBrowseId(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findLyricsBrowseId(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractTimedLyricsAsLrc(node: Any?): String? {
        val timedArr = findJsonArrayByKey(node, "timedLyricsData") ?: return null
        val sb = StringBuilder()
        for (i in 0 until timedArr.length()) {
            val item = timedArr.optJSONObject(i) ?: continue
            val lineText = item.optString("lyricLine", "").trim()
            val startMs = item.optJSONObject("cueRange")
                ?.optString("startTimeMilliseconds", "")
                ?.toLongOrNull() ?: continue
            if (lineText.isNotEmpty()) {
                val mins = startMs / 60_000L
                val secs = (startMs % 60_000L) / 1000L
                val cs = (startMs % 1000L) / 10L
                sb.append("[%02d:%02d.%02d]%s\n".format(mins, secs, cs, lineText))
            }
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun extractPlainLyrics(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                if (node.has("musicDescriptionShelfRenderer")) {
                    val text = extractRunsText(
                        node.getJSONObject("musicDescriptionShelfRenderer").optJSONObject("description")
                    )
                    if (text.isNotBlank()) return text
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractPlainLyrics(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractPlainLyrics(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun findJsonArrayByKey(node: Any?, targetKey: String): JSONArray? {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey) && node.optJSONArray(targetKey) != null) {
                    return node.optJSONArray(targetKey)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findJsonArrayByKey(node.opt(keys.next()), targetKey)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findJsonArrayByKey(node.opt(i), targetKey)?.let { return it }
                }
            }
        }
        return null
    }

    private fun pickBestAudioStream(streams: List<AudioStream>): AudioStream? {
        val urlStreams = streams.filter { it.isUrl && it.content.startsWith("http") }
        if (urlStreams.isEmpty()) return null
        val opusPreferred = urlStreams.filter {
            it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.OPUS
        }
        val m4aBackup = urlStreams.filter { it.format == MediaFormat.M4A }
        return (opusPreferred.maxByOrNull { it.averageBitrate }
            ?: m4aBackup.maxByOrNull { it.averageBitrate }
            ?: urlStreams.maxByOrNull { it.averageBitrate })
    }

    private fun parseExpireMs(streamUrl: String): Long? = runCatching {
        val query = URI(streamUrl).rawQuery ?: return null
        val expireSec = query.split('&')
            .firstOrNull { it.startsWith("expire=") }
            ?.substringAfter("expire=")
            ?.toLongOrNull() ?: return null
        expireSec * 1000L
    }.getOrNull()

    private fun extractRunsText(textObj: JSONObject?): String {
        if (textObj == null) return ""
        val runs = textObj.optJSONArray("runs") ?: return textObj.optString("simpleText", "")
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun extractLastThumbnail(thumbContainer: JSONObject?): String? {
        val arr = thumbContainer?.optJSONArray("thumbnails") ?: return null
        if (arr.length() == 0) return null
        return arr.optJSONObject(arr.length() - 1)?.optString("url")
    }

    private fun parseClockDuration(clock: String): Long {
        val parts = clock.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun StreamInfoItem.toTrackEntity(nowMs: Long = System.currentTimeMillis()): TrackEntity {
        val videoId = extractVideoId(url)
        val art = upgradeArtworkUrl(thumbnails.lastOrNull()?.url)
        return TrackEntity(
            id = "ytm:$videoId",
            sourceType = SourceType.YT_MUSIC,
            externalId = videoId,
            title = name.orEmpty(),
            artist = uploaderName.orEmpty().ifBlank { "Unknown Artist" },
            album = shortDescription.orEmpty().takeIf { it.length in 1..60 } ?: "",
            durationMs = if (duration > 0L) duration * 1000L else 0L,
            codec = "OPUS",
            sampleRateHz = 48_000,
            bitDepth = 16,
            bitrateKbps = 160,
            isLossless = false,
            streamOrUri = "https://music.youtube.com/watch?v=$videoId",
            artworkUri = art,
            updatedAtMs = nowMs
        )
    }

    private fun extractVideoId(rawUrl: String): String {
        val uri = runCatching { URI(rawUrl) }.getOrNull()
        val vParam = uri?.rawQuery?.split('&')
            ?.firstOrNull { it.startsWith("v=") }
            ?.substringAfter("v=")
        return vParam?.takeIf { it.isNotBlank() } ?: rawUrl.hashCode().toString()
    }

    private fun upgradeArtworkUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
    }
}
