package com.spofy.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlin.math.abs
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.common.util.concurrent.ListenableFuture
import com.spofy.app.ActivePlaybackContext
import com.spofy.app.MediaNavCommand
import com.spofy.app.ResolvedPlayableTrack
import com.spofy.app.SpofyApplication
import com.spofy.app.audio.service.OutputRouteInfo
import com.spofy.app.audio.service.SpofyMediaSessionService
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.MixEdgeKey
import com.spofy.app.audio.studio.MixRenderWorker
import com.spofy.app.audio.studio.MixTransitionKeys
import com.spofy.app.audio.studio.PreparedPlaylistTransition
import com.spofy.app.audio.studio.StudioPlayheadState
import com.spofy.app.audio.studio.StudioUiState
import com.spofy.app.audio.studio.TransitionCurveMath
import com.spofy.app.audio.studio.TransitionPreset
import com.spofy.app.core.queue.AutoQueueRecommender
import com.spofy.app.core.queue.PlaylistPlaybackHelper
import com.spofy.app.core.queue.QueueLocale
import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.core.state.EffectHandler
import com.spofy.app.core.state.MobiusStore
import com.spofy.app.core.state.PlaybackEffect
import com.spofy.app.core.state.PlaybackEvent
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.core.state.PlaybackSessionUpdate
import com.spofy.app.data.cache.DownloadResult
import com.spofy.app.data.cache.FilenameValidationResult
import com.spofy.app.data.cache.OfflineCacheManager
import com.spofy.app.data.db.BluetoothOffsetEntity
import com.spofy.app.data.db.ListeningStatsRow
import com.spofy.app.data.db.LyricDocumentEntity
import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaybackHistoryEntity
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TopArtistRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.db.escapeSqlLike
import com.spofy.app.data.preferences.FollowedArtist
import com.spofy.app.data.preferences.SavedAlbum
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.data.remote.SearchFilterMode
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.ui.lyrics.LrcParser
import com.spofy.app.ui.lyrics.ParsedLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class HomeFilterMode {
    SONGS_ONLY, PERSONAL_TOP, VIDEOS_REMIX
}

@Immutable
data class MixArtworkState(
    val isActive: Boolean = false,
    val fromTrackId: String? = null,
    val fromTrack: TrackEntity? = null,
    val toTrack: TrackEntity? = null,
    val progress: Float = 0f,
    val windowStartMs: Long = 0L,
    val windowEndMs: Long = 0L,
    val promoteThresholdFrac: Float = 0.62f
)

@Immutable
data class ArtistAboutState(
    val artistName: String = "",
    val artworkUri: String? = null,
    val subscriberCount: Long = 0L,
    val description: String = "",
    val isLoading: Boolean = false
)

@Immutable
data class HomeRecommendationItem(
    val id: String,
    val typeLabel: String,
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val track: TrackEntity? = null,
    val album: AlbumSummary? = null
)

@Immutable
data class MoreLikeArtistSection(
    val artistName: String,
    val artistArtwork: String?,
    val items: List<HomeRecommendationItem>
)

internal object PlaybackPositionGuard {
    const val USER_SEEK_GUARD_WINDOW_MS = 1_200L
    const val SEEK_TARGET_TOLERANCE_MS = 2_000L

    fun isUserSeekGuardActive(
        activeTrackId: String?,
        lastSeekTrackId: String?,
        nowElapsedMs: Long,
        lastSeekWallMs: Long
    ): Boolean = activeTrackId != null &&
        lastSeekTrackId == activeTrackId &&
        lastSeekWallMs > 0L &&
        (nowElapsedMs - lastSeekWallMs) in 0L until USER_SEEK_GUARD_WINDOW_MS

    fun resolveSeekAwarePositionMs(
        rawPosMs: Long,
        maxKnownDurationMs: Long,
        activeTrackId: String?,
        lastSeekTrackId: String?,
        nowElapsedMs: Long,
        lastSeekWallMs: Long,
        lastSeekTargetMs: Long
    ): Long {
        val safeRaw = rawPosMs.coerceAtLeast(0L)
        if (!isUserSeekGuardActive(activeTrackId, lastSeekTrackId, nowElapsedMs, lastSeekWallMs)) {
            return safeRaw
        }
        val clampedTarget = if (maxKnownDurationMs > 0L && maxKnownDurationMs < Long.MAX_VALUE) {
            lastSeekTargetMs.coerceIn(0L, maxKnownDurationMs)
        } else {
            lastSeekTargetMs.coerceAtLeast(0L)
        }
        return if (kotlin.math.abs(safeRaw - clampedTarget) > SEEK_TARGET_TOLERANCE_MS) {
            clampedTarget
        } else {
            safeRaw
        }
    }
}

internal object QueueReorderHelper {
    fun moveQueueItem(
        queue: List<TrackEntity>,
        fromIndex: Int,
        toIndex: Int,
        activeTrackId: String?
    ): List<TrackEntity> {
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return queue
        val movedId = queue[fromIndex].id
        val targetId = queue[toIndex].id
        if (movedId == activeTrackId || movedId == targetId) return queue
        val current = queue.distinctBy { it.id }.toMutableList()
        val resolvedFrom = current.indexOfFirst { it.id == movedId }
        if (resolvedFrom < 0) return queue
        val resolvedTargetBefore = current.indexOfFirst { it.id == targetId }
        if (resolvedTargetBefore < 0 || resolvedFrom == resolvedTargetBefore) return queue
        val activeIdxBefore = if (activeTrackId != null) current.indexOfFirst { it.id == activeTrackId } else -1
        val minAllowedIdx = if (activeIdxBefore >= 0) activeIdxBefore + 1 else 0
        if (activeIdxBefore >= 0 && resolvedFrom < minAllowedIdx) return queue
        val moved = current.removeAt(resolvedFrom)
        val resolvedTarget = current.indexOfFirst { it.id == targetId }
        val rawTargetIdx = when {
            resolvedTarget < 0 -> current.size
            resolvedFrom < resolvedTargetBefore -> resolvedTarget + 1
            else -> resolvedTarget
        }
        val clampedTarget = rawTargetIdx.coerceIn(minAllowedIdx.coerceAtMost(current.size), current.size)
        if (clampedTarget == resolvedFrom) return queue
        current.add(clampedTarget, moved)
        return current
    }

    fun moveQueueItemById(
        queue: List<TrackEntity>,
        movedTrackId: String,
        insertBeforeTrackId: String?,
        activeTrackId: String?
    ): List<TrackEntity> {
        if (movedTrackId == insertBeforeTrackId || movedTrackId == activeTrackId) return queue
        val current = queue.distinctBy { it.id }.toMutableList()
        val fromIdx = current.indexOfFirst { it.id == movedTrackId }
        if (fromIdx < 0) return queue
        val activeIdxBefore = if (activeTrackId != null) current.indexOfFirst { it.id == activeTrackId } else -1
        val minAllowedIdx = if (activeIdxBefore >= 0) activeIdxBefore + 1 else 0
        if (activeIdxBefore >= 0 && fromIdx < minAllowedIdx) return queue
        val moved = current.removeAt(fromIdx)
        val targetIdx = if (insertBeforeTrackId != null) {
            val beforeIdx = current.indexOfFirst { it.id == insertBeforeTrackId }
            if (beforeIdx >= 0) beforeIdx.coerceAtLeast(minAllowedIdx) else current.size
        } else {
            current.size
        }
        val clampedTarget = targetIdx.coerceIn(minAllowedIdx.coerceAtMost(current.size), current.size)
        if (clampedTarget == fromIdx) return queue
        current.add(clampedTarget, moved)
        return current
    }
}

internal object HomeTasteRotation {
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}]+""")
    private val SAFE_VERSION_TAG_REGEX = Regex(
        """\s*[\(\[]?\b(official\s+(music\s+)?video|official\s+audio|lyric(s)?(\s+video)?|visualizer|mv|audio|video)\b[\)\]]?\s*""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private fun isKnownArtistName(raw: String): Boolean {
        val clean = raw.trim()
        return clean.isNotBlank() &&
            !clean.equals("Unknown Artist", ignoreCase = true) &&
            !clean.equals("<unknown>", ignoreCase = true) &&
            !clean.equals("Various Artists", ignoreCase = true)
    }

    private fun hasKnownArtist(track: TrackEntity): Boolean = isKnownArtistName(track.artist)

    fun canonicalTrackKey(title: String, artist: String): String {
        val strippedTitle = title.replace(SAFE_VERSION_TAG_REGEX, " ").trim().ifBlank { title.trim() }
        val normTitle = strippedTitle.lowercase().replace(NON_ALNUM_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
        if (normTitle.isBlank()) return ""
        val normArtist = if (isKnownArtistName(artist)) {
            artist.lowercase().replace(NON_ALNUM_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
        } else {
            ""
        }
        return "$normTitle|$normArtist"
    }

    fun buildFrequentRecents(
        personalTop: List<PersonalTopRow>,
        recentHistory: List<RecentHistoryRow>,
        tracksById: Map<String, TrackEntity>,
        fallbackTracks: List<TrackEntity>,
        limit: Int = 3
    ): List<TrackEntity> {
        val out = LinkedHashMap<String, TrackEntity>()
        val seenSigs = HashSet<String>()
        fun tryAdd(track: TrackEntity) {
            if (out.size >= limit || !hasKnownArtist(track) || out.containsKey(track.id)) return
            val sig = canonicalTrackKey(track.title, track.artist)
            if (sig.isNotBlank() && !seenSigs.add(sig)) return
            out[track.id] = track
        }
        val recentById = recentHistory.associateBy({ it.track.id }, { it.track })
        for (row in personalTop) {
            if (out.size >= limit) break
            val resolved = tracksById[row.trackId]?.takeIf(::hasKnownArtist)
                ?: recentById[row.trackId]?.takeIf(::hasKnownArtist)
            if (resolved != null) tryAdd(resolved)
        }
        for (row in recentHistory.sortedByDescending { it.playedAtMs }) {
            if (out.size >= limit) break
            tryAdd(row.track)
        }
        for (tr in fallbackTracks) {
            if (out.size >= limit) break
            tryAdd(tr)
        }
        return out.values.toList()
    }

    fun pickSeedArtists(
        topArtistNames: List<Pair<String, String?>>,
        recentTracks: List<TrackEntity>,
        favoriteTracks: List<TrackEntity>,
        fallbackTracks: List<TrackEntity>,
        sessionSeed: Long
    ): List<Pair<String, String?>> {
        val artByArtist = LinkedHashMap<String, Pair<String, String?>>()
        fun addCandidate(name: String, art: String?) {
            val clean = name.trim()
            if (!isKnownArtistName(clean)) return
            val key = clean.lowercase()
            val existing = artByArtist[key]
            if (existing == null || (existing.second.isNullOrBlank() && !art.isNullOrBlank())) {
                artByArtist[key] = clean to (art?.takeIf { it.isNotBlank() } ?: existing?.second)
            }
        }
        topArtistNames.forEach { (name, art) -> addCandidate(name, art) }
        recentTracks.forEach { addCandidate(it.artist, it.artworkUri) }
        favoriteTracks.forEach { addCandidate(it.artist, it.artworkUri) }
        if (artByArtist.isEmpty()) {
            fallbackTracks.forEach { addCandidate(it.artist, it.artworkUri) }
        }
        return artByArtist.values.toList().shuffled(kotlin.random.Random(sessionSeed))
    }

    fun buildRecommendedItems(
        albums: List<AlbumSummary>,
        tracks: List<TrackEntity>,
        excludeTrackIds: Set<String>,
        sessionSeed: Long,
        limit: Int = 10
    ): List<HomeRecommendationItem> {
        val rng = kotlin.random.Random(sessionSeed)
        val albumEntries = albums
            .filter { alb ->
                alb.title.isNotBlank() &&
                    isKnownArtistName(alb.artist) &&
                    !alb.title.contains("karaoke", ignoreCase = true) &&
                    !alb.artist.contains("karaoke", ignoreCase = true) &&
                    !alb.title.contains("originally performed", ignoreCase = true)
            }
            .distinctBy { it.id }
            .shuffled(rng)
            .map { alb ->
                val isPlaylistUrl = alb.url.contains("list=RDCLAK") ||
                    alb.url.contains("list=PL") ||
                    alb.url.contains("list=VLPL") ||
                    alb.url.contains("/browse/VL")
                val label = when {
                    alb.category.equals("SINGLE", ignoreCase = true) || alb.trackCount == 1L -> "Single"
                    alb.category.equals("FEATURED", ignoreCase = true) || isPlaylistUrl -> "Playlist"
                    else -> "Album"
                }
                HomeRecommendationItem(
                    id = "alb:${alb.id}",
                    typeLabel = label,
                    title = alb.title,
                    subtitle = alb.artist,
                    artworkUri = alb.artworkUri,
                    album = alb
                )
            }
        val trackEntries = tracks
            .filter { it.title.isNotBlank() && hasKnownArtist(it) && it.id !in excludeTrackIds }
            .distinctBy { it.id }
            .shuffled(rng)
            .map { tr ->
                HomeRecommendationItem(
                    id = "tr:${tr.id}",
                    typeLabel = "Single",
                    title = tr.title,
                    subtitle = tr.artist,
                    artworkUri = tr.artworkUri,
                    track = tr
                )
            }
        val interleaved = mutableListOf<HomeRecommendationItem>()
        var ai = 0
        var ti = 0
        while (interleaved.size < limit && (ai < albumEntries.size || ti < trackEntries.size)) {
            if (ai < albumEntries.size) interleaved.add(albumEntries[ai++])
            if (interleaved.size >= limit) break
            if (ti < trackEntries.size) interleaved.add(trackEntries[ti++])
        }
        return interleaved
    }

    fun buildPlayNowTracks(
        tasteTracks: List<TrackEntity>,
        recentOrFavTracks: List<TrackEntity>,
        chartTracks: List<TrackEntity>,
        sessionSeed: Long,
        limit: Int = 20
    ): List<TrackEntity> {
        val rng = kotlin.random.Random(sessionSeed)
        fun isPlayableQuality(tr: TrackEntity): Boolean {
            return tr.title.isNotBlank() &&
                hasKnownArtist(tr) &&
                !tr.title.contains("karaoke", ignoreCase = true) &&
                !tr.artist.contains("karaoke", ignoreCase = true) &&
                !tr.title.contains("originally performed", ignoreCase = true)
        }
        val seenIds = HashSet<String>()
        val seenSigs = HashSet<String>()
        val out = mutableListOf<TrackEntity>()
        fun addUnique(tr: TrackEntity): Boolean {
            if (out.size >= limit || !isPlayableQuality(tr) || !seenIds.add(tr.id)) return false
            val sig = canonicalTrackKey(tr.title, tr.artist)
            if (sig.isNotBlank() && !seenSigs.add(sig)) return false
            out.add(tr)
            return true
        }
        val tasteShuffled = tasteTracks.shuffled(rng)
        val personalShuffled = recentOrFavTracks.shuffled(rng)
        val chartShuffled = chartTracks.shuffled(rng)
        // Prioritize taste-matched discovery tracks (~70%), weave personal favorites/history (~15%), backfill from charts.
        val tasteTarget = (limit * 7) / 10
        var ti = 0
        var pi = 0
        while (out.size < tasteTarget && ti < tasteShuffled.size) {
            addUnique(tasteShuffled[ti++])
            if (out.size < tasteTarget && pi < personalShuffled.size && ti % 4 == 0) {
                addUnique(personalShuffled[pi++])
            }
        }
        while (out.size < limit && pi < personalShuffled.size) {
            addUnique(personalShuffled[pi++])
        }
        while (out.size < limit && ti < tasteShuffled.size) {
            addUnique(tasteShuffled[ti++])
        }
        for (tr in chartShuffled) {
            if (out.size >= limit) break
            addUnique(tr)
        }
        return out
    }
}

@Immutable
data class HomeUiState(
    val isLoading: Boolean = false,
    val tracks: List<TrackEntity> = emptyList(),
    val playNowTracks: List<TrackEntity> = emptyList(),
    val personalTop: List<PersonalTopRow> = emptyList(),
    val filterMode: HomeFilterMode = HomeFilterMode.SONGS_ONLY,
    val isOfflineFallback: Boolean = false,
    val errorMessage: String? = null,
    val recommendedForToday: List<HomeRecommendationItem> = emptyList(),
    val moreLikeArtistName: String = "",
    val moreLikeArtistArtwork: String? = null,
    val moreLikeItems: List<HomeRecommendationItem> = emptyList(),
    val moreLikeSections: List<MoreLikeArtistSection> = emptyList(),
    val recommendationsLoading: Boolean = false
)

@Immutable
data class RecentSearchEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val isArtist: Boolean,
    val artistUrl: String? = null,
    val trackId: String? = null
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val suggestions: List<String> = emptyList(),
    val localResults: List<TrackEntity> = emptyList(),
    val onlineTracks: List<TrackEntity> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val preferArtistFirst: Boolean = false,
    val errorMessage: String? = null,
    val detailTitle: String? = null,
    val detailSubtitle: String? = null,
    val detailArtworkUri: String? = null,
    val detailIsArtist: Boolean = false,
    val detailDescription: String = "",
    val detailTracks: List<TrackEntity> = emptyList(),
    val detailReleases: List<AlbumSummary> = emptyList(),
    val detailFeaturedPlaylists: List<AlbumSummary> = emptyList(),
    val detailLoading: Boolean = false,
    val detailAlbum: AlbumSummary? = null
)

@Immutable
data class LyricsUiState(
    val isLoading: Boolean = false,
    val parsed: ParsedLyrics = ParsedLyrics(SyncTier.NONE, emptyList()),
    val origin: LyricOrigin? = null,
    val trackOffsetMs: Int = 0,
    val errorMessage: String? = null,
    val showTranslation: Boolean = false,
    val isTranslating: Boolean = false,
    val translatedLines: List<String> = emptyList(),
    val translationError: String? = null
)

@Immutable
data class SignalPathUiState(
    val sourceCodec: String = "-",
    val sourceSampleRateHz: Int = 0,
    val sourceBitrateKbps: Int = 0,
    val dspStage: String = "Float32 EQ + Limiter",
    val outputHardware: String = "Device Speaker"
)

enum class AutomixTransitionState {
    PENDING, ACTIVE, COMPLETED, FAILED_SKIPPED
}

@Immutable
data class PlaylistTransitionEditContext(
    val playlistId: String,
    val playlistName: String,
    val outgoingItemId: String,
    val incomingItemId: String,
    val fromTrack: TrackEntity,
    val toTrack: TrackEntity
) {
    val pairKey: String get() = MixTransitionKeys.pairKey(outgoingItemId, incomingItemId)
    val edgeKey: MixEdgeKey get() = MixEdgeKey(playlistId, outgoingItemId, incomingItemId)
}

@Immutable
data class CategoryHubUiState(
    val title: String,
    val query: String,
    val accentHex: Long,
    val isLoading: Boolean = true,
    val tracks: List<TrackEntity> = emptyList(),
    val playlists: List<AlbumSummary> = emptyList(),
    val errorMessage: String? = null
)

object PlaylistAddPolicy {
    const val ACTION_COOLDOWN_MS = 500L

    fun canTriggerAction(
        lastActionMs: Long,
        nowMs: Long,
        cooldownMs: Long = ACTION_COOLDOWN_MS
    ): Boolean = lastActionMs <= 0L || (nowMs - lastActionMs) >= cooldownMs

    fun filterAvailableTracks(
        candidates: List<TrackEntity>,
        existingIds: Set<String>
    ): List<TrackEntity> = candidates.distinctBy { it.id }.filterNot { it.id in existingIds }

    fun blendRecommendations(
        seedTracks: List<TrackEntity>,
        discoveryPool: List<TrackEntity>,
        existingIds: Set<String>,
        limit: Int = 25,
        randomSeed: Long = System.currentTimeMillis()
    ): List<TrackEntity> {
        val rng = kotlin.random.Random(randomSeed)
        val cleanSeeds = filterAvailableTracks(seedTracks, existingIds).shuffled(rng)
        val cleanDiscovery = filterAvailableTracks(discoveryPool, existingIds).shuffled(rng)
        val seedTarget = (limit * 0.6f).toInt()
        val picked = LinkedHashMap<String, TrackEntity>(limit)
        cleanSeeds.take(seedTarget).forEach { picked[it.id] = it }
        for (tr in cleanDiscovery) {
            if (picked.size >= limit) break
            picked.putIfAbsent(tr.id, tr)
        }
        for (tr in cleanSeeds) {
            if (picked.size >= limit) break
            picked.putIfAbsent(tr.id, tr)
        }
        return picked.values.toList()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SpofyViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as SpofyApplication).container
    private val dao = container.dao
    private val prefsRepo = container.preferences
    private val ytClient get() = container.ytMusicClient
    private val lrclibClient get() = container.lrclibClient
    private val localScanner get() = container.localScanner
    private val offlineDownloads get() = container.offlineDownloads
    val audioProcessor = container.audioProcessor
    private val routeMonitor = container.routeMonitor
    val studioEngine get() = container.studioEngine
    private val playlistMixEngine get() = container.playlistMixEngine
    @Volatile private var contextSyncReady: Boolean = false
    @Volatile private var studioCallbacksWired: Boolean = false
    @Volatile private var favoritesMutatedBeforeHydration: Boolean = false

    private val _homeState = MutableStateFlow(HomeUiState(isLoading = true))
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val recentPrefs by lazy {
        application.getSharedPreferences("spofy_recent_search", android.content.Context.MODE_PRIVATE)
    }
    private val recentSearchWriteMutex = Mutex()
    private val recentSearchWriteSeq = AtomicLong(0L)
    private var lastCommittedRecentSearchSeq = 0L
    private val _recentSearches = MutableStateFlow<List<RecentSearchEntry>>(emptyList())
    val recentSearches: StateFlow<List<RecentSearchEntry>> = _recentSearches.asStateFlow()

    private val favoritePrefs by lazy {
        application.getSharedPreferences("spofy_favorites", android.content.Context.MODE_PRIVATE)
    }
    private val _favoriteOrderIds = MutableStateFlow<List<String>>(emptyList())
    val favoriteTrackIds: StateFlow<Set<String>> = _favoriteOrderIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val favoriteTracks: StateFlow<List<TrackEntity>> = _favoriteOrderIds
        .mapLatest { orderIds ->
            if (orderIds.isEmpty()) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) {
                    val byId = dao.getTracksByIdsChunked(orderIds).associateBy { it.id }
                    orderIds.mapNotNull { byId[it] }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _queue = MutableStateFlow<List<TrackEntity>>(emptyList())
    val queue: StateFlow<List<TrackEntity>> = _queue.asStateFlow()

    private val _activeTrack = MutableStateFlow<TrackEntity?>(null)
    val activeTrack: StateFlow<TrackEntity?> = _activeTrack.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _bluetoothOffsetMs = MutableStateFlow(0)
    val bluetoothOffsetMs: StateFlow<Int> = _bluetoothOffsetMs.asStateFlow()

    private val _signalPath = MutableStateFlow(SignalPathUiState())
    val signalPath: StateFlow<SignalPathUiState> = _signalPath.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _localScanRunning = MutableStateFlow(false)
    val localScanRunning: StateFlow<Boolean> = _localScanRunning.asStateFlow()

    private val _mixRenderStatus = MutableStateFlow<String?>(null)
    val mixRenderStatus: StateFlow<String?> = _mixRenderStatus.asStateFlow()

    private val _mixRenderError = MutableStateFlow<String?>(null)
    val mixRenderError: StateFlow<String?> = _mixRenderError.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow<String?>(null)
    val selectedPlaylistId: StateFlow<String?> = _selectedPlaylistId.asStateFlow()

    val userPrefs: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserPreferences()
    )

