package com.spofy.app.data.remote

import com.spofy.app.BuildConfig
import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.roundToLong

enum class SearchFilterMode {
    SONGS, ALBUMS, ARTISTS, VIDEOS_REMIX
}

data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val artworkUri: String?,
    val trackCount: Long,
    val category: String = "ALBUM", // ALBUM | SINGLE | COMPILATION | FEATURED
    val year: Int = 0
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

    internal fun isSingleVideoUnavailableOrAgeRestricted(error: Throwable?): Boolean {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is ReCaptchaException || cur is SignInConfirmNotBotException) return false
            if (cur is AgeRestrictedContentException ||
                cur is GeographicRestrictionException ||
                cur is PrivateContentException ||
                cur is PaidContentException ||
                cur is YoutubeMusicPremiumContentException
            ) {
                return true
            }
            val msg = cur.message.orEmpty()
            if (msg.contains("confirm your age", ignoreCase = true) ||
                msg.contains("inappropriate for some users", ignoreCase = true) ||
                msg.contains("age-restricted", ignoreCase = true) ||
                msg.contains("age restricted", ignoreCase = true) ||
                msg.contains("age gate", ignoreCase = true) ||
                msg.contains("not available in your country", ignoreCase = true) ||
                msg.contains("private video", ignoreCase = true) ||
                msg.contains("no playable audio stream", ignoreCase = true)
            ) {
                return true
            }
            if (cur is ContentNotAvailableException &&
                !msg.contains("not a bot", ignoreCase = true) &&
                !msg.contains("reCaptcha", ignoreCase = true) &&
                !msg.contains("429", ignoreCase = true) &&
                !msg.contains("too many requests", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    internal fun isRateLimitOrLoginError(error: Throwable?): Boolean {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is ReCaptchaException || cur is SignInConfirmNotBotException) return true
            if (cur is AgeRestrictedContentException ||
                cur is GeographicRestrictionException ||
                cur is PrivateContentException ||
                cur is PaidContentException ||
                cur is YoutubeMusicPremiumContentException
            ) {
                return false
            }
            val msg = cur.message.orEmpty()
            val isAgeGate = msg.contains("confirm your age", ignoreCase = true) ||
                msg.contains("inappropriate for some users", ignoreCase = true) ||
                msg.contains("age-restricted", ignoreCase = true) ||
                msg.contains("age restricted", ignoreCase = true) ||
                msg.contains("age gate", ignoreCase = true)
            if (isAgeGate) return false
            if (msg.contains("RATE_LIMIT", ignoreCase = true) ||
                msg.contains("reCaptcha", ignoreCase = true) ||
                msg.contains("429", ignoreCase = true) ||
                msg.contains("too many requests", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("confirm you're not", ignoreCase = true) ||
                msg.contains("confirm you are not", ignoreCase = true) ||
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
        "Lagu sementara tidak tersedia. Coba lagi nanti."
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
    private val alternateVideoIdCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 64
    }
    private val lyricsTranslationCache = object : LinkedHashMap<String, CacheEntry<List<String>>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<List<String>>>?): Boolean = size > 20
    }
    private val artistProfileCache = object : LinkedHashMap<String, CacheEntry<ArtistProfile>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<ArtistProfile>>?): Boolean = size > 20
    }
    private val artistResolveCache = object : LinkedHashMap<String, CacheEntry<ArtistSummary>>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<ArtistSummary>>?): Boolean = size > 40
    }
    private val relatedTracksCache = object : LinkedHashMap<String, CacheEntry<List<TrackEntity>>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<List<TrackEntity>>>?): Boolean = size > 24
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
        val norm = region.uppercase(java.util.Locale.ROOT)
        val country = if (norm == "GLOBAL") "US" else norm

        // Official YouTube Music Top 100 chart playlists return 100 ranked tracks so Top 50 stays complete.
        val chartBrowseCandidates = when (norm) {
            "GLOBAL" -> listOf("VLPL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i")
            "US" -> listOf("VLPL4fGSI1pDJn69On1f-8NAvX_CYlx7QyZc")
            else -> listOf("VLPL4fGSI1pDJn5QPpj0R4vVgRWk8sSq549G", "VLPL4fGSI1pDJn4lW6MJA2q37CfnraqAizqE")
        }

        val collected = LinkedHashMap<String, TrackEntity>()
        fun appendUnique(items: List<TrackEntity>) {
            for (tr in items) {
                if (collected.size >= 50) break
                collected.putIfAbsent(tr.externalId, tr)
            }
        }

        for (browseId in chartBrowseCandidates) {
            if (collected.size >= 50 || isTemporarilyRateLimited()) break
            val plTracks = runCatching {
                fetchInnerTubeBrowseTracks(browseId = browseId, countryCode = country, maxItems = 120)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
            appendUnique(plTracks)
        }

        if (collected.size < 50 && !isTemporarilyRateLimited()) {
            val chartBrowse = runCatching {
                fetchInnerTubeBrowseTracks(browseId = "FEmusic_charts", countryCode = country, maxItems = 120)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
            appendUnique(chartBrowse)
        }

        if (collected.size >= 50 || isTemporarilyRateLimited()) {
            return@withContext collected.values.toList().take(50)
        }

        val homeTracks = runCatching {
            fetchInnerTubeBrowseTracks(browseId = "FEmusic_home", countryCode = country, maxItems = 100)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
        appendUnique(homeTracks)

        if (collected.size >= 50 || isTemporarilyRateLimited()) {
            return@withContext collected.values.toList().take(50)
        }

        val fallbackQuery = if (norm == "ID") "lagu populer indonesia terbaru" else "top hits global 50"
        val searchFallback = runCatching {
            search(fallbackQuery, SearchFilterMode.SONGS, region).tracks
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
        appendUnique(searchFallback)

        if (collected.size >= 50 || isTemporarilyRateLimited()) {
            return@withContext collected.values.toList().take(50)
        }

        val kioskTracks = runCatching {
            val kioskList = ServiceList.YouTube.kioskList
            val extractor = kioskList.getExtractorById("trending_music", null)
            extractor.fetchPage()
            extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
                .filter { it.duration in 30..900 }
                .map { it.toTrackEntity() }
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
        }.getOrDefault(emptyList())
        appendUnique(kioskTracks)

        collected.values.toList().take(50)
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

        // Prefer music-focused InnerTube suggestions (includes exact artist/song entities)
        val innerSuggestions = runCatching {
            fetchInnerTubeSuggestions(trimmed, country)
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
        }.getOrDefault(emptyList())

        val result = if (innerSuggestions.isNotEmpty()) {
            innerSuggestions
        } else if (!isTemporarilyRateLimited()) {
            ensureInitialized(region)
            runCatching {
                ServiceList.YouTube.suggestionExtractor
                    .suggestionList(trimmed)
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .take(6)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        if (result.isNotEmpty()) {
            putCached(suggestionsCache, cacheKey, result, SEARCH_CACHE_TTL_MS)
        }
        result
    }

    private fun fetchInnerTubeSuggestions(query: String, countryCode: String): List<String> {
        val payload = buildWebRemixContext(countryCode).apply {
            put("input", query)
        }
        val json = postInnerTube("music/get_search_suggestions", payload) ?: return emptyList()
        val sections = json.optJSONArray("contents") ?: return emptyList()
        val out = LinkedHashMap<String, String>()
        for (i in 0 until sections.length()) {
            val items = sections.optJSONObject(i)
                ?.optJSONObject("searchSuggestionsSectionRenderer")
                ?.optJSONArray("contents") ?: continue
            for (j in 0 until items.length()) {
                val entry = items.optJSONObject(j) ?: continue
                entry.optJSONObject("searchSuggestionRenderer")?.let { sr ->
                    val text = extractRunsText(sr.optJSONObject("suggestion")).trim()
                    if (text.isNotBlank()) out.putIfAbsent(text.lowercase(), text)
                }
                entry.optJSONObject("musicResponsiveListItemRenderer")?.let { mr ->
                    val cols = mr.optJSONArray("flexColumns")
                    val text = extractRunsText(
                        cols?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                    ).trim()
                    if (text.isNotBlank()) out.putIfAbsent(text.lowercase(), text)
                }
                if (out.size >= 6) break
            }
            if (out.size >= 6) break
        }
        return out.values.toList().take(6)
    }

    internal fun rankSearchBundle(
        query: String,
        bundle: SearchBundle,
        filter: SearchFilterMode,
        musicVideoTypes: Map<String, String> = emptyMap()
    ): SearchBundle {
        val qNorm = normalizeSearchToken(query)
        if (qNorm.isBlank()) return bundle
        val scoredArtists = bundle.artists.map { artist ->
            artist to scoreQueryMatch(qNorm, artist.name)
        }
        val scoredTracks = bundle.tracks.map { track ->
            val titleScore = scoreQueryMatch(qNorm, track.title)
            val artistScore = scoreQueryMatch(qNorm, track.artist)
            track to (titleScore to artistScore)
        }
        val bestArtistScore = scoredArtists.maxOfOrNull { it.second } ?: 0
        val bestTitleScore = scoredTracks.maxOfOrNull { it.second.first } ?: 0
        val artistIntent = filter == SearchFilterMode.ARTISTS ||
            (bestArtistScore >= 65 && bestArtistScore >= bestTitleScore - 5)

        val rankedArtists = if (filter == SearchFilterMode.SONGS) {
            when {
                artistIntent -> scoredArtists
                    .filter { it.second >= 45 }
                    .sortedWith(compareByDescending<Pair<ArtistSummary, Int>> { it.second }.thenByDescending { it.first.subscriberCount })
                    .map { it.first }
                else -> scoredArtists
                    .filter { it.second >= 65 }
                    .sortedWith(compareByDescending<Pair<ArtistSummary, Int>> { it.second }.thenByDescending { it.first.subscriberCount })
                    .map { it.first }
            }
        } else {
            scoredArtists
                .sortedWith(compareByDescending<Pair<ArtistSummary, Int>> { it.second }.thenByDescending { it.first.subscriberCount })
                .map { it.first }
        }

        val rankedTracks = if (filter == SearchFilterMode.SONGS) {
            scoredTracks.sortedByDescending { (track, pair) ->
                val (tScore, aScore) = pair
                val baseScore = if (artistIntent) aScore * 2 + tScore else tScore * 2 + aScore
                baseScore + audioTypeRankBonus(musicVideoTypes[track.externalId])
            }.map { it.first }
        } else {
            bundle.tracks
        }

        return bundle.copy(tracks = rankedTracks, artists = rankedArtists)
    }

    private fun audioTypeRankBonus(videoType: String?): Int = when (videoType) {
        "MUSIC_VIDEO_TYPE_ATV" -> 12
        "MUSIC_VIDEO_TYPE_OMV" -> -10
        else -> 0
    }

    internal fun isArtistIntentQuery(
        query: String,
        artists: List<ArtistSummary>,
        tracks: List<TrackEntity>
    ): Boolean {
        val qNorm = normalizeSearchToken(query)
        if (qNorm.isBlank() || artists.isEmpty()) return false
        val bestArtist = artists.maxOfOrNull { scoreQueryMatch(qNorm, it.name) } ?: 0
        val bestTitle = tracks.maxOfOrNull { scoreQueryMatch(qNorm, it.title) } ?: 0
        return bestArtist >= 65 && bestArtist >= bestTitle - 5
    }

    private fun normalizeSearchToken(raw: String): String =
        raw.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun scoreQueryMatch(qNorm: String, candidateRaw: String): Int {
        val cNorm = normalizeSearchToken(candidateRaw)
        if (qNorm.isBlank() || cNorm.isBlank()) return 0
        if (cNorm == qNorm) return 100
        if (cNorm.startsWith("$qNorm ")) return 86
        if (cNorm.startsWith(qNorm)) return 82
        val qTokens = qNorm.split(" ").filter { it.isNotBlank() }
        val cTokens = cNorm.split(" ").filter { it.isNotBlank() }.toSet()
        if ((" $cNorm ").contains(" $qNorm ")) return 70
        if (cNorm.contains(qNorm)) return 56
        if (qTokens.isNotEmpty()) {
            val matched = qTokens.count { qt -> cTokens.any { ct -> ct == qt || (qt.length >= 3 && ct.startsWith(qt)) } }
            if (matched == qTokens.size) return 60
            if (matched > 0) return (matched * 38) / qTokens.size
        }
        return 0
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
        var seedInner: SearchBundle? = null
        var seedInnerVideoTypes: Map<String, String> = emptyMap()
        if (filter == SearchFilterMode.SONGS || filter == SearchFilterMode.ARTISTS) {
            val innerVideoTypes = HashMap<String, String>()
            val innerResult = runCatching {
                fetchInnerTubeSearch(trimmed, filter, country, outVideoTypes = innerVideoTypes)
            }.onFailure {
                if (isRateLimitOrLoginError(it)) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
            }.getOrNull()
            if (isTemporarilyRateLimited()) throw rateLimitException()
            if (innerResult != null && (
                    (filter == SearchFilterMode.SONGS && innerResult.tracks.size >= 18) ||
                    (filter == SearchFilterMode.ARTISTS && innerResult.artists.isNotEmpty())
                )
            ) {
                val rankedInner = rankSearchBundle(trimmed, innerResult, filter, innerVideoTypes)
                putCached(searchCache, cacheKey, rankedInner, SEARCH_CACHE_TTL_MS)
                return@withContext rankedInner
            }
            seedInner = innerResult
            seedInnerVideoTypes = innerVideoTypes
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
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (filter == SearchFilterMode.SONGS) {
                    val fbTypes = HashMap<String, String>()
                    val existingInner = runCatching {
                        fetchInnerTubeSearch(trimmed, filter, country, outVideoTypes = fbTypes)
                    }.getOrNull()
                    if (existingInner != null && (existingInner.tracks.isNotEmpty() || existingInner.artists.isNotEmpty())) {
                        val rankedFallback = rankSearchBundle(trimmed, existingInner, filter, fbTypes)
                        putCached(searchCache, cacheKey, rankedFallback, SEARCH_CACHE_TTL_MS)
                        return@coroutineScope rankedFallback
                    }
                }
                if (isRateLimitOrLoginError(t)) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
                throw t
            }
            val extraArtists = artistDef?.await().orEmpty()
            val mergedArtists = ((seedInner?.artists.orEmpty()) + base.artists + extraArtists)
                .distinctBy { it.id }
                .distinctBy { it.name.lowercase() }
            val mergedTracks = ((seedInner?.tracks.orEmpty()) + base.tracks)
                .distinctBy { it.externalId }
            val mergedAlbums = ((seedInner?.albums.orEmpty()) + base.albums)
                .distinctBy { it.id }
            base.copy(
                tracks = mergedTracks,
                albums = mergedAlbums,
                artists = mergedArtists
            )
        }
        val rankedFinal = rankSearchBundle(trimmed, bundle, filter, seedInnerVideoTypes)
        if (rankedFinal.tracks.isNotEmpty() || rankedFinal.albums.isNotEmpty() || rankedFinal.artists.isNotEmpty()) {
            putCached(searchCache, cacheKey, rankedFinal, SEARCH_CACHE_TTL_MS)
        }
        rankedFinal
    }

    internal fun extractInnerTubeBrowseIdFromUrl(url: String): String? {
        val browseMatch = Regex("""music\.youtube\.com/browse/([A-Za-z0-9_-]+)""").find(url)
        if (browseMatch != null) return browseMatch.groupValues[1]
        val listMatch = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)
        if (listMatch != null) {
            val listId = listMatch.groupValues[1]
            return if (listId.startsWith("VL") || listId.startsWith("MPREb_")) listId else "VL$listId"
        }
        return null
    }

    internal fun isLikelyArtistChannel(pageType: String, browseId: String, subtitle: String): Boolean {
        if (browseId.isBlank()) return false
        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") return false
        val sub = subtitle.trim()
        if (sub.startsWith("Profile", ignoreCase = true) || sub.startsWith("Profil", ignoreCase = true)) return false
        if (pageType == "MUSIC_PAGE_TYPE_ARTIST") return true
        if (sub.contains("@")) return false
        return browseId.startsWith("UC") && (
            sub.startsWith("Artist", ignoreCase = true) ||
                sub.startsWith("Artis", ignoreCase = true)
            )
    }

    internal fun collectSearchItemsForTest(
        json: JSONObject,
        filter: SearchFilterMode,
        nowMs: Long = 0L
    ): SearchBundle {
        val tracks = mutableListOf<TrackEntity>()
        val artists = mutableListOf<ArtistSummary>()
        collectSearchItemsRecursively(json, filter, tracks, artists, nowMs)
        return SearchBundle(
            tracks = tracks.distinctBy { it.externalId },
            artists = artists.distinctBy { it.name.lowercase() }
        )
    }

    internal data class TranslationSegment(
        val lineIndex: Int,
        val text: String
    )

    internal fun buildTranslationChunks(
        lines: List<String>,
        maxEncodedChars: Int = MAX_TRANSLATION_QUERY_CHARS
    ): List<List<TranslationSegment>> {
        val segments = mutableListOf<TranslationSegment>()
        for (idx in lines.indices) {
            val trimmed = lines[idx].trim()
            if (trimmed.isEmpty()) continue
            for (part in splitOversizedTranslationLine(trimmed, maxEncodedChars)) {
                segments.add(TranslationSegment(idx, part))
            }
        }
        if (segments.isEmpty()) return emptyList()
        val chunks = mutableListOf<List<TranslationSegment>>()
        var current = mutableListOf<TranslationSegment>()
        var currentEncodedLen = 0
        for (seg in segments) {
            val segEncodedLen = encodedQueryLength(seg.text)
            val sepLen = if (current.isEmpty()) 0 else ENCODED_NEWLINE_LEN
            if (current.isNotEmpty() && currentEncodedLen + sepLen + segEncodedLen > maxEncodedChars) {
                chunks.add(current)
                current = mutableListOf()
                currentEncodedLen = 0
            }
            val addedSep = if (current.isEmpty()) 0 else ENCODED_NEWLINE_LEN
            current.add(seg)
            currentEncodedLen += addedSep + segEncodedLen
        }
        if (current.isNotEmpty()) chunks.add(current)
        return chunks
    }

    internal fun splitOversizedTranslationLine(
        text: String,
        maxEncodedChars: Int = MAX_TRANSLATION_QUERY_CHARS
    ): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (encodedQueryLength(trimmed) <= maxEncodedChars) return listOf(trimmed)

        val parts = mutableListOf<String>()
        val buf = StringBuilder()
        var bufEncodedLen = 0

        fun flush() {
            if (buf.isNotEmpty()) {
                parts.add(buf.toString())
                buf.setLength(0)
                bufEncodedLen = 0
            }
        }

        val words = trimmed.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        for (word in words) {
            val wordEncodedLen = encodedQueryLength(word)
            if (wordEncodedLen <= maxEncodedChars) {
                val sepLen = if (buf.isEmpty()) 0 else 1
                if (buf.isNotEmpty() && bufEncodedLen + sepLen + wordEncodedLen > maxEncodedChars) {
                    flush()
                }
                if (buf.isNotEmpty()) {
                    buf.append(' ')
                    bufEncodedLen += 1
                }
                buf.append(word)
                bufEncodedLen += wordEncodedLen
            } else {
                flush()
                var i = 0
                while (i < word.length) {
                    val cp = word.codePointAt(i)
                    val charCount = Character.charCount(cp)
                    val ch = word.substring(i, i + charCount)
                    val chEncodedLen = encodedQueryLength(ch)
                    if (buf.isNotEmpty() && bufEncodedLen + chEncodedLen > maxEncodedChars) {
                        flush()
                    }
                    buf.append(ch)
                    bufEncodedLen += chEncodedLen
                    i += charCount
                }
                flush()
            }
        }
        flush()
        return parts
    }

    private fun encodedQueryLength(text: String): Int =
        URLEncoder.encode(text, StandardCharsets.UTF_8.name()).length

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        val hex = "0123456789abcdef"
        val chars = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    private fun readBoundedBodyString(body: ResponseBody?, maxBytes: Int): String {
        if (body == null) return ""
        val declaredLen = body.contentLength()
        if (declaredLen > maxBytes.toLong()) {
            throw IllegalStateException("Respons terlalu besar (>$maxBytes byte)")
        }
        val charset = body.contentType()?.charset(StandardCharsets.UTF_8) ?: StandardCharsets.UTF_8
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val maxRead = minOf(buf.size, maxBytes - total + 1)
                val read = input.read(buf, 0, maxRead)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Respons terlalu besar (>$maxBytes byte)")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toString(charset.name())
    }

    suspend fun translateLyricsToIndonesian(
        trackId: String,
        lines: List<String>
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext Result.success(emptyList())
        val cacheKey = "$trackId|${lines.size}|${sha256Hex(lines.joinToString("\u0000"))}"
        getCached(lyricsTranslationCache, cacheKey)?.let { return@withContext Result.success(it) }

        val partsByLine = List(lines.size) { mutableListOf<String>() }
        val chunks = buildTranslationChunks(lines, MAX_TRANSLATION_QUERY_CHARS)
        if (chunks.isEmpty()) return@withContext Result.success(List(lines.size) { "" })

        var lastError: Throwable? = null
        for (chunk in chunks) {
            currentCoroutineContext().ensureActive()
            val resolved = translateSegmentChunk(chunk)
            if (resolved.isFailure) {
                lastError = resolved.exceptionOrNull()
                if (lastError is kotlinx.coroutines.CancellationException) throw lastError
                return@withContext Result.failure(
                    lastError ?: IllegalStateException("Tidak dapat menerjemahkan lirik saat ini.")
                )
            }
            val translatedLines = resolved.getOrThrow()
            chunk.forEachIndexed { pos, seg ->
                partsByLine[seg.lineIndex].add(translatedLines[pos].trim())
            }
        }
        currentCoroutineContext().ensureActive()
        val out = partsByLine.map { parts ->
            val nonBlank = parts.filter { it.isNotBlank() }
            if (nonBlank.size <= 1) {
                nonBlank.firstOrNull().orEmpty().trim()
            } else {
                buildString {
                    nonBlank.forEachIndexed { idx, piece ->
                        if (idx > 0) {
                            val prev = nonBlank[idx - 1].lastOrNull()
                            val cur = piece.firstOrNull()
                            val bothAsciiWord = prev != null && cur != null && prev.code < 128 && cur.code < 128 &&
                                (prev.isLetterOrDigit() || prev in ".,!?;:") && cur.isLetterOrDigit()
                            if (bothAsciiWord) append(' ')
                        }
                        append(piece)
                    }
                }.trim()
            }
        }
        putCached(lyricsTranslationCache, cacheKey, out, LYRICS_TRANSLATION_CACHE_TTL_MS)
        Result.success(out)
    }

    private suspend fun translateSegmentChunk(chunk: List<TranslationSegment>, depth: Int = 0): Result<List<String>> {
        if (chunk.isEmpty()) return Result.success(emptyList())
        val joined = chunk.joinToString("\n") { it.text }
        val primary = requestGoogleTranslateGtx(joined)
        if (primary.isSuccess) {
            val split = primary.getOrThrow().split("\n")
            if (split.size == chunk.size) return Result.success(split)
        } else if (primary.exceptionOrNull() is kotlinx.coroutines.CancellationException) {
            return Result.failure(primary.exceptionOrNull()!!)
        }

        val fallback = requestMyMemoryTranslation(joined, langPair = "Autodetect|id")
            .recoverCatching { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                val msg = err.message.orEmpty()
                if (msg.contains("AUTO", ignoreCase = true) || msg.contains("DISTINCT", ignoreCase = true)) {
                    requestMyMemoryTranslation(joined, langPair = "en|id").getOrThrow()
                } else {
                    throw err
                }
            }
        if (fallback.isSuccess) {
            val split = fallback.getOrThrow().split("\n")
            if (split.size == chunk.size) return Result.success(split)
        } else if (fallback.exceptionOrNull() is kotlinx.coroutines.CancellationException) {
            return Result.failure(fallback.exceptionOrNull()!!)
        }

        // If a multi-line batch came back with merged/extra newlines, bisect safely (max 4 levels) instead of spamming 40 single-line calls.
        if (chunk.size > 1 && depth < 4) {
            val mid = chunk.size / 2
            val left = translateSegmentChunk(chunk.subList(0, mid), depth + 1)
                .getOrElse { return Result.failure(it) }
            val right = translateSegmentChunk(chunk.subList(mid, chunk.size), depth + 1)
                .getOrElse { return Result.failure(it) }
            return Result.success(left + right)
        }

        val rawBest = primary.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
            ?: fallback.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
        if (rawBest != null) {
            val collapsed = rawBest.replace(Regex("""\s*\n+\s*"""), " ").trim()
            return Result.success(List(chunk.size) { idx -> if (idx == 0) collapsed else "" })
        }
        val err = fallback.exceptionOrNull() ?: primary.exceptionOrNull()
            ?: IllegalStateException("Tidak dapat menerjemahkan lirik saat ini.")
        return Result.failure(err)
    }

    private suspend fun requestGoogleTranslateGtx(text: String): Result<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success("")
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=id&dt=t&q=$encoded")
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()
        val call = okHttpClient.newCall(req)
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (cont.isActive) cont.resumeWith(Result.success(Result.failure(e)))
                }

                override fun onResponse(call: okhttp3.Call, resp: okhttp3.Response) {
                    val outcome = runCatching {
                        resp.use {
                            if (!it.isSuccessful) {
                                throw IllegalStateException("Terjemahan gagal (HTTP ${it.code})")
                            }
                            val body = readBoundedBodyString(it.body, MAX_TRANSLATION_BODY_BYTES)
                            val root = JSONArray(body)
                            val sentences = root.optJSONArray(0)
                                ?: throw IllegalStateException("Format terjemahan tidak dikenali")
                            val sb = StringBuilder()
                            for (i in 0 until sentences.length()) {
                                val seg = sentences.optJSONArray(i)?.optString(0).orEmpty()
                                sb.append(seg)
                            }
                            val translated = sb.toString()
                            if (translated.isBlank()) {
                                throw IllegalStateException("Hasil terjemahan kosong")
                            }
                            translated
                        }
                    }
                    if (cont.isActive) cont.resumeWith(Result.success(outcome))
                }
            })
        }
    }

    private suspend fun requestMyMemoryTranslation(
        text: String,
        langPair: String = "Autodetect|id"
    ): Result<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success("")
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val pairEncoded = URLEncoder.encode(langPair, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://api.mymemory.translated.net/get?q=$encoded&langpair=$pairEncoded")
            .header("User-Agent", "Spofy/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        val call = okHttpClient.newCall(req)
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (cont.isActive) cont.resumeWith(Result.success(Result.failure(e)))
                }

                override fun onResponse(call: okhttp3.Call, resp: okhttp3.Response) {
                    val outcome = runCatching {
                        resp.use {
                            if (!it.isSuccessful) {
                                throw IllegalStateException("Terjemahan gagal (HTTP ${it.code})")
                            }
                            val body = readBoundedBodyString(it.body, MAX_TRANSLATION_BODY_BYTES)
                            val json = JSONObject(body)
                            val status = json.optInt("responseStatus", 200)
                            if (status != 200) {
                                val details = json.optString("responseDetails", "Batas terjemahan tercapai")
                                throw IllegalStateException(details.ifBlank { "Batas terjemahan tercapai" })
                            }
                            val translated = json.optJSONObject("responseData")
                                ?.optString("translatedText")
                                .orEmpty()
                            if (translated.isBlank()) {
                                throw IllegalStateException("Hasil terjemahan kosong")
                            }
                            translated
                        }
                    }
                    if (cont.isActive) cont.resumeWith(Result.success(outcome))
                }
            })
        }
    }

    suspend fun fetchAlbumOrPlaylistTracks(url: String, region: String = "ID"): List<TrackEntity> =
        withContext(Dispatchers.IO) {
            if (isTemporarilyRateLimited()) throw rateLimitException()
            val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
            val browseId = extractInnerTubeBrowseIdFromUrl(url)
            if (browseId != null) {
                val browseTracks = runCatching {
                    fetchInnerTubeAlbumTracks(browseId, country)
                }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
                if (browseTracks.isNotEmpty()) return@withContext browseTracks
            }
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

    private fun fetchInnerTubeAlbumTracks(browseId: String, countryCode: String): List<TrackEntity> {
        val payload = buildWebRemixContext(countryCode).apply {
            put("browseId", browseId)
        }
        val json = postInnerTube("browse", payload) ?: return emptyList()
        val twoCol = json.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
        val twoColHeader = twoCol
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveHeaderRenderer")
        val header = json.optJSONObject("header")
        val headerObj = twoColHeader
            ?: header?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: header?.optJSONObject("musicDetailHeaderRenderer")
            ?: header?.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
                ?.optJSONObject("header")
                ?.optJSONObject("musicDetailHeaderRenderer")
        val albumTitle = extractRunsText(headerObj?.optJSONObject("title")).orEmpty()
        val albumArtist = extractArtistFromTextObject(headerObj?.optJSONObject("straplineTextOne"))
            .ifBlank { extractRunsText(headerObj?.optJSONObject("straplineTextOne")).trim() }
            .ifBlank { extractArtistFromTextObject(headerObj?.optJSONObject("subtitle")) }
        val albumArt = upgradeArtworkUrl(
            extractLastThumbnail(
                headerObj?.optJSONObject("thumbnail")
                    ?.optJSONObject("croppedSquareThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?: headerObj?.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
            )
        )
        val collected = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        val secondarySections = twoCol
            ?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        if (secondarySections != null) {
            for (i in 0 until secondarySections.length()) {
                val secObj = secondarySections.optJSONObject(i)
                val shelf = secObj?.optJSONObject("musicShelfRenderer")
                    ?: secObj?.optJSONObject("musicPlaylistShelfRenderer")
                    ?: continue
                val items = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val row = items.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveItem(row, now, inheritedArtist = albumArtist)?.let { collected.add(it) }
                }
            }
        }
        if (collected.isEmpty()) {
            collectTracksRecursively(json, collected, now)
        }
        return collected.distinctBy { it.externalId }.map { t ->
            t.copy(
                artist = if (albumArtist.isNotBlank() && (t.artist.isBlank() || t.artist == "Unknown Artist")) {
                    albumArtist
                } else t.artist,
                album = t.album.ifBlank { albumTitle },
                artworkUri = t.artworkUri ?: albumArt
            )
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

    suspend fun resolveArtistForTrack(
        trackId: String?,
        trackTitle: String?,
        artistName: String,
        region: String = "ID"
    ): ArtistSummary? = withContext(Dispatchers.IO) {
        val primaryName = artistName.trim()
        if (primaryName.isBlank()) return@withContext null
        if (isTemporarilyRateLimited()) return@withContext null
        ensureInitialized(region)
        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
        val videoId = trackId?.trim()?.takeIf { YT_VIDEO_ID_REGEX.matches(it) }
        val resolveCacheKey = "${region.uppercase()}|${videoId.orEmpty()}|${primaryName.lowercase()}"
        getCached(artistResolveCache, resolveCacheKey)?.let { return@withContext it }

        if (videoId != null) {
            val fromNext = runCatching {
                val nextPayload = buildWebRemixContext(country).apply {
                    put("videoId", videoId)
                    put("isAudioOnly", true)
                }
                val nextJson = postInnerTube("next", nextPayload)
                if (nextJson != null) extractArtistFromNextJson(nextJson, primaryName) else null
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
            }.getOrNull()
            if (fromNext != null) {
                putCached(artistResolveCache, resolveCacheKey, fromNext, 10 * 60_000L)
                return@withContext fromNext
            }
        }

        val cleanTitle = trackTitle?.trim().orEmpty()
        if (cleanTitle.isNotBlank() && !isTemporarilyRateLimited()) {
            val fromSongSearch = runCatching {
                val payload = buildWebRemixContext(country).apply {
                    put("query", "$cleanTitle $primaryName")
                    put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==")
                }
                val json = postInnerTube("search", payload)
                if (json != null) {
                    extractArtistFromSongSearchJson(json, videoId, cleanTitle, primaryName)
                } else null
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
            }.getOrNull()
            if (fromSongSearch != null) {
                putCached(artistResolveCache, resolveCacheKey, fromSongSearch, 10 * 60_000L)
                return@withContext fromSongSearch
            }
        }

        if (isTemporarilyRateLimited()) return@withContext null
        val candidates = runCatching {
            search(primaryName, SearchFilterMode.ARTISTS, region).artists
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
        }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return@withContext null

        candidates
            .sortedWith(
                compareByDescending<ArtistSummary> { it.name == primaryName }
                    .thenByDescending { it.name.equals(primaryName, ignoreCase = true) }
                    .thenByDescending { it.subscriberCount }
            )
            .firstOrNull()
            ?.also { putCached(artistResolveCache, resolveCacheKey, it, 10 * 60_000L) }
    }

    private fun extractArtistFromNextJson(nextJson: JSONObject, targetArtist: String): ArtistSummary? {
        val contents = nextJson
            .optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicQueueRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("playlistPanelRenderer")
            ?.optJSONArray("contents") ?: return null
        val firstPanel = contents.optJSONObject(0)?.optJSONObject("playlistPanelVideoRenderer")
            ?: return null
        val runs = firstPanel.optJSONObject("longBylineText")?.optJSONArray("runs")
            ?: firstPanel.optJSONObject("shortBylineText")?.optJSONArray("runs")
            ?: return null
        return pickArtistRun(runs, targetArtist)
    }

    private fun extractArtistFromSongSearchJson(
        searchJson: JSONObject,
        targetVideoId: String?,
        targetTitle: String,
        targetArtist: String
    ): ArtistSummary? {
        val items = ArrayList<JSONObject>()
        collectResponsiveItems(searchJson, items, 0)
        var bestFallback: ArtistSummary? = null
        for (renderer in items) {
            val vid = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
            val flexCols = renderer.optJSONArray("flexColumns") ?: continue
            val rowTitle = extractRunsText(
                flexCols.optJSONObject(0)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")
            )
            val bylineRuns = flexCols.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs") ?: continue
            val picked = pickArtistRun(bylineRuns, targetArtist) ?: continue
            if (!targetVideoId.isNullOrBlank() && vid == targetVideoId) return picked
            if (bestFallback == null &&
                rowTitle.equals(targetTitle, ignoreCase = true) &&
                picked.name.equals(targetArtist, ignoreCase = true)
            ) {
                bestFallback = picked
            }
        }
        return bestFallback
    }

    private fun collectResponsiveItems(node: Any?, out: MutableList<JSONObject>, depth: Int) {
        if (depth > MAX_JSON_DEPTH || node == null || out.size >= 15) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let {
                    out.add(it)
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectResponsiveItems(node.opt(keys.next()), out, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectResponsiveItems(node.opt(i), out, depth + 1)
                }
            }
        }
    }

    private fun pickArtistRun(runs: JSONArray, targetArtist: String): ArtistSummary? {
        var exactCase: ArtistSummary? = null
        var exactFold: ArtistSummary? = null
        var firstChannel: ArtistSummary? = null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val name = run.optString("text", "").trim()
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val browseId = browse.optString("browseId", "").trim()
            if (!browseId.startsWith("UC") || name.isBlank()) continue
            val url = "https://www.youtube.com/channel/$browseId"
            val summary = ArtistSummary(
                id = url,
                name = name,
                url = url,
                artworkUri = null,
                subscriberCount = 0L
            )
            if (firstChannel == null) firstChannel = summary
            if (exactCase == null && name == targetArtist) exactCase = summary
            if (exactFold == null && name.equals(targetArtist, ignoreCase = true)) exactFold = summary
        }
        return exactCase ?: exactFold ?: firstChannel
    }

    suspend fun fetchArtistProfile(
        channelUrl: String,
        artistName: String,
        region: String = "ID",
        onPartialProfile: ((ArtistProfile) -> Unit)? = null
    ): ArtistProfile = withContext(Dispatchers.IO) {
        val profileCacheKey = "${region.uppercase()}|${channelUrl.trim()}|${artistName.trim().lowercase()}"
        getCached(artistProfileCache, profileCacheKey)?.let { return@withContext it }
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

        val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
        val channelId = Regex("""/channel/(UC[A-Za-z0-9_-]+)""").find(normalizedUrl)?.groupValues?.get(1)
        if (!channelId.isNullOrBlank() && !isTemporarilyRateLimited()) {
            val ytMusicProfile = runCatching {
                fetchInnerTubeArtistProfile(channelId, artistName, country, onPartialProfile)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
            }.getOrNull()
            if (ytMusicProfile != null) {
                if (ytMusicProfile.name.isNotBlank()) resolvedName = ytMusicProfile.name
                if (!ytMusicProfile.artworkUri.isNullOrBlank()) artworkUri = ytMusicProfile.artworkUri
                if (ytMusicProfile.subscriberCount > 0L) subscriberCount = ytMusicProfile.subscriberCount
                if (ytMusicProfile.description.isNotBlank()) description = ytMusicProfile.description
                tracks.addAll(ytMusicProfile.popularTracks)
                releases.addAll(ytMusicProfile.releases)
                featured.addAll(ytMusicProfile.featuredPlaylists)
            }
        }

        // Only pay the slow NewPipe ChannelInfo scrape penalty when InnerTube returned too few tracks
        if (tracks.size < 4 && normalizedUrl.contains("/channel/") && !isTemporarilyRateLimited()) {
            runCatching {
                val channel = ChannelInfo.getInfo(ServiceList.YouTube, normalizedUrl)
                val rawChannelName = channel.name.orEmpty().trim()
                if (rawChannelName.isNotBlank() && resolvedName == artistName) {
                    resolvedName = rawChannelName
                        .replace(TOPIC_SUFFIX_REGEX, "")
                        .trim()
                        .ifBlank { artistName }
                }
                if (artworkUri.isNullOrBlank()) {
                    artworkUri = upgradeArtworkUrl(
                        channel.avatars.lastOrNull()?.url ?: channel.banners.lastOrNull()?.url
                    )
                }
                if (subscriberCount <= 0L) {
                    subscriberCount = channel.subscriberCount.coerceAtLeast(0L)
                }
                if (description.isBlank()) {
                    description = stripBioSourceAttribution(
                        channel.description.orEmpty()
                            .take(MAX_BIO_LENGTH * 2)
                            .replace(HORIZONTAL_WHITESPACE_REGEX, " ")
                            .trim()
                    ).take(2200)
                }

                if (tracks.size < 6 || releases.isEmpty()) {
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
                                    val subtitleGuess = item.uploaderName.orEmpty().ifBlank { resolvedName }
                                    val summary = AlbumSummary(
                                        id = item.url,
                                        title = title,
                                        artist = subtitleGuess,
                                        url = item.url,
                                        artworkUri = upgradeArtworkUrl(item.thumbnails.lastOrNull()?.url),
                                        trackCount = item.streamCount,
                                        category = classifyReleaseCategory(title, subtitleGuess, isPlaylistLike = false),
                                        year = extractYearFromText("$title $subtitleGuess")
                                    )
                                    val lower = title.lowercase()
                                    if (lower.contains("this is") || lower.contains("radio") ||
                                        lower.contains("mix") || lower.contains("playlist") ||
                                        !summary.artist.equals(resolvedName, ignoreCase = true)
                                    ) {
                                        featured.add(summary.copy(category = "FEATURED"))
                                    } else {
                                        releases.add(summary)
                                    }
                                }
                            }
                        }
                        if (tracks.size >= 15 && releases.size >= 6) break
                    }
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
                    featured.add(alb.copy(category = "FEATURED"))
                } else {
                    releases.add(
                        alb.copy(
                            category = classifyReleaseCategory(alb.title, alb.artist, isPlaylistLike = false),
                            year = if (alb.year > 0) alb.year else extractYearFromText("${alb.title} ${alb.artist}")
                        )
                    )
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
        val uniqueReleases = releases
            .distinctBy { it.id }
            .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.category })
        val uniqueFeatured = featured.distinctBy { it.id }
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
        ).also { built ->
            if (built.popularTracks.isNotEmpty() || built.releases.isNotEmpty()) {
                putCached(artistProfileCache, profileCacheKey, built, 5 * 60_000L)
            }
        }
    }

    private suspend fun fetchInnerTubeArtistProfile(
        channelId: String,
        fallbackName: String,
        countryCode: String,
        onPartialProfile: ((ArtistProfile) -> Unit)? = null
    ): ArtistProfile? {
        val payload = buildWebRemixContext(countryCode).apply {
            put("browseId", channelId)
        }
        val json = postInnerTube("browse", payload) ?: return null
        val header = json.optJSONObject("header")?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: json.optJSONObject("header")?.optJSONObject("musicVisualHeaderRenderer")
        val resolvedName = extractRunsText(header?.optJSONObject("title"))
            .replace(TOPIC_SUFFIX_REGEX, "")
            .trim()
            .ifBlank { fallbackName }
        val description = stripBioSourceAttribution(
            extractRunsText(header?.optJSONObject("description"))
                .take(MAX_BIO_LENGTH * 2)
                .replace(HORIZONTAL_WHITESPACE_REGEX, " ")
                .trim()
        ).take(2200)
        val artworkUri = upgradeArtworkUrl(
            extractLastThumbnail(
                header?.optJSONObject("thumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
            ) ?: extractLastThumbnail(
                header?.optJSONObject("foregroundThumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
            )
        )
        val subText = extractRunsText(
            header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("subscriberCountText")
        )
        val subscriberCount = parseCompactCount(subText)

        val popularTracks = mutableListOf<TrackEntity>()
        val releases = mutableListOf<AlbumSummary>()
        val featured = mutableListOf<AlbumSummary>()
        val now = System.currentTimeMillis()

        val sections = json.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")

        val pendingShelfFetches = mutableListOf<Triple<String, String?, String>>()
        if (sections != null) {
            for (i in 0 until sections.length()) {
                val sec = sections.optJSONObject(i) ?: continue
                // Top / Popular songs shelf (ordered by YouTube Music play popularity!)
                sec.optJSONObject("musicShelfRenderer")?.let { shelf ->
                    val title = extractRunsText(shelf.optJSONObject("title")).lowercase()
                    val isSongsShelf = title.isBlank() ||
                        title.contains("song") ||
                        title.contains("lagu") ||
                        title.contains("top")
                    if (isSongsShelf) {
                        val contents = shelf.optJSONArray("contents")
                        if (contents != null) {
                            for (j in 0 until contents.length()) {
                                val row = contents.optJSONObject(j)
                                    ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                                parseResponsiveItem(row, now)?.let { tr ->
                                    val fixed = if (tr.artist.isBlank() || tr.artist == "Unknown Artist") {
                                        tr.copy(artist = resolvedName)
                                    } else tr
                                    popularTracks.add(fixed)
                                }
                            }
                        }
                    }
                }
                // Albums / Singles / Compilations / Featured Playlists carousels
                sec.optJSONObject("musicCarouselShelfRenderer")?.let { carousel ->
                    val hdrObj = carousel.optJSONObject("header")
                        ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    val hdrTitle = extractRunsText(hdrObj?.optJSONObject("title")).lowercase()
                    val skipSection = hdrTitle.contains("video") ||
                        hdrTitle.contains("clip") ||
                        hdrTitle.contains("short") ||
                        hdrTitle.contains("fans might") ||
                        hdrTitle.contains("penggemar") ||
                        hdrTitle.contains("serupa")
                    if (skipSection) return@let

                    val sectionCategory = when {
                        hdrTitle.contains("compil") || hdrTitle.contains("kompil") -> "COMPILATION"
                        hdrTitle.contains("single") || hdrTitle.contains("ep") -> "SINGLE"
                        hdrTitle.contains("album") || hdrTitle.contains("rilis") -> "ALBUM"
                        hdrTitle.contains("playlist") || hdrTitle.contains("featured") || hdrTitle.contains("tampil") -> "FEATURED"
                        else -> "ALBUM"
                    }

                    val previewItems = mutableListOf<AlbumSummary>()
                    val contents = carousel.optJSONArray("contents")
                    if (contents != null) {
                        for (j in 0 until contents.length()) {
                            val twoRow = contents.optJSONObject(j)
                                ?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                            parseArtistReleaseTwoRow(twoRow, sectionCategory, resolvedName)?.let { previewItems.add(it) }
                        }
                    }
                    previewItems.forEach { summary ->
                        if (summary.category == "FEATURED" || summary.id.startsWith("VL")) {
                            featured.add(summary.copy(category = "FEATURED"))
                        } else {
                            releases.add(summary)
                        }
                    }

                    val moreEndpoint = hdrObj?.optJSONObject("moreContentButton")
                        ?.optJSONObject("buttonRenderer")
                        ?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?: hdrObj?.optJSONObject("title")
                            ?.optJSONArray("runs")
                            ?.optJSONObject(0)
                            ?.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                    val moreBrowseId = moreEndpoint?.optString("browseId").orEmpty()
                    val moreParams = moreEndpoint?.optString("params").orEmpty().takeIf { it.isNotBlank() }
                    if (moreBrowseId.isNotBlank()) {
                        pendingShelfFetches.add(Triple(moreBrowseId, moreParams, sectionCategory))
                    }
                }
            }
        }

        if (popularTracks.isEmpty() && releases.isEmpty() && description.isBlank() && artworkUri.isNullOrBlank()) {
            return null
        }

        // Immediately emit first-paint preview after 1 HTTP round-trip (~300-500ms)
        if (onPartialProfile != null && (popularTracks.isNotEmpty() || releases.isNotEmpty())) {
            onPartialProfile(
                ArtistProfile(
                    name = resolvedName,
                    artworkUri = artworkUri,
                    subscriberCount = subscriberCount,
                    description = description,
                    popularTracks = popularTracks.distinctBy { it.externalId }.take(20),
                    releases = releases
                        .distinctBy { it.id }
                        .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.title.lowercase() }),
                    featuredPlaylists = featured.distinctBy { it.id }
                )
            )
        }

        // Fetch full discography shelves in parallel without blocking initial Artist paint
        if (pendingShelfFetches.isNotEmpty() && !isTemporarilyRateLimited()) {
            val shelfResults = coroutineScope {
                pendingShelfFetches.map { (browseId, params, category) ->
                    async(Dispatchers.IO) {
                        val maxPages = if (category == "FEATURED") 2 else 6
                        runCatching {
                            fetchAllArtistShelfReleases(
                                browseId = browseId,
                                params = params,
                                defaultCategory = category,
                                fallbackArtist = resolvedName,
                                countryCode = countryCode,
                                maxPages = maxPages
                            )
                        }.getOrDefault(emptyList())
                    }
                }.map { it.await() }
            }
            shelfResults.forEach { fetched ->
                fetched.forEach { summary ->
                    if (summary.category == "FEATURED" || summary.id.startsWith("VL")) {
                        featured.add(summary.copy(category = "FEATURED"))
                    } else {
                        releases.add(summary)
                    }
                }
            }
        }

        return ArtistProfile(
            name = resolvedName,
            artworkUri = artworkUri,
            subscriberCount = subscriberCount,
            description = description,
            popularTracks = popularTracks.distinctBy { it.externalId }.take(20),
            releases = releases
                .distinctBy { it.id }
                .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.title.lowercase() }),
            featuredPlaylists = featured.distinctBy { it.id }
        )
    }

    private fun parseArtistReleaseTwoRow(
        twoRow: JSONObject,
        sectionCategory: String,
        resolvedName: String
    ): AlbumSummary? {
        val browseId = twoRow.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            .orEmpty()
        if (browseId.isBlank() || browseId.startsWith("UC")) return null
        val itemTitle = extractRunsText(twoRow.optJSONObject("title")).trim()
        if (itemTitle.isBlank()) return null
        val subtitleText = extractRunsText(twoRow.optJSONObject("subtitle")).trim()
        val thumb = upgradeArtworkUrl(
            extractLastThumbnail(
                twoRow.optJSONObject("thumbnailRenderer")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
            )
        )
        val url = when {
            browseId.startsWith("VL") -> "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
            else -> "https://music.youtube.com/browse/$browseId"
        }
        val finalCategory = if (browseId.startsWith("VL")) {
            "FEATURED"
        } else {
            classifyReleaseCategory(itemTitle, subtitleText, fallbackCategory = sectionCategory)
        }
        val cleanSubtitle = if (finalCategory == "FEATURED") {
            subtitleText
                .replace(Regex("""\s*[•·]\s*YouTube\s+Music""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""YouTube\s+Music""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Playlist" }
        } else {
            subtitleText
        }
        val year = extractYearFromText(subtitleText).takeIf { it > 0 } ?: extractYearFromText(itemTitle)
        return AlbumSummary(
            id = browseId,
            title = itemTitle,
            artist = cleanSubtitle.ifBlank { resolvedName },
            url = url,
            artworkUri = thumb,
            trackCount = 0L,
            category = finalCategory,
            year = year
        )
    }

    private fun fetchAllArtistShelfReleases(
        browseId: String,
        params: String?,
        defaultCategory: String,
        fallbackArtist: String,
        countryCode: String,
        maxPages: Int = 4
    ): List<AlbumSummary> {
        val collected = LinkedHashMap<String, AlbumSummary>()
        val seenTokens = HashSet<String>()
        var continuation: String? = null
        var page = 0
        while (page < maxPages && !isTemporarilyRateLimited() && !Thread.currentThread().isInterrupted) {
            val payload = buildWebRemixContext(countryCode).apply {
                if (continuation == null) {
                    put("browseId", browseId)
                    if (!params.isNullOrBlank()) put("params", params)
                } else {
                    put("continuation", continuation)
                }
            }
            val json = postInnerTube("browse", payload) ?: break
            collectTwoRowReleasesRecursively(json, defaultCategory, fallbackArtist, collected)
            val nextToken = findNextContinuationToken(json)
            if (nextToken.isNullOrBlank() || !seenTokens.add(nextToken)) break
            continuation = nextToken
            page++
        }
        return collected.values.toList()
    }

    private fun collectTwoRowReleasesRecursively(
        node: Any?,
        defaultCategory: String,
        fallbackArtist: String,
        out: LinkedHashMap<String, AlbumSummary>,
        depth: Int = 0
    ) {
        if (depth > MAX_JSON_DEPTH || node == null) return
        when (node) {
            is JSONObject -> {
                if (node.has("musicTwoRowItemRenderer")) {
                    parseArtistReleaseTwoRow(
                        node.getJSONObject("musicTwoRowItemRenderer"),
                        defaultCategory,
                        fallbackArtist
                    )?.let { out.putIfAbsent(it.id, it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectTwoRowReleasesRecursively(node.opt(keys.next()), defaultCategory, fallbackArtist, out, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectTwoRowReleasesRecursively(node.opt(i), defaultCategory, fallbackArtist, out, depth + 1)
                }
            }
        }
    }

    private fun findNextContinuationToken(node: Any?, depth: Int = 0): String? {
        if (depth > MAX_JSON_DEPTH || node == null) return null
        when (node) {
            is JSONObject -> {
                node.optJSONObject("nextContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("continuationCommand")?.optString("token")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findNextContinuationToken(node.opt(keys.next()), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findNextContinuationToken(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun classifyReleaseCategory(
        title: String,
        subtitle: String,
        fallbackCategory: String = "ALBUM",
        isPlaylistLike: Boolean = false
    ): String {
        if (isPlaylistLike) return "FEATURED"
        val sub = subtitle.lowercase()
        val t = title.lowercase()
        return when {
            sub.contains("compil") || sub.contains("kompil") -> "COMPILATION"
            sub.contains("single") || sub.contains("ep") -> "SINGLE"
            t.contains("greatest hits") || t.contains("best of") -> "COMPILATION"
            sub.contains("album") -> "ALBUM"
            else -> fallbackCategory
        }
    }

    private fun extractYearFromText(text: String): Int =
        Regex("""\b(19\d{2}|20\d{2})\b""").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    internal fun stripBioSourceAttribution(raw: String): String {
        if (raw.isBlank()) return ""
        val bounded = if (raw.length > MAX_BIO_LENGTH) raw.substring(0, MAX_BIO_LENGTH) else raw
        return bounded
            .replace(BIO_WIKIPEDIA_LINE_REGEX, "")
            .replace(BIO_WIKIPEDIA_CC_REGEX, "")
            .replace(BIO_CC_ATTRIBUTION_REGEX, "")
            .trim()
    }

    internal fun parseCompactCount(raw: String): Long {
        if (raw.isBlank()) return 0L
        // Prefer the count segment after bullet (e.g. "Maroon 5 • 12M subscribers") if present
        val segment = if (raw.contains('•')) {
            raw.substringAfterLast('•').trim().ifBlank { raw }
        } else {
            raw
        }
        val match = COMPACT_COUNT_REGEX.find(segment) ?: return 0L
        val rawNum = match.groupValues[1]
        val unit = match.groupValues[2].lowercase(java.util.Locale.ROOT)
        val numStr = if (THOUSANDS_GROUP_REGEX.matches(rawNum)) {
            rawNum.replace(",", "").replace(".", "")
        } else {
            rawNum.replace(",", ".")
        }
        val num = numStr.toDoubleOrNull() ?: return 0L
        val mult = when (unit) {
            "b", "miliar", "billion" -> 1_000_000_000.0
            "m", "jt", "juta", "million" -> 1_000_000.0
            "k", "rb", "ribu", "thousand" -> 1_000.0
            else -> 1.0
        }
        val scaled = num * mult
        if (!scaled.isFinite()) return 0L
        return scaled.roundToLong().coerceAtLeast(0L)
    }

    internal fun invalidateResolvedStream(videoIdOrUrl: String) {
        synchronized(cacheLock) {
            resolvedStreamCache.remove("$videoIdOrUrl|false")
            resolvedStreamCache.remove("$videoIdOrUrl|true")
            val altId = alternateVideoIdCache.remove(videoIdOrUrl)
            if (altId != null) {
                resolvedStreamCache.remove("$altId|false")
                resolvedStreamCache.remove("$altId|true")
            }
        }
    }

    internal fun putResolvedStreamForTest(key: String, value: ResolvedAudioStream, ttlMs: Long) {
        putCached(resolvedStreamCache, key, value, ttlMs)
    }

    internal fun getResolvedStreamForTest(key: String): ResolvedAudioStream? =
        getCached(resolvedStreamCache, key)

    internal fun resolvedStreamCacheSizeForTest(): Int = synchronized(cacheLock) {
        resolvedStreamCache.size
    }

    internal fun pickAlternateAudioCandidates(
        originalVideoId: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        candidates: List<TrackEntity>
    ): List<TrackEntity> {
        fun cleanTitle(raw: String): String = raw
            .lowercase()
            .replace(ALT_TITLE_NOISE_REGEX, " ")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        fun cleanArtist(raw: String): String = raw
            .lowercase()
            .replace(TOPIC_SUFFIX_REGEX, "")
            .replace("vevo", "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        val normTitle = cleanTitle(targetTitle)
        if (normTitle.isBlank()) return emptyList()
        val normArtist = cleanArtist(targetArtist).takeIf { it.isNotBlank() && it != "unknown artist" }.orEmpty()
        val artistTokens = normArtist.split(' ').filter { it.length >= 2 }

        return candidates.asSequence()
            .filter { it.externalId.isNotBlank() && it.externalId != originalVideoId }
            .distinctBy { it.externalId }
            .mapNotNull { cand ->
                val cTitle = cleanTitle(cand.title)
                if (cTitle.isBlank()) return@mapNotNull null
                val exactTitle = cTitle == normTitle
                val partialTitle = !exactTitle && (cTitle.contains(normTitle) || normTitle.contains(cTitle))
                if (!exactTitle && !partialTitle) return@mapNotNull null
                // Penalize live/remix/karaoke/slowed versions unless the target itself asks for them (word boundary).
                val hasNoiseTag = ALT_VERSION_REJECT_REGEXES.any { (tag, regex) ->
                    regex.containsMatchIn(cTitle) && !regex.containsMatchIn(normTitle) && tag.isNotEmpty()
                }
                if (hasNoiseTag) return@mapNotNull null

                val cArtist = cleanArtist(cand.artist)
                val artistMatches = normArtist.isEmpty() || (
                    cArtist.isNotEmpty() && (
                        cArtist == normArtist ||
                            cArtist.contains(normArtist) ||
                            normArtist.contains(cArtist) ||
                            (artistTokens.isNotEmpty() && artistTokens.all { cArtist.contains(it) })
                        )
                    )
                if (!artistMatches) return@mapNotNull null

                val durDiffMs = if (targetDurationMs > 0L && cand.durationMs > 0L) {
                    kotlin.math.abs(targetDurationMs - cand.durationMs)
                } else 0L
                if (targetDurationMs > 0L && cand.durationMs > 0L && durDiffMs > 45_000L) {
                    return@mapNotNull null
                }

                val score = (if (exactTitle) 100 else 60) +
                    (if (cArtist == normArtist) 40 else 20) +
                    (if (durDiffMs <= 20_000L) 25 else if (durDiffMs <= 35_000L) 10 else 0) -
                    (durDiffMs / 2_000L).toInt()
                cand to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(3)
            .toList()
    }

    private suspend fun resolveSingleVideoAudioStream(
        videoIdOrUrl: String,
        preferM4a: Boolean,
        excludeUrl: String?
    ): ResolvedAudioStream {
        val watchUrl = if (videoIdOrUrl.startsWith("http")) {
            videoIdOrUrl
        } else {
            "https://www.youtube.com/watch?v=$videoIdOrUrl"
        }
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
        return ResolvedAudioStream(
            streamUrl = streamUrl,
            codec = codecLabel,
            bitrateKbps = bitrate,
            sampleRateHz = if (codecLabel == "OPUS") 48_000 else 44_100,
            expiresAtMs = expiresAtMs
        )
    }

    suspend fun resolveAudioStream(
        videoIdOrUrl: String,
        region: String = "ID",
        preferM4a: Boolean = true,
        forceRefresh: Boolean = false,
        excludeUrl: String? = null,
        fallbackTitle: String? = null,
        fallbackArtist: String? = null,
        fallbackDurationMs: Long = 0L
    ): ResolvedAudioStream = withContext(Dispatchers.IO) {
        val streamKey = "$videoIdOrUrl|$preferM4a"
        if (forceRefresh || !excludeUrl.isNullOrBlank()) {
            invalidateResolvedStream(videoIdOrUrl)
        }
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

        val mappedAltId = if (!forceRefresh) synchronized(cacheLock) { alternateVideoIdCache[videoIdOrUrl] } else null
        val targetVideoId = mappedAltId ?: videoIdOrUrl

        var lastError: Throwable? = null
        var needsAlternateFallback = false
        for (attempt in 0 until 2) {
            try {
                val resolved = resolveSingleVideoAudioStream(
                    videoIdOrUrl = targetVideoId,
                    preferM4a = preferM4a,
                    excludeUrl = excludeUrl
                )
                val ttl = (resolved.expiresAtMs - System.currentTimeMillis() - 180_000L)
                    .coerceIn(60_000L, 4L * 3600L * 1000L)
                putCached(resolvedStreamCache, streamKey, resolved, ttl)
                if (targetVideoId != videoIdOrUrl) {
                    putCached(resolvedStreamCache, "$targetVideoId|$preferM4a", resolved, ttl)
                }
                return@withContext resolved
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val isRate = isRateLimitOrLoginError(t)
                val isSingleUnavail = isSingleVideoUnavailableOrAgeRestricted(t)
                val isOtherLogin = !isRate && t.message.orEmpty().contains("LOGIN_REQUIRED", ignoreCase = true)
                android.util.Log.w(
                    "SpofyStream",
                    "primaryFail vid=$targetVideoId orig=$videoIdOrUrl rate=$isRate unavail=$isSingleUnavail attempt=$attempt msg=${t.message?.take(140)}"
                )
                if (isRate) {
                    tripRateLimitCooldown()
                    throw rateLimitException()
                }
                lastError = t
                if (isSingleUnavail || isOtherLogin) {
                    if (mappedAltId != null) {
                        synchronized(cacheLock) { alternateVideoIdCache.remove(videoIdOrUrl) }
                    }
                    needsAlternateFallback = true
                    break
                }
                if (attempt == 0) delay(350L)
            }
        }

        // Fall back to the matching official public audio track (ATV) when a music video is age-restricted or unavailable.
        if (needsAlternateFallback && !fallbackTitle.isNullOrBlank()) {
            val country = if (region.uppercase() == "GLOBAL") "US" else region.uppercase()
            val query = "$fallbackTitle ${fallbackArtist.orEmpty().takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()}".trim()
            val songBundle = runCatching {
                fetchInnerTubeSearch(query, SearchFilterMode.SONGS, country, songsOnly = true)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                android.util.Log.w("SpofyStream", "altSearchFail q='$query' msg=${it.message?.take(120)}")
                if (isRateLimitOrLoginError(it)) tripRateLimitCooldown()
            }.getOrNull()
            if (!isTemporarilyRateLimited() && songBundle != null && songBundle.tracks.isNotEmpty()) {
                val origId = if (YT_VIDEO_ID_REGEX.matches(videoIdOrUrl)) videoIdOrUrl else extractVideoId(videoIdOrUrl)
                val candidates = pickAlternateAudioCandidates(
                    originalVideoId = origId,
                    targetTitle = fallbackTitle,
                    targetArtist = fallbackArtist.orEmpty(),
                    targetDurationMs = fallbackDurationMs,
                    candidates = songBundle.tracks
                )
                android.util.Log.w(
                    "SpofyStream",
                    "altCandidates orig=$origId q='$query' raw=${songBundle.tracks.size} picked=${candidates.map { it.externalId }}"
                )
                for (cand in candidates) {
                    try {
                        val altResolved = resolveSingleVideoAudioStream(
                            videoIdOrUrl = cand.externalId,
                            preferM4a = preferM4a,
                            excludeUrl = excludeUrl
                        )
                        val ttl = (altResolved.expiresAtMs - System.currentTimeMillis() - 180_000L)
                            .coerceIn(60_000L, 4L * 3600L * 1000L)
                        synchronized(cacheLock) {
                            alternateVideoIdCache[videoIdOrUrl] = cand.externalId
                        }
                        putCached(resolvedStreamCache, streamKey, altResolved, ttl)
                        putCached(resolvedStreamCache, "${cand.externalId}|$preferM4a", altResolved, ttl)
                        android.util.Log.i("SpofyStream", "altSuccess orig=$origId -> alt=${cand.externalId} codec=${altResolved.codec}")
                        return@withContext altResolved
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (altErr: Throwable) {
                        android.util.Log.w("SpofyStream", "altFail alt=${cand.externalId} msg=${altErr.message?.take(140)}")
                        if (isRateLimitOrLoginError(altErr)) {
                            tripRateLimitCooldown()
                            throw rateLimitException()
                        }
                        lastError = altErr
                    }
                }
            } else {
                android.util.Log.w(
                    "SpofyStream",
                    "altSkipped rate=${isTemporarilyRateLimited()} tracks=${songBundle?.tracks?.size ?: -1}"
                )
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
        countryCode: String,
        songsOnly: Boolean = false,
        outVideoTypes: MutableMap<String, String>? = null
    ): SearchBundle {
        val payload = buildWebRemixContext(countryCode).apply {
            put("query", query)
            if (filter == SearchFilterMode.ARTISTS) {
                // YouTube Music Artists filter params token (decoded base64 for JSON POST body)
                put("params", "EgWKAQIgAWoKEAkQBRAKEAMQBA==")
            } else if (songsOnly && filter == SearchFilterMode.SONGS) {
                // YouTube Music Songs filter params token (returns official audio/art tracks first)
                put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==")
            }
        }
        val json = postInnerTube("search", payload) ?: return SearchBundle()
        val tracks = mutableListOf<TrackEntity>()
        val artists = mutableListOf<ArtistSummary>()
        val now = System.currentTimeMillis()
        collectSearchItemsRecursively(json, filter, tracks, artists, now, outVideoTypes = outVideoTypes)
        return SearchBundle(
            tracks = tracks.distinctBy { it.externalId }.take(45),
            artists = artists.distinctBy { it.id.ifBlank { it.name.lowercase() } }.take(10)
        )
    }

    private fun collectSearchItemsRecursively(
        node: Any?,
        filter: SearchFilterMode,
        tracks: MutableList<TrackEntity>,
        artists: MutableList<ArtistSummary>,
        nowMs: Long,
        depth: Int = 0,
        inheritedArtist: String = "",
        outVideoTypes: MutableMap<String, String>? = null
    ) {
        if (depth > MAX_JSON_DEPTH || node == null || (tracks.size >= 55 && artists.size >= 10)) return
        when (node) {
            is JSONObject -> {
                var handledCard = false
                node.optJSONObject("musicCardShelfRenderer")?.let { card ->
                    handledCard = true
                    val cardArtist = parseInnerTubeArtistCard(card)
                    if (cardArtist != null) artists.add(cardArtist)
                    val cardInheritedArtist = cardArtist?.name ?: inheritedArtist
                    val cardKeys = card.keys()
                    while (cardKeys.hasNext()) {
                        collectSearchItemsRecursively(
                            card.opt(cardKeys.next()),
                            filter,
                            tracks,
                            artists,
                            nowMs,
                            depth + 1,
                            cardInheritedArtist,
                            outVideoTypes
                        )
                    }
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
                    val isChannelRow = pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                        pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
                        browseId.startsWith("UC")
                    if (isChannelRow) {
                        parseInnerTubeArtistRow(renderer, browseId, pageType)?.let { artists.add(it) }
                    } else if (filter == SearchFilterMode.SONGS) {
                        parseResponsiveItem(renderer, nowMs, inheritedArtist, outVideoTypes)?.let { entity ->
                            if (entity.durationMs <= 0L || entity.durationMs in 30_000L..900_000L) {
                                tracks.add(entity)
                            }
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (handledCard && key == "musicCardShelfRenderer") continue
                    if (key == "musicResponsiveListItemRenderer") continue
                    collectSearchItemsRecursively(
                        node.opt(key),
                        filter,
                        tracks,
                        artists,
                        nowMs,
                        depth + 1,
                        inheritedArtist,
                        outVideoTypes
                    )
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSearchItemsRecursively(
                        node.opt(i),
                        filter,
                        tracks,
                        artists,
                        nowMs,
                        depth + 1,
                        inheritedArtist,
                        outVideoTypes
                    )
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
        if (!isLikelyArtistChannel(pageType, browseId, subtitleText)) return null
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

    private fun parseInnerTubeArtistRow(
        renderer: JSONObject,
        browseId: String,
        pageType: String = ""
    ): ArtistSummary? {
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
        if (!isLikelyArtistChannel(pageType, browseId, subtitle)) return null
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

    private fun parseSubscriberCount(text: String): Long = parseCompactCount(text)

    private fun fetchInnerTubeBrowseTracks(
        browseId: String,
        countryCode: String,
        maxItems: Int = 100
    ): List<TrackEntity> {
        val payload = buildWebRemixContext(countryCode).apply {
            put("browseId", browseId)
        }
        val json = postInnerTube("browse", payload) ?: return emptyList()
        val collected = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        collectTracksRecursively(json, collected, now, maxItems = maxItems)
        return collected
    }

    private fun collectTracksRecursively(
        node: Any?,
        out: MutableList<TrackEntity>,
        nowMs: Long,
        depth: Int = 0,
        maxItems: Int = 100
    ) {
        if (depth > MAX_JSON_DEPTH || out.size >= maxItems || node == null) return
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
                    collectTracksRecursively(node.opt(key), out, nowMs, depth + 1, maxItems)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectTracksRecursively(node.opt(i), out, nowMs, depth + 1, maxItems)
                }
            }
        }
    }

    private fun parseResponsiveItem(
        renderer: JSONObject,
        nowMs: Long,
        inheritedArtist: String = "",
        outVideoTypes: MutableMap<String, String>? = null
    ): TrackEntity? {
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
        if (watchType.isNotBlank() && outVideoTypes != null) {
            outVideoTypes.putIfAbsent(videoId, watchType)
        }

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
        if (durationMs == 0L) {
            val fixedCols = renderer.optJSONArray("fixedColumns")
            if (fixedCols != null) {
                for (i in 0 until fixedCols.length()) {
                    val textObj = fixedCols.optJSONObject(i)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                    val fixedText = extractRunsText(textObj).trim()
                    if (CLOCK_DURATION_REGEX.matches(fixedText)) {
                        durationMs = parseClockDuration(fixedText)
                        break
                    }
                }
            }
        }
        if (artist.isBlank()) {
            artist = extractArtistFromTextObject(renderer.optJSONObject("longBylineText"))
                .ifBlank { extractArtistFromTextObject(renderer.optJSONObject("shortBylineText")) }
        }
        if (artist.isBlank() && inheritedArtist.isNotBlank()) {
            artist = inheritedArtist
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
        val sep = if (endpoint.contains('?')) "&" else "?"
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint${sep}prettyPrint=false")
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
                val raw = readBoundedBodyString(resp.body, MAX_INNERTUBE_BODY_BYTES)
                if (raw.isEmpty()) return@use null
                val parsed = JSONObject(raw)
                val playStatusObj = parsed.optJSONObject("playabilityStatus")
                val playStatus = playStatusObj?.optString("status").orEmpty()
                val playReason = playStatusObj?.optString("reason").orEmpty()
                val isAgeGate = playReason.contains("age", ignoreCase = true) ||
                    playReason.contains("inappropriate", ignoreCase = true)
                if (playStatus.equals("LOGIN_REQUIRED", ignoreCase = true) &&
                    !isAgeGate &&
                    (playReason.contains("bot", ignoreCase = true) ||
                        playReason.contains("confirm you're not", ignoreCase = true) ||
                        playReason.contains("confirm you are not", ignoreCase = true) ||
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
        val relCacheKey = "$country|$videoId"
        getCached(relatedTracksCache, relCacheKey)?.let { return@withContext it }
        val payload = buildWebRemixContext(country).apply {
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }
        val nextJson = postInnerTube("next", payload) ?: return@withContext emptyList()
        val results = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        collectPlaylistPanelTracksRecursively(nextJson, videoId, results, now)
        results.distinctBy { it.externalId }.take(30).also { built ->
            if (built.isNotEmpty()) {
                putCached(relatedTracksCache, relCacheKey, built, 5 * 60_000L)
            }
        }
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
        const val LYRICS_TRANSLATION_CACHE_TTL_MS = 6L * 3_600_000L
        const val MAX_JSON_DEPTH = 48
        const val MAX_BIO_LENGTH = 4096
        const val MAX_TRANSLATION_QUERY_CHARS = 460
        const val MAX_TRANSLATION_BODY_BYTES = 512 * 1024
        const val MAX_INNERTUBE_BODY_BYTES = 4 * 1024 * 1024
        const val ENCODED_NEWLINE_LEN = 3
        val CLOCK_DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
        val PLAY_COUNT_REGEX = Regex(
            """^\d+(?:[.,]\d+)*\s*(?:[KMB]|rb|jt)?\s+(?:(?:x|kali)\s+)?(?:plays?|views?|monthly\s+(?:listeners?|audience)|listeners?|ditonton|diputar|pendengar(?:\s+bulanan)?)$""",
            RegexOption.IGNORE_CASE
        )
        val YEAR_TOKEN_REGEX = Regex("""^(?:19|20)\d{2}$""")
        val BULLET_SEPARATOR_REGEX = Regex("""\s*[•·]\s*""")
        val WHITESPACE_REGEX = Regex("""\s+""")
        val HORIZONTAL_WHITESPACE_REGEX = Regex("""[ \t]+""")
        val TOPIC_SUFFIX_REGEX = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)
        val BIO_WIKIPEDIA_LINE_REGEX = Regex("""(?im)^[ \t]*(?:from|dari)[ \t]+wikipedia\b[\s\S]*$""")
        val BIO_WIKIPEDIA_CC_REGEX = Regex("""(?i)\b(?:from|dari)[ \t]+wikipedia(?:\s*\([^)]{0,120}\)|\s*,[^.\n]{0,120})?\s+under[ \t]+creative[ \t]+commons\b[\s\S]*$""")
        val BIO_CC_ATTRIBUTION_REGEX = Regex("""(?i)\bcreative[ \t]+commons[ \t]+attribution\b[\s\S]*$""")
        val COMPACT_COUNT_REGEX = Regex(
            """(?<![\p{L}\p{N}.,])(\d+(?:[.,]\d+)*)(?:\s*(miliar|billion|juta|million|ribu|thousand|jt|rb|[kmb]))?(?![\p{L}\p{N}])(?![.,]\d)""",
            RegexOption.IGNORE_CASE
        )
        val THOUSANDS_GROUP_REGEX = Regex("""^\d{1,3}(?:[.,]\d{3})+$""")
        val YT_VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
        val ALT_TITLE_NOISE_REGEX = Regex("""\s*[\(\[](?:official(?:\s+music)?\s+video|official\s+audio|explicit|clean|audio|lyric(?:s)?(?:\s+video)?|visualizer|mv|m/v|hd|4k)[\)\]]""", RegexOption.IGNORE_CASE)
        val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}]+""")
        val ALT_VERSION_REJECT_WORDS = listOf("live", "remix", "karaoke", "instrumental", "cover", "sped up", "slowed", "reverb", "8d", "nightcore")
        val ALT_VERSION_REJECT_REGEXES = ALT_VERSION_REJECT_WORDS.map { tag ->
            tag to Regex("""\b${Regex.escape(tag)}\b""")
        }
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
                sb.append("[%02d:%02d.%02d]%s\n".format(java.util.Locale.ROOT, mins, secs, cs, lineText))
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
        preferM4a: Boolean = true,
        excludeUrl: String? = null
    ): AudioStream? {
        val allUrlStreams = streams.filter { it.isUrl && it.content.startsWith("https://", ignoreCase = true) }
        if (allUrlStreams.isEmpty()) return null
        val filtered = if (!excludeUrl.isNullOrBlank()) {
            val withoutExcluded = allUrlStreams.filter { it.content != excludeUrl }
            if (withoutExcluded.isEmpty()) allUrlStreams else withoutExcluded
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
        if (!vParam.isNullOrBlank()) return vParam
        val host = uri?.host?.lowercase(java.util.Locale.ROOT).orEmpty()
        val pathSegs = uri?.path?.split('/')?.filter { it.isNotBlank() }.orEmpty()
        if (host.endsWith("youtu.be") && pathSegs.isNotEmpty()) return pathSegs.first()
        val shortsIdx = pathSegs.indexOf("shorts")
        if (shortsIdx >= 0 && shortsIdx + 1 < pathSegs.size) return pathSegs[shortsIdx + 1]
        return rawUrl.hashCode().toString()
    }

    private fun upgradeArtworkUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = if (raw.startsWith("//")) "https:$raw" else raw
        return normalized
            .replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
            .replace(Regex("""=s\d+-"""), "=s544-")
    }
}
