package com.spofy.app.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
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
import com.spofy.app.MediaNavCommand
import com.spofy.app.SpofyApplication
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.audio.service.OutputRouteInfo
import com.spofy.app.audio.service.SpofyMediaSessionService
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.MixEdgeKey
import com.spofy.app.audio.studio.MixRenderWorker
import com.spofy.app.audio.studio.StudioPlayheadState
import com.spofy.app.audio.studio.StudioUiState
import com.spofy.app.core.queue.AutoQueueRecommender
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
import com.spofy.app.data.db.CrossfadeCurve
import com.spofy.app.data.db.ListeningStatsRow
import com.spofy.app.data.db.LyricDocumentEntity
import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaybackHistoryEntity
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TopArtistRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.db.escapeSqlLike
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.data.remote.SearchFilterMode
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.ui.lyrics.LrcParser
import com.spofy.app.ui.lyrics.ParsedLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class HomeFilterMode {
    SONGS_ONLY, PERSONAL_TOP, VIDEOS_REMIX
}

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
        val moved = current.removeAt(resolvedFrom)
        val minAllowedIdx = if (activeTrackId != null) {
            val activeIdx = current.indexOfFirst { it.id == activeTrackId }
            if (activeIdx >= 0) activeIdx + 1 else 0
        } else 0
        val resolvedTarget = current.indexOfFirst { it.id == targetId }
        val rawTargetIdx = when {
            resolvedTarget < 0 -> current.size
            fromIndex < toIndex -> resolvedTarget + 1
            else -> resolvedTarget
        }
        current.add(rawTargetIdx.coerceIn(minAllowedIdx, current.size), moved)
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
        val moved = current.removeAt(fromIdx)
        val minAllowedIdx = if (activeTrackId != null) {
            val activeIdx = current.indexOfFirst { it.id == activeTrackId }
            if (activeIdx >= 0) activeIdx + 1 else 0
        } else 0
        val targetIdx = if (insertBeforeTrackId != null) {
            val beforeIdx = current.indexOfFirst { it.id == insertBeforeTrackId }
            if (beforeIdx >= 0) beforeIdx.coerceAtLeast(minAllowedIdx) else current.size
        } else {
            current.size
        }
        current.add(targetIdx.coerceIn(0, current.size), moved)
        return current
    }
}

internal object HomeTasteRotation {
    private fun hasKnownArtist(track: TrackEntity): Boolean {
        val clean = track.artist.trim()
        return clean.isNotBlank() &&
            !clean.equals("Unknown Artist", ignoreCase = true) &&
            !clean.equals("<unknown>", ignoreCase = true)
    }

    fun buildFrequentRecents(
        personalTop: List<PersonalTopRow>,
        recentHistory: List<RecentHistoryRow>,
        tracksById: Map<String, TrackEntity>,
        fallbackTracks: List<TrackEntity>,
        limit: Int = 3
    ): List<TrackEntity> {
        val out = LinkedHashMap<String, TrackEntity>()
        val recentById = recentHistory.associateBy({ it.track.id }, { it.track })
        for (row in personalTop) {
            if (out.size >= limit) break
            val resolved = tracksById[row.trackId]?.takeIf(::hasKnownArtist)
                ?: recentById[row.trackId]?.takeIf(::hasKnownArtist)
            if (resolved != null) out.putIfAbsent(resolved.id, resolved)
        }
        for (row in recentHistory.sortedByDescending { it.playedAtMs }) {
            if (out.size >= limit) break
            if (hasKnownArtist(row.track)) out.putIfAbsent(row.track.id, row.track)
        }
        for (tr in fallbackTracks) {
            if (out.size >= limit) break
            if (hasKnownArtist(tr)) out.putIfAbsent(tr.id, tr)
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
            if (clean.isBlank() || clean.equals("Unknown Artist", ignoreCase = true) || clean.equals("Various Artists", ignoreCase = true)) return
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
            .filter { it.title.isNotBlank() && it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) }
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
            .filter { it.title.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) && it.id !in excludeTrackIds }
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
}