    val darkTheme: StateFlow<Boolean> = userPrefs
        .map { it.darkTheme }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, userPrefs.value.darkTheme)

    val outputRoute: StateFlow<OutputRouteInfo> = routeMonitor.currentRoute

    val localTracks: StateFlow<List<TrackEntity>> = dao.observeTracksBySource(SourceType.LOCAL_SAF)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val mixExports: StateFlow<List<TrackEntity>> = dao.observeTracksBySource(SourceType.MIX_EXPORT)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = dao.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val offlineAssets: StateFlow<List<OfflineAssetRow>> = dao.observeOfflineAssets()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val selectedPlaylistTracks: StateFlow<List<PlaylistTrackRow>> = _selectedPlaylistId
        .flatMapLatest { id ->
            if (id == null) flow { emit(emptyList()) } else dao.observePlaylistTracks(id)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val allPlaylistTracksMap: StateFlow<Map<String, List<PlaylistTrackRow>>> = dao.observeAllPlaylistTracks()
        .map { rows -> rows.groupBy { it.playlistId } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _optimisticPlaylistTransitions = MutableStateFlow<Map<String, PlaylistTransitionEntity>>(emptyMap())

    val selectedPlaylistTransitions: StateFlow<Map<String, PlaylistTransitionEntity>> = combine(
        _selectedPlaylistId.flatMapLatest { id ->
            if (id == null) flow { emit(emptyList()) } else dao.observePlaylistTransitions(id)
        },
        _selectedPlaylistId,
        _optimisticPlaylistTransitions
    ) { list, playlistId, optimistic ->
        mergeOptimisticTransitions(list, playlistId, optimistic)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    val recentHistory: StateFlow<List<RecentHistoryRow>> = dao.observeRecentHistory(120)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _statsRangeDays = MutableStateFlow(30)
    val statsRangeDays: StateFlow<Int> = _statsRangeDays.asStateFlow()

    val listeningStats: StateFlow<ListeningStatsRow> = _statsRangeDays
        .flatMapLatest { days ->
            val since = if (days <= 0) 0L else System.currentTimeMillis() - days.toLong() * 86_400_000L
            dao.observeListeningStats(since)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ListeningStatsRow())

    val topArtists: StateFlow<List<TopArtistRow>> = _statsRangeDays
        .flatMapLatest { days ->
            val since = if (days <= 0) 0L else System.currentTimeMillis() - days.toLong() * 86_400_000L
            dao.observeTopArtists(since, 20)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val statsTopTracks: StateFlow<List<PersonalTopRow>> = _statsRangeDays
        .flatMapLatest { days ->
            val since = if (days <= 0) 0L else System.currentTimeMillis() - days.toLong() * 86_400_000L
            dao.observePersonalTopSongs(since)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _activeArtistAbout = MutableStateFlow(ArtistAboutState())
    val activeArtistAbout: StateFlow<ArtistAboutState> = _activeArtistAbout.asStateFlow()
    private val artistAboutCache = object : LinkedHashMap<String, ArtistAboutState>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtistAboutState>?): Boolean = size > 24
    }
    private var artistAboutJob: Job? = null

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private val _sleepTimerEndOfTrack = MutableStateFlow(false)
    val sleepTimerEndOfTrack: StateFlow<Boolean> = _sleepTimerEndOfTrack.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var detailJob: Job? = null
    private var detailRequestGen = 0L
    private var homeRecsJob: Job? = null
    private var translateJob: Job? = null
    private var translateRequestGen = 0L
    private var artistPickerJob: Job? = null
    private val _artistPickerResults = MutableStateFlow<List<ArtistSummary>>(emptyList())
    val artistPickerResults: StateFlow<List<ArtistSummary>> = _artistPickerResults.asStateFlow()
    private val _artistPickerLoading = MutableStateFlow(false)
    val artistPickerLoading: StateFlow<Boolean> = _artistPickerLoading.asStateFlow()
    private val _artistPickerError = MutableStateFlow<String?>(null)
    val artistPickerError: StateFlow<String?> = _artistPickerError.asStateFlow()
    private val homeSessionSeed: Long = System.currentTimeMillis() xor kotlin.random.Random.nextLong()
    private var homeRecsAttemptedSeed: Boolean = false

    private val _activePlaylistTransitionContext = MutableStateFlow<PlaylistTransitionEditContext?>(null)
    val activePlaylistTransitionContext: StateFlow<PlaylistTransitionEditContext?> =
        _activePlaylistTransitionContext.asStateFlow()

    private val _activePlaylistContextId = MutableStateFlow<String?>(null)
    val activePlaylistContextId: StateFlow<String?> = _activePlaylistContextId.asStateFlow()

    private val _activePlaylistAutomixId = MutableStateFlow<String?>(null)
    val activePlaylistAutomixId: StateFlow<String?> = _activePlaylistAutomixId.asStateFlow()

    private val activeAutomixTransitions: StateFlow<Map<String, PlaylistTransitionEntity>> = combine(
        _activePlaylistAutomixId.flatMapLatest { id ->
            if (id == null) flow { emit(emptyList()) } else dao.observePlaylistTransitions(id)
        },
        _activePlaylistAutomixId,
        _optimisticPlaylistTransitions
    ) { list, playlistId, optimistic ->
        mergeOptimisticTransitions(list, playlistId, optimistic)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _categoryHubState = MutableStateFlow<CategoryHubUiState?>(null)
    val categoryHubState: StateFlow<CategoryHubUiState?> = _categoryHubState.asStateFlow()

    private val _top50State = MutableStateFlow<CategoryHubUiState?>(null)
    val top50State: StateFlow<CategoryHubUiState?> = _top50State.asStateFlow()
    private var top50Job: Job? = null
    private var homeChartsJob: Job? = null
    private var albumLookupJob: Job? = null

    val studioState: StateFlow<StudioUiState> get() = studioEngine.state
    val studioPlayheadState: StateFlow<StudioPlayheadState> get() = studioEngine.playheadState

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _isMixing = MutableStateFlow(false)
    val isMixing: StateFlow<Boolean> = _isMixing.asStateFlow()

    private val _mixArtworkState = MutableStateFlow(MixArtworkState())
    val mixArtworkState: StateFlow<MixArtworkState> = _mixArtworkState.asStateFlow()

    // +1 = Next (swipe left), -1 = Previous (swipe right). Used by non-playlist 2D artwork swipe.
    private val _lastNavDirection = MutableStateFlow(1)
    val lastNavDirection: StateFlow<Int> = _lastNavDirection.asStateFlow()

    private val _studioSearchResults = MutableStateFlow<List<TrackEntity>>(emptyList())
    val studioSearchResults: StateFlow<List<TrackEntity>> = _studioSearchResults.asStateFlow()

    private val _studioSearchLoading = MutableStateFlow(false)
    val studioSearchLoading: StateFlow<Boolean> = _studioSearchLoading.asStateFlow()

    private val _playlistRecommendations = MutableStateFlow<List<TrackEntity>>(emptyList())
    val playlistRecommendations: StateFlow<List<TrackEntity>> = _playlistRecommendations.asStateFlow()

    private val _playlistRecommendationsLoading = MutableStateFlow(false)
    val playlistRecommendationsLoading: StateFlow<Boolean> = _playlistRecommendationsLoading.asStateFlow()

    private val _autoQueueLoading = MutableStateFlow(false)
    val autoQueueLoading: StateFlow<Boolean> = _autoQueueLoading.asStateFlow()

    private var autoQueueJob: Job? = null
    private var lastAutoQueueLocale: QueueLocale? = null
    private val autoQueuedIds = mutableSetOf<String>()
    private val playedSessionIds = LinkedHashSet<String>()

    private var studioSearchJob: Job? = null
    private var transitionOpenJob: Job? = null
    private var playlistRecsJob: Job? = null
    private var suggestionsJob: Job? = null
    private var mixRenderObserveJob: Job? = null
    private var categoryHubJob: Job? = null
    private val playbackRequestSeq = AtomicLong(0L)
    private var prepareJob: Job? = null
    private var prewarmJob: Job? = null
    private var lyricJob: Job? = null
    private var loadedLyricsTrackId: String? = null
    private var loadingLyricsTrackId: String? = null
    private var progressJob: Job? = null
    private var playTrackJob: Job? = null
    private val playTrackSeq = AtomicLong(0L)
    private var controllerReconnectJob: Job? = null
    private var playerListener: Player.Listener? = null
    private var trackPlayStartedWallMs: Long = 0L
    private val automixEdgeStates = mutableMapOf<String, AutomixTransitionState>()
    private var activeAutomixEdgeKey: String? = null
    private var automixFadeInUntilWallMs: Long = 0L
    @Volatile private var isStudioPreviewContinuingOnExo: Boolean = false
    private var previewContinuationHasSnapshot: Boolean = false
    private var previewContinuationSavedTrack: TrackEntity? = null
    private var previewContinuationSavedPosMs: Long = 0L
    private var activePlaylistBlendSec: Int = 10
    private var automixStageJob: Job? = null
    private var spliceArmJob: Job? = null
    private var prepareNextTrackJob: Job? = null
    @Volatile private var stagedPlaylistTransition: PreparedPlaylistTransition? = null
    @Volatile private var stagingEdgeKey: MixEdgeKey? = null
    @Volatile private var failedStageEdgeKey: MixEdgeKey? = null
    @Volatile private var failedStageAtWallMs: Long = 0L
    @Volatile private var spliceArmEdgeKey: MixEdgeKey? = null
    @Volatile private var spliceHandledUiEdgeKey: MixEdgeKey? = null
    @Volatile private var spliceFallbackEdgeKey: MixEdgeKey? = null
    @Volatile private var prioritizeNextMixStage: Boolean = false
    private var lastSpliceUiTrackId: String? = null
    private var lastSpliceUiPosBMs: Long = -1L
    private var lastSpliceUiPosAMs: Long = -1L
    private var lastHandoffMonotonicTrackId: String? = null
    private var lastHandoffMonotonicFloorMs: Long = -1L
    private var lastHandoffMonotonicWallMs: Long = 0L
    private var lastTrackSwitchWallMs: Long = 0L
    private var lastPolledProgressTrackId: String? = null
    private var lastPolledProgressMs: Long = -1L
    private var lastPolledProgressWallMs: Long = 0L
    private var suspectJumpCount: Int = 0
    @Volatile private var playlistAutoplayOverride: Boolean? = null
    private val controllerInitFinished = CompletableDeferred<Unit>()
    private var fallbackBridgeWakeLock: PowerManager.WakeLock? = null
    @Volatile private var isPlaylistMixBridging: Boolean = false

    private fun effectivePlaylistAutoplayEnabled(): Boolean =
        playlistAutoplayOverride ?: userPrefs.value.playlistAutoplayEnabled

    private fun acquireFallbackBridgeWakeLock() {
        val pm = getApplication<Application>().getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val wl = fallbackBridgeWakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Spofy:FallbackMixBridge").apply {
            setReferenceCounted(false)
            fallbackBridgeWakeLock = this
        }
        runCatching { wl.acquire(45_000L) }
    }

    private fun releaseFallbackBridgeWakeLock() {
        fallbackBridgeWakeLock?.let { wl ->
            if (wl.isHeld) runCatching { wl.release() }
        }
    }

    private fun cancelStagedOrArmedMixIfOutsideQueue(validIds: Set<String>) {
        val stagedTarget = stagedPlaylistTransition?.toTrack?.id
        if (stagedTarget != null && stagedTarget !in validIds) {
            automixStageJob?.cancel()
            automixStageJob = null
            stagedPlaylistTransition = null
            stagingEdgeKey = null
        }
        val armedTarget = container.mixBridgeCoordinator.armedPlan?.toTrack?.id
        if (armedTarget != null && armedTarget !in validIds) {
            spliceArmJob?.cancel()
            spliceArmJob = null
            spliceArmEdgeKey = null
            container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
        }
        if (preloadedNextTrackId != null && preloadedNextTrackId !in validIds) {
            prepareNextTrackJob?.cancel()
            prepareNextTrackJob = null
            preloadedNextTrackId = null
            preloadedNextTrackReady = false
            preloadedNextTrackTargetMs = 0L
            DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
        }
    }
    @Volatile private var bridgingTargetTrack: TrackEntity? = null
    @Volatile private var bridgingHandoffPosBMs: Long = 0L
    @Volatile private var preloadedNextTrackId: String? = null
    @Volatile private var preloadedNextTrackReady: Boolean = false
    @Volatile private var preloadedNextTrackTargetMs: Long = 0L
    @Volatile private var hasSwitchedUiToNextDuringBridge: Boolean = false
    @Volatile private var lastBridgeDeckBPosMs: Long = 0L
    @Volatile private var needsReloadTrackIdAfterBridgeAbort: String? = null

    private fun setPlaylistMixBridging(active: Boolean) {
        isPlaylistMixBridging = active
        container.isPlaylistMixBridging = active
        if (!active && (_mixArtworkState.value.isActive || _isMixing.value)) {
            _mixArtworkState.value = MixArtworkState()
            _isMixing.value = false
        }
    }
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    @Volatile private var autoRecoveredTrackId: String? = null
    @Volatile private var autoRecoverAttempts: Int = 0
    @Volatile private var autoRecoverAnchorPosMs: Long = -1L
    @Volatile private var autoRecoverStartedWallMs: Long = 0L
    @Volatile private var forceOpusFallbackTrackId: String? = null
    @Volatile private var forceFreshStreamTrackId: String? = null
    @Volatile private var failedUrlToExclude: String? = null
    private val detailBackStack = ArrayDeque<SearchUiState>()
    @Volatile private var pendingResumeTrackId: String? = null
    @Volatile private var pendingResumePositionMs: Long? = null
    private var lastUserSeekTrackId: String? = null
    private var lastUserSeekWallMs: Long = 0L
    private var lastUserSeekTargetMs: Long = 0L

    private fun clearSeekGuard() {
        lastUserSeekTrackId = null
        lastUserSeekWallMs = 0L
        lastUserSeekTargetMs = 0L
        container.mixBridgeCoordinator.lastExternalSeekMediaId = null
        container.mixBridgeCoordinator.lastExternalSeekWallMs = 0L
    }
    @Volatile private var shouldPlayAfterSeek: Boolean = false
    @Volatile private var restoredFromDiskOnly: Boolean = false
    private var isClearing: Boolean = false

    private val playbackEffectHandler = EffectHandler<PlaybackEffect, PlaybackEvent> { effect, dispatch ->
        when (effect) {
            is PlaybackEffect.PrepareAudioSource -> {
                val seq = playbackRequestSeq.incrementAndGet()
                prepareJob?.cancel()
                prepareJob = viewModelScope.launch {
                    prepareAndLoadTrack(effect.trackId, seq, dispatch)
                }
            }
            is PlaybackEffect.StartPlayback -> {
                viewModelScope.launch(Dispatchers.Main) {
                    mediaController?.play()
                    startProgressPolling()
                }
            }
            PlaybackEffect.PausePlayback -> {
                shouldPlayAfterSeek = false
                viewModelScope.launch(Dispatchers.Main) {
                    mediaController?.pause()
                }
            }
            is PlaybackEffect.SeekPlayback -> {
                viewModelScope.launch(Dispatchers.Main) {
                    val ctrl = mediaController ?: return@launch
                    val resumePlaying = shouldPlayAfterSeek ||
                        playbackStore.model.value.state == PlaybackLifecycleState.PLAYING
                    shouldPlayAfterSeek = false
                    val localSeekMs = (effect.positionMs - container.mixBridgeCoordinator.activeClipOffsetMs).coerceAtLeast(0L)
                    ctrl.seekTo(localSeekMs)
                    if (resumePlaying) {
                        if (!ctrl.playWhenReady) ctrl.play()
                        startProgressPolling()
                    }
                }
            }
            is PlaybackEffect.RecordHistoryIfValid -> {
                val thresholdMs = minOf(30_000L, effect.durationMs / 2L)
                if (effect.durationMs > 0L && effect.listenedMs >= thresholdMs) {
                    runCatching {
                        dao.insertHistory(
                            PlaybackHistoryEntity(
                                id = UUID.randomUUID().toString(),
                                trackId = effect.trackId,
                                playedAtMs = System.currentTimeMillis(),
                                listenDurationMs = effect.listenedMs,
                                completedFlag = true
                            )
                        )
                    }
                }
            }
            PlaybackEffect.StopForegroundService -> {
                shouldPlayAfterSeek = false
                viewModelScope.launch(Dispatchers.Main) {
                    mediaController?.pause()
                }
            }
        }
    }

    val playbackStore: MobiusStore<PlaybackSessionModel, PlaybackEvent, PlaybackEffect> = MobiusStore(
        initialModel = PlaybackSessionModel(),
        update = PlaybackSessionUpdate,
        effectHandler = playbackEffectHandler,
        scope = viewModelScope,
        onEffectError = { _, err ->
            android.util.Log.w("SpofyVM", "Playback effect error: ${err.message}")
        }
    )

    val playbackState: StateFlow<PlaybackSessionModel> = playbackStore.model

    private var lastSavedPlaybackTrackId: String? = null
    private var lastSavedPlaybackPosMs: Long = -1L
    private var lastSavedPlaybackWallMs: Long = 0L
    private var lastSavedPlaybackPlaylistId: String? = null
    private var lastSavedPlaybackAutomixId: String? = null

    private fun persistLastPlayed(trackId: String?, positionMs: Long, force: Boolean = false) {
        if (trackId.isNullOrBlank()) return
        val safePos = positionMs.coerceAtLeast(0L)
        val curPlId = _activePlaylistContextId.value
        val curMixId = _activePlaylistAutomixId.value
        val now = SystemClock.elapsedRealtime()
        if (!force &&
            trackId == lastSavedPlaybackTrackId &&
            curPlId == lastSavedPlaybackPlaylistId &&
            curMixId == lastSavedPlaybackAutomixId &&
            (now - lastSavedPlaybackWallMs < 3_000L || abs(safePos - lastSavedPlaybackPosMs) < 1_500L)
        ) {
            return
        }
        lastSavedPlaybackTrackId = trackId
        lastSavedPlaybackPosMs = safePos
        lastSavedPlaybackPlaylistId = curPlId
        lastSavedPlaybackAutomixId = curMixId
        lastSavedPlaybackWallMs = now
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { prefsRepo.saveLastPlayedState(trackId, safePos, curPlId, curMixId) }
        }
    }

    init {
        container.onBridgePauseRequested = {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                if (isPlaylistMixBridging) {
                    abortPlaylistMixBridge("service_pause")
                    runCatching { mediaController?.pause() }
                    playbackStore.dispatch(PlaybackEvent.Pause)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loadedRecents = loadRecentSearches()
            val loadedFavs = loadFavoriteIds()
            withContext(Dispatchers.Main.immediate) {
                if (recentSearchWriteSeq.get() == 0L && loadedRecents.isNotEmpty()) {
                    _recentSearches.value = loadedRecents
                }
                if (loadedFavs.isNotEmpty()) {
                    if (!favoritesMutatedBeforeHydration) {
                        _favoriteOrderIds.value = loadedFavs
                    } else {
                        val merged = (_favoriteOrderIds.value + loadedFavs).distinct()
                        _favoriteOrderIds.value = merged
                        saveFavoriteIds(merged)
                    }
                }
            }
        }
        container.mixBridgeCoordinator.onSpliceStartedMain = { plan ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                val itemKey = plan.edgeKey.itemEdgeKey
                automixEdgeStates[itemKey] = AutomixTransitionState.ACTIVE
                activeAutomixEdgeKey = itemKey
                stagedPlaylistTransition = null
                stagingEdgeKey = null
                if (plan.uiTakeoverFrac <= 0f && spliceHandledUiEdgeKey != plan.edgeKey) {
                    spliceHandledUiEdgeKey = plan.edgeKey
                    val safePosB = plan.deckBStartPosMs.coerceAtLeast(0L)
                    trackPlayStartedWallMs = System.currentTimeMillis()
                    recordPlayedSessionId(plan.toTrack.id)
                    autoQueuedIds.remove(plan.toTrack.id)
                    lastSpliceUiTrackId = plan.toTrack.id
                    lastSpliceUiPosBMs = safePosB
                    clearSeekGuard()
                    // Always update position before activeTrack so Compose never flashes Song A's timestamp clamped to Song B's duration.
                    _playbackPositionMs.value = safePosB
                    _activeTrack.value = plan.toTrack
                    persistLastPlayed(plan.toTrack.id, safePosB, force = true)
                    playbackStore.dispatch(
                        PlaybackEvent.ProgressTick(safePosB, plan.toTrack.durationMs)
                    )
                    loadLyricsForTrack(plan.toTrack)
                    refreshSignalPath(plan.toTrack)
                }
            }
        }
        container.mixBridgeCoordinator.onAutoTransitionToSplice = { plan ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                val itemKey = plan.edgeKey.itemEdgeKey
                val alreadySwitched = spliceHandledUiEdgeKey == plan.edgeKey
                val bgCtx = container.activePlaybackContext
                val wasUnHydrated = _queue.value.isEmpty() && bgCtx.queue.isNotEmpty()
                if (wasUnHydrated) {
                    _activePlaylistContextId.value = bgCtx.playlistId
                    _activePlaylistAutomixId.value = bgCtx.automixPlaylistId
                    activePlaylistBlendSec = bgCtx.blendSec.coerceIn(4, 24)
                    playlistAutoplayOverride = bgCtx.playlistAutoplayEnabled
                    _queue.value = bgCtx.queue
                    playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(bgCtx.playbackMode))
                    contextSyncReady = true
                }
                val activeQ = _queue.value
                val curIdx = activeQ.indexOfFirst { it.id == plan.fromTrackId }
                val nextIdx = activeQ.indexOfFirst { it.id == plan.toTrack.id }
                if (PlaylistPlaybackHelper.shouldResetCompletedEdgesOnWrap(curIdx, nextIdx)) {
                    automixEdgeStates.clear()
                } else {
                    automixEdgeStates[itemKey] = AutomixTransitionState.COMPLETED
                }
                activeAutomixEdgeKey = null
                spliceArmEdgeKey = null
                spliceHandledUiEdgeKey = null
                spliceFallbackEdgeKey = null
                DualDeckStudioEngine.promotePreloadedPinToActive()
                val prevUiB = if (alreadySwitched && lastSpliceUiTrackId == plan.toTrack.id) lastSpliceUiPosBMs else 0L
                val livePosB = maxOf(plan.clipStartBMs.coerceAtLeast(0L), prevUiB.coerceAtLeast(0L))
                lastHandoffMonotonicTrackId = plan.toTrack.id
                lastHandoffMonotonicFloorMs = livePosB
                lastHandoffMonotonicWallMs = SystemClock.elapsedRealtime()
                lastSpliceUiTrackId = plan.toTrack.id
                lastSpliceUiPosBMs = livePosB
                lastSpliceUiPosAMs = -1L
                lastPolledProgressTrackId = plan.toTrack.id
                lastPolledProgressMs = livePosB
                lastPolledProgressWallMs = SystemClock.elapsedRealtime()
                suspectJumpCount = 0
                clearSeekGuard()
                _playbackPositionMs.value = livePosB
                if (!alreadySwitched) {
                    trackPlayStartedWallMs = System.currentTimeMillis()
                    recordPlayedSessionId(plan.toTrack.id)
                    autoQueuedIds.remove(plan.toTrack.id)
                    _activeTrack.value = plan.toTrack
                    loadLyricsForTrack(plan.toTrack)
                    refreshSignalPath(plan.toTrack)
                }
                persistLastPlayed(plan.toTrack.id, livePosB, force = true)
                playbackStore.dispatch(
                    PlaybackEvent.SeamlessTrackHandoff(
                        fromTrackId = plan.fromTrackId,
                        fromDurationMs = plan.fromDurationMs,
                        nextTrackId = plan.toTrack.id,
                        nextDurationMs = plan.toTrack.durationMs,
                        positionMs = livePosB
                    )
                )
                if (wasUnHydrated) {
                    syncActivePlaybackContext(hasUi = true)
                    startProgressPolling()
                }
                warmNextTrackStream(plan.toTrack.id)
            }
        }
        container.mixBridgeCoordinator.onSpliceFinishedMain = { plan ->
            runCatching {
                Log.d("SpofyMixAudit", "onSingleSinkSpliceDone pairKey=${plan.edgeKey.pairKey} to=${plan.toTrack.id}")
            }
        }
        container.activePlaybackContext = container.activePlaybackContext.copy(hasActiveUi = true)
        container.onUiAttached?.invoke()
        connectMediaController()
        observeMediaNavCommands()
        observeQueueNavAvailability()
        observeActivePlaybackContext()
        observePreferences()
        observeOutputRoute()
        observePersonalTop()
        observeSearchPipeline()
        loadHomeCharts(forceRefresh = false)
        restoreLastPlayedTrackIfNeeded()
    }

    private fun syncActivePlaybackContext(hasUi: Boolean = !isClearing) {
        if (!contextSyncReady && hasUi) return
        container.activePlaybackContext = ActivePlaybackContext(
            playlistId = _activePlaylistContextId.value,
            automixPlaylistId = _activePlaylistAutomixId.value,
            blendSec = activePlaylistBlendSec,
            queue = _queue.value,
            playbackMode = playbackStore.model.value.playbackMode,
            playlistAutoplayEnabled = effectivePlaylistAutoplayEnabled(),
            chartRegion = userPrefs.value.chartRegion,
            activeTrackId = _activeTrack.value?.id,
            hasActiveUi = hasUi
        )
    }

    private fun observeActivePlaybackContext() {
        viewModelScope.launch {
            combine(
                combine(_activePlaylistContextId, _activePlaylistAutomixId, _queue) { plId, mixId, q ->
                    Triple(plId, mixId, q)
                },
                combine(
                    _activeTrack,
                    playbackStore.model.map { it.playbackMode }.distinctUntilChanged(),
                    userPrefs
                ) { active, mode, prefs ->
                    Triple(active?.id, mode, prefs)
                }
            ) { (plId, mixId, q), (activeId, mode, prefs) ->
                ActivePlaybackContext(
                    playlistId = plId,
                    automixPlaylistId = mixId,
                    blendSec = activePlaylistBlendSec,
                    queue = q,
                    playbackMode = mode,
                    playlistAutoplayEnabled = playlistAutoplayOverride ?: prefs.playlistAutoplayEnabled,
                    chartRegion = prefs.chartRegion,
                    activeTrackId = activeId,
                    hasActiveUi = !isClearing
                )
            }.collectLatest { ctx ->
                if (contextSyncReady && !isClearing) {
                    container.activePlaybackContext = ctx
                }
            }
        }
    }

    private fun restoreLastPlayedTrackIfNeeded() {
        viewModelScope.launch {
            val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull() ?: return@launch
            val savedId = prefs.lastPlayedTrackId ?: return@launch
            val savedPos = prefs.lastPlayedPositionMs.coerceAtLeast(0L)
            val savedPlId = prefs.lastPlayedPlaylistId
            val savedMixId = prefs.lastPlayedAutomixPlaylistId
            // Await MediaController connect (bounded) so live background context is never wiped by disk restore.
            withTimeoutOrNull(1_500L) { controllerInitFinished.await() }
            if (_activeTrack.value != null || mediaController?.currentMediaItem != null) return@launch
            contextSyncReady = true
            val restoredData = withContext(Dispatchers.IO) {
                val tr = runCatching { dao.getTrackById(savedId) }.getOrNull() ?: return@withContext null
                val plId = savedPlId ?: savedMixId
                val pl = if (plId != null) {
                    runCatching { dao.observePlaylists().first().firstOrNull { it.id == plId } }.getOrNull()
                } else null
                val plTracks = if (pl != null) {
                    runCatching { dao.observePlaylistTracks(pl.id).first().map { it.track } }.getOrDefault(emptyList())
                } else emptyList()
                Triple(tr, pl, plTracks)
            } ?: return@launch
            if (_activeTrack.value != null || mediaController?.currentMediaItem != null) return@launch
            val (track, restoredPl, restoredPlTracks) = restoredData
            val validQueue = if (restoredPl != null && restoredPlTracks.any { it.id == track.id }) {
                restoredPlTracks
            } else {
                listOf(track)
            }
            val effectivePlId = if (restoredPl != null && restoredPlTracks.any { it.id == track.id }) restoredPl.id else null
            val effectiveMixId = if (effectivePlId != null && restoredPl?.automixEnabled == true) effectivePlId else null
            val clampedPos = if (track.durationMs > 0L) savedPos.coerceIn(0L, (track.durationMs - 1_000L).coerceAtLeast(0L)) else savedPos
            restoredFromDiskOnly = true
            _activePlaylistContextId.value = effectivePlId
            _activePlaylistAutomixId.value = effectiveMixId
            if (effectiveMixId != null && restoredPl != null) {
                activePlaylistBlendSec = restoredPl.blendDurationSec.coerceIn(4, 24)
            }
            _playbackPositionMs.value = clampedPos
            _activeTrack.value = track
            _queue.value = validQueue
            lastSavedPlaybackTrackId = track.id
            lastSavedPlaybackPosMs = clampedPos
            lastSavedPlaybackPlaylistId = effectivePlId
            lastSavedPlaybackAutomixId = effectiveMixId
            syncActivePlaybackContext(hasUi = true)
            playbackStore.dispatch(
                PlaybackEvent.RestorePaused(
                    trackId = track.id,
                    positionMs = clampedPos,
                    durationMs = track.durationMs
                )
            )
            loadLyricsForTrack(track)
            refreshSignalPath(track)
        }
    }

    private fun observeMediaNavCommands() {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            container.mediaNavCommands.collect { cmd ->
                when (cmd) {
                    MediaNavCommand.NEXT -> skipNext()
                    MediaNavCommand.PREVIOUS -> skipPrevious()
                }
            }
        }
    }

    private fun observeQueueNavAvailability() {
        viewModelScope.launch {
            combine(_queue, _activeTrack) { queue, active ->
                val hasTrack = active != null
                // Keep Next/Prev enabled whenever a track is loaded: skipPrevious restarts >4s and skipNext triggers smart auto-queue even for 1-track queues.
                val canPrev = hasTrack
                val canNext = hasTrack
                canPrev to canNext
            }.distinctUntilChanged().collectLatest { (canPrev, canNext) ->
                container.canSkipPrevious = canPrev
                container.canSkipNext = canNext
                container.onQueueNavAvailabilityChanged?.invoke()
            }
        }
    }

    private fun connectMediaController() {
        if (isClearing) return
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, SpofyMediaSessionService::class.java))
        val listener = object : MediaController.Listener {
            override fun onDisconnected(controller: MediaController) {
                playerListener?.let { runCatching { controller.removeListener(it) } }
                if (mediaController === controller) {
                    mediaController = null
                }
                if (!isClearing) {
                    controllerReconnectJob?.cancel()
                    controllerReconnectJob = viewModelScope.launch(Dispatchers.Main) {
                        delay(1_200L)
                        if (!isClearing && mediaController == null) {
                            connectMediaController()
                        }
                    }
                }
            }
        }
        val future = MediaController.Builder(app, token)
            .setListener(listener)
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isClearing) {
                    controllerInitFinished.complete(Unit)
                    runCatching { MediaController.releaseFuture(future) }
                    return@addListener
                }
                val ctrl = runCatching { future.get() }.getOrNull() ?: run {
                    controllerInitFinished.complete(Unit)
                    return@addListener
                }
                playerListener?.let { old -> mediaController?.removeListener(old) }
                mediaController = ctrl
                val pListener = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (isPlaylistMixBridging) {
                            if (state == Player.STATE_READY &&
                                ctrl.currentMediaItem?.mediaId == bridgingTargetTrack?.id
                            ) {
                                preloadedNextTrackReady = true
                            }
                            return
                        }
                        when (state) {
                            Player.STATE_READY -> {
                                val activeId = _activeTrack.value?.id
                                val itemId = ctrl.currentMediaItem?.mediaId ?: activeId
                                if (pendingResumeTrackId != null && itemId == activeId) {
                                    val resumeMs = pendingResumePositionMs.takeIf { pendingResumeTrackId == activeId }
                                    pendingResumeTrackId = null
                                    pendingResumePositionMs = null
                                    if (resumeMs != null && resumeMs > 0L) {
                                        ctrl.seekTo(resumeMs)
                                    }
                                }
                                val model = playbackStore.model.value
                                if (model.state == PlaybackLifecycleState.BUFFERING) {
                                    playbackStore.dispatch(PlaybackEvent.DecoderReady)
                                }
                                refreshSignalPath()
                            }
                            Player.STATE_ENDED -> {
                                val endedMediaId = ctrl.currentMediaItem?.mediaId
                                val activeId = _activeTrack.value?.id
                                if (activeId != null && endedMediaId != null && endedMediaId != activeId) {
                                    Log.w(
                                        "SpofyPosAudit",
                                        "ignoredStaleStateEnded activeId=$activeId mediaId=$endedMediaId pos=${ctrl.currentPosition} dur=${ctrl.duration}"
                                    )
                                    return
                                }
                                Log.d(
                                    "SpofyPosAudit",
                                    "stateEnded id=$activeId pos=${ctrl.currentPosition} dur=${ctrl.duration} " +
                                        "clipOff=${container.mixBridgeCoordinator.activeClipOffsetMs} " +
                                        "seekAgeMs=${if (lastUserSeekWallMs > 0L) SystemClock.elapsedRealtime() - lastUserSeekWallMs else -1L}"
                                )
                                if (isStudioPreviewContinuingOnExo) {
                                    isStudioPreviewContinuingOnExo = false
                                    playbackStore.dispatch(PlaybackEvent.Pause)
                                    return
                                }
                                advanceToNextTrack(fromCompletion = true)
                            }
                            Player.STATE_BUFFERING, Player.STATE_IDLE -> Unit
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val current = playbackStore.model.value.state
                        val ctrlState = ctrl.playbackState
                        if (isPlaying && (current == PlaybackLifecycleState.PAUSED || current == PlaybackLifecycleState.BUFFERING)) {
                            playbackStore.dispatch(PlaybackEvent.Resume)
                        } else if (!isPlaying && current == PlaybackLifecycleState.PLAYING) {
                            if (isPlaylistMixBridging) return
                            // Never auto-pause on transient BUFFERING during seeks/rebuffering while playWhenReady is true.
                            if (ctrlState == Player.STATE_BUFFERING && ctrl.playWhenReady) {
                                return
                            }
                            if (ctrlState != Player.STATE_ENDED && ctrlState != Player.STATE_IDLE && !ctrl.playWhenReady) {
                                playbackStore.dispatch(PlaybackEvent.Pause)
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val active = _activeTrack.value
                        val currentMediaItem = ctrl.currentMediaItem
                        val erroredMediaId = currentMediaItem?.mediaId
                        if (active != null && erroredMediaId != null && erroredMediaId != active.id) {
                            return
                        }
                        val resumePos = container.mixBridgeCoordinator.activeClipOffsetMs +
                            ctrl.currentPosition.coerceAtLeast(0L)
                        val erroredUri = currentMediaItem?.localConfiguration?.uri
                        val wasFileUri = erroredUri?.scheme?.equals("file", ignoreCase = true) == true
                        val erroredFile = if (wasFileUri) erroredUri?.path?.let { File(it) } else null
                        val studioMediaRoot = File(getApplication<Application>().cacheDir, "studio_media")
                        val wasStudioMediaFile = erroredFile != null &&
                            SecurityGuard.isWithinDirectory(studioMediaRoot, erroredFile)
                        val wasOfflineFile = wasFileUri && !wasStudioMediaFile
                        val errText = buildString {
                            append(error.localizedMessage.orEmpty())
                            append(' ')
                            append(error.cause?.message.orEmpty())
                        }
                        val isBlockedOrRateLimited = ytClient.isTemporarilyRateLimited() ||
                            errText.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                            errText.contains("RATE_LIMIT", ignoreCase = true) ||
                            errText.contains("429", ignoreCase = true) ||
                            errText.contains("verifikasi", ignoreCase = true) ||
                            errText.contains("limit IP", ignoreCase = true)

                        if (active != null &&
                            active.sourceType == SourceType.YT_MUSIC &&
                            (autoRecoveredTrackId != active.id || autoRecoverAttempts < 2) &&
                            (!isBlockedOrRateLimited || autoRecoverAttempts == 0)
                        ) {
                            val recoverTrackId = active.id
                            val recoverSeq = playTrackSeq.get()
                            if (autoRecoveredTrackId != recoverTrackId) {
                                autoRecoveredTrackId = recoverTrackId
                                autoRecoverAttempts = 1
                            } else {
                                autoRecoverAttempts++
                            }
                            autoRecoverAnchorPosMs = resumePos
                            autoRecoverStartedWallMs = SystemClock.elapsedRealtime()
                            container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
                            container.mixBridgeCoordinator.activeClipOffsetMs = 0L
                            forceOpusFallbackTrackId = recoverTrackId
                            forceFreshStreamTrackId = recoverTrackId
                            failedUrlToExclude = active.streamOrUri
                            pendingResumeTrackId = recoverTrackId
                            pendingResumePositionMs = resumePos
                            ytClient.invalidateResolvedStream(active.externalId)
                            YouTubeChunkedDownloader.invalidateUrl(active.streamOrUri)
                            viewModelScope.launch {
                                if (wasStudioMediaFile) {
                                    withContext(Dispatchers.IO) {
                                        playlistMixEngine.removeCachedStudioMediaFile(active.externalId)
                                    }
                                    DualDeckStudioEngine.clearPinnedPlaybackMediaPathIfMatches(erroredFile?.absolutePath)
                                } else if (wasOfflineFile) {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            dao.getOfflineAsset(recoverTrackId)?.let { asset ->
                                                File(asset.localCachePath).delete()
                                                dao.upsertOfflineAsset(
                                                    asset.copy(fileSizeBytes = 0L, probeOk = false, status = OfflineStatus.FAILED)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (playTrackSeq.get() != recoverSeq || _activeTrack.value?.id != recoverTrackId) {
                                    return@launch
                                }
                                val cleared = active.copy(
                                    streamExpiresAtMs = 0L,
                                    streamOrUri = "https://music.youtube.com/watch?v=${active.externalId}"
                                )
                                _activeTrack.value = cleared
                                withContext(Dispatchers.IO) {
                                    runCatching { dao.updateTrackStreamInfo(cleared.id, cleared.streamOrUri, 0L) }
                                }
                                if (playTrackSeq.get() == recoverSeq && _activeTrack.value?.id == recoverTrackId) {
                                    playbackStore.dispatch(
                                        PlaybackEvent.SelectTrackAndPlay(cleared.id, cleared.durationMs)
                                    )
                                }
                            }
                            return
                        }
                        pendingResumeTrackId = null
                        pendingResumePositionMs = null
                        forceOpusFallbackTrackId = null
                        forceFreshStreamTrackId = null
                        failedUrlToExclude = null
                        shouldPlayAfterSeek = false
                        if (active != null && active.sourceType == SourceType.YT_MUSIC) {
                            ytClient.invalidateResolvedStream(active.externalId)
                            YouTubeChunkedDownloader.invalidateUrl(active.streamOrUri)
                            val clearedActive = active.copy(
                                streamExpiresAtMs = 0L,
                                streamOrUri = "https://music.youtube.com/watch?v=${active.externalId}"
                            )
                            _activeTrack.value = clearedActive
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching { dao.updateTrackStreamInfo(clearedActive.id, clearedActive.streamOrUri, 0L) }
                            }
                        }
                        val isForbidden = errText.contains("403") ||
                            errText.contains("memutus stream", ignoreCase = true) ||
                            error.cause is com.spofy.app.data.remote.StreamForbiddenException
                        val msg = when {
                            isBlockedOrRateLimited || isForbidden -> "Lagu sementara tidak tersedia. Coba lagi."
                            else -> "Lagu gagal diputar. Coba lagi."
                        }
                        playbackStore.dispatch(
                            PlaybackEvent.PlaybackFailed(
                                code = when {
                                    isBlockedOrRateLimited -> "RATE_LIMIT_GUARD"
                                    isForbidden -> "STREAM_403_CDN"
                                    else -> "PLAYBACK_ERR_${error.errorCode}"
                                },
                                message = msg
                            )
                        )
                        showBanner(msg)
                    }
                }
                playerListener = pListener
                ctrl.addListener(pListener)
                hydrateFromExistingController(ctrl)
                controllerInitFinished.complete(Unit)
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun hydrateFromExistingController(ctrl: MediaController) {
        val currentItemId = ctrl.currentMediaItem?.mediaId ?: return
        val canReplaceState = _activeTrack.value == null ||
            playbackStore.model.value.state == PlaybackLifecycleState.IDLE ||
            restoredFromDiskOnly
        if (!canReplaceState) return
        val reqSeq = playTrackSeq.get()
        viewModelScope.launch {
            val track = withContext(Dispatchers.IO) {
                runCatching { dao.getTrackById(currentItemId) }.getOrNull()
            } ?: return@launch
            if (playTrackSeq.get() != reqSeq) return@launch
            val stillCanHydrate = _activeTrack.value == null ||
                playbackStore.model.value.state == PlaybackLifecycleState.IDLE ||
                restoredFromDiskOnly
            if (!stillCanHydrate) return@launch
            val liveCtrl = mediaController ?: ctrl
            val liveId = liveCtrl.currentMediaItem?.mediaId ?: return@launch
            if (liveId != currentItemId) return@launch
            val clipOffset = container.mixBridgeCoordinator.activeClipOffsetMs
            val pos = (clipOffset + liveCtrl.currentPosition.coerceAtLeast(0L)).coerceAtLeast(0L)
            val dur = liveCtrl.duration.takeIf { it > 0L }?.let { clipOffset + it } ?: track.durationMs
            val isActivelyPlaying = liveCtrl.isPlaying || (
                liveCtrl.playWhenReady &&
                    liveCtrl.playbackState != Player.STATE_ENDED &&
                    liveCtrl.playbackState != Player.STATE_IDLE
                )
            restoredFromDiskOnly = false
            val bgCtx = container.activePlaybackContext
            val canRestoreBgQueue = bgCtx.queue.isNotEmpty() && bgCtx.queue.any { it.id == track.id }
            val diskPlFallback = if (!canRestoreBgQueue) {
                withContext(Dispatchers.IO) {
                    val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull()
                    val plId = prefs?.lastPlayedPlaylistId ?: prefs?.lastPlayedAutomixPlaylistId
                    if (plId != null) {
                        val pl = runCatching { dao.observePlaylists().first().firstOrNull { it.id == plId } }.getOrNull()
                        val plTracks = if (pl != null) {
                            runCatching { dao.observePlaylistTracks(pl.id).first().map { it.track } }.getOrDefault(emptyList())
                        } else emptyList()
                        if (pl != null && plTracks.any { it.id == track.id }) Pair(pl, plTracks) else null
                    } else null
                }
            } else null
            if (playTrackSeq.get() != reqSeq) return@launch
            _playbackPositionMs.value = pos
            _activeTrack.value = track
            if (canRestoreBgQueue) {
                _activePlaylistContextId.value = bgCtx.playlistId
                _activePlaylistAutomixId.value = bgCtx.automixPlaylistId
                activePlaylistBlendSec = bgCtx.blendSec.coerceIn(4, 24)
                playlistAutoplayOverride = bgCtx.playlistAutoplayEnabled
                _queue.value = bgCtx.queue
                playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(bgCtx.playbackMode))
            } else if (diskPlFallback != null) {
                val (pl, plTracks) = diskPlFallback
                _activePlaylistContextId.value = pl.id
                _activePlaylistAutomixId.value = if (pl.automixEnabled) pl.id else null
                activePlaylistBlendSec = pl.blendDurationSec.coerceIn(4, 24)
                _queue.value = plTracks
            } else if (_queue.value.isEmpty() || (_queue.value.size == 1 && _queue.value.first().id != track.id)) {
                _queue.value = listOf(track)
            }
            contextSyncReady = true
            syncActivePlaybackContext(hasUi = true)
            lastSavedPlaybackTrackId = track.id
            lastSavedPlaybackPosMs = pos
            lastSavedPlaybackPlaylistId = _activePlaylistContextId.value
            lastSavedPlaybackAutomixId = _activePlaylistAutomixId.value
            playbackStore.dispatch(
                PlaybackEvent.RestoreLive(
                    trackId = track.id,
                    positionMs = pos,
                    durationMs = dur,
                    isPlaying = isActivelyPlaying
                )
            )
            if (isActivelyPlaying) {
                startProgressPolling()
            }
            loadLyricsForTrack(track)
            refreshSignalPath(track)
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsRepo.preferences.collectLatest { prefs ->
                playlistAutoplayOverride = prefs.playlistAutoplayEnabled
                audioProcessor.updateSettings(
                    eqTenthsDb = prefs.eqBandsTenthsDb,
                    loudnessNorm = prefs.loudnessNormEnabled,
                    dspBypass = prefs.dspBypass,
                    vocalReductionPct = prefs.vocalReductionLevel
                )
                val plId = _activePlaylistContextId.value
                if (!prefs.playlistAutoplayEnabled && plId != null && autoQueuedIds.isNotEmpty()) {
                    autoQueueJob?.cancel()
                    val plTracks = allPlaylistTracksMap.value[plId]?.map { it.track }.orEmpty()
                    val filtered = PlaylistPlaybackHelper.filterQueueToPlaylist(
                        currentQueue = _queue.value,
                        playlistTracks = plTracks,
                        autoQueuedIds = autoQueuedIds
                    )
                    autoQueuedIds.clear()
                    _queue.value = filtered
                    cancelStagedOrArmedMixIfOutsideQueue(filtered.mapTo(HashSet()) { it.id })
                    syncActivePlaybackContext(hasUi = true)
                }
                refreshSignalPath()
            }
        }
    }

    private fun observeOutputRoute() {
        viewModelScope.launch {
            routeMonitor.currentRoute.collectLatest { route ->
                val saved = dao.getBluetoothOffset(route.deviceKey)
                _bluetoothOffsetMs.value = saved?.latencyOffsetMs ?: 0
                refreshSignalPath()
            }
        }
    }

    private fun observePersonalTop() {
        viewModelScope.launch {
            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L
            dao.observePersonalTopSongs(thirtyDaysAgo).collectLatest { rows ->
                _homeState.value = _homeState.value.copy(personalTop = rows)
            }
        }
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeSearchPipeline() {
        viewModelScope.launch {
            _searchQuery
                .debounce(280L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val trimmed = query.trim()
                    if (trimmed.isBlank()) {
                        suggestionsJob?.cancel()
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            suggestions = emptyList(),
                            localResults = emptyList(),
                            onlineTracks = emptyList(),
                            albums = emptyList(),
                            artists = emptyList(),
                            preferArtistFirst = false,
                            errorMessage = null
                        )
                        return@collectLatest
                    }

                    // Do NOT overwrite `query` here so fast IME typing never jumps or drops letters
                    val localMatches = runCatching {
                        dao.searchLocalTracksRaw(escapeSqlLike(trimmed), false)
                    }.getOrDefault(emptyList())

                    // Instant 0ms local suggestions from cached tracks & recents while online autocomplete resolves
                    val instantLocalSuggestions = buildList {
                        recentSearches.value.forEach { entry ->
                            if (entry.title.contains(trimmed, ignoreCase = true)) add(entry.title)
                        }
                        localMatches.forEach { tr ->
                            if (tr.artist.contains(trimmed, ignoreCase = true)) add(tr.artist)
                            if (tr.title.contains(trimmed, ignoreCase = true)) add(tr.title)
                        }
                    }.distinctBy { it.lowercase() }.take(5)

                    // Require >= 2 chars before firing online search/suggestions to avoid IP throttling
                    if (trimmed.length < 2) {
                        suggestionsJob?.cancel()
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            suggestions = instantLocalSuggestions,
                            localResults = localMatches,
                            onlineTracks = emptyList(),
                            albums = emptyList(),
                            artists = emptyList(),
                            preferArtistFirst = false,
                            errorMessage = null
                        )
                        return@collectLatest
                    }

                    _searchState.value = _searchState.value.copy(
                        suggestions = instantLocalSuggestions,
                        localResults = localMatches,
                        isLoading = true,
                        errorMessage = null
                    )

                    val region = userPrefs.value.chartRegion

                    // Fire suggestions independently so slow autocomplete never blocks song or artist results
                    suggestionsJob?.cancel()
                    suggestionsJob = viewModelScope.launch {
                        val sug = runCatching {
                            ytClient.fetchSearchSuggestions(trimmed, region)
                        }.getOrDefault(emptyList())
                        if (_searchQuery.value.trim() == trimmed) {
                            val mergedSug = (sug + instantLocalSuggestions)
                                .distinctBy { it.lowercase() }
                                .take(6)
                            _searchState.value = _searchState.value.copy(suggestions = mergedSug)
                        }
                    }

                    val result = try {
                        Result.success(ytClient.search(trimmed, SearchFilterMode.SONGS, region))
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    result.onSuccess { bundle ->
                        if (_searchQuery.value.trim() != trimmed) return@onSuccess
                        if (bundle.tracks.isNotEmpty()) {
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching { dao.upsertTracksPreservingMeta(bundle.tracks) }
                            }
                        }
                        val artistFirst = ytClient.isArtistIntentQuery(trimmed, bundle.artists, bundle.tracks)
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            onlineTracks = bundle.tracks,
                            albums = bundle.albums,
                            artists = bundle.artists,
                            preferArtistFirst = artistFirst,
                            errorMessage = null
                        )
                    }.onFailure { _ ->
                        if (_searchQuery.value.trim() != trimmed) return@onFailure
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            onlineTracks = emptyList(),
                            albums = emptyList(),
                            artists = emptyList(),
                            preferArtistFirst = false,
                            errorMessage = "Pencarian sedang gangguan. Menampilkan hasil lokal."
                        )
                    }
                }
        }
    }

    fun loadHomeCharts(forceRefresh: Boolean = true, regionOverride: String? = null) {
        homeChartsJob?.cancel()
        homeChartsJob = viewModelScope.launch {
            val region = regionOverride ?: if (forceRefresh) {
                userPrefs.value.chartRegion
            } else {
                prefsRepo.preferences.first().chartRegion
            }
            _homeState.value = _homeState.value.copy(isLoading = true, errorMessage = null)

            val localSeed = withContext(Dispatchers.IO) {
                runCatching {
                    dao.getRecentTracksBySource(SourceType.YT_MUSIC, 40)
                }.getOrDefault(emptyList())
            }
            if (!isActive) return@launch

            if (localSeed.isNotEmpty() && !forceRefresh) {
                val seededPlayNow = if (_homeState.value.playNowTracks.isEmpty()) {
                    HomeTasteRotation.buildPlayNowTracks(
                        tasteTracks = emptyList(),
                        recentOrFavTracks = localSeed,
                        chartTracks = localSeed,
                        sessionSeed = homeSessionSeed
                    )
                } else {
                    _homeState.value.playNowTracks
                }
                _homeState.value = _homeState.value.copy(
                    tracks = localSeed,
                    playNowTracks = seededPlayNow
                )
            }

            val fetchedResult = try {
                Result.success(ytClient.fetchChartsAndHome(region))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (!isActive) return@launch
            fetchedResult.onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(fetched) } }
                    if (!isActive) return@launch
                    _homeState.value = _homeState.value.copy(
                        isLoading = false,
                        tracks = fetched,
                        isOfflineFallback = false,
                        errorMessage = null
                    )
                    if (forceRefresh || !homeRecsAttemptedSeed) {
                        loadHomeRecommendations(fetched, region, forceRefresh = forceRefresh)
                    }
                } else {
                    _homeState.value = _homeState.value.copy(
                        isLoading = false,
                        tracks = localSeed,
                        isOfflineFallback = localSeed.isNotEmpty(),
                        errorMessage = if (localSeed.isEmpty()) {
                            "Katalog sementara tidak tersedia. Coba lagi."
                        } else null
                    )
                    if (localSeed.isNotEmpty() && !homeRecsAttemptedSeed) {
                        loadHomeRecommendations(localSeed, region, forceRefresh = false)
                    }
                }
            }.onFailure { _ ->
                if (!isActive) return@launch
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    tracks = localSeed,
                    isOfflineFallback = localSeed.isNotEmpty(),
                    errorMessage = if (localSeed.isEmpty()) {
                        "Katalog sementara tidak tersedia. Periksa koneksi lalu coba lagi."
                    } else {
                        null
                    }
                )
            }
        }
    }

    private fun loadHomeRecommendations(
        chartTracks: List<TrackEntity>,
        region: String,
        forceRefresh: Boolean
    ) {
        if (!forceRefresh && homeRecsAttemptedSeed && _homeState.value.recommendedForToday.isNotEmpty()) return
        homeRecsAttemptedSeed = true
        val refreshNonce = if (forceRefresh) System.currentTimeMillis() else 0L
        val effectiveSeed = homeSessionSeed xor refreshNonce
        homeRecsJob?.cancel()
        homeRecsJob = viewModelScope.launch {
            if (ytClient.isTemporarilyRateLimited()) return@launch
            // Brief settle delay so initial chart layout & artwork draw cleanly
            delay(80L)
            val (topArtistPairs, recentTracks, favTracks) = withContext(Dispatchers.IO) {
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L
                val favIds = _favoriteOrderIds.value.take(20)
                coroutineScope {
                    val topDef = async { runCatching { dao.observeTopArtists(thirtyDaysAgo, 16).first() }.getOrDefault(emptyList()) }
                    val recDef = async { runCatching { dao.observeRecentHistory(40).first() }.getOrDefault(emptyList()) }
                    val favDef = async {
                        if (favIds.isNotEmpty()) runCatching { dao.getTracksByIdsChunked(favIds) }.getOrDefault(emptyList()) else emptyList()
                    }
                    Triple(
                        topDef.await().map { it.artist to it.sampleArtworkUri },
                        recDef.await().map { it.track },
                        favDef.await()
                    )
                }
            }
            val seedArtists = HomeTasteRotation.pickSeedArtists(
                topArtistNames = topArtistPairs,
                recentTracks = recentTracks,
                favoriteTracks = favTracks,
                fallbackTracks = chartTracks,
                sessionSeed = effectiveSeed
            )
            if (seedArtists.isEmpty()) {
                _homeState.value = _homeState.value.copy(recommendationsLoading = false)
                return@launch
            }
            val recArtist = seedArtists.first()
            val moreLikeCandidates = seedArtists.drop(1).ifEmpty { listOf(recArtist) }.take(3)
            val primaryMoreArtist = moreLikeCandidates.first()
            val seedTrackForRelated = (recentTracks + favTracks + chartTracks)
                .filter { it.sourceType == SourceType.YT_MUSIC && it.externalId.isNotBlank() }
                .distinctBy { it.id }
                .shuffled(kotlin.random.Random(effectiveSeed + 7L))
                .firstOrNull()

            suspend fun fetchMoreLikeSection(
                artistPair: Pair<String, String?>,
                seedOffset: Long
            ): Pair<MoreLikeArtistSection?, List<TrackEntity>> {
                val artistSeedTrack = (recentTracks + favTracks + chartTracks).firstOrNull {
                    it.sourceType == SourceType.YT_MUSIC &&
                        it.artist.equals(artistPair.first, ignoreCase = true) &&
                        it.externalId != seedTrackForRelated?.externalId
                }
                val (tracksRaw, albumsRaw) = coroutineScope {
                    val albDef = async {
                        try {
                            ytClient.search(artistPair.first, SearchFilterMode.ALBUMS, region).albums
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                    val trDef = async {
                        try {
                            if (artistSeedTrack != null) {
                                ytClient.fetchRelatedTracks(artistSeedTrack.externalId, region)
                            } else {
                                ytClient.search(artistPair.first, SearchFilterMode.SONGS, region).tracks
                            }
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                    trDef.await() to albDef.await()
                }
                val items = HomeTasteRotation.buildRecommendedItems(
                    albums = albumsRaw,
                    tracks = tracksRaw.filterNot { it.artist.equals(artistPair.first, ignoreCase = true) }
                        .ifEmpty { tracksRaw },
                    excludeTrackIds = emptySet(),
                    sessionSeed = effectiveSeed + seedOffset,
                    limit = 10
                )
                val section = if (items.isNotEmpty()) {
                    MoreLikeArtistSection(
                        artistName = artistPair.first,
                        artistArtwork = artistPair.second,
                        items = items
                    )
                } else null
                return section to tracksRaw
            }

            // Phase 1: Recommended for today + first "Lainnya seperti" section fetched in parallel
            val (recTracksRaw, recAlbumsRaw, firstPair) = coroutineScope {
                val relatedDef = async {
                    if (seedTrackForRelated != null) {
                        try {
                            ytClient.fetchRelatedTracks(seedTrackForRelated.externalId, region)
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    } else emptyList()
                }
                val albumsDef = async {
                    try {
                        ytClient.search(recArtist.first, SearchFilterMode.ALBUMS, region).albums
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
                val firstSecDef = async { fetchMoreLikeSection(primaryMoreArtist, 29L) }
                Triple(relatedDef.await(), albumsDef.await(), firstSecDef.await())
            }
            if (!isActive) return@launch
            val (firstSection, firstMoreTracks) = firstPair
            val recItems = HomeTasteRotation.buildRecommendedItems(
                albums = recAlbumsRaw,
                tracks = recTracksRaw.ifEmpty { chartTracks.shuffled(kotlin.random.Random(effectiveSeed)) },
                excludeTrackIds = emptySet(),
                sessionSeed = effectiveSeed + 13L,
                limit = 10
            )
            val phase1Tracks = (recTracksRaw + firstMoreTracks).distinctBy { it.id }
            if (phase1Tracks.isNotEmpty()) {
                withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(phase1Tracks) } }
            }
            val personalPool = (recentTracks + favTracks).distinctBy { it.id }
            val playNowPhase1 = HomeTasteRotation.buildPlayNowTracks(
                tasteTracks = phase1Tracks,
                recentOrFavTracks = personalPool,
                chartTracks = chartTracks,
                sessionSeed = effectiveSeed + 97L,
                limit = 20
            )
            val sections = mutableListOf<MoreLikeArtistSection>()
            if (firstSection != null) sections.add(firstSection)
            _homeState.value = _homeState.value.copy(
                recommendedForToday = recItems,
                playNowTracks = playNowPhase1,
                moreLikeArtistName = firstSection?.artistName.orEmpty(),
                moreLikeArtistArtwork = firstSection?.artistArtwork,
                moreLikeItems = firstSection?.items.orEmpty(),
                moreLikeSections = sections.toList(),
                recommendationsLoading = moreLikeCandidates.size > 1
            )

            // Phase 2: Fetch up to 2 additional "Lainnya seperti <Artis>" sections in parallel into ONE state emit
            val extraResults = if (ytClient.isTemporarilyRateLimited()) {
                emptyList()
            } else {
                coroutineScope {
                    moreLikeCandidates.drop(1).mapIndexed { idx, extraArtist ->
                        async { fetchMoreLikeSection(extraArtist, 53L + idx * 17L) }
                    }.map { it.await() }
                }
            }
            val extraSections = extraResults.mapNotNull { it.first }
            val extraTracksToCache = extraResults.flatMap { it.second }
            if (extraTracksToCache.isNotEmpty()) {
                withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(extraTracksToCache.distinctBy { it.id }) } }
            }
            if (!isActive) return@launch
            val combinedTasteTracks = (phase1Tracks + extraTracksToCache).distinctBy { it.id }
            val playNowFinal = if (extraTracksToCache.isNotEmpty()) {
                HomeTasteRotation.buildPlayNowTracks(
                    tasteTracks = combinedTasteTracks,
                    recentOrFavTracks = personalPool,
                    chartTracks = chartTracks,
                    sessionSeed = effectiveSeed + 97L,
                    limit = 20
                )
            } else {
                playNowPhase1
            }
            if (extraSections.isNotEmpty()) {
                sections.addAll(extraSections)
                _homeState.value = _homeState.value.copy(
                    playNowTracks = playNowFinal,
                    moreLikeSections = sections.toList(),
                    recommendationsLoading = false
                )
            } else {
                _homeState.value = _homeState.value.copy(
                    playNowTracks = playNowFinal,
                    recommendationsLoading = false
                )
            }
        }
    }

    fun setHomeFilter(mode: HomeFilterMode) {
        _homeState.value = _homeState.value.copy(filterMode = mode)
    }

    fun setChartRegion(region: String) {
        val safe = if (region in listOf("ID", "US", "GLOBAL")) region else "ID"
        viewModelScope.launch {
            prefsRepo.setChartRegion(safe)
            loadHomeCharts(forceRefresh = true, regionOverride = safe)
        }
    }

    fun updateSearchQuery(query: String) {
        val safe = query.take(120)
        _searchQuery.value = safe
        _searchState.value = _searchState.value.copy(query = safe)
    }

    fun openAlbumDetail(album: AlbumSummary) {
        albumLookupJob?.cancel()
        val parentArtist = _searchState.value.detailTitle.takeIf { _searchState.value.detailIsArtist }
        val resolvedAlbum = album.copy(
            artist = LibraryCollectionLogic.resolveAlbumArtistForSave(album, parentArtistName = parentArtist)
        )
        if (_searchState.value.detailTitle != null && _searchState.value.detailIsArtist) {
            detailBackStack.addLast(_searchState.value)
        }
        detailJob?.cancel()
        val gen = ++detailRequestGen
        detailJob = viewModelScope.launch {
            _searchState.value = _searchState.value.copy(
                detailTitle = resolvedAlbum.title,
                detailSubtitle = album.artist,
                detailArtworkUri = resolvedAlbum.artworkUri,
                detailIsArtist = false,
                detailDescription = "",
                detailTracks = emptyList(),
                detailReleases = emptyList(),
                detailFeaturedPlaylists = emptyList(),
                detailLoading = true,
                detailAlbum = resolvedAlbum
            )
            val tracksResult = runCatching {
                ytClient.fetchAlbumOrPlaylistTracks(resolvedAlbum.url, userPrefs.value.chartRegion)
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
            if (!isActive || gen != detailRequestGen) return@launch
            tracksResult.onSuccess { tracks ->
                if (tracks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { dao.upsertTracksPreservingMeta(tracks) }
                    }
                }
                val finalAlbum = if (resolvedAlbum.artist.isBlank() && tracks.isNotEmpty()) {
                    resolvedAlbum.copy(
                        artist = LibraryCollectionLogic.resolveAlbumArtistForSave(
                            resolvedAlbum,
                            parentArtistName = parentArtist,
                            tracks = tracks
                        )
                    )
                } else {
                    resolvedAlbum
                }
                _searchState.value = _searchState.value.copy(
                    detailTracks = tracks,
                    detailLoading = false,
                    detailAlbum = finalAlbum
                )
            }.onFailure {
                _searchState.value = _searchState.value.copy(detailLoading = false)
                showBanner("Gagal memuat daftar lagu album.")
            }
        }
    }

    fun openArtistDetail(artist: ArtistSummary) {
        albumLookupJob?.cancel()
        recordRecentArtist(artist)
        detailBackStack.clear()
        detailJob?.cancel()
        val gen = ++detailRequestGen
        detailJob = viewModelScope.launch {
            val subText = formatSubscriberLabel(artist.subscriberCount)
            _searchState.value = _searchState.value.copy(
                detailTitle = artist.name,
                detailSubtitle = subText,
                detailArtworkUri = artist.artworkUri,
                detailIsArtist = true,
                detailDescription = "",
                detailTracks = emptyList(),
                detailReleases = emptyList(),
                detailFeaturedPlaylists = emptyList(),
                detailLoading = true,
                detailAlbum = null
            )
            val profileResult = runCatching {
                ytClient.fetchArtistProfile(
                    channelUrl = artist.url,
                    artistName = artist.name,
                    region = userPrefs.value.chartRegion,
                    onPartialProfile = { partial ->
                        if (isActive && gen == detailRequestGen) {
                            _searchState.value = _searchState.value.copy(
                                detailTitle = partial.name,
                                detailSubtitle = formatSubscriberLabel(
                                    partial.subscriberCount.takeIf { it > 0L } ?: artist.subscriberCount
                                ),
                                detailArtworkUri = partial.artworkUri ?: artist.artworkUri,
                                detailDescription = partial.description,
                                detailTracks = partial.popularTracks,
                                detailReleases = partial.releases,
                                detailFeaturedPlaylists = partial.featuredPlaylists,
                                detailLoading = false
                            )
                        }
                    }
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
            if (!isActive || gen != detailRequestGen) return@launch
            profileResult.onSuccess { profile ->
                if (profile.popularTracks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { dao.upsertTracksPreservingMeta(profile.popularTracks) }
                    }
                }
                _searchState.value = _searchState.value.copy(
                    detailTitle = profile.name,
                    detailSubtitle = formatSubscriberLabel(
                        profile.subscriberCount.takeIf { it > 0L } ?: artist.subscriberCount
                    ),
                    detailArtworkUri = profile.artworkUri ?: artist.artworkUri,
                    detailDescription = profile.description,
                    detailTracks = profile.popularTracks,
                    detailReleases = profile.releases,
                    detailFeaturedPlaylists = profile.featuredPlaylists,
                    detailLoading = false
                )
            }.onFailure {
                _searchState.value = _searchState.value.copy(detailLoading = false)
                showBanner("Gagal memuat halaman artis.")
            }
        }
    }

    private fun formatSubscriberLabel(count: Long): String {
        if (count <= 0L) return "Artis Terverifikasi"
        val jt = count / 1_000_000.0
        return if (jt >= 1.0) "%.1f jt pelanggan".format(jt) else "${count / 1_000L} rb pelanggan"
    }

    fun loadActiveArtistAbout(track: TrackEntity) {
        val primaryName = AutoQueueRecommender.primaryArtist(track.artist).trim()
        if (primaryName.isBlank()) {
            _activeArtistAbout.value = ArtistAboutState()
            return
        }
        val cacheKey = primaryName.lowercase()
        val cached = synchronized(artistAboutCache) { artistAboutCache[cacheKey] }
        if (cached != null) {
            _activeArtistAbout.value = cached
            return
        }
        if (_activeArtistAbout.value.artistName.equals(primaryName, ignoreCase = true) &&
            _activeArtistAbout.value.isLoading
        ) {
            return
        }
        artistAboutJob?.cancel()
        _activeArtistAbout.value = ArtistAboutState(
            artistName = primaryName,
            artworkUri = track.artworkUri,
            isLoading = true
        )
        artistAboutJob = viewModelScope.launch {
            delay(250L)
            val seedVideoId = track.takeIf { it.sourceType == SourceType.YT_MUSIC }
                ?.externalId
                ?.trim()
                ?.removePrefix("yt_")
                ?.takeIf { it.isNotBlank() }
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    val summary = ytClient.resolveArtistForTrack(
                        trackId = seedVideoId,
                        trackTitle = track.title,
                        artistName = primaryName,
                        region = userPrefs.value.chartRegion
                    )
                    if (summary != null) {
                        val profile = ytClient.fetchArtistProfile(
                            channelUrl = summary.url,
                            artistName = summary.name,
                            region = userPrefs.value.chartRegion
                        )
                        ArtistAboutState(
                            artistName = profile.name.ifBlank { primaryName },
                            artworkUri = profile.artworkUri ?: summary.artworkUri ?: track.artworkUri,
                            subscriberCount = profile.subscriberCount.takeIf { it > 0L } ?: summary.subscriberCount,
                            description = profile.description.trim(),
                            isLoading = false
                        )
                    } else {
                        ArtistAboutState(
                            artistName = primaryName,
                            artworkUri = track.artworkUri,
                            isLoading = false
                        )
                    }
                }.getOrElse {
                    if (it is CancellationException) throw it
                    ArtistAboutState(
                        artistName = primaryName,
                        artworkUri = track.artworkUri,
                        isLoading = false
                    )
                }
            }
            if (isActive) {
                synchronized(artistAboutCache) {
                    if (resolved.description.isNotBlank() || resolved.subscriberCount > 0L ||
                        (resolved.artworkUri != null && resolved.artworkUri != track.artworkUri)
                    ) {
                        artistAboutCache[cacheKey] = resolved
                    }
                }
                if (AutoQueueRecommender.primaryArtist(_activeTrack.value?.artist.orEmpty())
                        .equals(primaryName, ignoreCase = true)
                ) {
                    _activeArtistAbout.value = resolved
                }
            }
        }
    }

    fun openArtistForTrack(track: TrackEntity) {
        openArtistByName(rawArtistName = track.artist, seedTrack = track)
    }

    fun openArtistByName(rawArtistName: String, seedTrack: TrackEntity? = null) {
        val primaryName = AutoQueueRecommender.primaryArtist(rawArtistName)
        if (primaryName.isBlank()) return

        // Infer the originating track when clicking an artist label anywhere inside the app
        // so same-name artists (e.g. "Citizen" vs "CITIZEN") resolve to the exact channel.
        val effectiveSeed = seedTrack ?: sequenceOf(
            _activeTrack.value,
            _queue.value.firstOrNull { AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true) },
            _searchState.value.onlineTracks.firstOrNull { AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true) },
            _searchState.value.detailTracks.firstOrNull { AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true) },
            _homeState.value.tracks.firstOrNull { AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true) },
            favoriteTracks.value.firstOrNull { AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true) }
        ).firstOrNull {
            it != null && AutoQueueRecommender.primaryArtist(it.artist).equals(primaryName, ignoreCase = true)
        }
        val seedVideoId = effectiveSeed?.takeIf { it.sourceType == SourceType.YT_MUSIC }
            ?.externalId
            ?.trim()
            ?.removePrefix("yt_")
            ?.takeIf { it.isNotBlank() }

        // Only reuse cached artist list immediately when there is no track context to disambiguate
        // AND the artist name matches case-sensitively.
        if (seedVideoId == null) {
            val cachedArtist = _searchState.value.artists.firstOrNull { it.name == primaryName }
            if (cachedArtist != null) {
                openArtistDetail(cachedArtist)
                return
            }
        }

        albumLookupJob?.cancel()
        detailJob?.cancel()
        val gen = ++detailRequestGen
        detailJob = viewModelScope.launch {
            _searchState.value = _searchState.value.copy(
                detailTitle = primaryName,
                detailSubtitle = "Artis",
                detailArtworkUri = effectiveSeed?.artworkUri,
                detailIsArtist = true,
                detailDescription = "",
                detailTracks = emptyList(),
                detailReleases = emptyList(),
                detailFeaturedPlaylists = emptyList(),
                detailLoading = true,
                detailAlbum = null
            )
            val region = userPrefs.value.chartRegion
            val foundArtist = try {
                ytClient.resolveArtistForTrack(
                    trackId = seedVideoId,
                    trackTitle = effectiveSeed?.title,
                    artistName = primaryName,
                    region = region
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            if (!isActive || gen != detailRequestGen) return@launch

            if (foundArtist != null) {
                openArtistDetail(foundArtist)
            } else {
                val fallbackTracks = try {
                    val online = try {
                        ytClient.search(primaryName, SearchFilterMode.SONGS, region).tracks
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    if (!isActive || gen != detailRequestGen) return@launch
                    if (online.isNotEmpty()) online else {
                        val local = dao.searchLocalTracksRaw(escapeSqlLike(primaryName), false)
                        val homeMatches = _homeState.value.tracks.filter {
                            it.artist.contains(primaryName, ignoreCase = true)
                        }
                        (homeMatches + local).distinctBy { it.id }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    emptyList()
                }

                if (!isActive || gen != detailRequestGen) return@launch

                if (fallbackTracks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { dao.upsertTracksPreservingMeta(fallbackTracks) }
                    }
                }
                _searchState.value = _searchState.value.copy(
                    detailTitle = primaryName,
                    detailSubtitle = "Artis",
                    detailArtworkUri = fallbackTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                    detailIsArtist = true,
                    detailDescription = "",
                    detailTracks = fallbackTracks,
                    detailReleases = emptyList(),
                    detailFeaturedPlaylists = emptyList(),
                    detailLoading = false
                )
            }
        }
    }

    fun closeSearchDetail() {
        albumLookupJob?.cancel()
        detailRequestGen++
        detailJob?.cancel()
        val prev = detailBackStack.removeLastOrNull()
        if (prev != null) {
            _searchState.value = prev
            return
        }
        _searchState.value = _searchState.value.copy(
            detailTitle = null,
            detailSubtitle = null,
            detailArtworkUri = null,
            detailIsArtist = false,
            detailDescription = "",
            detailTracks = emptyList(),
            detailReleases = emptyList(),
            detailFeaturedPlaylists = emptyList(),
            detailLoading = false,
            detailAlbum = null
        )
    }

    fun toggleSaveAlbum(album: AlbumSummary) {
        viewModelScope.launch {
            val added = prefsRepo.toggleSavedAlbum(album, System.currentTimeMillis())
            showBanner(
                if (added) "Album \"${album.title}\" disimpan ke Koleksi"
                else "Album \"${album.title}\" dihapus dari Koleksi"
            )
        }
    }

    fun removeSavedAlbum(album: SavedAlbum) {
        viewModelScope.launch {
            prefsRepo.removeSavedAlbum(album)
            showBanner("Album \"${album.title}\" dihapus dari Koleksi")
        }
    }

    fun openAlbumFromTrack(track: TrackEntity, fallbackQueue: List<TrackEntity> = emptyList()) {
        val queue = fallbackQueue.ifEmpty { listOf(track) }
        val target = LibraryCollectionLogic.buildLikedAlbumTarget(track)
        if (target == null) {
            playTrack(track, queue)
            return
        }
        val (albumTitle, artistName) = target
        val savedMatch = LibraryCollectionLogic.findMatchingSavedAlbum(
            userPrefs.value.savedAlbums,
            albumTitle,
            artistName
        )
        if (savedMatch != null) {
            openAlbumDetail(LibraryCollectionLogic.toAlbumSummary(savedMatch))
            return
        }
        albumLookupJob?.cancel()
        albumLookupJob = viewModelScope.launch {
            val match = runCatching {
                val res = ytClient.search(
                    "$albumTitle $artistName",
                    SearchFilterMode.ALBUMS,
                    userPrefs.value.chartRegion
                )
                LibraryCollectionLogic.pickBestAlbumMatch(res.albums, albumTitle, artistName)
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }.getOrNull()
            if (!isActive) return@launch
            if (match != null) {
                openAlbumDetail(match)
            } else {
                playTrack(track, queue)
            }
        }
    }

    fun playTrack(
        track: TrackEntity,
        queueContext: List<TrackEntity> = emptyList(),
        fromMixedPlaylistId: String? = null,
        mixedBlendSec: Int = 10,
        fromPlaylistId: String? = null
    ) {
        val prevTrack = _activeTrack.value
        val prevStarted = trackPlayStartedWallMs
        if (prevTrack != null && prevTrack.id != track.id && prevStarted > 0L) {
            val listenedMs = (System.currentTimeMillis() - prevStarted).coerceAtLeast(0L)
            if (listenedMs >= 20_000L) {
                val completed = listenedMs >= 30_000L || (prevTrack.durationMs > 0L && listenedMs >= prevTrack.durationMs * 6L / 10L)
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        dao.insertHistory(
                            PlaybackHistoryEntity(
                                id = UUID.randomUUID().toString(),
                                trackId = prevTrack.id,
                                playedAtMs = System.currentTimeMillis(),
                                listenDurationMs = listenedMs,
                                completedFlag = completed
                            )
                        )
                    }
                }
            }
        }
        val reqSeq = playTrackSeq.incrementAndGet()
        restoredFromDiskOnly = false
        playTrackJob?.cancel()
        abortPlaylistMixBridge("play_track")
        val existingQueue = _queue.value
        val reusingExistingQueue = queueContext.isNotEmpty() &&
            queueContext.size == existingQueue.size &&
            queueContext.zip(existingQueue).all { (a, b) -> a.id == b.id }
        val resolvedPlaylistContextId = when {
            fromPlaylistId != null -> fromPlaylistId
            fromMixedPlaylistId != null -> fromMixedPlaylistId
            else -> null
        }
        val resolvedAutomixPlaylistId = when {
            fromMixedPlaylistId != null -> fromMixedPlaylistId
            else -> null
        }
        _activePlaylistContextId.value = resolvedPlaylistContextId
        _activePlaylistAutomixId.value = resolvedAutomixPlaylistId
        activePlaylistBlendSec = mixedBlendSec.coerceIn(4, 24)
        prioritizeNextMixStage = resolvedAutomixPlaylistId != null
        contextSyncReady = true
        automixEdgeStates.clear()
        activeAutomixEdgeKey = null
        automixFadeInUntilWallMs = 0L
        trackPlayStartedWallMs = System.currentTimeMillis()
        val isManualRetry = prevTrack?.id == track.id && (
            playbackStore.model.value.state == PlaybackLifecycleState.ERROR ||
                autoRecoveredTrackId == track.id
            )
        pendingResumeTrackId = null
        pendingResumePositionMs = null
        forceOpusFallbackTrackId = null
        forceFreshStreamTrackId = if (isManualRetry && track.sourceType == SourceType.YT_MUSIC) track.id else null
        failedUrlToExclude = if (isManualRetry && track.sourceType == SourceType.YT_MUSIC) {
            prevTrack?.streamOrUri?.takeIf { it.startsWith("https://") && !it.contains("music.youtube.com/watch") }
        } else null
        if (isManualRetry && track.sourceType == SourceType.YT_MUSIC) {
            ytClient.invalidateResolvedStream(track.externalId)
            YouTubeChunkedDownloader.invalidateUrl(prevTrack?.streamOrUri)
        }
        shouldPlayAfterSeek = false
        lastHandoffMonotonicFloorMs = -1L
        lastHandoffMonotonicTrackId = null
        lastTrackSwitchWallMs = SystemClock.elapsedRealtime()
        lastSpliceUiTrackId = null
        lastSpliceUiPosBMs = -1L
        lastSpliceUiPosAMs = -1L
        lastPolledProgressTrackId = null
        lastPolledProgressMs = -1L
        lastPolledProgressWallMs = 0L
        suspectJumpCount = 0
        clearSeekGuard()
        autoRecoveredTrackId = null
        autoRecoverAttempts = 0
        autoRecoverAnchorPosMs = -1L
        val nextQueue = when {
            queueContext.isEmpty() -> {
                autoQueuedIds.clear()
                listOf(track)
            }
            reusingExistingQueue -> {
                autoQueuedIds.remove(track.id)
                existingQueue
            }
            else -> {
                autoQueuedIds.clear()
                val distinct = queueContext.distinctBy { it.id }
                if (distinct.any { it.id == track.id }) distinct else listOf(track) + distinct
            }
        }
        recordPlayedSessionId(track.id)
        _queue.value = nextQueue
        _playbackPositionMs.value = 0L
        _activeTrack.value = track
        syncActivePlaybackContext(hasUi = true)
        persistLastPlayed(track.id, 0L, force = true)
        val curIdx = nextQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val upcomingCount = (nextQueue.size - curIdx - 1).coerceAtLeast(0)
        val allowAutoQueue = PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(
            playlistId = resolvedPlaylistContextId,
            playlistAutoplayEnabled = effectivePlaylistAutoplayEnabled()
        )
        val shouldRefill = allowAutoQueue && (
            queueContext.isEmpty() ||
                upcomingCount < AutoQueueRecommender.REFILL_THRESHOLD_COUNT
            )
        playTrackJob = viewModelScope.launch {
            val mergedTrack = withContext(Dispatchers.IO) {
                runCatching {
                    dao.upsertTracksPreservingMeta(listOf(track))
                    dao.getTrackById(track.id) ?: track
                }.getOrDefault(track)
            }
            if (playTrackSeq.get() != reqSeq) return@launch
            if (mergedTrack != track && _activeTrack.value?.id == mergedTrack.id) {
                _activeTrack.value = mergedTrack
            }
            recordRecentTrack(mergedTrack)
            runCatching { mediaController?.volume = 1f }
            playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(mergedTrack.id, mergedTrack.durationMs))
            loadLyricsForTrack(mergedTrack)
            if (shouldRefill) {
                refillSmartQueue(seed = mergedTrack)
            }
        }
    }

    fun addToQueue(track: TrackEntity) {
        viewModelScope.launch {
            val mergedTrack = withContext(Dispatchers.IO) {
                runCatching {
                    dao.upsertTracksPreservingMeta(listOf(track))
                    dao.getTrackById(track.id) ?: track
                }.getOrDefault(track)
            }
            recordRecentTrack(mergedTrack)
            val current = _queue.value.toMutableList()
            if (current.none { it.id == mergedTrack.id }) {
                current.add(mergedTrack)
                _queue.value = current
                _activeTrack.value?.id?.let { warmNextTrackStream(it) }
                showBanner("\"${mergedTrack.title}\" ditambahkan ke antrean.")
            } else {
                showBanner("\"${mergedTrack.title}\" sudah ada di antrean.")
            }
        }
    }

    fun addToQueueBatch(tracks: List<TrackEntity>) {
        val distinct = tracks.distinctBy { it.id }
        if (distinct.isEmpty()) return
        viewModelScope.launch {
            val merged = withContext(Dispatchers.IO) {
                runCatching {
                    dao.upsertTracksPreservingMeta(distinct)
                    distinct.map { dao.getTrackById(it.id) ?: it }
                }.getOrDefault(distinct)
            }
            val current = _queue.value.toMutableList()
            val existingIds = current.mapTo(HashSet()) { it.id }
            val fresh = merged.filter { existingIds.add(it.id) }
            if (fresh.isNotEmpty()) {
                current.addAll(fresh)
                _queue.value = current
                _activeTrack.value?.id?.let { warmNextTrackStream(it) }
                showBanner("${fresh.size} lagu ditambahkan ke antrean.")
            } else {
                showBanner("Semua lagu pilihan sudah ada di antrean.")
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val raw = _queue.value
        val activeId = _activeTrack.value?.id
        val updated = QueueReorderHelper.moveQueueItem(raw, fromIndex, toIndex, activeId)
        if (updated === raw) return
        autoQueuedIds.remove(raw[fromIndex].id)
        _queue.value = updated
        activeId?.let { warmNextTrackStream(it) }
    }

    fun moveQueueItemById(movedTrackId: String, insertBeforeTrackId: String?) {
        val raw = _queue.value
        val activeId = _activeTrack.value?.id
        val updated = QueueReorderHelper.moveQueueItemById(raw, movedTrackId, insertBeforeTrackId, activeId)
        if (updated === raw) return
        autoQueuedIds.remove(movedTrackId)
        _queue.value = updated
        activeId?.let { warmNextTrackStream(it) }
    }

    fun removeFromQueue(trackId: String) {
        if (trackId == _activeTrack.value?.id) return
        autoQueuedIds.remove(trackId)
        _queue.value = _queue.value.filterNot { it.id == trackId }
        _activeTrack.value?.id?.let { warmNextTrackStream(it) }
    }

    private fun recordPlayedSessionId(trackId: String) {
        playedSessionIds.remove(trackId)
        playedSessionIds.add(trackId)
        while (playedSessionIds.size > 40) {
            val iter = playedSessionIds.iterator()
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            } else {
                break
            }
        }
    }

    private fun inferRecentHistoryLocale(): QueueLocale? {
        val recent = recentHistory.value.take(6).map { it.track }
        if (recent.isEmpty()) return null
        var idCount = 0
        var nonIdCount = 0
        for (tr in recent) {
            when (AutoQueueRecommender.inferLocaleOrNull(tr)) {
                QueueLocale.INDONESIAN -> idCount++
                QueueLocale.NON_INDONESIAN -> nonIdCount++
                null -> Unit
            }
        }
        return when {
            idCount > nonIdCount -> QueueLocale.INDONESIAN
            nonIdCount > idCount -> QueueLocale.NON_INDONESIAN
            else -> null
        }
    }

    private fun refillSmartQueue(
        seed: TrackEntity,
        lyricsText: String? = null,
        replaceAutoTail: Boolean = false,
        autoAdvanceWhenReady: Boolean = false
    ) {
        if (!PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(
                playlistId = _activePlaylistContextId.value,
                playlistAutoplayEnabled = effectivePlaylistAutoplayEnabled()
            )
        ) {
            if (autoAdvanceWhenReady && _activeTrack.value?.id == seed.id) {
                playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
            }
            return
        }
        autoQueueJob?.cancel()
        val targetLocale = AutoQueueRecommender.inferLocale(
            track = seed,
            lyricsText = lyricsText,
            fallbackLocale = inferRecentHistoryLocale()
        )
        lastAutoQueueLocale = targetLocale
        val region = userPrefs.value.chartRegion

        autoQueueJob = viewModelScope.launch {
            _autoQueueLoading.value = true
            try {
                if (replaceAutoTail) {
                    val curQueue = _queue.value
                    val curIdx = curQueue.indexOfFirst { it.id == seed.id }
                    if (curIdx >= 0) {
                        val head = curQueue.take(curIdx + 1)
                        val manualTail = curQueue.drop(curIdx + 1).filterNot { it.id in autoQueuedIds }
                        _queue.value = head + manualTail
                        autoQueuedIds.clear()
                    }
                }

                val currentBeforeLocal = _queue.value
                val curIdxLocal = currentBeforeLocal.indexOfFirst { it.id == seed.id }.coerceAtLeast(0)
                val upcomingBeforeLocal = (currentBeforeLocal.size - curIdxLocal - 1).coerceAtLeast(0)
                val neededLocal = (AutoQueueRecommender.TARGET_UPCOMING_COUNT - upcomingBeforeLocal).coerceAtLeast(0)
                if (neededLocal <= 0) {
                    if (autoAdvanceWhenReady && _activeTrack.value?.id == seed.id) {
                        playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
                    }
                    return@launch
                }

                var addedAny = false
                val preferredArtists = (
                    recentHistory.value.take(20).map { it.track.artist } +
                        favoriteTracks.value.take(20).map { it.artist }
                    ).toSet()
                val recentSnapshot = playedSessionIds.toSet()

                // Pass 1 (online-first): YouTube Music vibe-matched radio + fallback locale search
                if (seed.sourceType == SourceType.YT_MUSIC && !ytClient.isTemporarilyRateLimited()) {
                    val qSnap1 = _queue.value
                    val curIdx1 = qSnap1.indexOfFirst { it.id == seed.id }.coerceAtLeast(0)
                    val upcomingBeforeOnline = (qSnap1.size - curIdx1 - 1).coerceAtLeast(0)
                    val neededOnline = (AutoQueueRecommender.TARGET_UPCOMING_COUNT - upcomingBeforeOnline).coerceAtLeast(0)

                    if (neededOnline > 0) {
                        val onlinePool = withContext(Dispatchers.IO) {
                            val related = try {
                                ytClient.fetchRelatedTracks(seed.externalId, region)
                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                emptyList()
                            }
                            val preliminary = AutoQueueRecommender.rankAndFilterRecommendations(
                                seed = seed,
                                targetLocale = targetLocale,
                                candidates = related,
                                existingIds = qSnap1.map { it.id }.toSet(),
                                existingKeys = qSnap1.map { AutoQueueRecommender.normalizedTrackKey(it) }.toSet(),
                                recentlyPlayedIds = recentSnapshot,
                                preferredArtists = preferredArtists,
                                allowAmbiguous = true,
                                preserveInputOrder = true,
                                limit = neededOnline
                            )
                            if (preliminary.size >= neededOnline || ytClient.isTemporarilyRateLimited()) {
                                preliminary
                            } else {
                                val combined = related.toMutableList()
                                val queries = AutoQueueRecommender.buildFallbackSearchQueries(seed, targetLocale)
                                for (query in queries.take(2)) {
                                    if (!isActive || ytClient.isTemporarilyRateLimited()) break
                                    val bundle = try {
                                        ytClient.search(query, SearchFilterMode.SONGS, region)
                                    } catch (ce: kotlinx.coroutines.CancellationException) {
                                        throw ce
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (bundle != null && bundle.tracks.isNotEmpty()) {
                                        combined.addAll(bundle.tracks)
                                    }
                                }
                                combined
                            }
                        }
                        if (!isActive || _activeTrack.value?.id != seed.id) return@launch

                        val qSnap2 = _queue.value
                        val onlinePicked = AutoQueueRecommender.rankAndFilterRecommendations(
                            seed = seed,
                            targetLocale = targetLocale,
                            candidates = onlinePool,
                            existingIds = qSnap2.map { it.id }.toSet(),
                            existingKeys = qSnap2.map { AutoQueueRecommender.normalizedTrackKey(it) }.toSet(),
                            recentlyPlayedIds = recentSnapshot,
                            preferredArtists = preferredArtists,
                            allowAmbiguous = true,
                            preserveInputOrder = true,
                            limit = neededOnline
                        )
                        if (onlinePicked.isNotEmpty() && _activeTrack.value?.id == seed.id) {
                            withContext(Dispatchers.IO) {
                                runCatching { dao.upsertTracksPreservingMeta(onlinePicked) }
                            }
                            if (!isActive || _activeTrack.value?.id != seed.id) return@launch
                            val merged = (_queue.value + onlinePicked).distinctBy { it.id }
                            onlinePicked.forEach { autoQueuedIds.add(it.id) }
                            _queue.value = merged
                            addedAny = true
                        }
                    }
                }

                // Pass 2 (offline/gap fallback): strict locale & script-matched local DB/memory recommendations
                val qSnap3 = _queue.value
                val curIdx3 = qSnap3.indexOfFirst { it.id == seed.id }.coerceAtLeast(0)
                val upcomingAfterOnline = (qSnap3.size - curIdx3 - 1).coerceAtLeast(0)
                val neededFallback = (AutoQueueRecommender.TARGET_UPCOMING_COUNT - upcomingAfterOnline).coerceAtLeast(0)
                if (neededFallback > 0) {
                    val localCandidates = withContext(Dispatchers.IO) {
                        val dbPool = runCatching { dao.getRandomAvailableTracks(120) }.getOrDefault(emptyList())
                        dbPool + _homeState.value.tracks + favoriteTracks.value + recentHistory.value.map { it.track }
                    }
                    if (!isActive || _activeTrack.value?.id != seed.id) return@launch

                    val qSnap4 = _queue.value
                    val localPicked = AutoQueueRecommender.rankAndFilterRecommendations(
                        seed = seed,
                        targetLocale = targetLocale,
                        candidates = localCandidates,
                        existingIds = qSnap4.map { it.id }.toSet(),
                        existingKeys = qSnap4.map { AutoQueueRecommender.normalizedTrackKey(it) }.toSet(),
                        recentlyPlayedIds = recentSnapshot,
                        preferredArtists = preferredArtists,
                        allowAmbiguous = false,
                        limit = neededFallback
                    )
                    if (localPicked.isNotEmpty() && _activeTrack.value?.id == seed.id) {
                        val merged = (_queue.value + localPicked).distinctBy { it.id }
                        localPicked.forEach { autoQueuedIds.add(it.id) }
                        _queue.value = merged
                        addedAny = true
                    }
                }

                if (autoAdvanceWhenReady && _activeTrack.value?.id == seed.id) {
                    if (addedAny) {
                        advanceToNextTrack(fromCompletion = true)
                    } else {
                        playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep playback resilient even when offline or rate-limited
                if (autoAdvanceWhenReady && _activeTrack.value?.id == seed.id) {
                    playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
                }
            } finally {
                _autoQueueLoading.value = false
            }
        }
    }

    fun togglePlayPause() {
        restoredFromDiskOnly = false
        val state = playbackStore.model.value.state
        when (state) {
            PlaybackLifecycleState.PLAYING,
            PlaybackLifecycleState.BUFFERING -> {
                if (isPlaylistMixBridging) {
                    abortPlaylistMixBridge("user_pause")
                    runCatching { mediaController?.pause() }
                }
                persistLastPlayed(_activeTrack.value?.id, _playbackPositionMs.value, force = true)
                playbackStore.dispatch(PlaybackEvent.Pause)
            }
            PlaybackLifecycleState.PAUSED -> {
                if (_activePlaylistAutomixId.value != null) {
                    prioritizeNextMixStage = true
                }
                val reloadId = needsReloadTrackIdAfterBridgeAbort
                val active = _activeTrack.value
                val ctrlMediaId = mediaController?.currentMediaItem?.mediaId
                val spliceInFlight = container.mixBridgeCoordinator.isSpliceActiveOrSplicing()
                val needsColdReload = active != null && !spliceInFlight && (reloadId == active.id || ctrlMediaId != active.id)
                if (needsColdReload) {
                    if (reloadId == active.id) needsReloadTrackIdAfterBridgeAbort = null
                    pendingResumeTrackId = active.id
                    pendingResumePositionMs = _playbackPositionMs.value.coerceAtLeast(0L)
                    playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(active.id, active.durationMs))
                } else {
                    playbackStore.dispatch(PlaybackEvent.Resume)
                }
            }
            PlaybackLifecycleState.ERROR, PlaybackLifecycleState.ENDED -> {
                _activeTrack.value?.let {
                    playTrack(
                        track = it,
                        queueContext = _queue.value,
                        fromMixedPlaylistId = _activePlaylistAutomixId.value,
                        mixedBlendSec = activePlaylistBlendSec,
                        fromPlaylistId = _activePlaylistContextId.value
                    )
                }
            }
            else -> Unit
        }
    }

    fun seekTo(targetMs: Long) {
        restoredFromDiskOnly = false
        val safeTarget = targetMs.coerceAtLeast(0L)
        val clipOffset = container.mixBridgeCoordinator.activeClipOffsetMs
        val armedNow = container.mixBridgeCoordinator.armedPlan
        val activeMixPlId = _activePlaylistAutomixId.value
        val curTrack = _activeTrack.value
        val keepArmedSplice = armedNow != null &&
            !container.mixBridgeCoordinator.isSpliceActiveOrSplicing() &&
            safeTarget >= clipOffset &&
            safeTarget < armedNow.triggerPosAMs - 200L
        val keepInFlightStage = activeMixPlId != null &&
            curTrack != null &&
            !isPlaylistMixBridging &&
            stagingEdgeKey?.playlistId == activeMixPlId &&
            automixStageJob?.isActive == true &&
            safeTarget >= clipOffset
        if (isPlaylistMixBridging || !keepArmedSplice) {
            val savedStageJob = if (keepInFlightStage) automixStageJob else null
            val savedStagingEdge = if (keepInFlightStage) stagingEdgeKey else null
            abortPlaylistMixBridge("user_seek", keepStageJob = keepInFlightStage)
            if (keepInFlightStage) {
                automixStageJob = savedStageJob
                stagingEdgeKey = savedStagingEdge
            }
        }
        if (activeMixPlId != null) {
            prioritizeNextMixStage = true
        }
        shouldPlayAfterSeek = playbackStore.model.value.state == PlaybackLifecycleState.PLAYING
        lastHandoffMonotonicFloorMs = -1L
        lastHandoffMonotonicTrackId = null
        lastSpliceUiTrackId = null
        lastSpliceUiPosBMs = -1L
        lastSpliceUiPosAMs = -1L
        lastUserSeekTrackId = _activeTrack.value?.id
        lastUserSeekTargetMs = safeTarget
        lastUserSeekWallMs = SystemClock.elapsedRealtime()
        lastPolledProgressTrackId = _activeTrack.value?.id
        lastPolledProgressMs = safeTarget
        lastPolledProgressWallMs = SystemClock.elapsedRealtime()
        suspectJumpCount = 0
        persistLastPlayed(_activeTrack.value?.id, safeTarget, force = true)
        if (clipOffset > 0L && curTrack != null && safeTarget < clipOffset) {
            container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
            container.mixBridgeCoordinator.activeClipOffsetMs = 0L
            pendingResumeTrackId = curTrack.id
            pendingResumePositionMs = safeTarget
            _playbackPositionMs.value = safeTarget
            playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(curTrack.id, curTrack.durationMs))
            return
        }
        if (curTrack != null && activeMixPlId != null) {
            val dur = mediaController?.duration?.takeIf { it > 0L }?.let { clipOffset + it }
                ?: playbackStore.model.value.durationMs.takeIf { it > 0L }
                ?: curTrack.durationMs
            val curMode = playbackStore.model.value.playbackMode
            val nextTr = resolveNextAutomixTrack(curTrack, curMode)
                ?: resolveNextAutomixTrack(curTrack, PlaybackMode.REPEAT_ALL)
            val edgeInfo = resolveAutomixEdgeInfo(activeMixPlId, curTrack, nextTr)
            val resetWindowMs = edgeInfo?.let { maxOf(it.estimatedTriggerFromEndMs, it.fadeWindowMs) } ?: 0L
            val remainingAfterSeek = (dur - safeTarget).coerceAtLeast(0L)
            val shouldReset = edgeInfo != null && shouldResetAutomixOnSeek(
                durationMs = dur,
                targetMs = safeTarget,
                resetWindowMs = resetWindowMs,
                skipFade = edgeInfo.skipFade
            )
            if (shouldReset) {
                val edge = edgeInfo!!
                if (automixEdgeStates[edge.edgeKey] != null) {
                    automixEdgeStates[edge.edgeKey] = AutomixTransitionState.PENDING
                    if (activeAutomixEdgeKey == edge.edgeKey) {
                        activeAutomixEdgeKey = null
                    }
                }
                if (nextTr != null) {
                    val legacyEdgeKey = MixTransitionKeys.legacyTrackEdgeKey(curTrack.id, nextTr.id)
                    if (automixEdgeStates[legacyEdgeKey] != null) {
                        automixEdgeStates[legacyEdgeKey] = AutomixTransitionState.PENDING
                        if (activeAutomixEdgeKey == legacyEdgeKey) {
                            activeAutomixEdgeKey = null
                        }
                    }
                }
                val prevFailed = failedStageEdgeKey
                if (prevFailed != null && prevFailed.playlistId == activeMixPlId) {
                    val failedItemKey = prevFailed.itemEdgeKey
                    if (automixEdgeStates[failedItemKey] != null) {
                        automixEdgeStates[failedItemKey] = AutomixTransitionState.PENDING
                    }
                    if (activeAutomixEdgeKey == failedItemKey) {
                        activeAutomixEdgeKey = null
                    }
                    failedStageEdgeKey = null
                }
                if (stagingEdgeKey?.playlistId == activeMixPlId ||
                    stagedPlaylistTransition?.edgeKey?.playlistId == activeMixPlId
                ) {
                    automixStageJob?.cancel()
                    automixStageJob = null
                    stagingEdgeKey = null
                    stagedPlaylistTransition = null
                }
                if (automixFadeInUntilWallMs > 0L) {
                    val doneKey = activeAutomixEdgeKey
                    if (doneKey != null && doneKey != edge.edgeKey &&
                        automixEdgeStates[doneKey] == AutomixTransitionState.ACTIVE
                    ) {
                        automixEdgeStates[doneKey] = AutomixTransitionState.COMPLETED
                        runCatching { Log.d("SpofyMixAudit", "onTransitionComplete pairKey=$doneKey") }
                    }
                    if (doneKey != edge.edgeKey) {
                        activeAutomixEdgeKey = null
                    }
                    automixFadeInUntilWallMs = 0L
                    runCatching { mediaController?.volume = 1f }
                } else if (activeAutomixEdgeKey != null && automixEdgeStates[activeAutomixEdgeKey] != null) {
                    automixEdgeStates[activeAutomixEdgeKey!!] = AutomixTransitionState.PENDING
                    activeAutomixEdgeKey = null
                }
            } else if (safeTarget == 0L && remainingAfterSeek >= 0L) {
                if (failedStageEdgeKey?.playlistId == activeMixPlId) {
                    failedStageEdgeKey = null
                }
                if (stagingEdgeKey?.playlistId == activeMixPlId ||
                    stagedPlaylistTransition?.edgeKey?.playlistId == activeMixPlId
                ) {
                    automixStageJob?.cancel()
                    automixStageJob = null
                    stagingEdgeKey = null
                    stagedPlaylistTransition = null
                }
                if (automixFadeInUntilWallMs > 0L) {
                    automixFadeInUntilWallMs = 0L
                    runCatching { mediaController?.volume = 1f }
                }
            }
        }
        _playbackPositionMs.value = safeTarget
        if (curTrack != null && needsReloadTrackIdAfterBridgeAbort == curTrack.id) {
            needsReloadTrackIdAfterBridgeAbort = null
            pendingResumeTrackId = curTrack.id
            pendingResumePositionMs = safeTarget
            playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(curTrack.id, curTrack.durationMs))
            return
        }
        playbackStore.dispatch(PlaybackEvent.Seek(safeTarget))
    }

    fun cyclePlaybackMode() {
        val modes = PlaybackMode.entries
        val cur = playbackStore.model.value.playbackMode
        val next = modes[(modes.indexOf(cur) + 1) % modes.size]
        playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(next))
    }

    fun toggleShuffle() {
        val cur = playbackStore.model.value.playbackMode
        val next = if (cur == PlaybackMode.SHUFFLE) PlaybackMode.SEQUENTIAL else PlaybackMode.SHUFFLE
        if (next == PlaybackMode.SHUFFLE) {
            val active = _activeTrack.value
            val q = _queue.value
            val idx = if (active != null) q.indexOfFirst { it.id == active.id } else -1
            if (idx >= 0 && idx < q.lastIndex) {
                val head = q.take(idx + 1)
                val tail = q.drop(idx + 1).shuffled()
                _queue.value = head + tail
                active?.id?.let { warmNextTrackStream(it) }
            }
        }
        playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(next))
    }

    fun cycleRepeatMode() {
        val cur = playbackStore.model.value.playbackMode
        val next = when (cur) {
            PlaybackMode.REPEAT_ALL -> PlaybackMode.REPEAT_ONE
            PlaybackMode.REPEAT_ONE -> PlaybackMode.SEQUENTIAL
            PlaybackMode.SEQUENTIAL, PlaybackMode.SHUFFLE -> PlaybackMode.REPEAT_ALL
        }
        playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(next))
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        _sleepTimerEndOfTrack.value = false
        val safeMin = minutes.coerceIn(1, 180)
        val targetMs = safeMin * 60_000L
        _sleepTimerRemainingMs.value = targetMs
        sleepTimerJob = viewModelScope.launch(Dispatchers.Main) {
            var remaining = targetMs
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _sleepTimerRemainingMs.value = remaining
            }
            if (isActive) {
                _sleepTimerRemainingMs.value = null
                playbackStore.dispatch(PlaybackEvent.Pause)
                showBanner("Pengatur waktu selesai. Pemutaran dijeda.")
            }
        }
        showBanner("Pengatur waktu diatur ke $safeMin menit.")
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        _sleepTimerRemainingMs.value = null
        _sleepTimerEndOfTrack.value = true
        showBanner("Pemutaran akan berhenti di akhir lagu ini.")
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingMs.value = null
        _sleepTimerEndOfTrack.value = false
        showBanner("Pengatur waktu dimatikan.")
    }

    fun playTrackByIdIfCached(trackId: String, onNotFound: () -> Unit = {}) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { dao.getTrackById(trackId) }.getOrNull()
            }
            if (found != null) {
                playTrack(found)
            } else {
                onNotFound()
            }
        }
    }

    fun skipNext() {
        _lastNavDirection.value = 1
        automixEdgeStates.clear()
        activeAutomixEdgeKey = null
        automixFadeInUntilWallMs = 0L
        runCatching { mediaController?.volume = 1f }
        advanceToNextTrack(fromCompletion = false)
    }

    fun skipPrevious() {
        val q = _queue.value
        val cur = _activeTrack.value ?: return
        if (_playbackPositionMs.value > 4_000L) {
            seekTo(0L)
            return
        }
        _lastNavDirection.value = -1
        val idx = q.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx > 0) idx - 1 else q.lastIndex.coerceAtLeast(0)
        q.getOrNull(prevIdx)?.let {
            playTrack(
                track = it,
                queueContext = q,
                fromMixedPlaylistId = _activePlaylistAutomixId.value,
                mixedBlendSec = activePlaylistBlendSec,
                fromPlaylistId = _activePlaylistContextId.value
            )
        }
    }

    private fun advanceToNextTrack(fromCompletion: Boolean) {
        _lastNavDirection.value = 1
        restoredFromDiskOnly = false
        playTrackSeq.incrementAndGet()
        playTrackJob?.cancel()
        lastHandoffMonotonicFloorMs = -1L
        lastHandoffMonotonicTrackId = null
        lastTrackSwitchWallMs = SystemClock.elapsedRealtime()
        lastSpliceUiTrackId = null
        lastSpliceUiPosBMs = -1L
        lastSpliceUiPosAMs = -1L
        lastPolledProgressTrackId = null
        lastPolledProgressMs = -1L
        lastPolledProgressWallMs = 0L
        suspectJumpCount = 0
        clearSeekGuard()
        if (!fromCompletion) {
            _playbackPositionMs.value = 0L
            abortPlaylistMixBridge("manual_next")
        }
        val preservePendingResume = fromCompletion && pendingResumeTrackId != null
        if (!preservePendingResume) {
            pendingResumeTrackId = null
            pendingResumePositionMs = null
        }
        forceOpusFallbackTrackId = null
        failedUrlToExclude = null
        shouldPlayAfterSeek = false
        if (fromCompletion && _sleepTimerEndOfTrack.value) {
            _sleepTimerEndOfTrack.value = false
            activeAutomixEdgeKey = null
            automixFadeInUntilWallMs = 0L
            runCatching { mediaController?.volume = 1f }
            playbackStore.dispatch(PlaybackEvent.Pause)
            showBanner("Pengatur waktu selesai di akhir lagu.")
            return
        }
        if (!fromCompletion) {
            automixEdgeStates.clear()
            activeAutomixEdgeKey = null
            automixFadeInUntilWallMs = 0L
            runCatching { mediaController?.volume = 1f }
        }
        val q = _queue.value
        val cur = _activeTrack.value
        if (q.isEmpty() || cur == null) {
            if (fromCompletion) playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
            return
        }
        val curIdx = q.indexOfFirst { it.id == cur.id }
        val mode = playbackStore.model.value.playbackMode
        val allowAutoQueue = PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(
            playlistId = _activePlaylistContextId.value,
            playlistAutoplayEnabled = effectivePlaylistAutoplayEnabled()
        )
        recordPlayedSessionId(cur.id)
        var exhaustedShuffle = false
        val nextTrack = when (mode) {
            PlaybackMode.REPEAT_ONE -> cur
            PlaybackMode.SHUFFLE -> {
                val upcoming = q.getOrNull(curIdx + 1)
                if (upcoming != null && upcoming.id != cur.id) {
                    upcoming
                } else {
                    val allUnplayed = q.filter { it.id != cur.id && it.id !in playedSessionIds }
                    if (allUnplayed.isNotEmpty()) {
                        allUnplayed.random()
                    } else {
                        exhaustedShuffle = true
                        val others = q.filter { it.id != cur.id }
                        if (others.isNotEmpty()) {
                            playedSessionIds.clear()
                            playedSessionIds.add(cur.id)
                            others.random()
                        } else if (!allowAutoQueue && q.isNotEmpty()) {
                            q.first()
                        } else {
                            null
                        }
                    }
                }
            }
            PlaybackMode.REPEAT_ALL -> q[(curIdx + 1) % q.size]
            PlaybackMode.SEQUENTIAL -> q.getOrNull(curIdx + 1)
                ?: if (!allowAutoQueue && q.isNotEmpty()) q.first() else null
        }
        if (mode == PlaybackMode.SHUFFLE && nextTrack != null && nextTrack.id != cur.id && curIdx >= 0) {
            val nextIdx = q.indexOfFirst { it.id == nextTrack.id }
            if (nextIdx > curIdx + 1) {
                val reordered = q.toMutableList()
                val picked = reordered.removeAt(nextIdx)
                reordered.add(curIdx + 1, picked)
                _queue.value = reordered
            }
        }
        if (mode == PlaybackMode.REPEAT_ONE) {
            automixFadeInUntilWallMs = 0L
            runCatching { mediaController?.volume = 1f }
        }
        if (nextTrack != null) {
            if (fromCompletion) {
                val curState = playbackStore.model.value.state
                if (curState != PlaybackLifecycleState.PLAYING && curState != PlaybackLifecycleState.BUFFERING) {
                    return
                }
                if (nextTrack.id != cur.id) {
                    val nextIdx = q.indexOfFirst { it.id == nextTrack.id }
                    val wrappedLoop = PlaylistPlaybackHelper.shouldResetCompletedEdgesOnWrap(curIdx, nextIdx)
                    val activeFadeKey = if (automixFadeInUntilWallMs > 0L) activeAutomixEdgeKey else null
                    if (wrappedLoop) {
                        automixEdgeStates.keys.removeAll { it != activeFadeKey }
                        if (activeFadeKey == null) activeAutomixEdgeKey = null
                        automixStageJob?.cancel()
                        automixStageJob = null
                        stagedPlaylistTransition = null
                        stagingEdgeKey = null
                        failedStageEdgeKey = null
                    } else {
                        val curMixPlId = _activePlaylistAutomixId.value
                        val prevEntryIds = if (curMixPlId != null) {
                            allPlaylistTracksMap.value[curMixPlId].orEmpty()
                                .filter { it.track.id == cur.id || it.track.id == nextTrack.id }
                                .map { it.entryId }
                                .toSet()
                        } else {
                            emptySet()
                        }
                        fun isStaleEdge(edge: MixEdgeKey?): Boolean =
                            edge != null && (
                                edge.outgoingItemId == cur.id ||
                                    edge.outgoingItemId == nextTrack.id ||
                                    edge.outgoingItemId in prevEntryIds
                                )
                        if (isStaleEdge(failedStageEdgeKey)) failedStageEdgeKey = null
                        if (isStaleEdge(stagingEdgeKey) || isStaleEdge(stagedPlaylistTransition?.edgeKey)) {
                            automixStageJob?.cancel()
                            automixStageJob = null
                            stagingEdgeKey = null
                            stagedPlaylistTransition = null
                        }
                        automixEdgeStates.keys.removeAll { key ->
                            key != activeFadeKey && (
                                key.startsWith("${nextTrack.id}->") ||
                                    (curMixPlId != null && prevEntryIds.any { eid -> key.startsWith("$eid->") })
                                )
                        }
                    }
                }
            }
            if (nextTrack.id != autoRecoveredTrackId) {
                autoRecoveredTrackId = null
                autoRecoverAttempts = 0
                autoRecoverAnchorPosMs = -1L
            }
            trackPlayStartedWallMs = System.currentTimeMillis()
            recordPlayedSessionId(nextTrack.id)
            autoQueuedIds.remove(nextTrack.id)
            _playbackPositionMs.value = 0L
            _activeTrack.value = nextTrack
            persistLastPlayed(nextTrack.id, 0L, force = true)
            loadLyricsForTrack(nextTrack)
            if (fromCompletion) {
                playbackStore.dispatch(PlaybackEvent.EndOfTrack(nextTrack.id, nextTrack.durationMs))
            } else {
                playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(nextTrack.id, nextTrack.durationMs))
            }
            val latestQ = _queue.value
            val latestIdx = latestQ.indexOfFirst { it.id == nextTrack.id }.coerceAtLeast(0)
            val remainingUpcoming = (latestQ.size - latestIdx - 1).coerceAtLeast(0)
            if (allowAutoQueue && (exhaustedShuffle || remainingUpcoming < AutoQueueRecommender.REFILL_THRESHOLD_COUNT)) {
                refillSmartQueue(seed = nextTrack)
            }
        } else if (mode == PlaybackMode.SEQUENTIAL || mode == PlaybackMode.SHUFFLE) {
            if (fromCompletion) {
                val curState = playbackStore.model.value.state
                if (curState != PlaybackLifecycleState.PLAYING && curState != PlaybackLifecycleState.BUFFERING) {
                    return
                }
            }
            if (allowAutoQueue) {
                refillSmartQueue(seed = cur, autoAdvanceWhenReady = fromCompletion)
                if (!fromCompletion) {
                    showBanner("Mencari lagu rekomendasi berikutnya...")
                }
            } else if (fromCompletion) {
                playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
            }
        } else if (fromCompletion) {
            playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
        }
    }

    private suspend fun resolvePlayableTrack(
        trackId: String,
        isPreload: Boolean = false
    ): Result<ResolvedPlayableTrack> {
        val useOpusFallback = forceOpusFallbackTrackId == trackId
        val forceFresh = forceFreshStreamTrackId == trackId || useOpusFallback
        val excludeUrl = if (forceFresh) failedUrlToExclude else null
        if (useOpusFallback) forceOpusFallbackTrackId = null
        if (forceFreshStreamTrackId == trackId) forceFreshStreamTrackId = null
        if (forceFresh) failedUrlToExclude = null
        return container.resolvePlayableTrack(
            trackId = trackId,
            region = userPrefs.value.chartRegion,
            fallbackTrack = _activeTrack.value,
            fallbackQueue = _queue.value,
            isPreload = isPreload,
            forceFresh = forceFresh,
            useOpusFallback = useOpusFallback,
            excludeUrl = excludeUrl
        )
    }

    private fun buildMediaItem(track: TrackEntity, resolvedUri: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(resolvedUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUri?.let { Uri.parse(it) })
                    .build()
            )
            .build()

    private fun prepareNextTrackPausedAt(nextTrack: TrackEntity, startPositionMs: Long) {
        prepareNextTrackJob?.cancel()
        preloadedNextTrackId = null
        preloadedNextTrackReady = false
        val targetStart = startPositionMs.coerceAtLeast(0L)
        preloadedNextTrackTargetMs = targetStart
        DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
        prepareNextTrackJob = viewModelScope.launch {
            var pinnedPath: String? = null
            try {
                val resolved = resolvePlayableTrack(nextTrack.id, isPreload = true).getOrNull() ?: return@launch
                pinnedPath = resolved.studioMediaPath
                if (!isPlaylistMixBridging || bridgingTargetTrack?.id != nextTrack.id) {
                    DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                    return@launch
                }
                val item = buildMediaItem(resolved.track, resolved.uri)
                withContext(Dispatchers.Main) {
                    if (!isPlaylistMixBridging || bridgingTargetTrack?.id != nextTrack.id) {
                        DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                        return@withContext
                    }
                    val ctrl = mediaController ?: run {
                        DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                        return@withContext
                    }
                    ctrl.volume = 0f
                    ctrl.playWhenReady = false
                    ctrl.setMediaItem(item, targetStart)
                    ctrl.prepare()
                    preloadedNextTrackId = resolved.track.id
                    if (ctrl.playbackState == Player.STATE_READY &&
                        ctrl.currentMediaItem?.mediaId == resolved.track.id
                    ) {
                        preloadedNextTrackReady = true
                    }
                }
            } catch (ce: CancellationException) {
                DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                throw ce
            }
        }
    }

    private fun abortPlaylistMixBridge(reason: String, keepStageJob: Boolean = false) {
        val wasBridging = isPlaylistMixBridging
        val switchedAlready = hasSwitchedUiToNextDuringBridge
        val resumeBPos = lastBridgeDeckBPosMs.coerceAtLeast(0L)
        val wasPreloadedId = preloadedNextTrackId
        val savedTargetMs = preloadedNextTrackTargetMs
        val keepSingleSinkSpliceOnPause = reason == "user_pause" || reason == "service_pause"
        if (!keepSingleSinkSpliceOnPause) {
            spliceArmJob?.cancel()
            spliceArmJob = null
            spliceArmEdgeKey = null
            spliceHandledUiEdgeKey = null
            spliceFallbackEdgeKey = null
            lastHandoffMonotonicFloorMs = -1L
            lastHandoffMonotonicTrackId = null
            lastSpliceUiTrackId = null
            lastSpliceUiPosBMs = -1L
            lastSpliceUiPosAMs = -1L
            container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
            if (reason == "play_track" || reason == "manual_next" || reason == "open_editor") {
                container.mixBridgeCoordinator.activeClipOffsetMs = 0L
            }
        }
        if (!keepStageJob) {
            automixStageJob?.cancel()
            automixStageJob = null
            stagedPlaylistTransition = null
            stagingEdgeKey = null
        }
        prepareNextTrackJob?.cancel()
        prepareNextTrackJob = null
        failedStageEdgeKey = null
        preloadedNextTrackId = null
        preloadedNextTrackReady = false
        preloadedNextTrackTargetMs = 0L
        hasSwitchedUiToNextDuringBridge = false
        lastBridgeDeckBPosMs = 0L
        setPlaylistMixBridging(false)
        bridgingTargetTrack = null
        bridgingHandoffPosBMs = 0L
        val activeId = _activeTrack.value?.id
        val ctrl = mediaController
        val ctrlItemId = ctrl?.currentMediaItem?.mediaId
        if (wasBridging && activeId != null && ctrlItemId == activeId && wasPreloadedId == activeId) {
            DualDeckStudioEngine.promotePreloadedPinToActive()
            if (switchedAlready && (reason == "user_pause" || reason == "service_pause") &&
                abs(resumeBPos - savedTargetMs) > 250L
            ) {
                runCatching { ctrl.seekTo(resumeBPos) }
                _playbackPositionMs.value = resumeBPos
            }
        } else {
            DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
        }
        if (wasBridging) {
            runCatching { Log.d("SpofyMixAudit", "playlistBridgeAbort reason=$reason") }
            if (activeId != null && ctrlItemId != null && ctrlItemId != activeId &&
                reason != "manual_next" && reason != "play_track" && reason != "open_editor"
            ) {
                needsReloadTrackIdAfterBridgeAbort = activeId
                if (switchedAlready) {
                    _playbackPositionMs.value = resumeBPos
                }
            }
        }
        if (container.isPlaylistMixEngineInitialized) {
            playlistMixEngine.stopPlaylistTransition()
            playlistMixEngine.releasePlaylistTransitionBuffers()
        }
        runCatching { ctrl?.volume = 1f }
    }

    private fun invalidateStagedTransition(
        playlistId: String,
        outgoingItemId: String,
        incomingItemId: String,
        fromTrackId: String? = null,
        toTrackId: String? = null
    ) {
        val targetKey = MixEdgeKey(playlistId, outgoingItemId, incomingItemId)
        val legacyKey = if (fromTrackId != null && toTrackId != null) {
            MixEdgeKey(playlistId, fromTrackId, toTrackId)
        } else {
            null
        }
        fun matchesEdge(edge: MixEdgeKey?): Boolean =
            edge != null && (edge == targetKey || (legacyKey != null && edge == legacyKey))
        val stagedMatches = stagedPlaylistTransition?.let { st ->
            matchesEdge(st.edgeKey) || (
                fromTrackId != null && toTrackId != null &&
                    st.edgeKey.playlistId == playlistId &&
                    st.fromTrack.id == fromTrackId &&
                    st.toTrack.id == toTrackId
                )
        } == true
        if (stagedMatches || matchesEdge(stagingEdgeKey) || matchesEdge(failedStageEdgeKey)) {
            automixStageJob?.cancel()
            automixStageJob = null
            stagedPlaylistTransition = null
            stagingEdgeKey = null
            failedStageEdgeKey = null
            failedStageAtWallMs = 0L
        }
        val armedMatches = container.mixBridgeCoordinator.armedPlan?.let { matchesEdge(it.edgeKey) } == true
        if (matchesEdge(spliceArmEdgeKey) || matchesEdge(spliceFallbackEdgeKey) || armedMatches) {
            spliceArmJob?.cancel()
            spliceArmJob = null
            if (matchesEdge(spliceArmEdgeKey)) spliceArmEdgeKey = null
            if (matchesEdge(spliceFallbackEdgeKey)) spliceFallbackEdgeKey = null
            if (armedMatches && !container.mixBridgeCoordinator.isSpliceActiveOrSplicing()) {
                container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
            }
        }
        val itemKey = targetKey.itemEdgeKey
        if (automixEdgeStates[itemKey] != null && automixEdgeStates[itemKey] != AutomixTransitionState.PENDING) {
            automixEdgeStates[itemKey] = AutomixTransitionState.PENDING
            if (activeAutomixEdgeKey == itemKey) activeAutomixEdgeKey = null
        }
        if (legacyKey != null) {
            val legacyEdgeStr = legacyKey.itemEdgeKey
            if (automixEdgeStates[legacyEdgeStr] != null && automixEdgeStates[legacyEdgeStr] != AutomixTransitionState.PENDING) {
                automixEdgeStates[legacyEdgeStr] = AutomixTransitionState.PENDING
                if (activeAutomixEdgeKey == legacyEdgeStr) activeAutomixEdgeKey = null
            }
        }
    }

    /**
     * Keeps live mix staging, armed splices, and edge states synchronized whenever any
     * playlist is created/edited/reordered/deleted or has its Mix mode toggled.
     */
    private fun invalidatePlaylistMixState(
        playlistId: String,
        clearAllEdges: Boolean,
        clearActiveIfMatches: Boolean = false
    ) {
        val matchesActive = _activePlaylistAutomixId.value == playlistId
        val matchesStaged = stagedPlaylistTransition?.edgeKey?.playlistId == playlistId
        val matchesStaging = stagingEdgeKey?.playlistId == playlistId
        val matchesArmed = container.mixBridgeCoordinator.armedPlan?.edgeKey?.playlistId == playlistId
        if (failedStageEdgeKey?.playlistId == playlistId) {
            failedStageEdgeKey = null
            failedStageAtWallMs = 0L
        }
        if (clearActiveIfMatches && matchesActive) {
            _activePlaylistAutomixId.value = null
            automixEdgeStates.clear()
            activeAutomixEdgeKey = null
        }
        val splicingNow = container.mixBridgeCoordinator.isSpliceActiveOrSplicing()
        if ((matchesActive || matchesStaged || matchesStaging || matchesArmed) &&
            (!splicingNow || clearActiveIfMatches)
        ) {
            automixStageJob?.cancel()
            automixStageJob = null
            spliceArmJob?.cancel()
            spliceArmJob = null
            stagedPlaylistTransition = null
            stagingEdgeKey = null
            spliceArmEdgeKey = null
            spliceFallbackEdgeKey = null
            if (!splicingNow) {
                container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
            }
            if (clearAllEdges && matchesActive) {
                automixEdgeStates.clear()
                activeAutomixEdgeKey = null
            }
        } else if (clearAllEdges && matchesActive && !splicingNow) {
            automixEdgeStates.clear()
            activeAutomixEdgeKey = null
        }
    }

    private suspend fun prepareAndLoadTrack(
        trackId: String,
        requestSeq: Long,
        dispatch: (PlaybackEvent) -> Unit
    ) {
        val resolvedResult = resolvePlayableTrack(trackId)

        if (playbackRequestSeq.get() != requestSeq) return
        val resolved = resolvedResult.getOrElse { err ->
            val raw = err.message.orEmpty()
            val code = raw.substringBefore('|', "403_STREAM_RESOLVE")
            val msg = raw.substringAfter('|', "Lagu gagal dimuat. Coba lagi.")
            dispatch(PlaybackEvent.PlaybackFailed(code, msg))
            return
        }
        val updatedTrack = resolved.track
        val resolvedUri = resolved.uri

        _activeTrack.value = updatedTrack
        refreshSignalPath(updatedTrack)

        val mediaItem = buildMediaItem(updatedTrack, resolvedUri)

        viewModelScope.launch(Dispatchers.Main) {
            if (playbackRequestSeq.get() != requestSeq) return@launch
            var ctrl = mediaController
            if (ctrl == null) {
                val future = controllerFuture
                if (future != null) {
                    val awaited = kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                        withContext(Dispatchers.IO) { runCatching { future.get() }.getOrNull() }
                    }
                    ctrl = mediaController ?: awaited
                }
            }
            if (playbackRequestSeq.get() != requestSeq) return@launch
            if (ctrl == null) {
                dispatch(PlaybackEvent.PlaybackFailed("MEDIA_CTRL_NULL", "Layanan audio belum siap."))
                return@launch
            }
            ctrl.setMediaItem(mediaItem)
            ctrl.prepare()
            val curState = playbackStore.model.value.state
            ctrl.playWhenReady = curState == PlaybackLifecycleState.BUFFERING || curState == PlaybackLifecycleState.PLAYING
            warmNextTrackStream(updatedTrack.id)
        }
    }

    private fun warmNextTrackStream(currentTrackId: String) {
        prewarmJob?.cancel()
        if (playbackStore.model.value.playbackMode == PlaybackMode.REPEAT_ONE) return
        val list = _queue.value
        val curIdx = list.indexOfFirst { it.id == currentTrackId }
        val nextTrack = if (curIdx >= 0 && curIdx + 1 < list.size) list[curIdx + 1] else return
        if (nextTrack.sourceType != SourceType.YT_MUSIC) return

        prewarmJob = viewModelScope.launch(Dispatchers.IO) {
            delay(12_000L)
            if (ytClient.isTemporarilyRateLimited()) return@launch
            if (playbackStore.model.value.state != PlaybackLifecycleState.PLAYING) return@launch
            val offline = dao.getOfflineAsset(nextTrack.id)
            if (offline != null && offline.status == OfflineStatus.CACHED_VERIFIED) return@launch
            val now = System.currentTimeMillis()
            val reuseUrl = nextTrack.streamOrUri.takeIf {
                it.startsWith("https://") &&
                    !it.contains("music.youtube.com/watch") &&
                    (nextTrack.streamExpiresAtMs ?: 0L) > now + 60_000L
            }
            val url = reuseUrl ?: runCatching {
                val resolved = ytClient.resolveAudioStream(
                    videoIdOrUrl = nextTrack.externalId,
                    region = userPrefs.value.chartRegion,
                    fallbackTitle = nextTrack.title,
                    fallbackArtist = nextTrack.artist,
                    fallbackDurationMs = nextTrack.durationMs
                )
                val updated = nextTrack.copy(
                    codec = resolved.codec,
                    bitrateKbps = resolved.bitrateKbps,
                    sampleRateHz = resolved.sampleRateHz,
                    streamOrUri = resolved.streamUrl,
                    streamExpiresAtMs = resolved.expiresAtMs
                )
                runCatching { dao.upsertTracksPreservingMeta(listOf(updated)) }
                resolved.streamUrl
            }.getOrNull()
            if (!url.isNullOrBlank()) {
                YouTubeChunkedDownloader.prewarmStream(getApplication(), container.okHttpClient, url)
            }
        }
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch(Dispatchers.Main) {
            var cachedSpliceFromTrack: TrackEntity? = null
            while (isActive) {
                val ctrl = mediaController
                val model = playbackStore.model.value
                if (isPlaylistMixBridging) {
                    delay(100L)
                    continue
                }
                if (ctrl != null && model.state == PlaybackLifecycleState.PLAYING) {
                    val spliceSnap = container.mixBridgeCoordinator.getProgressSnapshot()
                    if (spliceSnap != null) {
                        val sp = spliceSnap.plan
                        val resolvedFrom = _activeTrack.value?.takeIf { it.id == sp.fromTrackId }
                            ?: cachedSpliceFromTrack?.takeIf { it.id == sp.fromTrackId }
                            ?: _queue.value.firstOrNull { it.id == sp.fromTrackId }
                        if (resolvedFrom != null) cachedSpliceFromTrack = resolvedFrom
                        // Side-by-side follows exact Studio overlap window (triggerPosAMs -> mixEndInAMs).
                        val overlapActive = spliceSnap.phase != com.spofy.app.audio.dsp.MixBridgeAudioProcessor.SplicePhase.MICRO_XFADE_TO_B &&
                            spliceSnap.mixProgress < 0.995f
                        if (overlapActive) {
                            val clampedProg = spliceSnap.mixProgress.coerceIn(0f, 1f)
                            val curMix = _mixArtworkState.value
                            val crossedPromote = (curMix.progress < sp.artworkPromoteFrac) != (clampedProg < sp.artworkPromoteFrac)
                            if (!curMix.isActive ||
                                curMix.fromTrackId != sp.fromTrackId ||
                                curMix.toTrack?.id != sp.toTrack.id ||
                                crossedPromote ||
                                abs(clampedProg - curMix.progress) >= 0.04f ||
                                curMix.promoteThresholdFrac != sp.artworkPromoteFrac
                            ) {
                                _mixArtworkState.value = MixArtworkState(
                                    isActive = true,
                                    fromTrackId = sp.fromTrackId,
                                    fromTrack = resolvedFrom,
                                    toTrack = sp.toTrack,
                                    progress = clampedProg,
                                    windowStartMs = sp.triggerPosAMs,
                                    windowEndMs = sp.mixEndInAMs,
                                    promoteThresholdFrac = sp.artworkPromoteFrac
                                )
                            }
                            if (!_isMixing.value) _isMixing.value = true
                        } else if (_mixArtworkState.value.isActive || _isMixing.value) {
                            _mixArtworkState.value = MixArtworkState()
                            _isMixing.value = false
                        }
                        val uiTakeoverThreshold = sp.artworkPromoteFrac.coerceIn(0.22f, 0.85f)
                        val isMicroXfade = spliceSnap.phase == com.spofy.app.audio.dsp.MixBridgeAudioProcessor.SplicePhase.MICRO_XFADE_TO_B
                        val alreadyShowingToTrack = spliceHandledUiEdgeKey == sp.edgeKey || _activeTrack.value?.id == sp.toTrack.id
                        if (!isMicroXfade &&
                            spliceSnap.mixProgress >= uiTakeoverThreshold &&
                            spliceHandledUiEdgeKey != sp.edgeKey
                        ) {
                            spliceHandledUiEdgeKey = sp.edgeKey
                            val safePosB = spliceSnap.deckBPosMs.coerceIn(0L, sp.clipStartBMs.coerceAtLeast(0L))
                            trackPlayStartedWallMs = System.currentTimeMillis()
                            recordPlayedSessionId(sp.toTrack.id)
                            autoQueuedIds.remove(sp.toTrack.id)
                            lastSpliceUiTrackId = sp.toTrack.id
                            lastSpliceUiPosBMs = safePosB
                            clearSeekGuard()
                            _playbackPositionMs.value = safePosB
                            _activeTrack.value = sp.toTrack
                            persistLastPlayed(sp.toTrack.id, safePosB, force = true)
                            playbackStore.dispatch(
                                PlaybackEvent.ProgressTick(safePosB, sp.toTrack.durationMs)
                            )
                            loadLyricsForTrack(sp.toTrack)
                            refreshSignalPath(sp.toTrack)
                        } else if (alreadyShowingToTrack) {
                            // Never emit Song A's mixPosAMs once on Song B; allow continuous bridge dry tail past clipStartBMs.
                            val maxDurB = sp.toTrack.durationMs.takeIf { it > 0L } ?: maxOf(sp.clipStartBMs, spliceSnap.deckBPosMs)
                            val clampedB = spliceSnap.deckBPosMs.coerceIn(0L, maxDurB)
                            val floorB = maxOf(
                                if (lastSpliceUiTrackId == sp.toTrack.id && lastSpliceUiPosBMs >= 0L) lastSpliceUiPosBMs else 0L,
                                if (lastHandoffMonotonicTrackId == sp.toTrack.id && lastHandoffMonotonicFloorMs >= 0L) lastHandoffMonotonicFloorMs else 0L
                            )
                            val monoB = maxOf(floorB, clampedB)
                            lastSpliceUiTrackId = sp.toTrack.id
                            lastSpliceUiPosBMs = monoB
                            _playbackPositionMs.value = monoB
                        } else if (!isMicroXfade) {
                            val clampedA = spliceSnap.mixPosAMs.coerceIn(0L, sp.fullDurAMs.coerceAtLeast(0L))
                            val monoA = if (lastSpliceUiPosAMs >= 0L) maxOf(lastSpliceUiPosAMs, clampedA) else clampedA
                            lastSpliceUiPosAMs = monoA
                            _playbackPositionMs.value = monoA
                        }
                        delay(50L)
                        continue
                    }
                    // Guard the ~300-500 ms window after MixBridgeAudioProcessor finishes on the audio thread
                    // and before ExoPlayer posts onMediaItemTransition(AUTO) to Main so we never read stale EOF of Song A.
                    val pendingTransitionPlan = container.mixBridgeCoordinator.armedPlan
                    if (pendingTransitionPlan != null &&
                        _activeTrack.value?.id == pendingTransitionPlan.toTrack.id &&
                        ctrl.currentMediaItem?.mediaId == pendingTransitionPlan.fromTrackId
                    ) {
                        delay(50L)
                        continue
                    }
                    // Guard rapid track skips: never leak the outgoing track's position/duration into the incoming track's bar or Mix staging.
                    val ctrlMediaId = ctrl.currentMediaItem?.mediaId
                    val activeTrackId = _activeTrack.value?.id
                    if (activeTrackId != null && ctrlMediaId != null && ctrlMediaId != activeTrackId) {
                        delay(80L)
                        continue
                    }
                    val clipOffset = container.mixBridgeCoordinator.activeClipOffsetMs
                    val rawCtrlPos = ctrl.currentPosition.coerceAtLeast(0L)
                    val ctrlDur = ctrl.duration
                    val staleClipPos = clipOffset > 0L && ctrlDur > 0L && rawCtrlPos > ctrlDur + 1_000L
                    val rawPos = if (staleClipPos && lastPolledProgressTrackId == activeTrackId && lastPolledProgressMs >= 0L) {
                        lastPolledProgressMs
                    } else {
                        clipOffset + rawCtrlPos
                    }
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val maxKnownDur = (ctrlDur.takeIf { it > 0L }?.let { clipOffset + it } ?: model.durationMs)
                        .takeIf { it > 0L } ?: Long.MAX_VALUE
                    val justUserSeeked = PlaybackPositionGuard.isUserSeekGuardActive(
                        activeTrackId = activeTrackId,
                        lastSeekTrackId = lastUserSeekTrackId,
                        nowElapsedMs = nowElapsed,
                        lastSeekWallMs = lastUserSeekWallMs
                    )
                    val justExternalSeeked = PlaybackPositionGuard.isUserSeekGuardActive(
                        activeTrackId = activeTrackId,
                        lastSeekTrackId = container.mixBridgeCoordinator.lastExternalSeekMediaId,
                        nowElapsedMs = nowElapsed,
                        lastSeekWallMs = container.mixBridgeCoordinator.lastExternalSeekWallMs
                    )
                    val justSeeked = justUserSeeked || justExternalSeeked
                    val rawOrSeekPos = PlaybackPositionGuard.resolveSeekAwarePositionMs(
                        rawPosMs = rawPos,
                        maxKnownDurationMs = maxKnownDur,
                        activeTrackId = activeTrackId,
                        lastSeekTrackId = lastUserSeekTrackId,
                        nowElapsedMs = nowElapsed,
                        lastSeekWallMs = lastUserSeekWallMs,
                        lastSeekTargetMs = lastUserSeekTargetMs
                    )
                    // Guard backward buffer lag, post-handoff EOF spikes (4.5s window), and impossible non-seek forward spikes.
                    val floorMs = lastHandoffMonotonicFloorMs
                    val candidatePos = if (floorMs >= 0L && _activeTrack.value?.id == lastHandoffMonotonicTrackId) {
                        val ageMs = (nowElapsed - lastHandoffMonotonicWallMs).coerceAtLeast(0L)
                        val maxPlausiblePos = floorMs + ageMs + 1_500L
                        val isBogusSpike = !justSeeked && rawOrSeekPos > maxPlausiblePos && ageMs < 4_500L
                        if (isBogusSpike) {
                            (floorMs + ageMs).coerceAtMost(maxKnownDur)
                        } else if ((rawOrSeekPos >= floorMs && rawOrSeekPos <= maxPlausiblePos) || ageMs >= 4_500L) {
                            lastHandoffMonotonicFloorMs = -1L
                            lastHandoffMonotonicTrackId = null
                            rawOrSeekPos
                        } else {
                            floorMs
                        }
                    } else if (!justSeeked &&
                        (nowElapsed - lastTrackSwitchWallMs) < 1_500L &&
                        rawOrSeekPos > 3_500L &&
                        clipOffset == 0L
                    ) {
                        // Ignore stale EOF timestamp leaked from the previous track immediately after Next/Prev/Play.
                        0L
                    } else {
                        rawOrSeekPos
                    }
                    val pos = if (!justSeeked &&
                        ctrl.playbackState != Player.STATE_ENDED &&
                        activeTrackId != null &&
                        lastPolledProgressTrackId == activeTrackId &&
                        lastPolledProgressMs >= 0L
                    ) {
                        val realPollGapMs = (nowElapsed - lastPolledProgressWallMs).coerceAtLeast(0L)
                        val isSuddenForwardJump = candidatePos > lastPolledProgressMs + maxOf(12_000L, realPollGapMs + 5_000L)
                        if (isSuddenForwardJump && suspectJumpCount < 3) {
                            Log.w(
                                "SpofyPosAudit",
                                "blockedSpike id=$activeTrackId lastMs=$lastPolledProgressMs candMs=$candidatePos " +
                                    "rawCtrl=$rawCtrlPos ctrlDur=$ctrlDur clipOff=$clipOffset gapMs=$realPollGapMs " +
                                    "count=${suspectJumpCount + 1} state=${ctrl.playbackState} phase=${container.mixBridgeProcessor.getCurrentPhase()}"
                            )
                            suspectJumpCount++
                            (lastPolledProgressMs + realPollGapMs.coerceIn(0L, 1_000L)).coerceAtMost(maxKnownDur)
                        } else {
                            suspectJumpCount = 0
                            candidatePos
                        }
                    } else {
                        suspectJumpCount = 0
                        candidatePos
                    }
                    if (staleClipPos) {
                        Log.w(
                            "SpofyPosAudit",
                            "staleClipPos id=$activeTrackId rawCtrl=$rawCtrlPos ctrlDur=$ctrlDur clipOff=$clipOffset lastMs=$lastPolledProgressMs"
                        )
                    }
                    lastPolledProgressTrackId = activeTrackId
                    lastPolledProgressMs = pos
                    lastPolledProgressWallMs = nowElapsed
                    val dur = ctrlDur.takeIf { it > 0L }?.let { clipOffset + it } ?: model.durationMs
                    _playbackPositionMs.value = pos
                    persistLastPlayed(_activeTrack.value?.id, pos)
                    val recoveredId = autoRecoveredTrackId
                    if (recoveredId != null) {
                        val activeId = _activeTrack.value?.id
                        val sustainedPlayingMs = if (autoRecoverStartedWallMs > 0L) {
                            SystemClock.elapsedRealtime() - autoRecoverStartedWallMs
                        } else 0L
                        if (activeId != recoveredId || sustainedPlayingMs >= 12_000L) {
                            autoRecoveredTrackId = null
                            autoRecoverAttempts = 0
                            autoRecoverAnchorPosMs = -1L
                            autoRecoverStartedWallMs = 0L
                        }
                    }
                    val durChanged = dur != model.durationMs
                    if (durChanged && _activeTrack.value != null) {
                        _activeTrack.value = _activeTrack.value?.copy(durationMs = dur)
                    }
                    // Throttle coarse playbackState ticks so SpofyAppShell doesn't recompose every second while scrolling.
                    val crossedRestartMark = (pos >= 4_000L) != (model.positionMs >= 4_000L)
                    if (durChanged || crossedRestartMark || abs(pos - model.positionMs) >= 10_000L || pos < model.positionMs) {
                        playbackStore.dispatch(PlaybackEvent.ProgressTick(pos, dur))
                    }

                    // Live Mixed Playlist smooth equal-power one-shot transition bridge (50ms active ramp)
                    var pollDelayMs = 200L
                    val activeMixPlId = _activePlaylistAutomixId.value
                    val curTrack = _activeTrack.value
                    val nowMs = System.currentTimeMillis()
                    // Expose active outgoing audio splice only; automixFadeInUntilWallMs is the post-advance fade-in on the new track.
                    cachedSpliceFromTrack = null
                    val engineMixingNow = container.mixBridgeCoordinator.isSpliceActiveOrSplicing()
                    if (_isMixing.value != engineMixingNow) {
                        _isMixing.value = engineMixingNow
                    }
                    if (!engineMixingNow && _mixArtworkState.value.isActive) {
                        _mixArtworkState.value = MixArtworkState()
                    }
                    if (automixFadeInUntilWallMs > 0L) {
                        if (automixFadeInUntilWallMs > nowMs) {
                            pollDelayMs = 20L
                            val remainIn = automixFadeInUntilWallMs - nowMs
                            val frac = (1f - remainIn / 1_500f).coerceIn(0.05f, 1f)
                            ctrl.volume = kotlin.math.sin(frac * (kotlin.math.PI / 2.0)).toFloat()
                        } else {
                            automixFadeInUntilWallMs = 0L
                            ctrl.volume = 1f
                            val completedKey = activeAutomixEdgeKey
                            if (completedKey != null && automixEdgeStates[completedKey] == AutomixTransitionState.ACTIVE) {
                                automixEdgeStates[completedKey] = AutomixTransitionState.COMPLETED
                                runCatching { Log.d("SpofyMixAudit", "onTransitionComplete pairKey=$completedKey") }
                            }
                            activeAutomixEdgeKey = null
                        }
                    } else if (activeMixPlId != null && curTrack != null && dur > 8_000L) {
                        val remainingMs = (dur - pos).coerceAtLeast(0L)
                        val q = _queue.value
                        val nextTr = resolveNextAutomixTrack(curTrack, model.playbackMode)
                        val edgeInfo = resolveAutomixEdgeInfo(activeMixPlId, curTrack, nextTr)
                        val edgeState = edgeInfo?.let { automixEdgeStates[it.edgeKey] ?: AutomixTransitionState.PENDING }
                        if (edgeInfo != null &&
                            nextTr != null &&
                            !edgeInfo.skipFade &&
                            edgeState == AutomixTransitionState.PENDING &&
                            q.size > 1
                        ) {
                            val expectedEdgeKey = MixEdgeKey(
                                playlistId = activeMixPlId,
                                outgoingItemId = edgeInfo.fromEntryId ?: curTrack.id,
                                incomingItemId = edgeInfo.toEntryId ?: nextTr.id
                            )
                            val stageLeadMs = maxOf(45_000L, edgeInfo.estimatedTriggerFromEndMs + 25_000L)
                            val currentStaged = stagedPlaylistTransition?.takeIf {
                                it.edgeKey == expectedEdgeKey &&
                                    it.fromTrack.id == curTrack.id &&
                                    it.toTrack.id == nextTr.id
                            }
                            val readyToStage = prioritizeNextMixStage || pos >= 3_000L || remainingMs <= stageLeadMs
                            val alreadyArmed = container.mixBridgeCoordinator.isArmedFor(expectedEdgeKey)
                            val allowStageRetry = failedStageEdgeKey == expectedEdgeKey &&
                                remainingMs > 8_000L &&
                                (SystemClock.elapsedRealtime() - failedStageAtWallMs) >= 4_000L
                            if (currentStaged == null &&
                                !alreadyArmed &&
                                stagingEdgeKey != expectedEdgeKey &&
                                (failedStageEdgeKey != expectedEdgeKey || allowStageRetry) &&
                                readyToStage &&
                                (prioritizeNextMixStage || (nowMs - trackPlayStartedWallMs) >= 2_500L || remainingMs <= 12_000L)
                            ) {
                                prioritizeNextMixStage = false
                                stagingEdgeKey = expectedEdgeKey
                                val edgeId: String? = if (edgeInfo.fromEntryId != null && edgeInfo.toEntryId != null) {
                                    expectedEdgeKey.edgeId
                                } else {
                                    null
                                }
                                val region = userPrefs.value.chartRegion
                                val trackACopy = curTrack.copy(durationMs = dur)
                                val stagePlaySeq = playTrackSeq.get()
                                automixStageJob?.cancel()
                                automixStageJob = viewModelScope.launch {
                                    val freshSaved = withContext(Dispatchers.IO) {
                                        (edgeId?.let { _optimisticPlaylistTransitions.value[it] })
                                            ?: (edgeId?.let { runCatching { dao.getPlaylistTransitionById(it) }.getOrNull() })
                                            ?: edgeInfo.transition
                                            ?: runCatching {
                                                dao.getPlaylistTransition(activeMixPlId, curTrack.id, nextTr.id)
                                            }.getOrNull()
                                            ?: runCatching {
                                                dao.observePlaylistTransitions(activeMixPlId).first()
                                                    .filter { it.fromTrackId == curTrack.id && it.toTrackId == nextTr.id }
                                                    .maxByOrNull { it.updatedAtMs }
                                            }.getOrNull()
                                    }
                                    val prepared = playlistMixEngine.preparePlaylistTransition(
                                        edgeKey = expectedEdgeKey,
                                        fromTrack = trackACopy,
                                        toTrack = nextTr,
                                        savedEntity = freshSaved,
                                        region = region
                                    )
                                    if (stagingEdgeKey == expectedEdgeKey && playTrackSeq.get() == stagePlaySeq) {
                                        if (prepared != null) {
                                            stagedPlaylistTransition = prepared
                                            failedStageEdgeKey = null
                                        } else {
                                            failedStageEdgeKey = expectedEdgeKey
                                            failedStageAtWallMs = SystemClock.elapsedRealtime()
                                        }
                                        stagingEdgeKey = null
                                    }
                                }
                            }

                            val lateStartOffset = if (currentStaged != null &&
                                !currentStaged.skipTransition &&
                                pos >= currentStaged.triggerPosAMs - 15L
                            ) {
                                (pos - currentStaged.triggerPosAMs).coerceAtLeast(0L)
                            } else {
                                -1L
                            }
                            val isStagedLate = !alreadyArmed &&
                                currentStaged != null &&
                                !currentStaged.skipTransition &&
                                lateStartOffset >= 0L &&
                                lateStartOffset > (currentStaged.transitionWindowMs * 0.35f).toLong()
                            if (isStagedLate) {
                                failedStageEdgeKey = expectedEdgeKey
                                stagedPlaylistTransition = null
                            }
                            val usableStaged = if (isStagedLate) null else currentStaged

                            if (alreadyArmed) {
                                val armedPlan = container.mixBridgeCoordinator.armedPlan
                                val distToTrigger = if (armedPlan != null) armedPlan.triggerPosAMs - pos else Long.MAX_VALUE
                                pollDelayMs = if (distToTrigger in 0L..2_000L) 50L else 120L
                            } else if (usableStaged != null && !usableStaged.skipTransition) {
                                if (spliceFallbackEdgeKey != expectedEdgeKey &&
                                    spliceArmEdgeKey != expectedEdgeKey &&
                                    ctrl.duration > 0L &&
                                    pos < usableStaged.triggerPosAMs - 180L
                                ) {
                                    spliceArmEdgeKey = expectedEdgeKey
                                    val armTrackId = curTrack.id
                                    val armFullDurA = clipOffset + ctrl.duration
                                    val armClipOffsetA = clipOffset
                                    val armNextTrack = nextTr
                                    val armMixPlId = activeMixPlId
                                    val armPlaySeq = playTrackSeq.get()
                                    spliceArmJob?.cancel()
                                    spliceArmJob = viewModelScope.launch {
                                        var pinnedPath: String? = null
                                        try {
                                            val resolved = resolvePlayableTrack(armNextTrack.id, isPreload = true).getOrNull()
                                            if (resolved == null) {
                                                Log.w("SpofyMixAudit", "singleSinkFallback pairKey=${expectedEdgeKey.pairKey} reason=resolve_null")
                                                if (spliceArmEdgeKey == expectedEdgeKey) {
                                                    spliceFallbackEdgeKey = expectedEdgeKey
                                                    spliceArmEdgeKey = null
                                                }
                                                return@launch
                                            }
                                            pinnedPath = resolved.studioMediaPath
                                            val plan = withContext(Dispatchers.Default) {
                                                playlistMixEngine.renderPlaylistTransitionSplice(
                                                    edgeKey = expectedEdgeKey,
                                                    toMediaUri = resolved.uri,
                                                    fullDurAMs = armFullDurA,
                                                    activeClipOffsetMsA = armClipOffsetA,
                                                    pinnedMediaPath = pinnedPath
                                                )
                                            }
                                            if (plan == null) {
                                                Log.w("SpofyMixAudit", "singleSinkFallback pairKey=${expectedEdgeKey.pairKey} reason=plan_null")
                                                DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                                                if (spliceArmEdgeKey == expectedEdgeKey) {
                                                    spliceFallbackEdgeKey = expectedEdgeKey
                                                    spliceArmEdgeKey = null
                                                }
                                                return@launch
                                            }
                                            withContext(Dispatchers.Main) {
                                                val liveCtrl = mediaController
                                                val liveClip = container.mixBridgeCoordinator.activeClipOffsetMs
                                                val livePos = liveCtrl?.let { liveClip + it.currentPosition.coerceAtLeast(0L) } ?: Long.MAX_VALUE
                                                val stillValid = liveCtrl != null &&
                                                    playTrackSeq.get() == armPlaySeq &&
                                                    _activeTrack.value?.id == armTrackId &&
                                                    _activePlaylistAutomixId.value == armMixPlId &&
                                                    livePos < plan.triggerPosAMs - 150L
                                                if (!stillValid || !container.mixBridgeCoordinator.arm(plan)) {
                                                    Log.w(
                                                        "SpofyMixAudit",
                                                        "singleSinkFallback pairKey=${expectedEdgeKey.pairKey} reason=${if (!stillValid) "arm_late_or_stale" else "arm_rejected"}"
                                                    )
                                                    DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                                                    if (spliceArmEdgeKey == expectedEdgeKey) {
                                                        spliceFallbackEdgeKey = expectedEdgeKey
                                                        spliceArmEdgeKey = null
                                                    }
                                                } else {
                                                    spliceArmEdgeKey = null
                                                }
                                            }
                                        } catch (ce: CancellationException) {
                                            DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                                            if (spliceArmEdgeKey == expectedEdgeKey) {
                                                spliceArmEdgeKey = null
                                            }
                                            throw ce
                                        }
                                    }
                                    pollDelayMs = 80L
                                } else if (spliceArmEdgeKey == expectedEdgeKey) {
                                    pollDelayMs = 50L
                                } else if (pos >= usableStaged.triggerPosAMs - 15L) {
                                    val bridgeStaged = usableStaged
                                    val bridgeEdgeKey = edgeInfo.edgeKey
                                    val bridgeFromTrack = curTrack.copy(durationMs = dur)
                                    val bridgeNextTrack = nextTr
                                    val startOffset = lateStartOffset.coerceAtLeast(0L)
                                    Log.d("SpofyMixAudit", "playlistBridgeFallbackStart pairKey=$bridgeEdgeKey lateOffsetMs=$startOffset")
                                    automixEdgeStates[bridgeEdgeKey] = AutomixTransitionState.ACTIVE
                                    activeAutomixEdgeKey = bridgeEdgeKey
                                    hasSwitchedUiToNextDuringBridge = false
                                    lastBridgeDeckBPosMs = 0L
                                    acquireFallbackBridgeWakeLock()
                                    setPlaylistMixBridging(true)
                                    _mixArtworkState.value = MixArtworkState(
                                        isActive = true,
                                        fromTrackId = bridgeFromTrack.id,
                                        fromTrack = bridgeFromTrack,
                                        toTrack = bridgeNextTrack,
                                        progress = 0f,
                                        windowStartMs = bridgeStaged.triggerPosAMs,
                                        windowEndMs = bridgeStaged.triggerPosAMs + bridgeStaged.transitionWindowMs,
                                        promoteThresholdFrac = bridgeStaged.artworkPromoteFrac
                                    )
                                    _isMixing.value = true
                                    bridgingTargetTrack = bridgeNextTrack
                                    bridgingHandoffPosBMs = bridgeStaged.handoffPosBMs
                                    needsReloadTrackIdAfterBridgeAbort = null
                                    stagedPlaylistTransition = null
                                    stagingEdgeKey = null
                                    // Keep Song A audible while Mix AudioTrack allocates & pre-fills its first 46ms.
                                    val canSilentWake = bridgeStaged.handoffPosBMs > 850L &&
                                        bridgeStaged.transitionWindowMs >= 1_800L
                                    val wakeLeadMs = if (canSilentWake) {
                                        750L.coerceAtMost(bridgeStaged.transitionWindowMs / 3L)
                                    } else if (bridgeStaged.handoffPosBMs > 420L &&
                                        bridgeStaged.transitionWindowMs >= 1_200L
                                    ) {
                                        380L.coerceAtMost(bridgeStaged.transitionWindowMs / 3L)
                                    } else 0L
                                    val exoPreloadPosMs = (bridgeStaged.handoffPosBMs - wakeLeadMs).coerceAtLeast(0L)
                                    val started = playlistMixEngine.startPlaylistTransitionPlayback(
                                        startOffsetMs = startOffset,
                                        wakeLeadMs = wakeLeadMs,
                                        onAudioStarted = {
                                            if (!isPlaylistMixBridging) return@startPlaylistTransitionPlayback
                                            val entryCtrl = mediaController
                                            if (entryCtrl != null) {
                                                // Short 10ms fade-down once Mix PCM is physically playing through AudioFlinger.
                                                viewModelScope.launch(Dispatchers.Main) {
                                                    runCatching { entryCtrl.volume = 0.35f }
                                                    delay(10L)
                                                    if (isPlaylistMixBridging) {
                                                        runCatching {
                                                            entryCtrl.volume = 0f
                                                            entryCtrl.pause()
                                                        }
                                                    }
                                                }
                                            }
                                            prepareNextTrackPausedAt(bridgeNextTrack, exoPreloadPosMs)
                                        },
                                        onWakeExoPlayer = {
                                            if (!isPlaylistMixBridging) return@startPlaylistTransitionPlayback
                                            val wakeCtrl = mediaController ?: return@startPlaylistTransitionPlayback
                                            if (preloadedNextTrackId == bridgeNextTrack.id &&
                                                wakeCtrl.currentMediaItem?.mediaId == bridgeNextTrack.id
                                            ) {
                                                // Start ExoPlayer silently at the exact matching Song B timestamp so
                                                // AudioTrack/AudioSink warm up completely before the exit crossfade.
                                                runCatching {
                                                    wakeCtrl.volume = 0f
                                                    wakeCtrl.play()
                                                }
                                                runCatching {
                                                    Log.d(
                                                        "SpofyMixAudit",
                                                        "onWakeExoPlayer track=${bridgeNextTrack.id} exoTargetMs=$exoPreloadPosMs wakeLeadMs=$wakeLeadMs"
                                                    )
                                                }
                                            }
                                        },
                                        onUiTakeover = { deckBPosMs ->
                                            if (!isPlaylistMixBridging || hasSwitchedUiToNextDuringBridge) {
                                                return@startPlaylistTransitionPlayback
                                            }
                                            hasSwitchedUiToNextDuringBridge = true
                                            val safePosB = deckBPosMs.coerceAtLeast(0L)
                                            lastBridgeDeckBPosMs = safePosB
                                            trackPlayStartedWallMs = System.currentTimeMillis()
                                            recordPlayedSessionId(bridgeNextTrack.id)
                                            autoQueuedIds.remove(bridgeNextTrack.id)
                                            _playbackPositionMs.value = safePosB
                                            _activeTrack.value = bridgeNextTrack
                                            persistLastPlayed(bridgeNextTrack.id, safePosB, force = true)
                                            playbackStore.dispatch(
                                                PlaybackEvent.ProgressTick(safePosB, bridgeNextTrack.durationMs)
                                            )
                                            loadLyricsForTrack(bridgeNextTrack)
                                            refreshSignalPath(bridgeNextTrack)
                                        },
                                        onProgress = { prog, deckBPosMs ->
                                            if (isPlaylistMixBridging) {
                                                val safeProg = prog.coerceIn(0f, 1f)
                                                val overlapActive = safeProg < 0.995f
                                                val curMix = _mixArtworkState.value
                                                if (overlapActive) {
                                                    if (!curMix.isActive ||
                                                        curMix.fromTrackId != bridgeFromTrack.id ||
                                                        curMix.toTrack?.id != bridgeNextTrack.id ||
                                                        abs(safeProg - curMix.progress) >= 0.005f ||
                                                        curMix.promoteThresholdFrac != bridgeStaged.artworkPromoteFrac
                                                    ) {
                                                        _mixArtworkState.value = MixArtworkState(
                                                            isActive = true,
                                                            fromTrackId = bridgeFromTrack.id,
                                                            fromTrack = bridgeFromTrack,
                                                            toTrack = bridgeNextTrack,
                                                            progress = safeProg,
                                                            windowStartMs = bridgeStaged.triggerPosAMs,
                                                            windowEndMs = bridgeStaged.triggerPosAMs + bridgeStaged.transitionWindowMs,
                                                            promoteThresholdFrac = bridgeStaged.artworkPromoteFrac
                                                        )
                                                    }
                                                } else if (curMix.isActive) {
                                                    _mixArtworkState.value = MixArtworkState()
                                                }
                                                if (_isMixing.value != overlapActive) _isMixing.value = overlapActive
                                                val safePosB = deckBPosMs.coerceAtLeast(0L)
                                                lastBridgeDeckBPosMs = safePosB
                                                _playbackPositionMs.value = if (hasSwitchedUiToNextDuringBridge) {
                                                    safePosB
                                                } else {
                                                    (
                                                        bridgeStaged.triggerPosAMs +
                                                            (prog * bridgeStaged.transitionWindowMs).toLong()
                                                        ).coerceAtLeast(0L)
                                                }
                                            }
                                        },
                                        onComplete = { handoffMs ->
                                            releaseFallbackBridgeWakeLock()
                                            if (!isPlaylistMixBridging) return@startPlaylistTransitionPlayback
                                            val switchedAlready = hasSwitchedUiToNextDuringBridge
                                            automixEdgeStates[bridgeEdgeKey] = AutomixTransitionState.COMPLETED
                                            activeAutomixEdgeKey = null
                                            setPlaylistMixBridging(false)
                                            bridgingTargetTrack = null
                                            bridgingHandoffPosBMs = 0L
                                            hasSwitchedUiToNextDuringBridge = false
                                            lastBridgeDeckBPosMs = 0L
                                            prepareNextTrackJob?.cancel()
                                            prepareNextTrackJob = null
                                            val handoffCtrl = mediaController
                                            val isPreloadedItem = preloadedNextTrackId == bridgeNextTrack.id &&
                                                handoffCtrl?.currentMediaItem?.mediaId == bridgeNextTrack.id
                                            val wasReady = isPreloadedItem &&
                                                (preloadedNextTrackReady || handoffCtrl?.playbackState == Player.STATE_READY)
                                            val savedTargetMs = preloadedNextTrackTargetMs
                                            preloadedNextTrackId = null
                                            preloadedNextTrackReady = false
                                            preloadedNextTrackTargetMs = 0L
                                            if (isPreloadedItem) {
                                                DualDeckStudioEngine.promotePreloadedPinToActive()
                                            } else {
                                                DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
                                            }
                                            runCatching {
                                                Log.d(
                                                    "SpofyMixAudit",
                                                    "onPlaylistBridgeComplete pairKey=$bridgeEdgeKey preset=${bridgeStaged.presetName} " +
                                                        "bars=${bridgeStaged.transitionBars} handoffPosBMs=$handoffMs preloaded=$isPreloadedItem ready=$wasReady earlyUi=$switchedAlready"
                                                )
                                            }
                                            _playbackPositionMs.value = handoffMs
                                            if (!switchedAlready) {
                                                trackPlayStartedWallMs = System.currentTimeMillis()
                                                recordPlayedSessionId(bridgeNextTrack.id)
                                                autoQueuedIds.remove(bridgeNextTrack.id)
                                                _activeTrack.value = bridgeNextTrack
                                                loadLyricsForTrack(bridgeNextTrack)
                                                refreshSignalPath(bridgeNextTrack)
                                            }
                                            persistLastPlayed(bridgeNextTrack.id, handoffMs, force = true)
                                            if (isPreloadedItem) {
                                                val liveExoPos = runCatching { handoffCtrl.currentPosition }.getOrDefault(savedTargetMs)
                                                val wasAlreadyRunning = runCatching { handoffCtrl.playWhenReady }.getOrDefault(false)
                                                if (!wasAlreadyRunning) {
                                                    handoffCtrl.volume = 0.25f
                                                    if (abs(handoffMs - savedTargetMs) > 500L) {
                                                        handoffCtrl.seekTo(handoffMs)
                                                    }
                                                    handoffCtrl.play()
                                                } else {
                                                    if (abs(handoffMs - liveExoPos) > 1_200L) {
                                                        // Only seek when wildly drifted; never flush a warm aligned decoder.
                                                        handoffCtrl.seekTo(handoffMs)
                                                    }
                                                    if (!runCatching { handoffCtrl.isPlaying }.getOrDefault(false)) {
                                                        handoffCtrl.play()
                                                    }
                                                }
                                                val expectedNextId = bridgeNextTrack.id
                                                viewModelScope.launch(Dispatchers.Main) {
                                                    val steps = floatArrayOf(0.28f, 0.55f, 0.82f, 1f)
                                                    for (vol in steps) {
                                                        if (_activeTrack.value?.id == expectedNextId && !isPlaylistMixBridging) {
                                                            runCatching { handoffCtrl.volume = vol }
                                                        }
                                                        delay(16L)
                                                    }
                                                }
                                                playbackStore.dispatch(
                                                    PlaybackEvent.SeamlessTrackHandoff(
                                                        fromTrackId = bridgeFromTrack.id,
                                                        fromDurationMs = bridgeFromTrack.durationMs,
                                                        nextTrackId = bridgeNextTrack.id,
                                                        nextDurationMs = bridgeNextTrack.durationMs,
                                                        positionMs = handoffMs
                                                    )
                                                )
                                                warmNextTrackStream(bridgeNextTrack.id)
                                            } else {
                                                handoffCtrl?.volume = 1f
                                                pendingResumeTrackId = bridgeNextTrack.id
                                                pendingResumePositionMs = handoffMs
                                                playbackStore.dispatch(
                                                    PlaybackEvent.EndOfTrack(bridgeNextTrack.id, bridgeNextTrack.durationMs)
                                                )
                                            }
                                        },
                                        onAborted = {
                                            releaseFallbackBridgeWakeLock()
                                            if (isPlaylistMixBridging) {
                                                val switchedAlready = hasSwitchedUiToNextDuringBridge
                                                val resumeBPos = if (switchedAlready) lastBridgeDeckBPosMs.coerceAtLeast(0L) else 0L
                                                val savedTargetMs = preloadedNextTrackTargetMs
                                                failedStageEdgeKey = expectedEdgeKey
                                                automixEdgeStates[bridgeEdgeKey] = AutomixTransitionState.FAILED_SKIPPED
                                                activeAutomixEdgeKey = null
                                                setPlaylistMixBridging(false)
                                                bridgingTargetTrack = null
                                                bridgingHandoffPosBMs = 0L
                                                hasSwitchedUiToNextDuringBridge = false
                                                lastBridgeDeckBPosMs = 0L
                                                preloadedNextTrackReady = false
                                                preloadedNextTrackTargetMs = 0L
                                                val ctrlNow = mediaController
                                                runCatching { ctrlNow?.volume = 1f }
                                                if (ctrlNow != null &&
                                                    preloadedNextTrackId == bridgeNextTrack.id &&
                                                    ctrlNow.currentMediaItem?.mediaId == bridgeNextTrack.id
                                                ) {
                                                    preloadedNextTrackId = null
                                                    DualDeckStudioEngine.promotePreloadedPinToActive()
                                                    runCatching {
                                                        if (abs(resumeBPos - savedTargetMs) > 250L) {
                                                            ctrlNow.seekTo(resumeBPos)
                                                        }
                                                        ctrlNow.play()
                                                    }
                                                    _playbackPositionMs.value = resumeBPos
                                                    if (!switchedAlready) {
                                                        trackPlayStartedWallMs = System.currentTimeMillis()
                                                        recordPlayedSessionId(bridgeNextTrack.id)
                                                        autoQueuedIds.remove(bridgeNextTrack.id)
                                                        _activeTrack.value = bridgeNextTrack
                                                        loadLyricsForTrack(bridgeNextTrack)
                                                        refreshSignalPath(bridgeNextTrack)
                                                    }
                                                    playbackStore.dispatch(
                                                        PlaybackEvent.SeamlessTrackHandoff(
                                                            fromTrackId = bridgeFromTrack.id,
                                                            fromDurationMs = bridgeFromTrack.durationMs,
                                                            nextTrackId = bridgeNextTrack.id,
                                                            nextDurationMs = bridgeNextTrack.durationMs,
                                                            positionMs = resumeBPos
                                                        )
                                                    )
                                                } else if (switchedAlready) {
                                                    preloadedNextTrackId = null
                                                    DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
                                                    pendingResumeTrackId = bridgeNextTrack.id
                                                    pendingResumePositionMs = resumeBPos
                                                    _playbackPositionMs.value = resumeBPos
                                                    playbackStore.dispatch(
                                                        PlaybackEvent.EndOfTrack(bridgeNextTrack.id, bridgeNextTrack.durationMs)
                                                    )
                                                } else if (ctrlNow != null &&
                                                    playbackStore.model.value.state == PlaybackLifecycleState.PLAYING
                                                ) {
                                                    preloadedNextTrackId = null
                                                    DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
                                                    runCatching { ctrlNow.play() }
                                                } else {
                                                    preloadedNextTrackId = null
                                                    DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
                                                }
                                            }
                                        }
                                    )
                                    if (started) {
                                        pollDelayMs = 100L
                                    } else {
                                        ctrl.volume = 1f
                                        ctrl.play()
                                        setPlaylistMixBridging(false)
                                        bridgingTargetTrack = null
                                        bridgingHandoffPosBMs = 0L
                                        hasSwitchedUiToNextDuringBridge = false
                                        lastBridgeDeckBPosMs = 0L
                                        automixEdgeStates[bridgeEdgeKey] = AutomixTransitionState.FAILED_SKIPPED
                                        activeAutomixEdgeKey = null
                                        failedStageEdgeKey = expectedEdgeKey
                                    }
                                } else if (usableStaged.triggerPosAMs - pos <= 1_000L) {
                                    pollDelayMs = 16L
                                } else if (usableStaged.triggerPosAMs - pos <= 5_000L) {
                                    pollDelayMs = 50L
                                }
                            } else if (currentStaged == null &&
                                stagingEdgeKey == expectedEdgeKey &&
                                remainingMs > 1_500L
                            ) {
                                pollDelayMs = 80L
                            } else if (edgeInfo.fadeWindowMs > 0L && remainingMs in 1L..edgeInfo.fadeWindowMs) {
                                pollDelayMs = 20L
                                val x = (remainingMs.toFloat() / edgeInfo.fadeWindowMs.toFloat()).coerceIn(0f, 1f)
                                ctrl.volume = kotlin.math.sin(x * (kotlin.math.PI / 2.0)).toFloat().coerceAtLeast(0.05f)
                                if (remainingMs <= 300L) {
                                    automixEdgeStates[edgeInfo.edgeKey] = AutomixTransitionState.ACTIVE
                                    activeAutomixEdgeKey = edgeInfo.edgeKey
                                    automixFadeInUntilWallMs = nowMs + 1_500L
                                    pendingResumeTrackId = nextTr.id
                                    pendingResumePositionMs = 0L
                                    advanceToNextTrack(fromCompletion = true)
                                }
                            } else if (ctrl.volume != 1f) {
                                ctrl.volume = 1f
                            }
                        } else if (ctrl.volume != 1f) {
                            ctrl.volume = 1f
                        }
                    } else if (ctrl.volume != 1f) {
                        ctrl.volume = 1f
                    }
                    delay(pollDelayMs)
                    continue
                } else if (model.state != PlaybackLifecycleState.PLAYING &&
                    model.state != PlaybackLifecycleState.BUFFERING
                ) {
                    runCatching { ctrl?.volume = 1f }
                    break
                }
                delay(200L)
            }
        }
    }

    private fun loadLyricsForTrack(track: TrackEntity) {
        // Guard against duplicate reloads (e.g. MediaController reconnect or metadata update) wiping active lyrics
        if (track.id == loadedLyricsTrackId &&
            !_lyricsState.value.isLoading &&
            _lyricsState.value.parsed.lines.isNotEmpty()
        ) {
            return
        }
        if (track.id == loadingLyricsTrackId && lyricJob?.isActive == true) {
            return
        }
        lyricJob?.cancel()
        translateRequestGen++
        translateJob?.cancel()
        loadingLyricsTrackId = track.id
        lyricJob = viewModelScope.launch {
            if (_lyricsState.value.parsed.lines.isEmpty() || loadedLyricsTrackId != track.id) {
                loadedLyricsTrackId = null
                _lyricsState.value = LyricsUiState(isLoading = true)
            }
            val cached = withContext(Dispatchers.IO) { dao.getLyric(track.id) }
            if (_activeTrack.value?.id != track.id) return@launch
            if (cached != null) {
                val parsed = withContext(Dispatchers.Default) {
                    runCatching { LrcParser.parse(cached.rawLrcContent) }
                        .getOrElse { ParsedLyrics(SyncTier.NONE, emptyList()) }
                }
                if (_activeTrack.value?.id != track.id) return@launch
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = parsed,
                    origin = cached.sourceOrigin,
                    trackOffsetMs = cached.syncOffsetMs
                )
                if (parsed.lines.isNotEmpty()) {
                    loadedLyricsTrackId = track.id
                }
                refineAutoQueueLocaleFromLyrics(track, parsed)
                if (parsed.tier == SyncTier.LINE || parsed.tier == SyncTier.WORD) {
                    loadingLyricsTrackId = null
                    return@launch
                }
            }

            // Fetch YouTube Music built-in lyrics and LRCLIB concurrently so lyrics appear up to 2x faster
            val region = userPrefs.value.chartRegion
            val (fromYt, fromLrc) = coroutineScope {
                val ytDef = async {
                    if (track.sourceType == SourceType.YT_MUSIC) {
                        try {
                            ytClient.fetchYouTubeMusicLyrics(track.externalId, region)
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                    } else null
                }
                val lrcDef = async {
                    try {
                        lrclibClient.fetchLyrics(
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            durationMs = track.durationMs
                        )
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }
                }
                ytDef.await() to lrcDef.await()
            }

            val remote = when {
                fromYt != null && fromYt.syncTier == SyncTier.LINE -> fromYt
                fromLrc != null && fromLrc.syncTier == SyncTier.LINE -> fromLrc
                fromLrc != null -> fromLrc
                else -> fromYt
            }

            if (_activeTrack.value?.id != track.id) return@launch
            if (remote != null) {
                val parsed = withContext(Dispatchers.Default) {
                    runCatching { LrcParser.parse(remote.rawContent) }
                        .getOrElse { ParsedLyrics(SyncTier.NONE, emptyList()) }
                }
                if (_activeTrack.value?.id != track.id) return@launch
                val preservedOffsetMs = cached?.syncOffsetMs ?: 0
                // Cancel any translation started against the earlier PLAIN cache so it cannot stamp onto upgraded LINE lyrics.
                translateRequestGen++
                translateJob?.cancel()
                runCatching {
                    dao.upsertLyric(
                        LyricDocumentEntity(
                            trackId = track.id,
                            syncTier = parsed.tier,
                            rawLrcContent = remote.rawContent,
                            sourceOrigin = remote.origin,
                            syncOffsetMs = preservedOffsetMs,
                            fetchedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = parsed,
                    origin = remote.origin,
                    trackOffsetMs = preservedOffsetMs
                )
                if (parsed.lines.isNotEmpty()) {
                    loadedLyricsTrackId = track.id
                }
                refineAutoQueueLocaleFromLyrics(track, parsed)
            } else if (cached == null) {
                // Only emit empty error when nothing was already loaded from cache
                loadedLyricsTrackId = null
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = ParsedLyrics(SyncTier.NONE, emptyList()),
                    origin = null,
                    errorMessage = "Lirik tidak tersedia untuk lagu ini."
                )
            }
            if (loadingLyricsTrackId == track.id) {
                loadingLyricsTrackId = null
            }
        }
    }

    private fun refineAutoQueueLocaleFromLyrics(track: TrackEntity, parsed: ParsedLyrics) {
        if (!PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(
                playlistId = _activePlaylistContextId.value,
                playlistAutoplayEnabled = effectivePlaylistAutoplayEnabled()
            )
        ) {
            return
        }
        if (_activeTrack.value?.id != track.id || parsed.lines.isEmpty()) return
        val lyricsSample = parsed.lines.take(40).joinToString(" ") { it.text }
        if (lyricsSample.isBlank()) return
        val detected = AutoQueueRecommender.inferLocaleOrNull(track, lyricsSample) ?: return
        if (lastAutoQueueLocale != null && detected != lastAutoQueueLocale) {
            refillSmartQueue(
                seed = track,
                lyricsText = lyricsSample,
                replaceAutoTail = true
            )
        }
    }

    fun toggleLyricsTranslation() {
        val track = _activeTrack.value ?: return
        val current = _lyricsState.value
        val lines = current.parsed.lines
        if (lines.isEmpty()) return
        if (current.showTranslation && current.translationError == null) {
            translateRequestGen++
            translateJob?.cancel()
            _lyricsState.value = current.copy(showTranslation = false, isTranslating = false, translationError = null)
            return
        }
        if (current.translatedLines.size == lines.size && current.translatedLines.any { it.isNotBlank() }) {
            translateRequestGen++
            translateJob?.cancel()
            _lyricsState.value = current.copy(showTranslation = true, isTranslating = false, translationError = null)
            return
        }
        val reqGen = ++translateRequestGen
        translateJob?.cancel()
        _lyricsState.value = current.copy(showTranslation = true, isTranslating = true, translationError = null)
        translateJob = viewModelScope.launch {
            val res = try {
                ytClient.translateLyricsToIndonesian(track.id, lines.map { it.text })
            } catch (ce: CancellationException) {
                throw ce
            }
            res.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            if (!isActive ||
                reqGen != translateRequestGen ||
                _activeTrack.value?.id != track.id ||
                _lyricsState.value.parsed.lines.size != lines.size
            ) {
                return@launch
            }
            res.onSuccess { translated ->
                _lyricsState.value = _lyricsState.value.copy(
                    showTranslation = true,
                    isTranslating = false,
                    translatedLines = translated,
                    translationError = null
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _lyricsState.value = _lyricsState.value.copy(
                    showTranslation = true,
                    isTranslating = false,
                    translationError = err.message ?: "Tidak dapat menerjemahkan lirik saat ini."
                )
            }
        }
    }

    fun adjustTrackLyricOffset(deltaMs: Int) {
        val track = _activeTrack.value ?: return
        val nextOffset = (_lyricsState.value.trackOffsetMs + deltaMs).coerceIn(-5000, 5000)
        _lyricsState.value = _lyricsState.value.copy(trackOffsetMs = nextOffset)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val existing = dao.getLyric(track.id) ?: return@runCatching
                    dao.upsertLyric(existing.copy(syncOffsetMs = nextOffset))
                }
            }
        }
    }

    fun updateBluetoothOffset(offsetMs: Int) {
        val clamped = offsetMs.coerceIn(0, 600)
        _bluetoothOffsetMs.value = clamped
        val route = routeMonitor.currentRoute.value
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    dao.upsertBluetoothOffset(
                        BluetoothOffsetEntity(
                            deviceKey = route.deviceKey,
                            deviceName = route.displayName,
                            latencyOffsetMs = clamped,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun resetBluetoothOffsets() {
        _bluetoothOffsetMs.value = 0
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { dao.clearBluetoothOffsets() } }
            showBanner("Kalibrasi delay Bluetooth direset.")
        }
    }

    fun refreshSignalPath(trackOverride: TrackEntity? = null) {
        val t = trackOverride ?: _activeTrack.value
        val prefs = userPrefs.value
        val route = routeMonitor.currentRoute.value
        val dspDesc = when {
            prefs.dspBypass -> "Bypass (Direct AudioSink)"
            prefs.vocalReductionLevel > 0 -> "Float32 EQ + ReplayGain + Mid-Side"
            else -> "Float32 EQ (${audioProcessor.activeEncodingName})"
        }
        _signalPath.value = SignalPathUiState(
            sourceCodec = t?.codec ?: "-",
            sourceSampleRateHz = t?.sampleRateHz ?: 0,
            sourceBitrateKbps = t?.bitrateKbps ?: 0,
            dspStage = dspDesc,
            outputHardware = route.displayName
        )
    }

    // Preferences & EQ
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDarkTheme(enabled) }
    }

    fun setNavbarStyle(style: Int) {
        viewModelScope.launch { prefsRepo.setNavbarStyle(style) }
    }

    fun setEqBand(index: Int, tenthsDb: Int) {
        viewModelScope.launch { prefsRepo.setEqBandTenthsDb(index, tenthsDb) }
    }

    fun setEqPresetBands(bandsTenthsDb: List<Int>) {
        viewModelScope.launch { prefsRepo.setEqBands(bandsTenthsDb) }
    }

    fun resetEqBands() {
        viewModelScope.launch { prefsRepo.resetEqBands() }
    }

    fun setLoudnessNorm(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setLoudnessNorm(enabled) }
    }

    fun setDspBypass(bypass: Boolean) {
        viewModelScope.launch { prefsRepo.setDspBypass(bypass) }
    }

    fun setPlaylistAutoplay(enabled: Boolean) {
        // Apply synchronously before DataStore I/O so concurrent transitions never see stale true.
        playlistAutoplayOverride = enabled
        viewModelScope.launch {
            val plId = _activePlaylistContextId.value
            if (!enabled && plId != null) {
                autoQueueJob?.cancel()
                val plTracks = allPlaylistTracksMap.value[plId]?.map { it.track }
                    ?: withContext(Dispatchers.IO) {
                        runCatching { dao.observePlaylistTracks(plId).first().map { it.track } }
                            .getOrDefault(emptyList())
                    }
                val filtered = PlaylistPlaybackHelper.filterQueueToPlaylist(
                    currentQueue = _queue.value,
                    playlistTracks = plTracks,
                    autoQueuedIds = autoQueuedIds
                )
                autoQueuedIds.clear()
                _queue.value = filtered
                cancelStagedOrArmedMixIfOutsideQueue(filtered.mapTo(HashSet()) { it.id })
                syncActivePlaybackContext(hasUi = true)
            } else {
                syncActivePlaybackContext(hasUi = true)
            }
            prefsRepo.setPlaylistAutoplay(enabled)
        }
    }

    fun setVocalReduction(percent: Int) {
        viewModelScope.launch { prefsRepo.setVocalReductionPercent(percent) }
    }

    fun setCacheQuota(bytes: Long) {
        viewModelScope.launch { prefsRepo.setCacheQuotaBytes(bytes) }
    }

    // Local MediaStore & SAF scanning
    fun scanDeviceMediaStore() {
        if (_localScanRunning.value) return
        viewModelScope.launch {
            _localScanRunning.value = true
            runCatching { localScanner.scanMediaStore() }
                .onSuccess { count -> showBanner("Ditemukan $count file audio lokal di perangkat.") }
                .onFailure { showBanner("Gagal memindai audio lokal.") }
            _localScanRunning.value = false
        }
    }

    fun scanSafFolder(treeUri: Uri) {
        if (_localScanRunning.value) return
        viewModelScope.launch {
            _localScanRunning.value = true
            runCatching { localScanner.scanSafTree(treeUri) }
                .onSuccess { count -> showBanner("Diimpor $count lagu dari folder SAF.") }
                .onFailure { showBanner("Gagal membaca folder SAF.") }
            _localScanRunning.value = false
        }
    }

    // Offline cache & pinning
    fun pinTrackOffline(track: TrackEntity) {
        if (track.sourceType != SourceType.YT_MUSIC) {
            showBanner("Lagu lokal sudah tersedia offline.")
            return
        }
        viewModelScope.launch {
            showBanner("Mengunduh \"${track.title}\" untuk offline...")
            when (val res = offlineDownloads.downloadAndPinTrack(track, userPrefs.value.cacheQuotaBytes, isPinned = true)) {
                is DownloadResult.Success -> showBanner("\"${track.title}\" tersimpan offline.")
                is DownloadResult.Failure -> showBanner(res.message)
            }
        }
    }

    fun unpinOrDeleteOffline(trackId: String, title: String? = null) {
        viewModelScope.launch {
            offlineDownloads.deleteCachedAsset(trackId)
            val curOrder = userPrefs.value.offlineTrackOrder
            if (trackId in curOrder) {
                prefsRepo.setOfflineTrackOrder(curOrder.filterNot { it == trackId })
            }
            val msg = if (!title.isNullOrBlank()) "\"$title\" dihapus dari Offline." else "Lagu offline dihapus."
            showBanner(msg)
        }
    }

    fun toggleOfflinePin(trackId: String, currentlyPinned: Boolean, title: String? = null) {
        val nextPinned = !currentlyPinned
        viewModelScope.launch {
            offlineDownloads.setPinned(trackId, nextPinned)
            val label = title?.takeIf { it.isNotBlank() } ?: "Lagu"
            if (nextPinned) {
                showBanner("\"$label\" di-pin (tidak ikut terhapus).")
            } else {
                showBanner("Pin dilepas dari \"$label\".")
            }
        }
    }

    fun saveOfflineTrackOrder(orderedTrackIds: List<String>) {
        viewModelScope.launch {
            prefsRepo.setOfflineTrackOrder(orderedTrackIds)
        }
    }

    fun playOfflineTrack(trackId: String, orderedTrackIds: List<String>) {
        viewModelScope.launch {
            val lookupIds = (listOf(trackId) + orderedTrackIds).distinct()
            val orderedTracks = withContext(Dispatchers.IO) {
                val map = runCatching { dao.getTracksByIds(lookupIds) }
                    .getOrDefault(emptyList())
                    .associateBy { it.id }
                lookupIds.mapNotNull { map[it] }
            }
            val target = orderedTracks.firstOrNull { it.id == trackId }
            if (target != null) {
                playTrack(target, orderedTracks)
            } else {
                showBanner("File lagu offline tidak ditemukan.")
            }
        }
    }

    fun clearUnpinnedCache() {
        viewModelScope.launch {
            offlineDownloads.clearUnpinnedCache()
            showBanner("Cache non-pinned dibersihkan.")
        }
    }

    // Profile, Stats & Category Hub
    fun updateProfile(name: String, bio: String, accentIndex: Int) {
        viewModelScope.launch {
            prefsRepo.setProfile(name, bio, accentIndex)
            showBanner("Profil diperbarui.")
        }
    }

    fun updateProfileAvatar(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = app.contentResolver.getType(uri).orEmpty()
                    if (mime.isNotBlank() && !mime.startsWith("image/")) {
                        throw IllegalArgumentException("File harus berupa gambar.")
                    }
                    val bitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val src = android.graphics.ImageDecoder.createSource(app.contentResolver, uri)
                        android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                            val maxDim = maxOf(info.size.width, info.size.height)
                            if (maxDim > 512) {
                                val scale = 512f / maxDim.toFloat()
                                decoder.setTargetSize(
                                    (info.size.width * scale).toInt().coerceAtLeast(1),
                                    (info.size.height * scale).toInt().coerceAtLeast(1)
                                )
                            }
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        val boundsOpts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        app.contentResolver.openInputStream(uri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it, null, boundsOpts)
                        }
                        var sample = 1
                        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                        while (maxDim / sample > 1024) sample *= 2
                        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                        val raw = app.contentResolver.openInputStream(uri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it, null, decodeOpts)
                        } ?: throw IllegalStateException("Tidak dapat membaca gambar.")
                        val curMax = maxOf(raw.width, raw.height)
                        if (curMax > 512) {
                            val scale = 512f / curMax.toFloat()
                            val scaled = android.graphics.Bitmap.createScaledBitmap(
                                raw,
                                (raw.width * scale).toInt().coerceAtLeast(1),
                                (raw.height * scale).toInt().coerceAtLeast(1),
                                true
                            )
                            if (scaled !== raw) raw.recycle()
                            scaled
                        } else {
                            raw
                        }
                    }
                    val dir = app.filesDir
                    val target = java.io.File(dir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                    val tmp = java.io.File(dir, "${target.name}.tmp")
                    try {
                        java.io.FileOutputStream(tmp).use { out ->
                            if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)) {
                                throw IllegalStateException("Gagal menyimpan gambar profil.")
                            }
                        }
                        if (!tmp.renameTo(target)) {
                            tmp.copyTo(target, overwrite = true)
                            tmp.delete()
                        }
                        // Clean up previous internal avatar files after atomic swap
                        dir.listFiles()?.forEach { f ->
                            if (f.name.startsWith("profile_avatar_") && f.name.endsWith(".jpg") && f.name != target.name) {
                                f.delete()
                            }
                        }
                        target.absolutePath
                    } finally {
                        if (tmp.exists()) tmp.delete()
                        bitmap.recycle()
                    }
                }
            }
            savedPath.onSuccess { path ->
                prefsRepo.setProfileAvatarPath(path)
                showBanner("Foto profil diperbarui.")
            }.onFailure { err ->
                showBanner(err.message ?: "Gagal memperbarui foto profil.")
            }
        }
    }

    fun clearProfileAvatar() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    app.filesDir.listFiles()?.forEach { f ->
                        if (f.name.startsWith("profile_avatar_") && f.name.endsWith(".jpg")) {
                            f.delete()
                        }
                    }
                }
            }
            prefsRepo.setProfileAvatarPath(null)
            showBanner("Foto profil dihapus.")
        }
    }

    fun saveFollowedArtists(artists: List<FollowedArtist>) {
        viewModelScope.launch {
            prefsRepo.setFollowedArtists(artists)
            showBanner(
                if (artists.isEmpty()) "Daftar artis diperbarui."
                else "${artists.size} artis tersimpan di Koleksi."
            )
        }
    }

    fun searchArtistsForPicker(rawQuery: String) {
        artistPickerJob?.cancel()
        val trimmed = rawQuery.trim()
        artistPickerJob = viewModelScope.launch {
            _artistPickerError.value = null
            if (trimmed.isNotEmpty() && trimmed.length < 2) {
                _artistPickerLoading.value = false
                return@launch
            }
            if (trimmed.isNotEmpty()) delay(280L)
            _artistPickerLoading.value = true
            if (trimmed.isEmpty()) {
                fun isValidArtist(raw: String): Boolean {
                    val clean = raw.trim()
                    return clean.isNotBlank() &&
                        !clean.equals("Unknown Artist", ignoreCase = true) &&
                        !clean.equals("<unknown>", ignoreCase = true) &&
                        !clean.equals("Various Artists", ignoreCase = true)
                }

                // Always build taste candidates dynamically from current listening history, favorites, and top artists.
                val seedMap = LinkedHashMap<String, ArtistSummary>()
                fun addLocalSeed(rawName: String, art: String?) {
                    val name = AutoQueueRecommender.primaryArtist(rawName).trim()
                    if (!isValidArtist(name)) return
                    val key = name.lowercase(java.util.Locale.ROOT)
                    val prev = seedMap[key]
                    if (prev == null) {
                        seedMap[key] = ArtistSummary(id = name, name = name, url = "", artworkUri = art?.takeIf { it.isNotBlank() }, subscriberCount = 0L)
                    } else if (prev.artworkUri.isNullOrBlank() && !art.isNullOrBlank()) {
                        seedMap[key] = prev.copy(artworkUri = art)
                    }
                }
                topArtists.value.forEach { addLocalSeed(it.artist, it.sampleArtworkUri) }
                recentHistory.value.take(30).forEach { addLocalSeed(it.track.artist, it.track.artworkUri) }
                favoriteTracks.value.take(25).forEach { addLocalSeed(it.artist, it.artworkUri) }
                userPrefs.value.followedArtists.forEach { addLocalSeed(it.name, it.artworkUri) }

                val seedNames = seedMap.values.map { it.name }.take(3)
                val locale = inferRecentHistoryLocale()
                val regionalQuery = when {
                    locale == QueueLocale.INDONESIAN -> "artis indonesia populer terbaru"
                    locale == QueueLocale.NON_INDONESIAN -> "popular indie pop rock artists"
                    userPrefs.value.chartRegion.equals("ID", ignoreCase = true) -> "artis populer indonesia"
                    else -> "popular artists"
                }
                val queries = buildList {
                    seedNames.take(2).forEach { add(it) }
                    add(regionalQuery)
                }.distinct()

                val onlineMap = LinkedHashMap<String, ArtistSummary>()
                for (q in queries) {
                    if (!isActive) return@launch
                    val res = try {
                        ytClient.search(q, SearchFilterMode.ARTISTS, userPrefs.value.chartRegion)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }
                    res?.artists.orEmpty()
                        .filter { isValidArtist(it.name) }
                        .forEach { art ->
                            val key = art.name.trim().lowercase(java.util.Locale.ROOT)
                            val prev = onlineMap[key]
                            if (prev == null || (prev.artworkUri.isNullOrBlank() && !art.artworkUri.isNullOrBlank())) {
                                onlineMap[key] = art
                            }
                        }
                }
                if (!isActive) return@launch

                // Enrich local taste seeds with crisp online artist portraits when available, then append related online artists.
                val prioritizedTaste = seedMap.values.map { local ->
                    val online = onlineMap[local.name.lowercase(java.util.Locale.ROOT)]
                    if (online != null) {
                        local.copy(
                            id = online.id.ifBlank { local.id },
                            url = online.url.ifBlank { local.url },
                            artworkUri = online.artworkUri?.takeIf { it.isNotBlank() } ?: local.artworkUri,
                            subscriberCount = online.subscriberCount
                        )
                    } else {
                        local
                    }
                }
                val homeFallback = _homeState.value.tracks.mapNotNull { tr ->
                    val primary = AutoQueueRecommender.primaryArtist(tr.artist).trim()
                    if (!isValidArtist(primary)) null
                    else ArtistSummary(id = primary, name = primary, url = "", artworkUri = tr.artworkUri, subscriberCount = 0L)
                }
                val relatedExtras = onlineMap.values
                    .filterNot { seedMap.containsKey(it.name.trim().lowercase(java.util.Locale.ROOT)) }
                    .shuffled()
                val merged = (prioritizedTaste + relatedExtras + homeFallback)
                    .distinctBy { it.name.trim().lowercase(java.util.Locale.ROOT) }
                    .take(42)

                _artistPickerResults.value = merged
                _artistPickerLoading.value = false
                _artistPickerError.value = if (merged.isEmpty()) {
                    "Tidak dapat memuat daftar artis. Periksa koneksi lalu coba lagi."
                } else {
                    null
                }
                return@launch
            }

            val bundle = try {
                ytClient.search(trimmed, SearchFilterMode.ARTISTS, userPrefs.value.chartRegion)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (!isActive) return@launch
            val fetched = bundle?.artists.orEmpty()
                .filter { it.name.isNotBlank() && !it.name.equals("Unknown Artist", ignoreCase = true) }
                .distinctBy { it.name.lowercase(java.util.Locale.ROOT) }
            _artistPickerResults.value = fetched
            _artistPickerLoading.value = false
            _artistPickerError.value = if (fetched.isEmpty()) {
                "Artis \"$trimmed\" tidak ditemukan."
            } else {
                null
            }
        }
    }

    fun setStatsRangeDays(days: Int) {
        _statsRangeDays.value = days
    }

    fun clearAllRecentSearches() {
        _recentSearches.value = emptyList()
        saveRecentSearches(emptyList())
    }

    fun openSearchCategoryHub(title: String, query: String, accentHex: Long) {
        categoryHubJob?.cancel()
        _categoryHubState.value = CategoryHubUiState(
            title = title,
            query = query,
            accentHex = accentHex,
            isLoading = true
        )
        categoryHubJob = viewModelScope.launch {
            val region = userPrefs.value.chartRegion
            val (tracksRes, albumsRes) = coroutineScope {
                val tracksDef = async {
                    try {
                        ytClient.search(query, SearchFilterMode.SONGS, region)
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }
                }
                val albumsDef = async {
                    try {
                        ytClient.search(query, SearchFilterMode.ALBUMS, region)
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }
                }
                tracksDef.await() to albumsDef.await()
            }
            val tracks = tracksRes?.tracks.orEmpty()
            val albums = albumsRes?.albums.orEmpty().distinctBy { it.id }
            if (tracks.isNotEmpty()) {
                launch(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(tracks) } }
            }
            _categoryHubState.value = CategoryHubUiState(
                title = title,
                query = query,
                accentHex = accentHex,
                isLoading = false,
                tracks = tracks,
                playlists = albums,
                errorMessage = if (tracks.isEmpty() && albums.isEmpty()) {
                    "Konten kategori belum tersedia saat offline."
                } else {
                    null
                }
            )
        }
    }

    fun closeSearchCategoryHub() {
        categoryHubJob?.cancel()
        _categoryHubState.value = null
    }

    fun openTop50Chart(regionCode: String) {
        val norm = regionCode.uppercase(java.util.Locale.ROOT)
        val (title, queryKey, accentHex) = when (norm) {
            "GLOBAL" -> Triple("Top 50 Global", "GLOBAL", 0xFF1DB489L)
            "US" -> Triple("Top 50 USA", "US", 0xFF2E6BD9L)
            else -> Triple("Top 50 Indonesia", "ID", 0xFFEB1E32L)
        }
        top50Job?.cancel()
        val seedTracks = if (userPrefs.value.chartRegion.equals(queryKey, ignoreCase = true)) {
            _homeState.value.tracks.distinctBy { it.id }
        } else {
            emptyList()
        }
        _top50State.value = CategoryHubUiState(
            title = title,
            query = queryKey,
            accentHex = accentHex,
            isLoading = seedTracks.size < 50,
            tracks = seedTracks
        )
        top50Job = viewModelScope.launch {
            val fetched = try {
                ytClient.fetchChartsAndHome(queryKey).distinctBy { it.id }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
            if (!isActive) return@launch
            val finalTracks = fetched.ifEmpty { seedTracks }
            if (fetched.isNotEmpty()) {
                withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(fetched) } }
            }
            if (!isActive) return@launch
            _top50State.value = CategoryHubUiState(
                title = title,
                query = queryKey,
                accentHex = accentHex,
                isLoading = false,
                tracks = finalTracks,
                errorMessage = if (finalTracks.isEmpty()) "Tangga lagu sementara tidak tersedia. Coba lagi nanti." else null
            )
        }
    }

    fun closeTop50Chart() {
        top50Job?.cancel()
        _top50State.value = null
    }

    // Playlists (Normal & Mixed)
    fun createPlaylist(rawName: String, isMixed: Boolean = false) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            showBanner("Nama playlist wajib 1-80 karakter.")
            return
        }
        val now = System.currentTimeMillis()
        val id = "pl:${UUID.randomUUID()}"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    dao.upsertPlaylist(
                        PlaylistEntity(
                            id = id,
                            name = trimmed,
                            automixEnabled = isMixed,
                            blendDurationSec = if (isMixed) 10 else 12,
                            createdAtMs = now,
                            updatedAtMs = now
                        )
                    )
                }.isSuccess
            }
            if (ok) {
                val label = if (isMixed) "Mixed playlist" else "Playlist"
                showBanner("$label \"$trimmed\" dibuat.")
            } else {
                showBanner("Gagal membuat playlist.")
            }
        }
    }

    fun togglePlaylistMixMode(playlistId: String) {
        val existing = playlists.value.firstOrNull { it.id == playlistId } ?: return
        val nextMixed = !existing.automixEnabled
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                dao.updatePlaylistMixMode(
                    playlistId = playlistId,
                    automixEnabled = nextMixed,
                    blendDurationSec = existing.blendDurationSec.coerceIn(6, 20),
                    updatedAtMs = System.currentTimeMillis()
                )
            if (nextMixed) {
                    val rows = dao.observePlaylistTracks(playlistId).first()
                    rows.forEach { row ->
                        if (row.track.bpmTenths == null || row.track.camelotKey.isNullOrBlank()) {
                            val (bpm, key) = DualDeckStudioEngine.estimateBpmAndCamelotKey(row.track)
                            dao.updateTrackBpmAndKey(row.track.id, bpm, key)
                        }
                    }
                }
            }
            withContext(Dispatchers.Main.immediate) {
                if (nextMixed && _activePlaylistContextId.value == playlistId) {
                    _activePlaylistAutomixId.value = playlistId
                    activePlaylistBlendSec = existing.blendDurationSec.coerceIn(4, 24)
                    prioritizeNextMixStage = true
                    syncActivePlaybackContext(hasUi = true)
                    persistLastPlayed(_activeTrack.value?.id, _playbackPositionMs.value, force = true)
                }
                invalidatePlaylistMixState(
                    playlistId = playlistId,
                    clearAllEdges = true,
                    clearActiveIfMatches = !nextMixed
                )
                if (!nextMixed && _activePlaylistContextId.value == playlistId) {
                    persistLastPlayed(_activeTrack.value?.id, _playbackPositionMs.value, force = true)
                }
            }
            showBanner(
                if (nextMixed) "Mode Mix aktif: transisi & BPM/Key ditampilkan."
                else "Mode Mix dinonaktifkan (Normal playlist)."
            )
        }
    }

    /**
     * Binds Mix mode to the currently playing track inside a mixed playlist without restarting
     * playback from 0:00 (recovers seamlessly when the song was restored/started outside Mix).
     */
    fun ensurePlaylistMixActive(
        playlistId: String,
        tracks: List<TrackEntity>,
        blendSec: Int
    ) {
        val active = _activeTrack.value
        val distinct = tracks.distinctBy { it.id }
        if (active == null || distinct.none { it.id == active.id }) {
            distinct.firstOrNull()?.let { first ->
                playTrack(
                    track = first,
                    queueContext = distinct,
                    fromMixedPlaylistId = playlistId,
                    mixedBlendSec = blendSec,
                    fromPlaylistId = playlistId
                )
            }
            return
        }
        restoredFromDiskOnly = false
        _activePlaylistContextId.value = playlistId
        _activePlaylistAutomixId.value = playlistId
        activePlaylistBlendSec = blendSec.coerceIn(4, 24)
        contextSyncReady = true
        autoQueuedIds.clear()
        _queue.value = distinct
        automixEdgeStates.clear()
        activeAutomixEdgeKey = null
        failedStageEdgeKey = null
        failedStageAtWallMs = 0L
        prioritizeNextMixStage = true
        syncActivePlaybackContext(hasUi = true)
        persistLastPlayed(active.id, _playbackPositionMs.value, force = true)
        val st = playbackStore.model.value.state
        if (st != PlaybackLifecycleState.PLAYING && st != PlaybackLifecycleState.BUFFERING) {
            togglePlayPause()
        }
    }

    fun sortPlaylistByBpmKey(playlistId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val rows = runCatching { dao.observePlaylistTracks(playlistId).first() }.getOrDefault(emptyList())
            if (rows.size < 2) return@launch
            val enriched = rows.map { row ->
                val (bpm, key) = DualDeckStudioEngine.estimateBpmAndCamelotKey(row.track)
                if (row.track.bpmTenths == null || row.track.camelotKey.isNullOrBlank()) {
                    runCatching { dao.updateTrackBpmAndKey(row.track.id, bpm, key) }
                }
                Triple(row.entryId, bpm, DualDeckStudioEngine.parseCamelotSortScore(key))
            }
            val sortedIds = enriched
                .sortedWith(compareBy({ it.second }, { it.third }))
                .map { it.first }
            runCatching { dao.reorderPlaylistAtomic(sortedIds) }
            withContext(Dispatchers.Main.immediate) {
                invalidatePlaylistMixState(playlistId = playlistId, clearAllEdges = true)
            }
            showBanner("Urutan playlist diselaraskan berdasarkan BPM & Camelot Key.")
        }
    }

    private data class AutomixEdgeInfo(
        val edgeKey: String,
        val transition: PlaylistTransitionEntity?,
        val skipFade: Boolean,
        val fadeWindowMs: Long,
        val fromEntryId: String? = null,
        val toEntryId: String? = null,
        val estimatedTriggerFromEndMs: Long = 0L
    )

    private fun resolveNextAutomixTrack(
        curTrack: TrackEntity,
        mode: PlaybackMode
    ): TrackEntity? {
        val q = _queue.value
        val curIdx = q.indexOfFirst { it.id == curTrack.id }
        val lockToPlaylist = _activePlaylistContextId.value != null && !effectivePlaylistAutoplayEnabled()
        if (curIdx < 0) return if (lockToPlaylist && q.isNotEmpty()) q.first() else null
        return when (mode) {
            PlaybackMode.REPEAT_ONE -> null
            PlaybackMode.REPEAT_ALL -> if (q.size > 1) q[(curIdx + 1) % q.size] else null
            PlaybackMode.SHUFFLE,
            PlaybackMode.SEQUENTIAL -> q.getOrNull(curIdx + 1)
                ?: if (q.size > 1 && lockToPlaylist) {
                    q.first()
                } else {
                    null
                }
        }
    }

    private fun resolveAutomixEdgeInfo(
        activeMixPlId: String,
        curTrack: TrackEntity,
        nextTr: TrackEntity?
    ): AutomixEdgeInfo? {
        if (nextTr == null) return null
        val plRows = allPlaylistTracksMap.value[activeMixPlId].orEmpty()
        val matchIdx = plRows.indices.firstOrNull { i ->
            plRows[i].track.id == curTrack.id &&
                plRows.getOrNull(i + 1)?.track?.id == nextTr.id
        }
        val fromEntryId = matchIdx?.let { plRows[it].entryId }
        val toEntryId = matchIdx?.let { plRows[it + 1].entryId }
        val itemEdgeKey = if (fromEntryId != null && toEntryId != null) {
            MixTransitionKeys.itemEdgeKey(fromEntryId, toEntryId)
        } else {
            null
        }
        val legacyKey = MixTransitionKeys.legacyTrackEdgeKey(curTrack.id, nextTr.id)
        val transitions = activeAutomixTransitions.value
        val pairTrans = MixTransitionKeys.lookupTransition(
            transitions = transitions,
            playlistId = activeMixPlId,
            outgoingItemId = fromEntryId,
            incomingItemId = toEntryId,
            fromTrackId = curTrack.id,
            toTrackId = nextTr.id
        ) ?: if (fromEntryId == null || toEntryId == null) {
            transitions.values
                .asSequence()
                .filter {
                    it.playlistId == activeMixPlId &&
                        it.fromTrackId == curTrack.id &&
                        it.toTrackId == nextTr.id
                }
                .maxByOrNull { it.updatedAtMs }
        } else {
            null
        }
        val effectiveKey = itemEdgeKey ?: legacyKey
        val skipFade = pairTrans?.presetName == TransitionPreset.NO_TRANSITION.name
        val bars = (pairTrans?.transitionBars ?: 4).coerceIn(2, 16)
        val realWindowMs = if (skipFade) {
            0L
        } else {
            TransitionCurveMath.computeTransitionWindowMs(
                bars = bars,
                durAMs = curTrack.durationMs,
                durBMs = nextTr.durationMs,
                bpmATenths = curTrack.bpmTenths,
                bpmBTenths = nextTr.bpmTenths
            )
        }
        val estimatedTriggerFromEndMs = if (skipFade) {
            0L
        } else {
            realWindowMs + -(pairTrans?.deckAOffsetMs?.coerceAtMost(0L) ?: 0L)
        }
        val fadeWindowMs = when {
            skipFade -> 0L
            pairTrans != null -> realWindowMs.coerceIn(1_800L, 6_000L)
            else -> (activePlaylistBlendSec * 400L).coerceIn(2_000L, 5_000L)
        }
        return AutomixEdgeInfo(
            edgeKey = effectiveKey,
            transition = pairTrans,
            skipFade = skipFade,
            fadeWindowMs = fadeWindowMs,
            fromEntryId = fromEntryId,
            toEntryId = toEntryId,
            estimatedTriggerFromEndMs = estimatedTriggerFromEndMs
        )
    }

    private fun putTransitionKeys(
        map: MutableMap<String, PlaylistTransitionEntity>,
        entity: PlaylistTransitionEntity
    ) {
        map[entity.id] = entity
        val itemEdgeKey = MixTransitionKeys.extractItemEdgeKey(entity.playlistId, entity.id)
        if (itemEdgeKey != null) {
            map[itemEdgeKey] = entity
        } else if (!entity.id.startsWith("${entity.playlistId}:")) {
            val legacyKey = MixTransitionKeys.legacyTrackEdgeKey(entity.fromTrackId, entity.toTrackId)
            val existingLegacy = map[legacyKey]
            if (existingLegacy == null || entity.updatedAtMs >= existingLegacy.updatedAtMs) {
                map[legacyKey] = entity
            }
        }
    }

    private fun buildPlaylistTransitionsMap(
        list: List<PlaylistTransitionEntity>
    ): Map<String, PlaylistTransitionEntity> {
        val map = LinkedHashMap<String, PlaylistTransitionEntity>(list.size * 3)
        for (entity in list) {
            putTransitionKeys(map, entity)
        }
        return map
    }

    private fun mergeOptimisticTransitions(
        dbRows: List<PlaylistTransitionEntity>,
        playlistId: String?,
        optimistic: Map<String, PlaylistTransitionEntity>
    ): Map<String, PlaylistTransitionEntity> {
        val map = buildPlaylistTransitionsMap(dbRows).toMutableMap()
        if (playlistId != null && optimistic.isNotEmpty()) {
            for (entity in optimistic.values) {
                if (entity.playlistId != playlistId) continue
                val existing = map[entity.id]
                if (existing == null || entity.updatedAtMs >= existing.updatedAtMs) {
                    val staleIds = map.entries
                        .filter { (k, v) ->
                            v.playlistId == playlistId &&
                                v.fromTrackId == entity.fromTrackId &&
                                v.toTrackId == entity.toTrackId &&
                                v.id != entity.id &&
                                v.updatedAtMs <= entity.updatedAtMs &&
                                (k == v.id || k == MixTransitionKeys.legacyTrackEdgeKey(v.fromTrackId, v.toTrackId) ||
                                    k == MixTransitionKeys.extractItemEdgeKey(v.playlistId, v.id))
                        }
                        .map { it.key }
                    for (staleKey in staleIds) {
                        map.remove(staleKey)
                    }
                    putTransitionKeys(map, entity)
                }
            }
        }
        return map
    }

    fun openPlaylistTransitionEditor(
        playlistId: String,
        playlistName: String,
        outgoingItemId: String,
        incomingItemId: String,
        fromTrack: TrackEntity,
        toTrack: TrackEntity
    ) {
        transitionOpenJob?.cancel()
        abortPlaylistMixBridge("open_editor")
        val curPlaybackState = playbackStore.model.value.state
        if (mediaController?.isPlaying == true ||
            mediaController?.playWhenReady == true ||
            curPlaybackState == PlaybackLifecycleState.PLAYING ||
            curPlaybackState == PlaybackLifecycleState.BUFFERING
        ) {
            playbackStore.dispatch(PlaybackEvent.Pause)
            runCatching { mediaController?.pause() }
        }
        val ctx = PlaylistTransitionEditContext(
            playlistId = playlistId,
            playlistName = playlistName,
            outgoingItemId = outgoingItemId,
            incomingItemId = incomingItemId,
            fromTrack = fromTrack,
            toTrack = toTrack
        )
        _activePlaylistTransitionContext.value = ctx
        ensureStudioPreviewCallbacksWired()
        val edgeKey = ctx.edgeKey
        val edgeId = edgeKey.edgeId
        val knownSaved = _optimisticPlaylistTransitions.value[edgeId]
            ?: MixTransitionKeys.lookupTransition(
                transitions = selectedPlaylistTransitions.value,
                playlistId = playlistId,
                outgoingItemId = outgoingItemId,
                incomingItemId = incomingItemId,
                fromTrackId = fromTrack.id,
                toTrackId = toTrack.id
            )
        val region = userPrefs.value.chartRegion
        if (knownSaved != null) {
            studioEngine.openEdgePair(viewModelScope, edgeKey, fromTrack, toTrack, knownSaved, region, autoPlay = true)
        } else {
            transitionOpenJob = viewModelScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        dao.getPlaylistTransitionById(edgeId)
                            ?: dao.getPlaylistTransition(playlistId, fromTrack.id, toTrack.id)
                    }.getOrNull()
                }
                val current = _activePlaylistTransitionContext.value
                if (current?.edgeKey != ctx.edgeKey) {
                    return@launch
                }
                studioEngine.openEdgePair(viewModelScope, edgeKey, fromTrack, toTrack, saved, region, autoPlay = true)
            }
        }
    }

    private fun persistActiveTransition(
        ctx: PlaylistTransitionEditContext,
        onComplete: (Boolean) -> Unit
    ): PlaylistTransitionEntity {
        val edgeId = ctx.edgeKey.edgeId
        val entity = studioEngine.toPlaylistTransitionEntity(
            playlistId = ctx.playlistId,
            fromTrackId = ctx.fromTrack.id,
            toTrackId = ctx.toTrack.id,
            isCustom = true
        ).copy(id = edgeId)
        _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value + (edgeId to entity)
        viewModelScope.launch(Dispatchers.IO) {
            val savedOk = runCatching {
                dao.savePlaylistTransitionAtomic(entity)
            }.onFailure { err ->
                Log.w("SpofyVM", "Failed saving transition edge=$edgeId: ${err.message}")
            }.isSuccess
            if (savedOk) {
                val confirmed = withTimeoutOrNull(2_000L) {
                    dao.observePlaylistTransitions(ctx.playlistId).first { rows ->
                        rows.any { it.id == edgeId && it.updatedAtMs >= entity.updatedAtMs }
                    }
                    true
                } ?: false
                if (confirmed) {
                    _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value.let { cur ->
                        if (cur[edgeId]?.updatedAtMs == entity.updatedAtMs) cur - edgeId else cur
                    }
                }
            } else {
                _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value.let { cur ->
                    if (cur[edgeId]?.updatedAtMs == entity.updatedAtMs) cur - edgeId else cur
                }
            }
            withContext(Dispatchers.Main) {
                onComplete(savedOk)
            }
        }
        return entity
    }

    private fun stopStudioPreviewExoContinuation(
        restorePrevious: Boolean,
        clearSnapshot: Boolean = restorePrevious
    ) {
        if (isStudioPreviewContinuingOnExo) {
            isStudioPreviewContinuingOnExo = false
            playbackStore.dispatch(PlaybackEvent.Pause)
            runCatching { mediaController?.pause() }
        }
        if (restorePrevious && previewContinuationHasSnapshot) {
            val savedTrack = previewContinuationSavedTrack
            val savedPosMs = previewContinuationSavedPosMs
            previewContinuationHasSnapshot = false
            previewContinuationSavedTrack = null
            previewContinuationSavedPosMs = 0L
            pendingResumeTrackId = null
            pendingResumePositionMs = 0L
            _playbackPositionMs.value = savedPosMs
            _activeTrack.value = savedTrack
            if (savedTrack != null) {
                needsReloadTrackIdAfterBridgeAbort = savedTrack.id
            } else {
                runCatching { mediaController?.clearMediaItems() }
            }
        } else if (clearSnapshot) {
            previewContinuationHasSnapshot = false
            previewContinuationSavedTrack = null
            previewContinuationSavedPosMs = 0L
        }
    }

    fun disposeStudioPreview(reason: String = "unmount") {
        transitionOpenJob?.cancel()
        stopStudioPreviewExoContinuation(restorePrevious = true, clearSnapshot = true)
        studioEngine.disposePreview(reason)
    }

    fun toggleStudioPreviewPlayback() {
        if (isStudioPreviewContinuingOnExo) {
            stopStudioPreviewExoContinuation(restorePrevious = false, clearSnapshot = false)
            return
        }
        if (!studioEngine.state.value.isPlaying) {
            val st = playbackStore.model.value.state
            if (st == PlaybackLifecycleState.PLAYING ||
                st == PlaybackLifecycleState.BUFFERING ||
                mediaController?.playWhenReady == true
            ) {
                playbackStore.dispatch(PlaybackEvent.Pause)
                runCatching { mediaController?.pause() }
            }
        }
        studioEngine.togglePlayPause()
    }

    fun saveActivePlaylistTransition() {
        val ctx = _activePlaylistTransitionContext.value ?: return
        val activeEdge = studioEngine.state.value.activeEdgeKey
        if (activeEdge != null && (activeEdge.outgoingItemId != ctx.outgoingItemId || activeEdge.incomingItemId != ctx.incomingItemId)) return
        transitionOpenJob?.cancel()
        invalidateStagedTransition(ctx.playlistId, ctx.outgoingItemId, ctx.incomingItemId, ctx.fromTrack.id, ctx.toTrack.id)
        if (_activePlaylistAutomixId.value == ctx.playlistId) {
            prioritizeNextMixStage = true
        }
        persistActiveTransition(ctx) { savedOk ->
            if (savedOk) {
                showBanner("Transisi \"${ctx.fromTrack.title}\" → \"${ctx.toTrack.title}\" tersimpan.")
            } else {
                showBanner("Gagal menyimpan transisi. Coba lagi.")
            }
        }
        studioEngine.disposePreview("save")
        stopStudioPreviewExoContinuation(restorePrevious = true, clearSnapshot = true)
        _activePlaylistTransitionContext.value = null
    }

    fun saveAndPlayPlaylistTransition() {
        val ctx = _activePlaylistTransitionContext.value ?: return
        val activeEdge = studioEngine.state.value.activeEdgeKey
        if (activeEdge != null && (activeEdge.outgoingItemId != ctx.outgoingItemId || activeEdge.incomingItemId != ctx.incomingItemId)) return
        transitionOpenJob?.cancel()
        invalidateStagedTransition(ctx.playlistId, ctx.outgoingItemId, ctx.incomingItemId, ctx.fromTrack.id, ctx.toTrack.id)
        if (_activePlaylistAutomixId.value == ctx.playlistId) {
            prioritizeNextMixStage = true
        }
        persistActiveTransition(ctx) { savedOk ->
            if (savedOk) {
                showBanner("Transisi tersimpan. Memutar \"${ctx.playlistName}\"...")
            } else {
                showBanner("Gagal menyimpan transisi. Memutar dengan pengaturan sebelumnya.")
            }
        }
        studioEngine.disposePreview("save_and_play")
        stopStudioPreviewExoContinuation(restorePrevious = false, clearSnapshot = true)
        _activePlaylistTransitionContext.value = null
        val playlist = playlists.value.firstOrNull { it.id == ctx.playlistId }
        val blendSec = playlist?.blendDurationSec ?: 10
        val queueTracks = allPlaylistTracksMap.value[ctx.playlistId]
            ?.map { it.track }
            ?.takeIf { it.isNotEmpty() }
            ?: selectedPlaylistTracks.value
                .map { it.track }
                .takeIf { it.isNotEmpty() }
            ?: listOf(ctx.fromTrack, ctx.toTrack)
        val startTrack = queueTracks.firstOrNull { it.id == ctx.fromTrack.id } ?: ctx.fromTrack
        prioritizeNextMixStage = true
        playTrack(
            track = startTrack,
            queueContext = queueTracks,
            fromMixedPlaylistId = ctx.playlistId,
            mixedBlendSec = blendSec,
            fromPlaylistId = ctx.playlistId
        )
    }

    fun cancelPlaylistTransitionEdit() {
        transitionOpenJob?.cancel()
        stopStudioPreviewExoContinuation(restorePrevious = true, clearSnapshot = true)
        studioEngine.disposePreview("cancel")
        _activePlaylistTransitionContext.value = null
    }

    fun selectPlaylist(playlistId: String?) {
        _selectedPlaylistId.value = playlistId
    }

    fun addTrackToPlaylist(
        playlistId: String,
        track: TrackEntity,
        onResult: ((added: Boolean, message: String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val inserted = dao.addTrackToPlaylistAtomic(
                        playlistId = playlistId,
                        track = track,
                        entryId = UUID.randomUUID().toString(),
                        addedAtMs = System.currentTimeMillis()
                    )
                    if (inserted) {
                        "\"${track.title}\" ditambahkan ke playlist." to true
                    } else {
                        "\"${track.title}\" sudah ada di playlist." to false
                    }
                }
            }
            outcome.onSuccess { (msg, added) ->
                if (added) {
                    invalidatePlaylistMixState(playlistId = playlistId, clearAllEdges = false)
                }
                showBanner(msg)
                onResult?.invoke(added, msg)
            }.onFailure {
                val msg = "Gagal menambahkan lagu ke playlist."
                showBanner(msg)
                onResult?.invoke(false, msg)
            }
        }
    }

    fun addTracksToPlaylistBatch(playlistId: String, tracks: List<TrackEntity>) {
        val distinct = tracks.distinctBy { it.id }
        if (distinct.isEmpty()) return
        viewModelScope.launch {
            val addedCount = withContext(Dispatchers.IO) {
                var count = 0
                val now = System.currentTimeMillis()
                distinct.forEachIndexed { idx, track ->
                    val inserted = runCatching {
                        dao.addTrackToPlaylistAtomic(
                            playlistId = playlistId,
                            track = track,
                            entryId = UUID.randomUUID().toString(),
                            addedAtMs = now + idx
                        )
                    }.getOrDefault(false)
                    if (inserted) count++
                }
                count
            }
            if (addedCount > 0) {
                invalidatePlaylistMixState(playlistId = playlistId, clearAllEdges = false)
                showBanner("$addedCount lagu ditambahkan ke playlist.")
            } else {
                showBanner("Semua lagu pilihan sudah ada di playlist.")
            }
        }
    }

    fun loadPlaylistRecommendations(
        playlistId: String,
        currentTracks: List<TrackEntity>,
        refresh: Boolean = false
    ) {
        playlistRecsJob?.cancel()
        playlistRecsJob = viewModelScope.launch {
            _playlistRecommendationsLoading.value = true
            val existingIds = currentTracks.map { it.id }.toSet()
            val randomSeed = System.nanoTime()
            val localPool = try {
                withContext(Dispatchers.IO) { dao.getRandomAvailableTracks(50) }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            } + homeState.value.tracks + favoriteTracks.value

            // Show immediate local shuffle so sheet never feels blank
            val quickLocal = PlaylistAddPolicy.blendRecommendations(
                seedTracks = emptyList(),
                discoveryPool = localPool,
                existingIds = existingIds,
                limit = 25,
                randomSeed = randomSeed
            )
            if (refresh || _playlistRecommendations.value.isEmpty() || quickLocal.isNotEmpty()) {
                _playlistRecommendations.value = quickLocal
            }

            if (!ytClient.isTemporarilyRateLimited()) {
                val fallbackQueries = listOf(
                    "hits indonesia terbaru",
                    "pop indonesia santai",
                    "indie indonesia viral",
                    "lagu barat populer",
                    "acoustic hits"
                )
                val artistSeeds = (
                    currentTracks.map { it.artist } +
                        topArtists.value.map { it.artist }
                    )
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                    .distinct()
                    .shuffled(kotlin.random.Random(randomSeed))
                val chosenSeeds = buildList {
                    artistSeeds.take(2).forEach { add(it) }
                    if (size < 2) {
                        add(fallbackQueries.random(kotlin.random.Random(randomSeed)))
                    } else if (refresh) {
                        add(fallbackQueries.random(kotlin.random.Random(randomSeed + 7L)))
                    }
                }.take(2)

                val region = userPrefs.value.chartRegion
                val seedResults = coroutineScope {
                    chosenSeeds.map { q ->
                        async(Dispatchers.IO) {
                            try {
                                ytClient.search(q, SearchFilterMode.SONGS, region).tracks
                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                emptyList()
                            }
                        }
                    }.flatMap { it.await() }
                }

                if (seedResults.isNotEmpty()) {
                    launch(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(seedResults) } }
                }

                // Re-read current playlist/favorites tracks defensively in case user added while loading
                val latestExisting = if (playlistId == FAVORITES_RECOMMENDATION_KEY) {
                    _favoriteOrderIds.value.toSet()
                } else {
                    try {
                        dao.observePlaylistTracks(playlistId).first().map { it.track.id }.toSet()
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        existingIds
                    }
                }

                _playlistRecommendations.value = PlaylistAddPolicy.blendRecommendations(
                    seedTracks = seedResults,
                    discoveryPool = localPool,
                    existingIds = latestExisting,
                    limit = 25,
                    randomSeed = randomSeed
                )
            }
            _playlistRecommendationsLoading.value = false
        }
    }

    fun movePlaylistEntry(rows: List<PlaylistTrackRow>, fromIdx: Int, toIdx: Int) {
        if (fromIdx !in rows.indices || toIdx !in rows.indices || fromIdx == toIdx) return
        val reordered = rows.toMutableList()
        val moved = reordered.removeAt(fromIdx)
        reordered.add(toIdx, moved)
        viewModelScope.launch {
            runCatching { dao.reorderPlaylistAtomic(reordered.map { it.entryId }) }
                .onSuccess {
                    rows.firstOrNull()?.playlistId?.let { plId ->
                        invalidatePlaylistMixState(playlistId = plId, clearAllEdges = true)
                    }
                }
        }
    }

    fun commitPlaylistEdits(
        playlistName: String,
        removedEntryIds: List<String>,
        orderedEntryIds: List<String>,
        playlistId: String? = _selectedPlaylistId.value
    ) {
        viewModelScope.launch {
            runCatching {
                dao.commitPlaylistEditsAtomic(
                    playlistId = playlistId,
                    removedEntryIds = removedEntryIds,
                    orderedEntryIds = orderedEntryIds,
                    updatedAtMs = System.currentTimeMillis()
                )
            }.onSuccess {
                playlistId?.let { invalidatePlaylistMixState(playlistId = it, clearAllEdges = true) }
                val msg = if (removedEntryIds.isNotEmpty()) {
                    "Perubahan pada \"$playlistName\" disimpan (${removedEntryIds.size} dihapus)."
                } else {
                    "Urutan lagu pada \"$playlistName\" disimpan."
                }
                showBanner(msg)
            }.onFailure {
                showBanner("Gagal menyimpan perubahan playlist.")
            }
        }
    }

    fun removePlaylistEntry(
        entryId: String,
        trackTitle: String? = null,
        playlistName: String? = null,
        playlistId: String? = null
    ) {
        viewModelScope.launch {
            val resolvedPlId = playlistId ?: withContext(Dispatchers.IO) {
                runCatching { dao.getPlaylistIdByEntryId(entryId) }.getOrNull()
            } ?: _selectedPlaylistId.value
            runCatching {
                dao.removePlaylistEntryAtomic(
                    playlistId = playlistId,
                    entryId = entryId,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
                .onSuccess {
                    resolvedPlId?.let { invalidatePlaylistMixState(playlistId = it, clearAllEdges = true) }
                    val msg = when {
                        !trackTitle.isNullOrBlank() && !playlistName.isNullOrBlank() ->
                            "\"$trackTitle\" dihapus dari \"$playlistName\"."
                        !trackTitle.isNullOrBlank() -> "\"$trackTitle\" dihapus dari playlist."
                        else -> "Lagu dihapus dari playlist."
                    }
                    showBanner(msg)
                }
                .onFailure {
                    showBanner("Gagal menghapus lagu dari playlist.")
                }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            runCatching { dao.deletePlaylist(playlistId) }
                .onSuccess {
                    invalidatePlaylistMixState(
                        playlistId = playlistId,
                        clearAllEdges = true,
                        clearActiveIfMatches = true
                    )
                    _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value
                        .filterValues { it.playlistId != playlistId }
                    if (_selectedPlaylistId.value == playlistId) {
                        _selectedPlaylistId.value = null
                    }
                    if (_activePlaylistContextId.value == playlistId) {
                        _activePlaylistContextId.value = null
                    }
                    showBanner("Playlist dihapus. File asli tetap aman.")
                }
                .onFailure {
                    showBanner("Gagal menghapus playlist. Coba lagi.")
                }
        }
    }

    // Studio Mixer (P1)
    fun searchTracksForStudio(rawQuery: String) {
        studioSearchJob?.cancel()
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) {
            _studioSearchResults.value = emptyList()
            _studioSearchLoading.value = false
            return
        }
        studioSearchJob = viewModelScope.launch {
            _studioSearchLoading.value = true
            delay(200L)
            val local = try {
                dao.searchLocalTracksRaw(escapeSqlLike(trimmed), false)
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Throwable) {
                emptyList()
            }
            if (!isActive) return@launch
            if (local.isNotEmpty()) {
                _studioSearchResults.value = local
            }
            val online = try {
                ytClient.search(trimmed, SearchFilterMode.SONGS, userPrefs.value.chartRegion).tracks
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Throwable) {
                emptyList()
            }
            if (!isActive) return@launch
            if (online.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { dao.upsertTracksPreservingMeta(online) }
                }
            }
            _studioSearchResults.value = (local + online).distinctBy { it.id }
            _studioSearchLoading.value = false
        }
    }

    fun clearStudioSearch() {
        studioSearchJob?.cancel()
        _studioSearchResults.value = emptyList()
        _studioSearchLoading.value = false
    }

    fun loadStudioDeck(isDeckA: Boolean, track: TrackEntity) {
        if (_activePlaylistTransitionContext.value != null) return
        val region = userPrefs.value.chartRegion
        viewModelScope.launch {
            launch(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(listOf(track)) } }
            studioEngine.loadTrackToDeck(isDeckA, track, region)
        }
    }

    fun exportStudioMix(rawTitle: String, leadSeconds: Int = 4, tailSeconds: Int = 6) {
        val validation = OfflineCacheManager.validateExportFilename(rawTitle)
        if (validation is FilenameValidationResult.Invalid) {
            _mixRenderError.value = "${validation.code}: ${validation.message}"
            return
        }
        val cleanName = (validation as FilenameValidationResult.Valid).sanitizedName
        _mixRenderError.value = null

        val studioSnapshot = studioEngine.state.value
        val deckAId = studioSnapshot.deckATrack?.id.orEmpty()
        val deckBId = studioSnapshot.deckBTrack?.id.orEmpty()
        val workRequest = OneTimeWorkRequestBuilder<MixRenderWorker>()
            .setInputData(
                workDataOf(
                    MixRenderWorker.KEY_EXPORT_FILENAME to cleanName,
                    MixRenderWorker.KEY_LEAD_SECONDS to leadSeconds.coerceIn(0, 30),
                    MixRenderWorker.KEY_TAIL_SECONDS to tailSeconds.coerceIn(0, 30),
                    MixRenderWorker.KEY_DECK_A_TRACK_ID to deckAId,
                    MixRenderWorker.KEY_DECK_B_TRACK_ID to deckBId,
                    MixRenderWorker.KEY_REGION to userPrefs.value.chartRegion
                )
            )
            .build()

        val wm = WorkManager.getInstance(getApplication())
        val reqId = workRequest.id
        mixRenderObserveJob?.cancel()
        mixRenderObserveJob = viewModelScope.launch {
            val existingActive = withContext(Dispatchers.IO) {
                runCatching {
                    wm.getWorkInfosForUniqueWork("spofy_mix_render").get().any { !it.state.isFinished }
                }.getOrDefault(false)
            }
            if (existingActive) {
                _mixRenderError.value = "Render mix lain masih berjalan. Tunggu hingga selesai sebelum ekspor baru."
                return@launch
            }
            wm.enqueueUniqueWork("spofy_mix_render", ExistingWorkPolicy.KEEP, workRequest)
            _mixRenderStatus.value = "Merender \"$cleanName.wav\" ke Music/Spofy..."
            wm.getWorkInfoByIdFlow(reqId).collectLatest { info ->
                if (info == null) return@collectLatest
                when (info.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        val durMs = info.outputData.getLong(MixRenderWorker.KEY_DURATION_MS, 0L)
                        val savedName = info.outputData.getString(MixRenderWorker.KEY_EXPORT_FILENAME) ?: cleanName
                        val durLabel = if (durMs > 0L) " (${durMs / 1000L} dtk)" else ""
                        _mixRenderStatus.value = "Mix \"$savedName.wav\"$durLabel tersimpan di Music/Spofy/."
                    }
                    WorkInfo.State.FAILED -> {
                        _mixRenderStatus.value = null
                        _mixRenderError.value = info.outputData.getString(MixRenderWorker.KEY_ERROR)
                            ?: "Render mix gagal."
                    }
                    WorkInfo.State.CANCELLED -> {
                        _mixRenderStatus.value = null
                    }
                    WorkInfo.State.RUNNING -> {
                        val pct = info.progress.getInt(MixRenderWorker.KEY_PROGRESS, 0)
                        _mixRenderStatus.value = "Merender \"$cleanName.wav\" ($pct%)..."
                    }
                    else -> Unit
                }
            }
        }
    }

    fun clearMixMessages() {
        _mixRenderError.value = null
        _mixRenderStatus.value = null
    }

    fun createPlaylistAndAddTrack(rawName: String, track: TrackEntity) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            showBanner("Nama playlist wajib 1-80 karakter.")
            return
        }
        val now = System.currentTimeMillis()
        val id = "pl:${UUID.randomUUID()}"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    dao.createPlaylistWithTracksAtomic(
                        playlist = PlaylistEntity(
                            id = id,
                            name = trimmed,
                            createdAtMs = now,
                            updatedAtMs = now
                        ),
                        tracks = listOf(track),
                        entryIds = listOf(UUID.randomUUID().toString()),
                        addedAtMs = now
                    )
                }.isSuccess
            }
            if (ok) {
                showBanner("\"${track.title}\" ditambahkan ke \"$trimmed\"")
            } else {
                showBanner("Gagal membuat playlist dan menambahkan lagu.")
            }
        }
    }

    private fun ensureStudioPreviewCallbacksWired() {
        if (studioCallbacksWired) return
        studioCallbacksWired = true
        studioEngine.onPreviewDeckBExhausted = { toTrack, posBMs ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                if (_activePlaylistTransitionContext.value == null) return@launch
                if (!previewContinuationHasSnapshot) {
                    previewContinuationHasSnapshot = true
                    previewContinuationSavedTrack = _activeTrack.value
                    previewContinuationSavedPosMs = _playbackPositionMs.value.coerceAtLeast(0L)
                }
                isStudioPreviewContinuingOnExo = true
                pendingResumeTrackId = toTrack.id
                pendingResumePositionMs = posBMs.coerceAtLeast(0L)
                _playbackPositionMs.value = posBMs.coerceAtLeast(0L)
                _activeTrack.value = toTrack
                playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(toTrack.id, toTrack.durationMs))
            }
        }
        studioEngine.onPreviewRestartRequested = {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                if (_activePlaylistTransitionContext.value == null) return@launch
                if (isStudioPreviewContinuingOnExo) {
                    stopStudioPreviewExoContinuation(restorePrevious = false, clearSnapshot = false)
                    studioEngine.startPlayback(withLeadIn = true)
                }
            }
        }
    }

    fun toggleFavorite(track: TrackEntity) {
        favoritesMutatedBeforeHydration = true
        val current = _favoriteOrderIds.value
        val adding = track.id !in current
        if (adding) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { dao.upsertTracksPreservingMeta(listOf(track)) }
                }
                val latest = _favoriteOrderIds.value
                if (track.id !in latest) {
                    val updated = listOf(track.id) + latest
                    _favoriteOrderIds.value = updated
                    saveFavoriteIds(updated)
                }
                showBanner("\"${track.title}\" ditambahkan ke Lagu yang Disukai")
            }
        } else {
            val updated = current.filterNot { it == track.id }
            _favoriteOrderIds.value = updated
            saveFavoriteIds(updated)
            showBanner("\"${track.title}\" dihapus dari Lagu yang Disukai")
        }
    }

    fun setFavoritesBatch(tracks: List<TrackEntity>, liked: Boolean) {
        val distinct = tracks.distinctBy { it.id }
        if (distinct.isEmpty()) return
        favoritesMutatedBeforeHydration = true
        val current = _favoriteOrderIds.value
        val currentSet = current.toSet()
        if (liked) {
            val toAdd = distinct.filterNot { it.id in currentSet }
            if (toAdd.isEmpty()) return
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { dao.upsertTracksPreservingMeta(toAdd) }
                }
                val latest = _favoriteOrderIds.value
                val latestSet = latest.toSet()
                val freshAdd = toAdd.filterNot { it.id in latestSet }
                if (freshAdd.isEmpty()) return@launch
                val updated = freshAdd.map { it.id } + latest
                _favoriteOrderIds.value = updated
                saveFavoriteIds(updated)
                showBanner("${freshAdd.size} lagu ditambahkan ke Lagu yang Disukai")
            }
        } else {
            val removeIds = distinct.mapTo(HashSet()) { it.id }
            val updated = current.filterNot { it in removeIds }
            val removedCount = current.size - updated.size
            if (removedCount == 0) return
            _favoriteOrderIds.value = updated
            saveFavoriteIds(updated)
            showBanner("$removedCount lagu dihapus dari Lagu yang Disukai")
        }
    }

    fun addTrackToFavorites(
        track: TrackEntity,
        onResult: ((added: Boolean, message: String) -> Unit)? = null
    ) {
        favoritesMutatedBeforeHydration = true
        if (track.id in _favoriteOrderIds.value) {
            val msg = "\"${track.title}\" sudah ada di Lagu yang Disukai."
            showBanner(msg)
            onResult?.invoke(false, msg)
            return
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { dao.upsertTracksPreservingMeta(listOf(track)) }
            }
            val latest = _favoriteOrderIds.value
            if (track.id in latest) {
                val msg = "\"${track.title}\" sudah ada di Lagu yang Disukai."
                showBanner(msg)
                onResult?.invoke(false, msg)
            } else {
                val updated = listOf(track.id) + latest
                _favoriteOrderIds.value = updated
                saveFavoriteIds(updated)
                val msg = "\"${track.title}\" ditambahkan ke Lagu yang Disukai."
                showBanner(msg)
                onResult?.invoke(true, msg)
            }
        }
    }

    fun commitFavoriteEdits(removedTrackIds: List<String>, orderedTrackIds: List<String>) {
        favoritesMutatedBeforeHydration = true
        val removedSet = removedTrackIds.toSet()
        val orderedSet = orderedTrackIds.toSet()
        val current = _favoriteOrderIds.value
        val updated = orderedTrackIds.filterNot { it in removedSet } +
            current.filterNot { it in removedSet || it in orderedSet }
        if (updated == current) return
        _favoriteOrderIds.value = updated
        saveFavoriteIds(updated)
        showBanner("Perubahan Lagu yang Disukai disimpan.")
    }

    fun resolveRecentTrack(entry: RecentSearchEntry, onResolved: (TrackEntity) -> Unit) {
        if (entry.isArtist) return
        val tid = entry.trackId ?: return
        viewModelScope.launch {
            val fromDb = withContext(Dispatchers.IO) { dao.getTrackById(tid) }
            val fallbackInMemory = fromDb
                ?: (homeState.value.tracks + searchState.value.onlineTracks + searchState.value.localResults +
                    localTracks.value + _queue.value + recentHistory.value.map { it.track } +
                    allPlaylistTracksMap.value.values.flatten().map { it.track })
                    .firstOrNull { it.id == tid }
            if (fallbackInMemory != null) {
                onResolved(fallbackInMemory)
            } else {
                showBanner("Buka lagu ini dulu untuk menambahkan ke playlist atau favorit.")
            }
        }
    }

    fun toggleFavoriteRecentEntry(entry: RecentSearchEntry) {
        resolveRecentTrack(entry) { track -> toggleFavorite(track) }
    }

    fun renamePlaylist(playlistId: String, rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            showBanner("Nama playlist wajib 1-80 karakter.")
            return
        }
        val existing = playlists.value.firstOrNull { it.id == playlistId } ?: return
        viewModelScope.launch {
            runCatching {
                dao.upsertPlaylist(existing.copy(name = trimmed, updatedAtMs = System.currentTimeMillis()))
            }.onSuccess {
                showBanner("Playlist diubah menjadi \"$trimmed\"")
            }.onFailure {
                showBanner("Gagal mengubah nama playlist.")
            }
        }
    }

    fun pinTracksOffline(tracks: List<TrackEntity>) {
        val targets = tracks.filter { it.sourceType == SourceType.YT_MUSIC }.take(15)
        if (targets.isEmpty()) {
            showBanner("Tidak ada lagu online untuk diunduh.")
            return
        }
        showBanner("Mengunduh ${targets.size} lagu untuk offline...")
        viewModelScope.launch {
            var ok = 0
            for (tr in targets) {
                val res = offlineDownloads.downloadAndPinTrack(tr, userPrefs.value.cacheQuotaBytes, isPinned = true)
                if (res is DownloadResult.Success) ok++
            }
            showBanner("$ok dari ${targets.size} lagu berhasil disimpan offline.")
        }
    }

    fun saveTracksAsNewPlaylist(rawName: String, tracks: List<TrackEntity>) {
        val trimmed = rawName.trim()
        val uniqueTracks = tracks.distinctBy { it.id }
        if (trimmed.isEmpty() || uniqueTracks.isEmpty()) {
            showBanner("Tidak ada lagu untuk disimpan ke Koleksi.")
            return
        }
        val safeName = trimmed.take(80)
        val now = System.currentTimeMillis()
        val id = "pl:${UUID.randomUUID()}"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    dao.createPlaylistWithTracksAtomic(
                        playlist = PlaylistEntity(
                            id = id,
                            name = safeName,
                            automixEnabled = false,
                            createdAtMs = now,
                            updatedAtMs = now
                        ),
                        tracks = uniqueTracks,
                        entryIds = List(uniqueTracks.size) { UUID.randomUUID().toString() },
                        addedAtMs = now
                    )
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                showBanner("\"$safeName\" ditambahkan ke Koleksi Kamu.")
            } else {
                showBanner("Gagal menyimpan playlist. Coba lagi.")
            }
        }
    }

    private fun loadFavoriteIds(): List<String> = runCatching {
        val raw = favoritePrefs.getString("ids_json", null) ?: return emptyList()
        val arr = org.json.JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
    }.getOrDefault(emptyList())

    private fun saveFavoriteIds(ids: List<String>) {
        runCatching {
            val arr = org.json.JSONArray()
            ids.forEach { arr.put(it) }
            favoritePrefs.edit().putString("ids_json", arr.toString()).apply()
        }
    }

    fun removeRecentSearch(key: String) {
        val updated = _recentSearches.value.filterNot { it.key == key }
        _recentSearches.value = updated
        saveRecentSearches(updated)
    }

    fun openRecentEntry(entry: RecentSearchEntry) {
        if (entry.isArtist) {
            if (!entry.artistUrl.isNullOrBlank()) {
                openArtistDetail(
                    ArtistSummary(
                        id = entry.artistUrl,
                        name = entry.title,
                        url = entry.artistUrl,
                        artworkUri = entry.artworkUri,
                        subscriberCount = 0L
                    )
                )
            } else {
                openArtistByName(entry.title)
            }
        } else {
            val tid = entry.trackId ?: return
            viewModelScope.launch {
                val track = dao.getTrackById(tid)
                if (track != null) {
                    playTrack(track)
                } else {
                    updateSearchQuery(entry.title)
                }
            }
        }
    }

    private fun isUnknownArtistLabel(raw: String): Boolean {
        val cleaned = raw.trim()
        return cleaned.isBlank() || cleaned.equals("Unknown Artist", ignoreCase = true) || cleaned.equals("<unknown>", ignoreCase = true)
    }

    private fun normalizeRecentTrackSig(entry: RecentSearchEntry): String? {
        if (entry.isArtist) return null
        val artistPart = entry.subtitle.removePrefix("Lagu · ").removePrefix("Lagu").trim()
        val key = HomeTasteRotation.canonicalTrackKey(entry.title, artistPart)
        return if (key.isNotBlank()) "tr:$key" else null
    }

    private fun recordRecentTrack(track: TrackEntity) {
        val safeSubtitle = if (isUnknownArtistLabel(track.artist)) "Lagu" else "Lagu · ${track.artist.trim()}"
        val entry = RecentSearchEntry(
            key = "tr:${track.id}",
            title = track.title,
            subtitle = safeSubtitle,
            artworkUri = track.artworkUri,
            isArtist = false,
            trackId = track.id
        )
        pushRecentSearch(entry)
    }

    private fun recordRecentArtist(artist: ArtistSummary) {
        val cleanName = artist.name.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        if (isUnknownArtistLabel(cleanName)) return
        val entry = RecentSearchEntry(
            key = "ar:${cleanName.lowercase()}",
            title = cleanName,
            subtitle = "Artis",
            artworkUri = artist.artworkUri,
            isArtist = true,
            artistUrl = artist.url
        )
        pushRecentSearch(entry)
    }

    private fun pushRecentSearch(entry: RecentSearchEntry) {
        val incomingSig = normalizeRecentTrackSig(entry)
        val filtered = _recentSearches.value.filterNot { existing ->
            existing.key == entry.key ||
                (incomingSig != null && normalizeRecentTrackSig(existing) == incomingSig)
        }
        val updated = (listOf(entry) + filtered).take(14)
        _recentSearches.value = updated
        saveRecentSearches(updated)
    }

    private fun loadRecentSearches(): List<RecentSearchEntry> = runCatching {
        val raw = recentPrefs.getString("items_json", null) ?: return emptyList()
        val arr = org.json.JSONArray(raw)
        val seenKeys = mutableSetOf<String>()
        val seenSigs = mutableSetOf<String>()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title")
                val isArtist = obj.optBoolean("isArtist", false)
                if (isArtist && isUnknownArtistLabel(title)) continue
                val rawSub = obj.optString("subtitle")
                val cleanedSub = if (!isArtist && rawSub.startsWith("Lagu · ") && isUnknownArtistLabel(rawSub.removePrefix("Lagu · "))) {
                    "Lagu"
                } else {
                    rawSub
                }
                val entry = RecentSearchEntry(
                    key = obj.optString("key"),
                    title = title,
                    subtitle = cleanedSub,
                    artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() },
                    isArtist = isArtist,
                    artistUrl = obj.optString("artistUrl").takeIf { it.isNotBlank() },
                    trackId = obj.optString("trackId").takeIf { it.isNotBlank() }
                )
                val sig = normalizeRecentTrackSig(entry)
                if (!seenKeys.add(entry.key)) continue
                if (sig != null && !seenSigs.add(sig)) continue
                add(entry)
            }
        }
    }.getOrDefault(emptyList())

    private fun saveRecentSearches(items: List<RecentSearchEntry>) {
        val snapshot = items.toList()
        val seq = recentSearchWriteSeq.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            recentSearchWriteMutex.withLock {
                if (seq < lastCommittedRecentSearchSeq) return@withLock
                runCatching {
                    val arr = org.json.JSONArray()
                    snapshot.forEach { e ->
                        arr.put(
                            org.json.JSONObject().apply {
                                put("key", e.key)
                                put("title", e.title)
                                put("subtitle", e.subtitle)
                                put("artworkUri", e.artworkUri.orEmpty())
                                put("isArtist", e.isArtist)
                                put("artistUrl", e.artistUrl.orEmpty())
                                put("trackId", e.trackId.orEmpty())
                            }
                        )
                    }
                    recentPrefs.edit().putString("items_json", arr.toString()).apply()
                    lastCommittedRecentSearchSeq = seq
                }
            }
        }
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        super.onCleared()
        isClearing = true
        playTrackJob?.cancel()
        prepareJob?.cancel()
        prewarmJob?.cancel()
        lyricJob?.cancel()
        translateJob?.cancel()
        homeRecsJob?.cancel()
        homeChartsJob?.cancel()
        albumLookupJob?.cancel()
        top50Job?.cancel()
        suggestionsJob?.cancel()
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        detailJob?.cancel()
        controllerReconnectJob?.cancel()
        mixRenderObserveJob?.cancel()
        categoryHubJob?.cancel()
        playlistRecsJob?.cancel()
        autoQueueJob?.cancel()
        studioSearchJob?.cancel()
        transitionOpenJob?.cancel()
        automixStageJob?.cancel()
        spliceArmJob?.cancel()
        prepareNextTrackJob?.cancel()
        val wasFallbackBridging = container.isPlaylistMixBridging
        releaseFallbackBridgeWakeLock()
        setPlaylistMixBridging(false)
        container.onBridgePauseRequested = null
        if (container.isStudioEngineInitialized) {
            studioEngine.onPreviewDeckBExhausted = null
            studioEngine.onPreviewRestartRequested = null
        }
        studioCallbacksWired = false
        stopStudioPreviewExoContinuation(restorePrevious = false, clearSnapshot = true)
        val prevCtx = container.activePlaybackContext
        val isCtrlPlayingNow = mediaController?.playWhenReady == true
        val keepMixAliveForBackground = !wasFallbackBridging && prevCtx.automixPlaylistId != null && (
            container.mixBridgeCoordinator.armedPlan != null ||
                container.mixBridgeCoordinator.isSpliceActiveOrSplicing() ||
                isCtrlPlayingNow
            )
        container.activePlaybackContext = prevCtx.copy(hasActiveUi = false)
        container.mixBridgeCoordinator.onSpliceStartedMain = null
        container.mixBridgeCoordinator.onAutoTransitionToSplice = null
        container.mixBridgeCoordinator.onSpliceFinishedMain = null
        if (wasFallbackBridging && container.isPlaylistMixEngineInitialized) {
            // Stop orphaned dual-AudioTrack bridge so VM callbacks never leak or double-play.
            playlistMixEngine.stopPlaylistTransition()
            playlistMixEngine.releasePlaylistTransitionBuffers()
            mediaController?.let { c ->
                runCatching { c.volume = 1f }
            }
        }
        if (!keepMixAliveForBackground) {
            container.mixBridgeCoordinator.cancel(removeQueuedItem = true)
            if (!isCtrlPlayingNow) {
                DualDeckStudioEngine.setPinnedPlaybackMediaPath(null)
            }
            DualDeckStudioEngine.setPreloadedPinnedPlaybackMediaPath(null)
            if (container.isPlaylistMixEngineInitialized && !wasFallbackBridging) {
                playlistMixEngine.stopPlaylistTransition()
                playlistMixEngine.releasePlaylistTransitionBuffers()
            }
        }
        artistPickerJob?.cancel()
        if (container.isStudioEngineInitialized) {
            studioEngine.disposePreview("viewmodel_cleared")
        }
        val ctrl = mediaController
        val listener = playerListener
        if (ctrl != null && listener != null) {
            runCatching { ctrl.removeListener(listener) }
        }
        playerListener = null
        mediaController = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    companion object {
        const val FAVORITES_RECOMMENDATION_KEY = "__favorites__"

        internal fun shouldResetAutomixOnSeek(
            durationMs: Long,
            targetMs: Long,
            resetWindowMs: Long,
            skipFade: Boolean
        ): Boolean {
            if (durationMs <= 0L) return targetMs == 0L && skipFade
            val remainingAfterSeek = (durationMs - targetMs.coerceAtLeast(0L)).coerceAtLeast(0L)
            return if (resetWindowMs > 0L) {
                durationMs > 8_000L && remainingAfterSeek > resetWindowMs
            } else {
                skipFade && (targetMs == 0L || remainingAfterSeek > 1_000L)
            }
        }
    }
}
