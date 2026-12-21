package com.spofy.app.data.remote

import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

data class ArtistProfile(
    val name: String,
    val artworkUri: String?,
    val subscriberCount: Long,
    val description: String = "",
    val popularTracks: List<TrackEntity> = emptyList(),
    val releases: List<AlbumSummary> = emptyList(),
    val featuredPlaylists: List<AlbumSummary> = emptyList()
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

    @Volatile
    private var rateLimitCooldownUntilMs: Long = 0L

    fun isTemporarilyRateLimited(): Boolean = System.currentTimeMillis() < rateLimitCooldownUntilMs

    private fun tripRateLimitCooldown(durationMs: Long = RATE_LIMIT_COOLDOWN_MS) {
        val target = System.currentTimeMillis() + durationMs
        if (target > rateLimitCooldownUntilMs) {
            rateLimitCooldownUntilMs = target
        }
    }

    private fun isRateLimitOrLoginError(error: Throwable?): Boolean {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is org.schabi.newpipe.extractor.exceptions.ReCaptchaException) return true
            val msg = cur.message.orEmpty()
            if (msg.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                msg.contains("RATE_LIMIT", ignoreCase = true) ||
                msg.contains("reCaptcha", ignoreCase = true) ||
                msg.contains("429", ignoreCase = true) ||
                msg.contains("too many requests", ignoreCase = true) ||
                msg.contains("Sign in to confirm", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("limit IP", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    private fun rateLimitException(): IllegalStateException = IllegalStateException(
        "Server membatasi sementara (verifikasi/limit IP). Gunakan lagu lokal/offline atau coba sebentar lagi."
    )

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)

    private val cacheLock = Any()
    private val searchCache = object : LinkedHashMap<String, CacheEntry<SearchBundle>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<SearchBundle>>?): Boolean = size > 24
    }
    private val suggestionsCache = object : LinkedHashMap<String, CacheEntry<List<String>>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<List<String>>>?): Boolean = size > 24
    }
    private val resolvedStreamCache = object : LinkedHashMap<String, CacheEntry<ResolvedAudioStream>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<ResolvedAudioStream>>?): Boolean = size > 24
    }

    private fun <T> getCached(map: LinkedHashMap<String, CacheEntry<T>>, key: String): T? = synchronized(cacheLock) {
        val entry = map[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        entry.value
    }

    private fun <T> putCached(map: LinkedHashMap<String, CacheEntry<T>>, key: String, value: T, ttlMs: Long) {
        synchronized(cacheLock) {
            map[key] = CacheEntry(value, System.currentTimeMillis() + ttlMs)
        }
    }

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
        if (isTemporarilyRateLimited()) return@withContext emptyList()
        ensureInitialized(region)
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()

        val chartTracks = runCatching {
            fetchInnerTubeBrowseTracks(browseId = "FEmusic_charts", countryCode = country)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())

        if (chartTracks.size >= 8 || isTemporarilyRateLimited()) {
            return@withContext chartTracks.distinctBy { it.externalId }.take(50)
        }

        val homeTracks = runCatching {
            fetchInnerTubeBrowseTracks(browseId = "FEmusic_home", countryCode = country)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())

        val combined = (chartTracks + homeTracks).distinctBy { it.externalId }
        if (combined.size >= 8 || isTemporarilyRateLimited()) {
            return@withContext combined.take(50)
        }

        val fallbackQuery = if (region.uppercase() == "ID") "lagu populer indonesia" else "top hits pop"
        val searchFallback = runCatching {
            search(fallbackQuery, SearchFilterMode.SONGS, region).tracks
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())

        if (searchFallback.isNotEmpty() || isTemporarilyRateLimited()) {
            return@withContext (combined + searchFallback).distinctBy { it.externalId }.take(50)
        }

        runCatching {
            val kioskList = ServiceList.YouTube.kioskList
            val extractor = kioskList.getExtractorById("trending_music", null)
            extractor.fetchPage()
            extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
                .filter { it.duration in 30..900 }
                .map { it.toTrackEntity() }
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
        }
            .getOrDefault(emptyList()).take(50)
    }

    suspend fun fetchSearchSuggestions(
        query: String,
        region: String = "ID"
    ): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
        val cacheKey = "$country|${trimmed.lowercase()}"
        getCached(suggestionsCache, cacheKey)?.let { return@withContext it }
        if (isTemporarilyRateLimited()) return@withContext emptyList()
        ensureInitialized(region)
        val result = runCatching {
            ServiceList.YouTube.suggestionExtractor
                .suggestionList(trimmed)
                .filter { it.isNotBlank() }
                .distinct()
                .take(5)
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
        }
            .getOrDefault(emptyList())
        if (result.isNotEmpty()) {
            putCached(suggestionsCache, cacheKey, result, SEARCH_CACHE_TTL_MS)
        }
        result
    }

    suspend fun search(
        query: String,
        filter: SearchFilterMode,
        region: String = "ID"
    ): SearchBundle = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext SearchBundle()
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
        val cacheKey = "${filter.name}|$country|${trimmed.lowercase()}"
        getCached(searchCache, cacheKey)?.let { return@withContext it }
        if (isTemporarilyRateLimited()) throw rateLimitException()

        // Fast single-POST InnerTube search for SONGS & ARTISTS (~3-5x faster than NewPipe HTML scrape)
        if (filter == SearchFilterMode.SONGS || filter == SearchFilterMode.ARTISTS) {
            val innerResult = runCatching {
                fetchInnerTubeSearch(trimmed, filter, country)
            }.onFailure {
                if (isRateLimitOrLoginError(it)) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
            }.getOrNull()
            if (isTemporarilyRateLimited()) throw rateLimitException()
            if (innerResult != null && (
                    (filter == SearchFilterMode.SONGS && (innerResult.tracks.isNotEmpty() || innerResult.artists.isNotEmpty())) ||
                    (filter == SearchFilterMode.ARTISTS && innerResult.artists.isNotEmpty())
                )
            ) {
                putCached(searchCache, cacheKey, innerResult, SEARCH_CACHE_TTL_MS)
                return@withContext innerResult
            }
        }

        ensureInitialized(region)

        val contentFilter = when (filter) {
            SearchFilterMode.SONGS -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            SearchFilterMode.ALBUMS -> YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
            SearchFilterMode.ARTISTS -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
            SearchFilterMode.VIDEOS_REMIX -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
        }

        val bundle = coroutineScope {
            val primaryDef = async {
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
                            if (filter != SearchFilterMode.SONGS || entity.durationMs <= 0L || entity.durationMs in 30_000L..900_000L) {
                                tracks.add(entity)
                            }
                        }
                        is PlaylistInfoItem -> albums.add(
                            AlbumSummary(
                                id = item.url,
                                title = item.name.orEmpty(),
                                artist = item.uploaderName.orEmpty().ifBlank { "Various Artists" },
                                url = item.url,
                                artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                                trackCount = item.streamCount
                            )
                        )
                        is ChannelInfoItem -> artists.add(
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
                SearchBundle(tracks = tracks, albums = albums, artists = artists)
            }
            val artistDef: kotlinx.coroutines.Deferred<List<ArtistSummary>>? =
                if (filter == SearchFilterMode.SONGS) {
                    async<List<ArtistSummary>> {
                        runCatching {
                            val aQh = ServiceList.YouTube.searchQHFactory.fromQuery(
                                trimmed,
                                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS),
                                ""
                            )
                            SearchInfo.getInfo(ServiceList.YouTube, aQh).relatedItems
                                .filterIsInstance<ChannelInfoItem>()
                                .take(3)
                                .map { item ->
                                    ArtistSummary(
                                        id = item.url,
                                        name = item.name.orEmpty(),
                                        url = item.url,
                                        artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                                        subscriberCount = item.subscriberCount
                                    )
                                }
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }

            val base = try {
                primaryDef.await()
            } catch (t: Throwable) {
                if (isRateLimitOrLoginError(t)) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
                throw t
            }
            val extraArtists = artistDef?.await().orEmpty()
            val mergedArtists = (base.artists + extraArtists)
                .distinctBy { it.id }
                .distinctBy { it.name.lowercase() }
            base.copy(
                tracks = base.tracks.distinctBy { it.id },
                albums = base.albums.distinctBy { it.id },
                artists = mergedArtists
            )
        }
        if (bundle.tracks.isNotEmpty() || bundle.albums.isNotEmpty() || bundle.artists.isNotEmpty()) {
            putCached(searchCache, cacheKey, bundle, SEARCH_CACHE_TTL_MS)
        }
        bundle
    }

    suspend fun fetchAlbumOrPlaylistTracks(url: String, region: String = "ID"): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            if (isTemporarilyRateLimited()) throw rateLimitException()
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
        if (isTemporarilyRateLimited()) return@withContext emptyList()
        ensureInitialized(region)
        val normalizedUrl = channelUrl.replace("music.youtube.com/channel/", "www.youtube.com/channel/")
        val fromTabs = runCatching {
            val channel = ChannelInfo.getInfo(ServiceList.YouTube, normalizedUrl)
            val tabHandler = channel.tabs.firstOrNull()
            if (tabHandler != null) {
                ChannelTabInfo.getInfo(ServiceList.YouTube, tabHandler).relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { item ->
                        item.toTrackEntity().let { t ->
                            if (artistName.isNotBlank() && (t.artist.isBlank() || t.artist == "Unknown Artist")) {
                                t.copy(artist = artistName)
                            } else t
                        }
                    }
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

    suspend fun fetchArtistProfile(
        channelUrl: String,
        artistName: String,
        region: String = "ID"
    ): ArtistProfile = withContext(Dispatchers.IO) {
        if (isTemporarilyRateLimited()) {
            return@withContext ArtistProfile(
                name = artistName,
                artworkUri = null,
                subscriberCount = 0L
            )
        }
        ensureInitialized(region)
        val normalizedUrl = channelUrl
            .replace("music.youtube.com/channel/", "www.youtube.com/channel/")
        var resolvedName = artistName
        var artworkUri: String? = null
        var subscriberCount = 0L
        var description = ""
        val tracks = mutableListOf<TrackEntity>()
        val releases = mutableListOf<AlbumSummary>()
        val featured = mutableListOf<AlbumSummary>()

        if (normalizedUrl.contains("/channel/") && !isTemporarilyRateLimited()) {
            runCatching {
                val channel = ChannelInfo.getInfo(ServiceList.YouTube, normalizedUrl)
                val rawChannelName = channel.name.orEmpty().trim()
                if (rawChannelName.isNotBlank()) {
                    resolvedName = rawChannelName
                        .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                        .trim()
                        .ifBlank { artistName }
                }
                artworkUri = upgradeArtworkUrl(
                    channel.avatars.lastOrNull()?.url ?: channel.banners.lastOrNull()?.url
                )
                subscriberCount = channel.subscriberCount.coerceAtLeast(0L)
                description = channel.description.orEmpty()
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                    .take(260)

                for (tabHandler in channel.tabs) {
                    if (isTemporarilyRateLimited()) break
                    val tabName = tabHandler.contentFilters.firstOrNull().orEmpty().lowercase()
                    if (tabName.contains("shorts") || tabName.contains("clip")) continue
                    val items = runCatching {
                        ChannelTabInfo.getInfo(ServiceList.YouTube, tabHandler).relatedItems
                    }.getOrDefault(emptyList())
                    for (item in items) {
                        when (item) {
                            is StreamInfoItem -> {
                                if (tracks.size < 20 && item.duration in 45..900) {
                                    val ent = item.toTrackEntity()
                                    tracks.add(
                                        if (ent.artist == "Unknown Artist") ent.copy(artist = resolvedName) else ent
                                    )
                                }
                            }
                            is PlaylistInfoItem -> {
                                val title = item.name.orEmpty()
                                if (title.isBlank()) continue
                                val summary = AlbumSummary(
                                    id = item.url,
                                    title = title,
                                    artist = item.uploaderName.orEmpty().ifBlank { resolvedName },
                                    url = item.url,
                                    artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                                    trackCount = item.streamCount
                                )
                                val lower = title.lowercase()
                                if (lower.contains("this is") || lower.contains("radio") ||
                                    lower.contains("mix") || lower.contains("playlist") ||
                                    !summary.artist.equals(resolvedName, ignoreCase = true)
                                ) {
                                    if (featured.size < 10) featured.add(summary)
                                } else {
                                    if (releases.size < 12) releases.add(summary)
                                }
                            }
                        }
                    }
                    if (tracks.size >= 15 && releases.size >= 6) break
                }
            }.onFailure { if (isRateLimitOrLoginError(it)) tripRateLimitCooldown() }
        }

        if (tracks.size < 6 && artistName.isNotBlank() && !isTemporarilyRateLimited()) {
            runCatching {
                search(artistName, SearchFilterMode.SONGS, region).tracks
            }.getOrDefault(emptyList()).forEach { tracks.add(it) }
        }

        if (releases.isEmpty() && artistName.isNotBlank() && !isTemporarilyRateLimited()) {
            val cleanArtist = resolvedName.ifBlank { artistName }
            val candidates = runCatching {
                search(cleanArtist, SearchFilterMode.ALBUMS, region).albums
            }.getOrDefault(emptyList())
            val matchingFirst = candidates.sortedByDescending {
                it.artist.contains(cleanArtist, ignoreCase = true) ||
                    it.title.contains(cleanArtist, ignoreCase = true)
            }
            matchingFirst.forEach { alb ->
                val isPlaylistLike = alb.title.contains("radio", ignoreCase = true) ||
                    alb.title.contains("this is", ignoreCase = true) ||
                    alb.title.contains("mix", ignoreCase = true) ||
                    alb.title.contains("best of", ignoreCase = true)
                if (isPlaylistLike) {
                    if (featured.size < 10) featured.add(alb)
                } else {
                    if (releases.size < 10) releases.add(alb)
                }
            }
        }

        val fallbackArtistName = resolvedName.ifBlank { artistName }
        val uniqueTracks = tracks
            .distinctBy { it.externalId }
            .map { t ->
                if (fallbackArtistName.isNotBlank() && (t.artist.isBlank() || t.artist == "Unknown Artist")) {
                    t.copy(artist = fallbackArtistName)
                } else t
            }
            .take(20)
        val uniqueReleases = releases.distinctBy { it.id }.take(12)
        val uniqueFeatured = featured.distinctBy { it.id }.take(10)
        if (artworkUri.isNullOrBlank()) {
            artworkUri = uniqueTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                ?: uniqueReleases.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
        }
        ArtistProfile(
            name = resolvedName,
            artworkUri = artworkUri,
            subscriberCount = subscriberCount,
            description = description,
            popularTracks = uniqueTracks,
            releases = uniqueReleases,
            featuredPlaylists = uniqueFeatured
        )
    }

    suspend fun resolveAudioStream(
        videoIdOrUrl: String,
        region: String = "ID",
        preferM4a: Boolean = false,
        forceRefresh: Boolean = false,
        excludeUrl: String? = null
    ): ResolvedAudioStream = withContext(Dispatchers.IO) {
        val streamKey = "$videoIdOrUrl|$preferM4a"
        if (!forceRefresh) {
            getCached(resolvedStreamCache, streamKey)?.let { cached ->
                if (cached.expiresAtMs > System.currentTimeMillis() + 120_000L &&
                    (excludeUrl == null || cached.streamUrl != excludeUrl)
                ) {
                    return@withContext cached
                }
            }
        }
        if (isTemporarilyRateLimited()) throw rateLimitException()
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
                val best = pickBestAudioStream(
                    streamInfo.audioStreams,
                    preferM4a = preferM4a,
                    excludeUrl = excludeUrl
                ) ?: throw IllegalStateException("No playable audio stream found for $videoIdOrUrl")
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
                val resolved = ResolvedAudioStream(
                    streamUrl = streamUrl,
                    codec = codecLabel,
                    bitrateKbps = bitrate,
                    sampleRateHz = if (codecLabel == "OPUS") 48_000 else 44_100,
                    expiresAtMs = expiresAtMs
                )
                val ttl = (expiresAtMs - System.currentTimeMillis() - 180_000L).coerceIn(60_000L, 4L * 3600L * 1000L)
                putCached(resolvedStreamCache, streamKey, resolved, ttl)
                return@withContext resolved
            } catch (t: Throwable) {
                if (isRateLimitOrLoginError(t)) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
                lastError = t
                if (attempt == 0) delay(350L)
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

    private fun fetchInnerTubeSearch(
        query: String,
        filter: SearchFilterMode,
        countryCode: String
    ): SearchBundle {
        val payload = buildWebRemixContext(countryCode).apply {
            put("query", query)
            if (filter == SearchFilterMode.ARTISTS) {
                // YouTube Music Artists filter params token (decoded base64 for JSON POST body)
                put("params", "EgWKAQIgAWoKEAkQBRAKEAMQBA==")
            }
        }
        val json = postInnerTube("search", payload) ?: return SearchBundle()
        val tracks = mutableListOf<TrackEntity>()
        val artists = mutableListOf<ArtistSummary>()
        val now = System.currentTimeMillis()
        collectSearchItemsRecursively(json, filter, tracks, artists, now)
        return SearchBundle(
            tracks = tracks.distinctBy { it.externalId }.take(25),
            artists = artists.distinctBy { it.name.lowercase() }.take(8)
        )
    }

    private fun collectSearchItemsRecursively(
        node: Any?,
        filter: SearchFilterMode,
        tracks: MutableList<TrackEntity>,
        artists: MutableList<ArtistSummary>,
        nowMs: Long,
        depth: Int = 0
    ) {
        if (depth > MAX_JSON_DEPTH || node == null || (tracks.size >= 30 && artists.size >= 8)) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicCardShelfRenderer")?.let { card ->
                    parseInnerTubeArtistCard(card)?.let { artists.add(it) }
                }
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    val browseEndpoint = renderer.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                    val browseId = browseEndpoint?.optString("browseId").orEmpty()
                    val pageType = browseEndpoint
                        ?.optJSONObject("browseEndpointContextSupportedConfigs")
                        ?.optJSONObject("browseEndpointContextMusicConfig")
                        ?.optString("pageType")
                        .orEmpty()
                    if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId.startsWith("UC")) {
                        parseInnerTubeArtistRow(renderer, browseId)?.let { artists.add(it) }
                    } else if (filter == SearchFilterMode.SONGS) {
                        parseResponsiveItem(renderer, nowMs)?.let { entity ->
                            if (entity.durationMs <= 0L || entity.durationMs in 30_000L..900_000L) {
                                tracks.add(entity)
                            }
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectSearchItemsRecursively(node.opt(keys.next()), filter, tracks, artists, nowMs, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSearchItemsRecursively(node.opt(i), filter, tracks, artists, nowMs, depth + 1)
                }
            }
        }
    }

    private fun parseInnerTubeArtistCard(card: JSONObject): ArtistSummary? {
        val titleObj = card.optJSONObject("title")
        val runs = titleObj?.optJSONArray("runs")
        val navBrowse = runs?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = navBrowse?.optString("browseId").orEmpty()
        val pageType = navBrowse
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
            .orEmpty()
        val subtitleText = extractRunsText(card.optJSONObject("subtitle"))
        val isArtist = pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            (browseId.startsWith("UC") && subtitleText.contains("Artist", ignoreCase = true))
        if (!isArtist || browseId.isBlank()) return null
        val name = extractRunsText(titleObj)
        if (name.isBlank()) return null
        val thumb = extractLastThumbnail(
            card.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )
        val subCount = parseSubscriberCount(subtitleText)
        val url = "https://www.youtube.com/channel/$browseId"
        return ArtistSummary(
            id = url,
            name = name,
            url = url,
            artworkUri = upgradeArtworkUrl(thumb),
            subscriberCount = subCount
        )
    }

    private fun parseInnerTubeArtistRow(renderer: JSONObject, browseId: String): ArtistSummary? {
        if (browseId.isBlank()) return null
        val flexCols = renderer.optJSONArray("flexColumns") ?: return null
        val name = extractRunsText(
            flexCols.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
        )
        if (name.isBlank()) return null
        val subtitle = extractRunsText(
            flexCols.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
        )
        val thumb = extractLastThumbnail(
            renderer.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        )
        val url = "https://www.youtube.com/channel/$browseId"
        return ArtistSummary(
            id = url,
            name = name,
            url = url,
            artworkUri = upgradeArtworkUrl(thumb),
            subscriberCount = parseSubscriberCount(subtitle)
        )
    }

    private fun parseSubscriberCount(text: String): Long {
        val m = Regex("""(\d+(?:[.,]\d+)?)\s*([KMB])""", RegexOption.IGNORE_CASE).find(text) ?: return 0L
        val num = m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return 0L
        val mult = when (m.groupValues[2].uppercase()) {
            "K" -> 1_000.0
            "M" -> 1_000_000.0
            "B" -> 1_000_000_000.0
            else -> 1.0
        }
        return (num * mult).toLong()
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

    private fun collectTracksRecursively(
        node: Any?,
        out: MutableList<TrackEntity>,
        nowMs: Long,
        depth: Int = 0
    ) {
        if (depth > MAX_JSON_DEPTH || out.size >= 60 || node == null) return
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
                    collectTracksRecursively(node.opt(key), out, nowMs, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectTracksRecursively(node.opt(i), out, nowMs, depth + 1)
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

        val col1 = extractColumnTokens(flexColumnText(flexCols, 1))
        if (col1.firstRawToken.lowercase() in NON_TRACK_FIRST_TOKENS) {
            return null
        }

        var artist = col1.artistFromEndpoint
        var album = ""
        var durationMs = 0L
        for (text in col1.tokens) {
            if (text.isBlank() || text == "•" || text == "·" || text == "-" || text == ",") continue
            if (CLOCK_DURATION_REGEX.matches(text)) {
                if (durationMs == 0L) durationMs = parseClockDuration(text)
                continue
            }
            if (PLAY_COUNT_REGEX.matches(text)) continue
            if (text.lowercase() in SKIPPED_ARTIST_TOKENS) continue
            if (artist.isBlank() && YEAR_TOKEN_REGEX.matches(text)) continue
            if (artist.isBlank()) {
                artist = text
            } else if (album.isBlank() && !text.equals(artist, ignoreCase = true)) {
                album = text
            }
        }

        val col2 = extractColumnTokens(flexColumnText(flexCols, 2))
        if (artist.isBlank()) {
            artist = col2.artistFromEndpoint.ifBlank { firstArtistCandidate(col2.tokens) }
        }
        if (durationMs == 0L) {
            durationMs = col2.tokens.firstOrNull { CLOCK_DURATION_REGEX.matches(it) }
                ?.let(::parseClockDuration) ?: 0L
        }
        if (artist.isBlank()) {
            artist = extractArtistFromTextObject(renderer.optJSONObject("longBylineText"))
                .ifBlank { extractArtistFromTextObject(renderer.optJSONObject("shortBylineText")) }
        }
        if (artist.isBlank()) {
            artist = "Unknown Artist"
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

        val artist = extractArtistFromTextObject(renderer.optJSONObject("subtitle"))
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
        if (isTemporarilyRateLimited()) return null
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
                if (resp.code == 429) {
                    tripRateLimitCooldown()
                    return@use null
                }
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string() ?: return@use null
                val parsed = JSONObject(raw)
                val playStatusObj = parsed.optJSONObject("playabilityStatus")
                val playStatus = playStatusObj?.optString("status").orEmpty()
                val playReason = playStatusObj?.optString("reason").orEmpty()
                if (playStatus.equals("LOGIN_REQUIRED", ignoreCase = true) &&
                    (playReason.contains("bot", ignoreCase = true) ||
                        playReason.contains("confirm you", ignoreCase = true) ||
                        playReason.contains("rate", ignoreCase = true))
                ) {
                    tripRateLimitCooldown()
                    return@use null
                }
                parsed
            }
        }.getOrNull()
    }

    suspend fun fetchRelatedTracks(
        videoId: String,
        region: String = "ID"
    ): List<TrackEntity> = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || isTemporarilyRateLimited()) return@withContext emptyList()
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
        val payload = buildWebRemixContext(country).apply {
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }
        val nextJson = postInnerTube("next", payload) ?: return@withContext emptyList()
        val results = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        collectPlaylistPanelTracksRecursively(nextJson, videoId, results, now)
        results.distinctBy { it.externalId }.take(30)
    }

    private fun collectPlaylistPanelTracksRecursively(
        node: Any?,
        seedVideoId: String,
        out: MutableList<TrackEntity>,
        nowMs: Long,
        depth: Int = 0
    ) {
        if (depth > MAX_JSON_DEPTH || node == null || out.size >= 36) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("playlistPanelVideoRenderer")?.let { renderer ->
                    parsePlaylistPanelItem(renderer, nowMs)?.let { entity ->
                        if (entity.externalId != seedVideoId &&
                            (entity.durationMs <= 0L || entity.durationMs in 30_000L..900_000L)
                        ) {
                            out.add(entity)
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectPlaylistPanelTracksRecursively(node.opt(keys.next()), seedVideoId, out, nowMs, depth + 1)
                    if (out.size >= 36) return
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPlaylistPanelTracksRecursively(node.opt(i), seedVideoId, out, nowMs, depth + 1)
                    if (out.size >= 36) return
                }
            }
        }
    }

    private fun parsePlaylistPanelItem(renderer: JSONObject, nowMs: Long): TrackEntity? {
        val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = extractRunsText(renderer.optJSONObject("title"))
            .takeIf { it.isNotBlank() } ?: return null
        val artist = extractArtistFromTextObject(renderer.optJSONObject("longBylineText"))
            .ifBlank { extractArtistFromTextObject(renderer.optJSONObject("shortBylineText")) }
            .ifBlank { "Unknown Artist" }
        val lengthStr = extractRunsText(renderer.optJSONObject("lengthText"))
        val durationMs = parseDurationClockMs(lengthStr)
        val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumb = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else null
        return TrackEntity(
            id = "ytm:$videoId",
            sourceType = SourceType.YT_MUSIC,
            externalId = videoId,
            title = title,
            artist = artist,
            album = "",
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

    private fun parseDurationClockMs(raw: String): Long {
        val parts = raw.trim().split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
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
        const val SEARCH_CACHE_TTL_MS = 5L * 60L * 1000L
        const val RATE_LIMIT_COOLDOWN_MS = 45L * 1000L
        const val MAX_JSON_DEPTH = 48
        val CLOCK_DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
        val PLAY_COUNT_REGEX = Regex(
            """^\d+(?:[.,]\d+)*\s*(?:[KMB]|rb|jt)?\s+(?:(?:x|kali)\s+)?(?:plays?|views?|monthly\s+(?:listeners?|audience)|listeners?|ditonton|diputar|pendengar(?:\s+bulanan)?)$""",
            RegexOption.IGNORE_CASE
        )
        val YEAR_TOKEN_REGEX = Regex("""^(?:19|20)\d{2}$""")
        val BULLET_SEPARATOR_REGEX = Regex("""\s*[•·]\s*""")
        val NON_TRACK_FIRST_TOKENS = setOf("episode", "podcast", "album", "playlist", "artist", "profile")
        val SKIPPED_ARTIST_TOKENS = setOf("song", "video", "single", "ep", "&", "x", "feat.", "ft.")
    }

    private data class ColumnTokens(
        val firstRawToken: String,
        val artistFromEndpoint: String,
        val tokens: List<String>
    )

    private fun flexColumnText(flexCols: JSONArray, index: Int): JSONObject? =
        flexCols.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")

    private fun isArtistNavigationRun(run: JSONObject): Boolean {
        val pageType = run.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
            .orEmpty()
        return pageType == "MUSIC_PAGE_TYPE_ARTIST"
    }

    private fun isSkippableArtistToken(text: String): Boolean {
        if (text.isBlank() || text == "•" || text == "·" || text == "-" || text == ",") return true
        if (CLOCK_DURATION_REGEX.matches(text) || PLAY_COUNT_REGEX.matches(text)) return true
        val lower = text.lowercase()
        return lower in SKIPPED_ARTIST_TOKENS || lower in NON_TRACK_FIRST_TOKENS
    }

    private fun firstArtistCandidate(tokens: List<String>): String =
        tokens.firstOrNull { !isSkippableArtistToken(it) && !YEAR_TOKEN_REGEX.matches(it) }.orEmpty()

    private fun extractColumnTokens(textObj: JSONObject?): ColumnTokens {
        if (textObj == null) return ColumnTokens("", "", emptyList())
        val runs = textObj.optJSONArray("runs")
        if (runs != null && runs.length() > 0) {
            val tokens = mutableListOf<String>()
            var firstRaw = ""
            var artistFromEndpoint = ""
            for (i in 0 until runs.length()) {
                val run = runs.optJSONObject(i) ?: continue
                val rawText = run.optString("text").trim()
                if (rawText.isEmpty()) continue
                val firstSegment = if (rawText.contains('•') || rawText.contains('·')) {
                    rawText.split(BULLET_SEPARATOR_REGEX).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                } else {
                    rawText
                }
                if (firstRaw.isEmpty() && firstSegment.isNotEmpty()) {
                    firstRaw = firstSegment
                }
                if (artistFromEndpoint.isBlank() &&
                    isArtistNavigationRun(run) &&
                    !isSkippableArtistToken(rawText)
                ) {
                    artistFromEndpoint = rawText
                }
                if (rawText.contains('•') || rawText.contains('·')) {
                    rawText.split(BULLET_SEPARATOR_REGEX)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { tokens.add(it) }
                } else {
                    tokens.add(rawText)
                }
            }
            return ColumnTokens(firstRaw, artistFromEndpoint, tokens)
        }
        val simple = textObj.optString("simpleText", "").trim()
        if (simple.isEmpty()) return ColumnTokens("", "", emptyList())
        val parts = simple.split(BULLET_SEPARATOR_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return ColumnTokens(parts.firstOrNull().orEmpty(), "", parts)
    }

    private fun extractArtistFromTextObject(textObj: JSONObject?): String {
        val parsed = extractColumnTokens(textObj)
        return parsed.artistFromEndpoint.ifBlank { firstArtistCandidate(parsed.tokens) }
    }

    private fun findLyricsBrowseId(node: Any?, depth: Int = 0): String? {
        if (depth > MAX_JSON_DEPTH || node == null) return null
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
                    findLyricsBrowseId(node.opt(keys.next()), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findLyricsBrowseId(node.opt(i), depth + 1)?.let { return it }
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

    private fun extractPlainLyrics(node: Any?, depth: Int = 0): String? {
        if (depth > MAX_JSON_DEPTH || node == null) return null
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
                    extractPlainLyrics(node.opt(keys.next()), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractPlainLyrics(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findJsonArrayByKey(node: Any?, targetKey: String, depth: Int = 0): JSONArray? {
        if (depth > MAX_JSON_DEPTH || node == null) return null
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey) && node.optJSONArray(targetKey) != null) {
                    return node.optJSONArray(targetKey)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findJsonArrayByKey(node.opt(keys.next()), targetKey, depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findJsonArrayByKey(node.opt(i), targetKey, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun pickBestAudioStream(
        streams: List<AudioStream>,
        preferM4a: Boolean = false,
        excludeUrl: String? = null
    ): AudioStream? {
        val allUrlStreams = streams.filter { it.isUrl && it.content.startsWith("http") }
        if (allUrlStreams.isEmpty()) return null
        val filtered = if (!excludeUrl.isNullOrBlank()) {
            allUrlStreams.filter { it.content != excludeUrl }.ifEmpty { allUrlStreams }
        } else {
            allUrlStreams
        }
        val opusPreferred = filtered.filter {
            it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.OPUS
        }
        val m4aBackup = filtered.filter { it.format == MediaFormat.M4A }
        return if (preferM4a) {
            m4aBackup.maxByOrNull { it.averageBitrate }
                ?: opusPreferred.maxByOrNull { it.averageBitrate }
                ?: filtered.maxByOrNull { it.averageBitrate }
        } else {
            opusPreferred.maxByOrNull { it.averageBitrate }
                ?: m4aBackup.maxByOrNull { it.averageBitrate }
                ?: filtered.maxByOrNull { it.averageBitrate }
        }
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
        val runs = textObj.optJSONArray("runs") ?: return textObj.optString("simpleText", "").trim()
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
        val normalized = if (raw.startsWith("//")) "https:$raw" else raw
        return normalized
            .replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
            .replace(Regex("""=s\d+-"""), "=s544-")
    }
}