@Immutable
data class HomeUiState(
    val isLoading: Boolean = false,
    val tracks: List<TrackEntity> = emptyList(),
    val personalTop: List<PersonalTopRow> = emptyList(),
    val filterMode: HomeFilterMode = HomeFilterMode.SONGS_ONLY,
    val isOfflineFallback: Boolean = false,
    val errorMessage: String? = null,
    val recommendedForToday: List<HomeRecommendationItem> = emptyList(),
    val moreLikeArtistName: String = "",
    val moreLikeArtistArtwork: String? = null,
    val moreLikeItems: List<HomeRecommendationItem> = emptyList(),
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
    val detailLoading: Boolean = false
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
    PENDING, ACTIVE, COMPLETED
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
    val pairKey: String get() = "${outgoingItemId}__${incomingItemId}"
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
    private val ytClient = container.ytMusicClient
    private val lrclibClient = container.lrclibClient
    private val localScanner = container.localScanner
    private val offlineDownloads = container.offlineDownloads
    val audioProcessor = container.audioProcessor
    private val routeMonitor = container.routeMonitor
    val studioEngine = container.studioEngine

    private val _homeState = MutableStateFlow(HomeUiState(isLoading = true))
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val recentPrefs by lazy {
        application.getSharedPreferences("spofy_recent_search", android.content.Context.MODE_PRIVATE)
    }
    private val recentSearchWriteMutex = Mutex()
    private var recentSearchWriteSeq = 0L
    private var lastCommittedRecentSearchSeq = 0L
    private val _recentSearches = MutableStateFlow<List<RecentSearchEntry>>(loadRecentSearches())
    val recentSearches: StateFlow<List<RecentSearchEntry>> = _recentSearches.asStateFlow()

    private val favoritePrefs by lazy {
        application.getSharedPreferences("spofy_favorites", android.content.Context.MODE_PRIVATE)
    }
    private val initialFavoriteIds = loadFavoriteIds()
    private val _favoriteOrderIds = MutableStateFlow<List<String>>(initialFavoriteIds)
    val favoriteTrackIds: StateFlow<Set<String>> = _favoriteOrderIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialFavoriteIds.toSet())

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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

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
    private val homeSessionSeed: Long = System.currentTimeMillis() xor kotlin.random.Random.nextLong()
    private var homeRecsAttemptedSeed: Boolean = false

    private val _activePlaylistTransitionContext = MutableStateFlow<PlaylistTransitionEditContext?>(null)
    val activePlaylistTransitionContext: StateFlow<PlaylistTransitionEditContext?> =
        _activePlaylistTransitionContext.asStateFlow()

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

    val studioState: StateFlow<StudioUiState> = studioEngine.state
    val studioPlayheadState: StateFlow<StudioPlayheadState> = studioEngine.playheadState

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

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
    private var progressJob: Job? = null
    private var playTrackJob: Job? = null
    private val playTrackSeq = AtomicLong(0L)
    private var controllerReconnectJob: Job? = null
    private var playerListener: Player.Listener? = null
    private var trackPlayStartedWallMs: Long = 0L
    private val automixEdgeStates = mutableMapOf<String, AutomixTransitionState>()
    private var activeAutomixEdgeKey: String? = null
    private var automixFadeInUntilWallMs: Long = 0L
    private var activePlaylistBlendSec: Int = 10
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    @Volatile private var autoRecoveredTrackId: String? = null
    @Volatile private var autoRecoverAttempts: Int = 0
    @Volatile private var forceM4aFallbackTrackId: String? = null
    @Volatile private var failedUrlToExclude: String? = null
    private val detailBackStack = ArrayDeque<SearchUiState>()
    private var pendingResumePositionMs: Long? = null
    private var lastUserSeekWallMs: Long = 0L
    private var lastUserSeekTargetMs: Long = 0L
    private var shouldPlayAfterSeek: Boolean = false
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
                viewModelScope.launch(Dispatchers.Main) {
                    mediaController?.pause()
                }
            }
            is PlaybackEffect.SeekPlayback -> {
                viewModelScope.launch(Dispatchers.Main) {
                    val ctrl = mediaController ?: return@launch
                    val resumePlaying = shouldPlayAfterSeek || ctrl.playWhenReady
                    shouldPlayAfterSeek = false
                    ctrl.seekTo(effect.positionMs)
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
                viewModelScope.launch(Dispatchers.Main) {
                    mediaController?.pause()
                }
            }
        }
    }

    val playbackStore = MobiusStore(
        initialModel = PlaybackSessionModel(),
        update = PlaybackSessionUpdate,
        effectHandler = playbackEffectHandler,
        scope = viewModelScope,
        onEffectError = { _, err ->
            android.util.Log.w("SpofyVM", "Playback effect error: ${err.message}")
        }
    )

    val playbackState: StateFlow<PlaybackSessionModel> = playbackStore.model

    init {
        connectMediaController()
        observeMediaNavCommands()
        observeQueueNavAvailability()
        observePreferences()
        observeOutputRoute()
        observePersonalTop()
        observeSearchPipeline()
        loadHomeCharts(forceRefresh = false)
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
                val idx = queue.indexOfFirst { it.id == active?.id }
                val canPrev = hasTrack && (idx > 0 || queue.size > 1)
                val canNext = hasTrack && (idx in 0 until queue.lastIndex || queue.size > 1)
                canPrev to canNext
            }.distinctUntilChanged().collectLatest { (canPrev, canNext) ->
                container.canSkipPrevious = canPrev
                container.canSkipNext = canNext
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
                    runCatching { MediaController.releaseFuture(future) }
                    return@addListener
                }
                val ctrl = runCatching { future.get() }.getOrNull() ?: return@addListener
                playerListener?.let { old -> mediaController?.removeListener(old) }
                mediaController = ctrl
                val pListener = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        when (state) {
                            Player.STATE_READY -> {
                                if (autoRecoveredTrackId != null && autoRecoveredTrackId == _activeTrack.value?.id) {
                                    autoRecoveredTrackId = null
                                    autoRecoverAttempts = 0
                                }
                                val resumeMs = pendingResumePositionMs
                                if (resumeMs != null && resumeMs > 1_500L) {
                                    pendingResumePositionMs = null
                                    ctrl.seekTo(resumeMs)
                                }
                                val model = playbackStore.model.value
                                if (model.state == PlaybackLifecycleState.BUFFERING) {
                                    playbackStore.dispatch(PlaybackEvent.DecoderReady)
                                }
                                refreshSignalPath()
                            }
                            Player.STATE_ENDED -> {
                                advanceToNextTrack(fromCompletion = true)
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val current = playbackStore.model.value.state
                        val ctrlState = ctrl.playbackState
                        if (isPlaying && (current == PlaybackLifecycleState.PAUSED || current == PlaybackLifecycleState.BUFFERING)) {
                            playbackStore.dispatch(PlaybackEvent.Resume)
                        } else if (!isPlaying && current == PlaybackLifecycleState.PLAYING) {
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
                        val resumePos = ctrl.currentPosition.coerceAtLeast(0L)
                        val wasOfflineFile = currentMediaItem?.localConfiguration?.uri?.scheme?.equals("file", ignoreCase = true) == true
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

                        val canAutoRecover = active != null &&
                            active.sourceType == SourceType.YT_MUSIC &&
                            (autoRecoveredTrackId != active.id || autoRecoverAttempts < 2) &&
                            (!isBlockedOrRateLimited || autoRecoverAttempts == 0)

                        if (canAutoRecover && active != null) {
                            val recoverTrackId = active.id
                            val recoverSeq = playTrackSeq.get()
                            if (autoRecoveredTrackId != recoverTrackId) {
                                autoRecoveredTrackId = recoverTrackId
                                autoRecoverAttempts = 1
                            } else {
                                autoRecoverAttempts++
                            }
                            forceM4aFallbackTrackId = recoverTrackId
                            failedUrlToExclude = active.streamOrUri
                            pendingResumePositionMs = resumePos
                            viewModelScope.launch {
                                if (wasOfflineFile) {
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
                                    runCatching { dao.upsertTracks(listOf(cleared)) }
                                }
                                if (playTrackSeq.get() == recoverSeq && _activeTrack.value?.id == recoverTrackId) {
                                    playbackStore.dispatch(
                                        PlaybackEvent.SelectTrackAndPlay(cleared.id, cleared.durationMs)
                                    )
                                }
                            }
                            return
                        }
                        pendingResumePositionMs = null
                        forceM4aFallbackTrackId = null
                        failedUrlToExclude = null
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
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun hydrateFromExistingController(ctrl: MediaController) {
        val currentItemId = ctrl.currentMediaItem?.mediaId ?: return
        if (_activeTrack.value != null && playbackStore.model.value.state != PlaybackLifecycleState.IDLE) return
        viewModelScope.launch {
            val track = withContext(Dispatchers.IO) {
                runCatching { dao.getTrackById(currentItemId) }.getOrNull()
            } ?: return@launch
            if (_activeTrack.value == null) {
                _activeTrack.value = track
            }
            val pos = ctrl.currentPosition.coerceAtLeast(0L)
            val dur = ctrl.duration.takeIf { it > 0L } ?: track.durationMs
            _playbackPositionMs.value = pos
            if (playbackStore.model.value.state == PlaybackLifecycleState.IDLE) {
                playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(track.id, dur))
                if (ctrl.playbackState == Player.STATE_READY) {
                    playbackStore.dispatch(PlaybackEvent.DecoderReady)
                    playbackStore.dispatch(PlaybackEvent.ProgressTick(pos, dur))
                    if (!ctrl.isPlaying && !ctrl.playWhenReady) {
                        playbackStore.dispatch(PlaybackEvent.Pause)
                    }
                    startProgressPolling()
                }
            }
            loadLyricsForTrack(track)
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsRepo.preferences.collectLatest { prefs ->
                audioProcessor.updateSettings(
                    eqTenthsDb = prefs.eqBandsTenthsDb,
                    loudnessNorm = prefs.loudnessNormEnabled,
                    dspBypass = prefs.dspBypass,
                    vocalReductionPct = prefs.vocalReductionLevel
                )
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

    private fun observeSearchPipeline() {
        viewModelScope.launch {
            _searchQuery
                .debounce(150L)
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
                    }.onFailure { err ->
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            errorMessage = "Pencarian sedang gangguan. Menampilkan hasil lokal."
                        )
                    }
                }
        }
    }

    fun loadHomeCharts(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val region = if (forceRefresh) {
                userPrefs.value.chartRegion
            } else {
                prefsRepo.preferences.first().chartRegion
            }
            _homeState.value = _homeState.value.copy(isLoading = true, errorMessage = null)

            val localSeed = withContext(Dispatchers.IO) {
                runCatching {
                    dao.observeTracksBySource(SourceType.YT_MUSIC).first().take(40)
                }.getOrDefault(emptyList())
            }

            if (localSeed.isNotEmpty() && !forceRefresh) {
                _homeState.value = _homeState.value.copy(tracks = localSeed)
            }

            val fetchedResult = try {
                Result.success(ytClient.fetchChartsAndHome(region))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            fetchedResult.onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(fetched) } }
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
            }.onFailure { err ->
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
            _homeState.value = _homeState.value.copy(recommendationsLoading = true)
            val (topArtistPairs, recentTracks, favTracks) = withContext(Dispatchers.IO) {
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L
                val topArtistsRows = runCatching { dao.observeTopArtists(thirtyDaysAgo, 12).first() }.getOrDefault(emptyList())
                val recRows = runCatching { dao.observeRecentHistory(40).first() }.getOrDefault(emptyList())
                val favIds = _favoriteOrderIds.value.take(15)
                val favs = if (favIds.isNotEmpty()) runCatching { dao.getTracksByIdsChunked(favIds) }.getOrDefault(emptyList()) else emptyList()
                Triple(
                    topArtistsRows.map { it.artist to it.sampleArtworkUri },
                    recRows.map { it.track },
                    favs
                )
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
            val moreLikeArtist = seedArtists.getOrNull(1) ?: recArtist
            val seedTrackForRelated = (recentTracks + favTracks + chartTracks)
                .filter { it.sourceType == SourceType.YT_MUSIC && it.externalId.isNotBlank() }
                .distinctBy { it.id }
                .shuffled(kotlin.random.Random(effectiveSeed + 7L))
                .firstOrNull()
            val moreLikeSeedTrack = (recentTracks + favTracks + chartTracks)
                .firstOrNull {
                    it.sourceType == SourceType.YT_MUSIC &&
                        it.artist.equals(moreLikeArtist.first, ignoreCase = true)
                }

            val recPair = coroutineScope {
                val relatedDef = async {
                    if (seedTrackForRelated != null) {
                        runCatching { ytClient.fetchRelatedTracks(seedTrackForRelated.externalId, region) }
                            .getOrDefault(emptyList())
                    } else emptyList()
                }
                val albumsDef = async {
                    runCatching { ytClient.search(recArtist.first, SearchFilterMode.ALBUMS, region).albums }
                        .getOrDefault(emptyList())
                }
                val moreAlbumsDef = async {
                    runCatching { ytClient.search(moreLikeArtist.first, SearchFilterMode.ALBUMS, region).albums }
                        .getOrDefault(emptyList())
                }
                val moreRelatedDef = async {
                    if (moreLikeSeedTrack != null && moreLikeSeedTrack.externalId != seedTrackForRelated?.externalId) {
                        runCatching { ytClient.fetchRelatedTracks(moreLikeSeedTrack.externalId, region) }
                            .getOrDefault(emptyList())
                    } else {
                        runCatching { ytClient.search(moreLikeArtist.first, SearchFilterMode.SONGS, region).tracks }
                            .getOrDefault(emptyList())
                    }
                }
                Pair(
                    relatedDef.await() to albumsDef.await(),
                    moreRelatedDef.await() to moreAlbumsDef.await()
                )
            }

            val (recTracksRaw, recAlbumsRaw) = recPair.first
            val (moreTracksRaw, moreAlbumsRaw) = recPair.second
            val recItems = HomeTasteRotation.buildRecommendedItems(
                albums = recAlbumsRaw,
                tracks = recTracksRaw.ifEmpty { chartTracks.shuffled(kotlin.random.Random(effectiveSeed)) },
                excludeTrackIds = emptySet(),
                sessionSeed = effectiveSeed + 13L,
                limit = 10
            )
            val moreItems = HomeTasteRotation.buildRecommendedItems(
                albums = moreAlbumsRaw,
                tracks = moreTracksRaw.filterNot { it.artist.equals(moreLikeArtist.first, ignoreCase = true) }
                    .ifEmpty { moreTracksRaw },
                excludeTrackIds = emptySet(),
                sessionSeed = effectiveSeed + 29L,
                limit = 10
            )
            val newTracksToCache = (recTracksRaw + moreTracksRaw).distinctBy { it.id }
            if (newTracksToCache.isNotEmpty()) {
                withContext(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(newTracksToCache) } }
            }
            _homeState.value = _homeState.value.copy(
                recommendedForToday = recItems,
                moreLikeArtistName = if (moreItems.isNotEmpty()) moreLikeArtist.first else "",
                moreLikeArtistArtwork = moreLikeArtist.second,
                moreLikeItems = moreItems,
                recommendationsLoading = false
            )
        }
    }

    fun setHomeFilter(mode: HomeFilterMode) {
        _homeState.value = _homeState.value.copy(filterMode = mode)
    }

    fun setChartRegion(region: String) {
        viewModelScope.launch {
            prefsRepo.setChartRegion(region)
            loadHomeCharts(forceRefresh = true)
        }
    }

    fun updateSearchQuery(query: String) {
        val safe = query.take(120)
        _searchQuery.value = safe
        _searchState.value = _searchState.value.copy(query = safe)
    }

    fun openAlbumDetail(album: AlbumSummary) {
        if (_searchState.value.detailTitle != null && _searchState.value.detailIsArtist) {
            detailBackStack.addLast(_searchState.value)
        }
        detailJob?.cancel()
        val gen = ++detailRequestGen
        detailJob = viewModelScope.launch {
            _searchState.value = _searchState.value.copy(
                detailTitle = album.title,
                detailSubtitle = album.artist,
                detailArtworkUri = album.artworkUri,
                detailIsArtist = false,
                detailDescription = "",
                detailTracks = emptyList(),
                detailReleases = emptyList(),
                detailFeaturedPlaylists = emptyList(),
                detailLoading = true
            )
            val tracksResult = runCatching {
                ytClient.fetchAlbumOrPlaylistTracks(album.url, userPrefs.value.chartRegion)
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
                _searchState.value = _searchState.value.copy(
                    detailTracks = tracks,
                    detailLoading = false
                )
            }.onFailure {
                _searchState.value = _searchState.value.copy(detailLoading = false)
                showBanner("Gagal memuat daftar lagu album.")
            }
        }
    }

    fun openArtistDetail(artist: ArtistSummary) {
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
                detailLoading = true
            )
            val profileResult = runCatching {
                ytClient.fetchArtistProfile(artist.url, artist.name, userPrefs.value.chartRegion)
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

    fun openArtistByName(rawArtistName: String) {
        val primaryName = rawArtistName
            .split(Regex(""",|\bfeat\.|\bft\.| & | x """, RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.trim()
            .orEmpty()
            .ifBlank { rawArtistName.trim() }
        if (primaryName.isBlank()) return

        // Reuse exact matching cached artist summary immediately when available
        val cachedArtist = _searchState.value.artists.firstOrNull {
            it.name.equals(primaryName, ignoreCase = true)
        }
        if (cachedArtist != null) {
            openArtistDetail(cachedArtist)
            return
        }

        detailJob?.cancel()
        val gen = ++detailRequestGen
        detailJob = viewModelScope.launch {
            _searchState.value = _searchState.value.copy(
                detailTitle = primaryName,
                detailSubtitle = "Memuat profil artis...",
                detailArtworkUri = null,
                detailIsArtist = true,
                detailDescription = "",
                detailTracks = emptyList(),
                detailReleases = emptyList(),
                detailFeaturedPlaylists = emptyList(),
                detailLoading = true
            )
            val region = userPrefs.value.chartRegion
            val foundArtist = runCatching {
                ytClient.search(primaryName, SearchFilterMode.ARTISTS, region).artists.firstOrNull()
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()

            if (!isActive || gen != detailRequestGen) return@launch

            if (foundArtist != null) {
                openArtistDetail(foundArtist)
            } else {
                val fallbackTracks = runCatching {
                    val online = runCatching {
                        ytClient.search(primaryName, SearchFilterMode.SONGS, region).tracks
                    }.onFailure {
                        if (it is CancellationException) throw it
                    }.getOrDefault(emptyList())
                    if (online.isNotEmpty()) online else {
                        val local = dao.searchLocalTracksRaw(escapeSqlLike(primaryName), false)
                        val homeMatches = _homeState.value.tracks.filter {
                            it.artist.contains(primaryName, ignoreCase = true)
                        }
                        (homeMatches + local).distinctBy { it.id }
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                }.getOrDefault(emptyList())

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
            detailLoading = false
        )
    }

    fun playTrack(
        track: TrackEntity,
        queueContext: List<TrackEntity> = emptyList(),
        fromMixedPlaylistId: String? = null,
        mixedBlendSec: Int = 10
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
        playTrackJob?.cancel()
        _activePlaylistAutomixId.value = fromMixedPlaylistId
        activePlaylistBlendSec = mixedBlendSec.coerceIn(4, 24)
        automixEdgeStates.clear()
        activeAutomixEdgeKey = null
        automixFadeInUntilWallMs = 0L
        trackPlayStartedWallMs = System.currentTimeMillis()
        pendingResumePositionMs = null
        shouldPlayAfterSeek = false
        if (track.id != autoRecoveredTrackId) {
            autoRecoveredTrackId = null
            autoRecoverAttempts = 0
        }
        val existingQueue = _queue.value
        val reusingExistingQueue = queueContext.isNotEmpty() &&
            queueContext.size == existingQueue.size &&
            queueContext.zip(existingQueue).all { (a, b) -> a.id == b.id }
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
        _activeTrack.value = track
        _playbackPositionMs.value = 0L
        val curIdx = nextQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val upcomingCount = (nextQueue.size - curIdx - 1).coerceAtLeast(0)
        val shouldRefill = queueContext.isEmpty() ||
            upcomingCount < AutoQueueRecommender.REFILL_THRESHOLD_COUNT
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
                if (neededLocal <= 0) return@launch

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

                if (autoAdvanceWhenReady && addedAny && _activeTrack.value?.id == seed.id) {
                    advanceToNextTrack(fromCompletion = true)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep playback resilient even when offline or rate-limited
            } finally {
                _autoQueueLoading.value = false
            }
        }
    }

    fun togglePlayPause() {
        val state = playbackStore.model.value.state
        when (state) {
            PlaybackLifecycleState.PLAYING -> playbackStore.dispatch(PlaybackEvent.Pause)
            PlaybackLifecycleState.PAUSED -> playbackStore.dispatch(PlaybackEvent.Resume)
            PlaybackLifecycleState.ERROR, PlaybackLifecycleState.ENDED -> {
                _activeTrack.value?.let { playTrack(it, _queue.value) }
            }
            else -> Unit
        }
    }

    fun seekTo(targetMs: Long) {
        val safeTarget = targetMs.coerceAtLeast(0L)
        shouldPlayAfterSeek = playbackStore.model.value.state == PlaybackLifecycleState.PLAYING ||
            (mediaController?.playWhenReady == true)
        lastUserSeekTargetMs = safeTarget
        lastUserSeekWallMs = SystemClock.elapsedRealtime()
        val curTrack = _activeTrack.value
        val activeMixPlId = _activePlaylistAutomixId.value
        if (curTrack != null && activeMixPlId != null) {
            val dur = mediaController?.duration?.takeIf { it > 0L }
                ?: playbackStore.model.value.durationMs.takeIf { it > 0L }
                ?: curTrack.durationMs
            val nextTr = resolveNextAutomixTrack(curTrack, playbackStore.model.value.playbackMode)
            val edgeInfo = resolveAutomixEdgeInfo(activeMixPlId, curTrack, nextTr)
            if (edgeInfo != null && dur > 15_000L && edgeInfo.fadeWindowMs > 0L) {
                val remainingAfterSeek = (dur - safeTarget).coerceAtLeast(0L)
                if (remainingAfterSeek > edgeInfo.fadeWindowMs) {
                    if (automixEdgeStates[edgeInfo.edgeKey] != null) {
                        automixEdgeStates[edgeInfo.edgeKey] = AutomixTransitionState.PENDING
                        if (activeAutomixEdgeKey == edgeInfo.edgeKey) {
                            activeAutomixEdgeKey = null
                        }
                    }
                    if (automixFadeInUntilWallMs > 0L) {
                        val doneKey = activeAutomixEdgeKey
                        if (doneKey != null && doneKey != edgeInfo.edgeKey &&
                            automixEdgeStates[doneKey] == AutomixTransitionState.ACTIVE
                        ) {
                            automixEdgeStates[doneKey] = AutomixTransitionState.COMPLETED
                            runCatching { Log.d("SpofyMixAudit", "onTransitionComplete pairKey=$doneKey") }
                        }
                        if (doneKey != edgeInfo.edgeKey) {
                            activeAutomixEdgeKey = null
                        }
                        automixFadeInUntilWallMs = 0L
                        runCatching { mediaController?.volume = 1f }
                    }
                }
            }
        }
        _playbackPositionMs.value = safeTarget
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
        val idx = q.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx > 0) idx - 1 else q.lastIndex.coerceAtLeast(0)
        q.getOrNull(prevIdx)?.let { playTrack(it, q) }
    }

    private fun advanceToNextTrack(fromCompletion: Boolean) {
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
                        playedSessionIds.clear()
                        playedSessionIds.add(cur.id)
                        q.filter { it.id != cur.id }.randomOrNull()
                    }
                }
            }
            PlaybackMode.REPEAT_ALL -> q[(curIdx + 1) % q.size]
            PlaybackMode.SEQUENTIAL -> q.getOrNull(curIdx + 1)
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
            trackPlayStartedWallMs = System.currentTimeMillis()
            recordPlayedSessionId(nextTrack.id)
            autoQueuedIds.remove(nextTrack.id)
            _activeTrack.value = nextTrack
            loadLyricsForTrack(nextTrack)
            if (fromCompletion) {
                playbackStore.dispatch(PlaybackEvent.EndOfTrack(nextTrack.id, nextTrack.durationMs))
            } else {
                playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(nextTrack.id, nextTrack.durationMs))
            }
            val latestQ = _queue.value
            val latestIdx = latestQ.indexOfFirst { it.id == nextTrack.id }.coerceAtLeast(0)
            val remainingUpcoming = (latestQ.size - latestIdx - 1).coerceAtLeast(0)
            if (exhaustedShuffle || remainingUpcoming < AutoQueueRecommender.REFILL_THRESHOLD_COUNT) {
                refillSmartQueue(seed = nextTrack)
            }
        } else if (mode == PlaybackMode.SEQUENTIAL) {
            refillSmartQueue(seed = cur, autoAdvanceWhenReady = fromCompletion)
            if (!fromCompletion) {
                showBanner("Mencari lagu rekomendasi berikutnya...")
            }
        } else if (fromCompletion) {
            playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
        }
    }

    private suspend fun prepareAndLoadTrack(
        trackId: String,
        requestSeq: Long,
        dispatch: (PlaybackEvent) -> Unit
    ) {
        val resolvedResult = withContext(Dispatchers.IO) {
            val track: TrackEntity = dao.getTrackById(trackId)
                ?: _activeTrack.value?.takeIf { it.id == trackId }
                ?: return@withContext Result.failure<Pair<TrackEntity, String>>(
                    IllegalStateException("404_TRACK_NOT_FOUND|Track tidak ditemukan.")
                )

            val cachedAsset = dao.getOfflineAsset(track.id)
            var resolvedUri: String? = null
            var updatedTrack: TrackEntity = track

            if (cachedAsset != null && cachedAsset.status == OfflineStatus.CACHED_VERIFIED &&
                File(cachedAsset.localCachePath).exists()
            ) {
                resolvedUri = Uri.fromFile(File(cachedAsset.localCachePath)).toString()
                dao.upsertOfflineAsset(cachedAsset.copy(lastAccessedMs = System.currentTimeMillis()))
            } else if (track.sourceType != SourceType.YT_MUSIC) {
                resolvedUri = track.streamOrUri
            } else {
                val now = System.currentTimeMillis()
                val useM4aFallback = forceM4aFallbackTrackId == track.id
                val excludeUrl = if (useM4aFallback) failedUrlToExclude else null
                if (useM4aFallback) {
                    forceM4aFallbackTrackId = null
                    failedUrlToExclude = null
                }
                val canReuse = !useM4aFallback &&
                    track.streamOrUri.startsWith("https://") &&
                    !track.streamOrUri.contains("music.youtube.com/watch") &&
                    (track.streamExpiresAtMs ?: 0L) > now + 60_000L

                if (canReuse) {
                    resolvedUri = track.streamOrUri
                } else {
                    val streamResult = runCatching {
                        ytClient.resolveAudioStream(
                            videoIdOrUrl = track.externalId,
                            region = userPrefs.value.chartRegion,
                            preferM4a = useM4aFallback,
                            forceRefresh = useM4aFallback,
                            excludeUrl = excludeUrl
                        )
                    }
                    val stream = streamResult.getOrNull()
                    if (stream == null) {
                        return@withContext Result.failure<Pair<TrackEntity, String>>(
                            IllegalStateException("403_STREAM_RESOLVE|Lagu sementara tidak tersedia. Coba lagi.")
                        )
                    }
                    resolvedUri = stream.streamUrl
                    updatedTrack = track.copy(
                        codec = stream.codec,
                        bitrateKbps = stream.bitrateKbps,
                        sampleRateHz = stream.sampleRateHz,
                        streamOrUri = stream.streamUrl,
                        streamExpiresAtMs = stream.expiresAtMs
                    )
                    dao.upsertTracksPreservingMeta(listOf(updatedTrack))
                }
            }

            if (resolvedUri.isNullOrBlank()) {
                return@withContext Result.failure<Pair<TrackEntity, String>>(
                    IllegalStateException("403_STREAM_RESOLVE|Lagu gagal dimuat. Coba lagi.")
                )
            }
            val app = getApplication<Application>()
            val allowedFileRoots = listOf(
                File(app.filesDir, "offline_cache"),
                File(app.cacheDir, "yt_stream_buf")
            )
            if (!SecurityGuard.isAllowedStreamUri(resolvedUri, allowedFileRoots)) {
                return@withContext Result.failure<Pair<TrackEntity, String>>(
                    IllegalStateException("SEC_UNTRUSTED_URI|Sumber audio tidak valid.")
                )
            }
            Result.success(updatedTrack to resolvedUri)
        }

        if (playbackRequestSeq.get() != requestSeq) return
        val pair = resolvedResult.getOrElse { err ->
            val raw = err.message.orEmpty()
            val code = raw.substringBefore('|', "403_STREAM_RESOLVE")
            val msg = raw.substringAfter('|', "Lagu gagal dimuat. Coba lagi.")
            dispatch(PlaybackEvent.PlaybackFailed(code, msg))
            return
        }
        val (updatedTrack, resolvedUri) = pair

        _activeTrack.value = updatedTrack
        refreshSignalPath(updatedTrack)

        val mediaItem = MediaItem.Builder()
            .setMediaId(updatedTrack.id)
            .setUri(resolvedUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(updatedTrack.title)
                    .setArtist(updatedTrack.artist)
                    .setAlbumTitle(updatedTrack.album)
                    .setArtworkUri(updatedTrack.artworkUri?.let { Uri.parse(it) })
                    .build()
            )
            .build()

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
            ctrl.playWhenReady = true
            warmNextTrackStream(updatedTrack.id)
        }
    }

    private fun warmNextTrackStream(currentTrackId: String) {
        prewarmJob?.cancel()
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
                val resolved = ytClient.resolveAudioStream(nextTrack.externalId, userPrefs.value.chartRegion)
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
            while (isActive) {
                val ctrl = mediaController
                val model = playbackStore.model.value
                if (ctrl != null && model.state == PlaybackLifecycleState.PLAYING) {
                    val rawPos = ctrl.currentPosition.coerceAtLeast(0L)
                    val justSeeked = (SystemClock.elapsedRealtime() - lastUserSeekWallMs) < 700L
                    val pos = if (justSeeked && abs(rawPos - lastUserSeekTargetMs) > 2_000L) {
                        lastUserSeekTargetMs
                    } else {
                        rawPos
                    }
                    val dur = ctrl.duration.takeIf { it > 0L } ?: model.durationMs
                    _playbackPositionMs.value = pos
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
                    if (automixFadeInUntilWallMs > 0L) {
                        if (automixFadeInUntilWallMs > nowMs) {
                            pollDelayMs = 50L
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
                    } else if (activeMixPlId != null && curTrack != null && dur > 15_000L) {
                        val remainingMs = (dur - pos).coerceAtLeast(0L)
                        val q = _queue.value
                        val nextTr = resolveNextAutomixTrack(curTrack, model.playbackMode)
                        val edgeInfo = resolveAutomixEdgeInfo(activeMixPlId, curTrack, nextTr)
                        val edgeState = edgeInfo?.let { automixEdgeStates[it.edgeKey] ?: AutomixTransitionState.PENDING }
                        if (edgeInfo != null &&
                            !edgeInfo.skipFade &&
                            edgeInfo.fadeWindowMs > 0L &&
                            edgeState == AutomixTransitionState.PENDING &&
                            remainingMs in 1L..edgeInfo.fadeWindowMs &&
                            q.size > 1
                        ) {
                            pollDelayMs = 50L
                            val x = (remainingMs.toFloat() / edgeInfo.fadeWindowMs.toFloat()).coerceIn(0f, 1f)
                            ctrl.volume = kotlin.math.sin(x * (kotlin.math.PI / 2.0)).toFloat().coerceAtLeast(0.05f)
                            if (remainingMs <= 300L) {
                                automixEdgeStates[edgeInfo.edgeKey] = AutomixTransitionState.ACTIVE
                                activeAutomixEdgeKey = edgeInfo.edgeKey
                                automixFadeInUntilWallMs = nowMs + 1_500L
                                advanceToNextTrack(fromCompletion = true)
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
        lyricJob?.cancel()
        translateRequestGen++
        translateJob?.cancel()
        lyricJob = viewModelScope.launch {
            _lyricsState.value = LyricsUiState(isLoading = true)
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
                refineAutoQueueLocaleFromLyrics(track, parsed)
                if (parsed.tier == SyncTier.LINE || parsed.tier == SyncTier.WORD) {
                    return@launch
                }
            }

            // Try YouTube Music built-in lyrics first for YT_MUSIC, then LRCLIB fallback
            val fromYt = if (track.sourceType == SourceType.YT_MUSIC) {
                try {
                    ytClient.fetchYouTubeMusicLyrics(track.externalId, userPrefs.value.chartRegion)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }

            val remote = if (fromYt != null && fromYt.syncTier == SyncTier.LINE) {
                fromYt
            } else {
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
                } ?: fromYt
            }

            if (_activeTrack.value?.id != track.id) return@launch
            if (remote != null) {
                val parsed = withContext(Dispatchers.Default) {
                    runCatching { LrcParser.parse(remote.rawContent) }
                        .getOrElse { ParsedLyrics(SyncTier.NONE, emptyList()) }
                }
                if (_activeTrack.value?.id != track.id) return@launch
                runCatching {
                    dao.upsertLyric(
                        LyricDocumentEntity(
                            trackId = track.id,
                            syncTier = parsed.tier,
                            rawLrcContent = remote.rawContent,
                            sourceOrigin = remote.origin,
                            syncOffsetMs = 0,
                            fetchedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = parsed,
                    origin = remote.origin,
                    trackOffsetMs = 0
                )
                refineAutoQueueLocaleFromLyrics(track, parsed)
            } else {
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = ParsedLyrics(SyncTier.NONE, emptyList()),
                    origin = null,
                    errorMessage = "Lirik tidak tersedia untuk lagu ini."
                )
            }
        }
    }

    private fun refineAutoQueueLocaleFromLyrics(track: TrackEntity, parsed: ParsedLyrics) {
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

    fun unpinOrDeleteOffline(trackId: String) {
        viewModelScope.launch {
            offlineDownloads.deleteCachedAsset(trackId)
            showBanner("Cache offline dihapus.")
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
            val tracksRes = try {
                ytClient.search(query, SearchFilterMode.SONGS, region)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            val albumsRes = try {
                ytClient.search(query, SearchFilterMode.ALBUMS, region)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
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
            showBanner(
                if (nextMixed) "Mode Mix aktif: transisi & BPM/Key ditampilkan."
                else "Mode Mix dinonaktifkan (Normal playlist)."
            )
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
            showBanner("Urutan playlist diselaraskan berdasarkan BPM & Camelot Key.")
        }
    }

    private data class AutomixEdgeInfo(
        val edgeKey: String,
        val transition: PlaylistTransitionEntity?,
        val skipFade: Boolean,
        val fadeWindowMs: Long
    )

    private fun resolveNextAutomixTrack(
        curTrack: TrackEntity,
        mode: PlaybackMode
    ): TrackEntity? {
        val q = _queue.value
        val curIdx = q.indexOfFirst { it.id == curTrack.id }
        if (curIdx < 0) return null
        return when (mode) {
            PlaybackMode.REPEAT_ONE -> null
            PlaybackMode.REPEAT_ALL -> if (q.size > 1) q[(curIdx + 1) % q.size] else null
            PlaybackMode.SHUFFLE -> q.firstOrNull { it.id != curTrack.id }
            PlaybackMode.SEQUENTIAL -> q.getOrNull(curIdx + 1)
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
        val itemEdgeKey = matchIdx?.let { "${plRows[it].entryId}->${plRows[it + 1].entryId}" }
        val itemEdgeId = itemEdgeKey?.let { "$activeMixPlId:$it" }
        val legacyKey = "${curTrack.id}->${nextTr.id}"
        val transitions = activeAutomixTransitions.value
        val pairTrans = (itemEdgeId?.let { transitions[it] })
            ?: (itemEdgeKey?.let { transitions[it] })
            ?: transitions[legacyKey]
        val effectiveKey = itemEdgeKey ?: legacyKey
        val skipFade = pairTrans?.presetName == "NO_TRANSITION"
        val fadeWindowMs = when {
            skipFade -> 0L
            pairTrans != null -> (pairTrans.transitionBars * 400L).coerceIn(1_800L, 4_500L)
            else -> (activePlaylistBlendSec * 250L).coerceIn(2_000L, 4_000L)
        }
        return AutomixEdgeInfo(
            edgeKey = effectiveKey,
            transition = pairTrans,
            skipFade = skipFade,
            fadeWindowMs = fadeWindowMs
        )
    }

    private fun putTransitionKeys(
        map: MutableMap<String, PlaylistTransitionEntity>,
        entity: PlaylistTransitionEntity
    ) {
        map[entity.id] = entity
        val itemPrefix = "${entity.playlistId}:"
        if (entity.id.startsWith(itemPrefix)) {
            map[entity.id.removePrefix(itemPrefix)] = entity
        }
        map["${entity.fromTrackId}->${entity.toTrackId}"] = entity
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
        if (mediaController?.isPlaying == true ||
            mediaController?.playWhenReady == true ||
            playbackStore.model.value.state == PlaybackLifecycleState.PLAYING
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
        val edgeId = "${playlistId}:${outgoingItemId}->${incomingItemId}"
        val itemEdgeKey = "${outgoingItemId}->${incomingItemId}"
        val legacyKey = "${fromTrack.id}->${toTrack.id}"
        val knownSaved = selectedPlaylistTransitions.value[edgeId]
            ?: selectedPlaylistTransitions.value[itemEdgeKey]
            ?: selectedPlaylistTransitions.value[legacyKey]
        val edgeKey = MixEdgeKey(
            playlistId = playlistId,
            outgoingItemId = outgoingItemId,
            incomingItemId = incomingItemId
        )
        if (knownSaved != null) {
            studioEngine.openEdgePair(viewModelScope, edgeKey, fromTrack, toTrack, knownSaved)
        } else {
            transitionOpenJob = viewModelScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        dao.getPlaylistTransition(playlistId, fromTrack.id, toTrack.id)
                    }.getOrNull()
                }
                val current = _activePlaylistTransitionContext.value
                if (current?.pairKey != ctx.pairKey || current.playlistId != ctx.playlistId) {
                    return@launch
                }
                studioEngine.openEdgePair(viewModelScope, edgeKey, fromTrack, toTrack, saved)
            }
        }
    }

    private fun persistActiveTransition(ctx: PlaylistTransitionEditContext): PlaylistTransitionEntity {
        val edgeId = "${ctx.playlistId}:${ctx.outgoingItemId}->${ctx.incomingItemId}"
        val entity = studioEngine.toPlaylistTransitionEntity(
            playlistId = ctx.playlistId,
            fromTrackId = ctx.fromTrack.id,
            toTrackId = ctx.toTrack.id,
            isCustom = true
        ).copy(id = edgeId)
        _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value + (edgeId to entity)
        viewModelScope.launch(Dispatchers.IO) {
            val savedOk = runCatching {
                val existing = dao.getPlaylistTransition(ctx.playlistId, ctx.fromTrack.id, ctx.toTrack.id)
                if (existing != null && existing.id != edgeId) {
                    dao.deletePlaylistTransition(ctx.playlistId, ctx.fromTrack.id, ctx.toTrack.id)
                }
                dao.upsertPlaylistTransition(entity)
            }.onFailure { err ->
                Log.w("SpofyVM", "Failed saving transition edge=$edgeId: ${err.message}")
            }.isSuccess
            if (savedOk) {
                withTimeoutOrNull(2_000L) {
                    dao.observePlaylistTransitions(ctx.playlistId).first { rows ->
                        rows.any { it.id == edgeId && it.updatedAtMs >= entity.updatedAtMs }
                    }
                }
            }
            _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value.let { cur ->
                if (cur[edgeId]?.updatedAtMs == entity.updatedAtMs) cur - edgeId else cur
            }
        }
        return entity
    }

    fun disposeStudioPreview(reason: String = "unmount") {
        transitionOpenJob?.cancel()
        studioEngine.disposePreview(reason)
    }

    fun saveActivePlaylistTransition() {
        val ctx = _activePlaylistTransitionContext.value ?: return
        transitionOpenJob?.cancel()
        persistActiveTransition(ctx)
        studioEngine.disposePreview("save")
        _activePlaylistTransitionContext.value = null
        showBanner("Transisi \"${ctx.fromTrack.title}\" → \"${ctx.toTrack.title}\" tersimpan.")
    }

    fun saveAndPlayPlaylistTransition() {
        val ctx = _activePlaylistTransitionContext.value ?: return
        transitionOpenJob?.cancel()
        persistActiveTransition(ctx)
        studioEngine.disposePreview("save_and_play")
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
        playTrack(
            track = startTrack,
            queueContext = queueTracks,
            fromMixedPlaylistId = ctx.playlistId,
            mixedBlendSec = blendSec
        )
        showBanner("Transisi tersimpan. Memutar \"${ctx.playlistName}\"...")
    }

    fun cancelPlaylistTransitionEdit() {
        transitionOpenJob?.cancel()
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
                showBanner(msg)
                onResult?.invoke(added, msg)
            }.onFailure {
                val msg = "Gagal menambahkan lagu ke playlist."
                showBanner(msg)
                onResult?.invoke(false, msg)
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

                // Re-read current playlist tracks defensively in case user added while loading
                val latestExisting = try {
                    dao.observePlaylistTracks(playlistId).first().map { it.track.id }.toSet()
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    existingIds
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

    fun clearPlaylistRecommendations() {
        playlistRecsJob?.cancel()
        _playlistRecommendationsLoading.value = false
    }

    fun movePlaylistEntry(rows: List<PlaylistTrackRow>, fromIdx: Int, toIdx: Int) {
        if (fromIdx !in rows.indices || toIdx !in rows.indices || fromIdx == toIdx) return
        val reordered = rows.toMutableList()
        val moved = reordered.removeAt(fromIdx)
        reordered.add(toIdx, moved)
        viewModelScope.launch {
            runCatching { dao.reorderPlaylistAtomic(reordered.map { it.entryId }) }
        }
    }

    fun commitPlaylistEdits(
        playlistName: String,
        removedEntryIds: List<String>,
        orderedEntryIds: List<String>
    ) {
        viewModelScope.launch {
            runCatching {
                removedEntryIds.forEach { entryId -> dao.deletePlaylistTrack(entryId) }
                if (orderedEntryIds.isNotEmpty()) {
                    dao.reorderPlaylistAtomic(orderedEntryIds)
                }
            }.onSuccess {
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
        playlistName: String? = null
    ) {
        viewModelScope.launch {
            runCatching { dao.deletePlaylistTrack(entryId) }
                .onSuccess {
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
            _optimisticPlaylistTransitions.value = _optimisticPlaylistTransitions.value
                .filterValues { it.playlistId != playlistId }
            if (_selectedPlaylistId.value == playlistId) {
                _selectedPlaylistId.value = null
            }
            showBanner("Playlist dihapus. File asli tetap aman.")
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
        viewModelScope.launch {
            launch(Dispatchers.IO) { runCatching { dao.upsertTracksPreservingMeta(listOf(track)) } }
            studioEngine.loadTrackToDeck(isDeckA, track)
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
                    MixRenderWorker.KEY_DECK_B_TRACK_ID to deckBId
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
                    dao.upsertPlaylist(
                        PlaylistEntity(
                            id = id,
                            name = trimmed,
                            createdAtMs = now,
                            updatedAtMs = now
                        )
                    )
                    dao.addTrackToPlaylistAtomic(
                        playlistId = id,
                        track = track,
                        entryId = UUID.randomUUID().toString(),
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

    fun toggleFavorite(track: TrackEntity) {
        val current = _favoriteOrderIds.value
        val adding = track.id !in current
        val updated = if (adding) {
            listOf(track.id) + current
        } else {
            current.filterNot { it == track.id }
        }
        _favoriteOrderIds.value = updated
        saveFavoriteIds(updated)
        if (adding) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { dao.upsertTracksPreservingMeta(listOf(track)) }
            }
            showBanner("\"${track.title}\" ditambahkan ke Lagu yang Disukai")
        } else {
            showBanner("\"${track.title}\" dihapus dari Lagu yang Disukai")
        }
    }

    fun setFavoritesBatch(tracks: List<TrackEntity>, liked: Boolean) {
        val distinct = tracks.distinctBy { it.id }
        if (distinct.isEmpty()) return
        val current = _favoriteOrderIds.value
        val currentSet = current.toSet()
        if (liked) {
            val toAdd = distinct.filterNot { it.id in currentSet }
            if (toAdd.isEmpty()) return
            val updated = toAdd.map { it.id } + current
            _favoriteOrderIds.value = updated
            saveFavoriteIds(updated)
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { dao.upsertTracksPreservingMeta(toAdd) }
            }
            showBanner("${distinct.size} lagu ditambahkan ke Lagu yang Disukai")
        } else {
            val removeIds = distinct.mapTo(HashSet()) { it.id }
            val updated = current.filterNot { it in removeIds }
            if (updated.size == current.size) return
            _favoriteOrderIds.value = updated
            saveFavoriteIds(updated)
            showBanner("${distinct.size} lagu dihapus dari Lagu yang Disukai")
        }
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
        val t = entry.title.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
        val artistPart = entry.subtitle.removePrefix("Lagu · ").removePrefix("Lagu").trim()
        val a = if (isUnknownArtistLabel(artistPart)) "" else artistPart.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
        return if (t.isNotBlank()) "tr:$t|$a" else null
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
        val seq = ++recentSearchWriteSeq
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
        studioEngine.disposePreview("viewmodel_cleared")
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
}
