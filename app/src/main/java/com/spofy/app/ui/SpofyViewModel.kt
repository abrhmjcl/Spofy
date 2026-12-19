package com.spofy.app.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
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
import com.spofy.app.SpofyApplication
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.audio.service.OutputRouteInfo
import com.spofy.app.audio.service.SpofyMediaSessionService
import com.spofy.app.audio.studio.MixRenderWorker
import com.spofy.app.audio.studio.StudioUiState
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
import com.spofy.app.data.db.LyricDocumentEntity
import com.spofy.app.data.db.LyricOrigin
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaybackHistoryEntity
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.db.escapeSqlLike
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.data.remote.SearchFilterMode
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.ui.lyrics.LrcParser
import com.spofy.app.ui.lyrics.ParsedLyrics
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class HomeFilterMode {
    SONGS_ONLY, PERSONAL_TOP, VIDEOS_REMIX
}

data class HomeUiState(
    val isLoading: Boolean = false,
    val tracks: List<TrackEntity> = emptyList(),
    val personalTop: List<PersonalTopRow> = emptyList(),
    val filterMode: HomeFilterMode = HomeFilterMode.SONGS_ONLY,
    val isOfflineFallback: Boolean = false,
    val errorMessage: String? = null
)

data class RecentSearchEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val isArtist: Boolean,
    val artistUrl: String? = null,
    val trackId: String? = null
)

data class SearchUiState(
    val query: String = "",
    val filterMode: SearchFilterMode = SearchFilterMode.SONGS,
    val losslessLocalOnly: Boolean = false,
    val isLoading: Boolean = false,
    val suggestions: List<String> = emptyList(),
    val localResults: List<TrackEntity> = emptyList(),
    val onlineTracks: List<TrackEntity> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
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

data class LyricsUiState(
    val isLoading: Boolean = false,
    val parsed: ParsedLyrics = ParsedLyrics(SyncTier.NONE, emptyList()),
    val origin: LyricOrigin? = null,
    val trackOffsetMs: Int = 0,
    val errorMessage: String? = null
)

data class SignalPathUiState(
    val sourceCodec: String = "-",
    val sourceSampleRateHz: Int = 0,
    val sourceBitrateKbps: Int = 0,
    val dspStage: String = "Float32 EQ + Limiter",
    val outputHardware: String = "Device Speaker"
)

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
    private val _searchFilter = MutableStateFlow(SearchFilterMode.SONGS)
    private val _losslessLocalOnly = MutableStateFlow(false)
    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val recentPrefs by lazy {
        application.getSharedPreferences("spofy_recent_search", android.content.Context.MODE_PRIVATE)
    }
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

    val favoriteTracks: StateFlow<List<TrackEntity>> = combine(
        dao.observeAllTracks(),
        _favoriteOrderIds
    ) { allTracks, orderIds ->
        val byId = allTracks.associateBy { it.id }
        orderIds.mapNotNull { byId[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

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

    val studioState: StateFlow<StudioUiState> = studioEngine.state

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _studioSearchResults = MutableStateFlow<List<TrackEntity>>(emptyList())
    val studioSearchResults: StateFlow<List<TrackEntity>> = _studioSearchResults.asStateFlow()

    private val _studioSearchLoading = MutableStateFlow(false)
    val studioSearchLoading: StateFlow<Boolean> = _studioSearchLoading.asStateFlow()

    private var studioSearchJob: Job? = null
    private var suggestionsJob: Job? = null
    private val playbackRequestSeq = AtomicLong(0L)
    private var prepareJob: Job? = null
    private var prewarmJob: Job? = null
    private var lyricJob: Job? = null
    private var progressJob: Job? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var autoRecoveredTrackId: String? = null
    private var forceM4aFallbackTrackId: String? = null
    private var failedUrlToExclude: String? = null
    private val detailBackStack = ArrayDeque<SearchUiState>()
    private var pendingResumePositionMs: Long? = null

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
                    mediaController?.seekTo(effect.positionMs)
                }
            }
            is PlaybackEffect.RecordHistoryIfValid -> {
                val thresholdMs = minOf(30_000L, effect.durationMs / 2L)
                if (effect.durationMs > 0L && effect.listenedMs >= thresholdMs) {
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
        scope = viewModelScope
    )

    val playbackState: StateFlow<PlaybackSessionModel> = playbackStore.model

    init {
        connectMediaController()
        observePreferences()
        observeOutputRoute()
        observePersonalTop()
        observeSearchPipeline()
        loadHomeCharts(forceRefresh = false)
    }

    private fun connectMediaController() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, SpofyMediaSessionService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val ctrl = runCatching { future.get() }.getOrNull() ?: return@addListener
                mediaController = ctrl
                ctrl.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        when (state) {
                            Player.STATE_READY -> {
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
                        if (isPlaying && current == PlaybackLifecycleState.PAUSED) {
                            playbackStore.dispatch(PlaybackEvent.Resume)
                        } else if (!isPlaying && current == PlaybackLifecycleState.PLAYING) {
                            val ctrlState = ctrl.playbackState
                            if (ctrlState != Player.STATE_ENDED && ctrlState != Player.STATE_IDLE) {
                                playbackStore.dispatch(PlaybackEvent.Pause)
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val active = _activeTrack.value
                        val resumePos = ctrl.currentPosition.coerceAtLeast(0L)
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

                        if (!isBlockedOrRateLimited &&
                            active != null &&
                            active.sourceType == SourceType.YT_MUSIC &&
                            autoRecoveredTrackId != active.id
                        ) {
                            autoRecoveredTrackId = active.id
                            forceM4aFallbackTrackId = active.id
                            failedUrlToExclude = active.streamOrUri
                            pendingResumePositionMs = resumePos
                            viewModelScope.launch {
                                val cleared = active.copy(
                                    streamExpiresAtMs = 0L,
                                    streamOrUri = "https://music.youtube.com/watch?v=${active.externalId}"
                                )
                                _activeTrack.value = cleared
                                dao.upsertTracks(listOf(cleared))
                                playbackStore.dispatch(
                                    PlaybackEvent.SelectTrackAndPlay(cleared.id, cleared.durationMs)
                                )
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
                            isBlockedOrRateLimited -> "Server membatasi sementara (verifikasi/limit IP). Putar lagu lokal/offline atau coba sebentar lagi."
                            isForbidden -> "Server audio memutus stream ini (HTTP 403). Coba putar lagu lain atau simpan offline."
                            else -> "Stream gagal diputar: ${error.localizedMessage ?: "coba putar ulang"}"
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
                })
            },
            ContextCompat.getMainExecutor(app)
        )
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
            combine(_searchQuery, _searchFilter, _losslessLocalOnly) { q, f, lossless ->
                Triple(q, f, lossless)
            }
                .debounce(320L)
                .distinctUntilChanged()
                .collectLatest { (query, filter, lossless) ->
                    val trimmed = query.trim()
                    if (trimmed.isBlank()) {
                        suggestionsJob?.cancel()
                        _searchState.value = _searchState.value.copy(
                            filterMode = filter,
                            losslessLocalOnly = lossless,
                            isLoading = false,
                            suggestions = emptyList(),
                            localResults = emptyList(),
                            onlineTracks = emptyList(),
                            albums = emptyList(),
                            artists = emptyList(),
                            errorMessage = null
                        )
                        return@collectLatest
                    }

                    // Do NOT overwrite `query` here so fast IME typing never jumps or drops letters
                    val localMatches = runCatching {
                        dao.searchLocalTracksRaw(escapeSqlLike(trimmed), lossless)
                    }.getOrDefault(emptyList())

                    // Require >= 2 chars before firing online search/suggestions to avoid IP throttling
                    if (trimmed.length < 2) {
                        suggestionsJob?.cancel()
                        _searchState.value = _searchState.value.copy(
                            filterMode = filter,
                            losslessLocalOnly = lossless,
                            isLoading = false,
                            suggestions = emptyList(),
                            localResults = localMatches,
                            errorMessage = null
                        )
                        return@collectLatest
                    }

                    _searchState.value = _searchState.value.copy(
                        filterMode = filter,
                        losslessLocalOnly = lossless,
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
                            _searchState.value = _searchState.value.copy(suggestions = sug)
                        }
                    }

                    val result = runCatching { ytClient.search(trimmed, filter, region) }
                    result.onSuccess { bundle ->
                        if (bundle.tracks.isNotEmpty()) {
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching { dao.upsertTracks(bundle.tracks) }
                            }
                        }
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            onlineTracks = bundle.tracks,
                            albums = bundle.albums,
                            artists = bundle.artists,
                            errorMessage = null
                        )
                    }.onFailure { err ->
                        _searchState.value = _searchState.value.copy(
                            isLoading = false,
                            errorMessage = "Pencarian online gagal (${err.message ?: "offline"}). Menampilkan hasil lokal."
                        )
                    }
                }
        }
    }

    fun loadHomeCharts(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val cached = dao.observeTracksBySource(SourceType.YT_MUSIC)
            // Read snapshot once via dao query or first flow emission
            val region = userPrefs.value.chartRegion
            _homeState.value = _homeState.value.copy(isLoading = true, errorMessage = null)

            val localSeed = runCatching {
                dao.searchLocalTracksRaw("", false)
            }.getOrDefault(emptyList()).filter { it.sourceType == SourceType.YT_MUSIC }

            if (localSeed.isNotEmpty() && !forceRefresh) {
                _homeState.value = _homeState.value.copy(tracks = localSeed)
            }

            runCatching {
                ytClient.fetchChartsAndHome(region)
            }.onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    dao.upsertTracks(fetched)
                    _homeState.value = _homeState.value.copy(
                        isLoading = false,
                        tracks = fetched,
                        isOfflineFallback = false,
                        errorMessage = null
                    )
                } else {
                    _homeState.value = _homeState.value.copy(
                        isLoading = false,
                        tracks = localSeed,
                        isOfflineFallback = localSeed.isNotEmpty(),
                        errorMessage = if (localSeed.isEmpty()) {
                            if (ytClient.isTemporarilyRateLimited()) {
                                "Server membatasi sementara (verifikasi/limit IP). Putar lagu lokal/offline atau coba sebentar lagi."
                            } else {
                                "Katalog chart belum tersedia. Coba cari lagu langsung di tab Search."
                            }
                        } else null
                    )
                }
            }.onFailure { err ->
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    tracks = localSeed,
                    isOfflineFallback = localSeed.isNotEmpty(),
                    errorMessage = if (localSeed.isEmpty()) {
                        "Tidak dapat memuat katalog musik (${err.message ?: "periksa koneksi"})."
                    } else {
                        null
                    }
                )
            }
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

    fun updateSearchFilter(mode: SearchFilterMode) {
        _searchFilter.value = mode
        _searchState.value = _searchState.value.copy(filterMode = mode)
    }

    fun toggleLosslessLocalOnly() {
        val next = !_losslessLocalOnly.value
        _losslessLocalOnly.value = next
        _searchState.value = _searchState.value.copy(losslessLocalOnly = next)
    }

    fun openAlbumDetail(album: AlbumSummary) {
        if (_searchState.value.detailTitle != null && _searchState.value.detailIsArtist) {
            detailBackStack.addLast(_searchState.value)
        }
        viewModelScope.launch {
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
            runCatching {
                ytClient.fetchAlbumOrPlaylistTracks(album.url, userPrefs.value.chartRegion)
            }.onSuccess { tracks ->
                if (tracks.isNotEmpty()) runCatching { dao.upsertTracks(tracks) }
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
        viewModelScope.launch {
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
            runCatching {
                ytClient.fetchArtistProfile(artist.url, artist.name, userPrefs.value.chartRegion)
            }.onSuccess { profile ->
                if (profile.popularTracks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { dao.upsertTracks(profile.popularTracks) }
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

        // Reuse matching cached artist summary immediately when available
        val cachedArtist = _searchState.value.artists.firstOrNull {
            it.name.equals(primaryName, ignoreCase = true) ||
                it.name.contains(primaryName, ignoreCase = true)
        }
        if (cachedArtist != null) {
            openArtistDetail(cachedArtist)
            return
        }

        viewModelScope.launch {
            _searchState.value = _searchState.value.copy(
                detailTitle = primaryName,
                detailSubtitle = "Memuat profil artis...",
                detailArtworkUri = null,
                detailIsArtist = true,
                detailTracks = emptyList(),
                detailLoading = true
            )
            val region = userPrefs.value.chartRegion
            val foundArtist = runCatching {
                ytClient.search(primaryName, SearchFilterMode.ARTISTS, region).artists.firstOrNull()
            }.getOrNull()

            if (foundArtist != null) {
                openArtistDetail(foundArtist)
            } else {
                val fallbackTracks = runCatching {
                    val online = runCatching {
                        ytClient.search(primaryName, SearchFilterMode.SONGS, region).tracks
                    }.getOrDefault(emptyList())
                    if (online.isNotEmpty()) online else {
                        val local = dao.searchLocalTracksRaw(escapeSqlLike(primaryName), false)
                        val homeMatches = _homeState.value.tracks.filter {
                            it.artist.contains(primaryName, ignoreCase = true)
                        }
                        (homeMatches + local).distinctBy { it.id }
                    }
                }.getOrDefault(emptyList())

                if (fallbackTracks.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { dao.upsertTracks(fallbackTracks) }
                    }
                }
                _searchState.value = _searchState.value.copy(
                    detailTitle = primaryName,
                    detailSubtitle = "Artis",
                    detailArtworkUri = fallbackTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                    detailIsArtist = true,
                    detailTracks = fallbackTracks,
                    detailLoading = false
                )
            }
        }
    }

    fun closeSearchDetail() {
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

    fun playTrack(track: TrackEntity, queueContext: List<TrackEntity> = emptyList()) {
        pendingResumePositionMs = null
        if (track.id != autoRecoveredTrackId) {
            autoRecoveredTrackId = null
        }
        viewModelScope.launch {
            dao.upsertTracks(listOf(track))
            recordRecentTrack(track)
            val nextQueue = if (queueContext.isNotEmpty()) {
                queueContext
            } else {
                val existing = _queue.value
                if (existing.any { it.id == track.id }) existing else existing + track
            }
            _queue.value = nextQueue
            _activeTrack.value = track
            _playbackPositionMs.value = 0L
            playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(track.id, track.durationMs))
            loadLyricsForTrack(track)
        }
    }

    fun addToQueue(track: TrackEntity) {
        viewModelScope.launch {
            dao.upsertTracks(listOf(track))
            recordRecentTrack(track)
            val current = _queue.value.toMutableList()
            if (current.none { it.id == track.id }) {
                current.add(track)
                _queue.value = current
                showBanner("\"${track.title}\" ditambahkan ke antrean.")
            } else {
                showBanner("\"${track.title}\" sudah ada di antrean.")
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _queue.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        _queue.value = current
    }

    fun removeFromQueue(trackId: String) {
        _queue.value = _queue.value.filterNot { it.id == trackId }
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
        _playbackPositionMs.value = targetMs.coerceAtLeast(0L)
        playbackStore.dispatch(PlaybackEvent.Seek(targetMs))
    }

    fun cyclePlaybackMode() {
        val modes = PlaybackMode.entries
        val cur = playbackStore.model.value.playbackMode
        val next = modes[(modes.indexOf(cur) + 1) % modes.size]
        playbackStore.dispatch(PlaybackEvent.SetPlaybackMode(next))
    }

    fun skipNext() = advanceToNextTrack(fromCompletion = false)

    fun skipPrevious() {
        val q = _queue.value
        val cur = _activeTrack.value ?: return
        if (playbackStore.model.value.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        val idx = q.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx > 0) idx - 1 else q.lastIndex.coerceAtLeast(0)
        q.getOrNull(prevIdx)?.let { playTrack(it, q) }
    }

    private fun advanceToNextTrack(fromCompletion: Boolean) {
        val q = _queue.value
        val cur = _activeTrack.value
        if (q.isEmpty() || cur == null) {
            if (fromCompletion) playbackStore.dispatch(PlaybackEvent.EndOfTrack(null, 0L))
            return
        }
        val curIdx = q.indexOfFirst { it.id == cur.id }
        val mode = playbackStore.model.value.playbackMode
        val nextTrack = when (mode) {
            PlaybackMode.REPEAT_ONE -> cur
            PlaybackMode.SHUFFLE -> q.filter { it.id != cur.id }.randomOrNull() ?: cur
            PlaybackMode.REPEAT_ALL -> q[(curIdx + 1) % q.size]
            PlaybackMode.SEQUENTIAL -> q.getOrNull(curIdx + 1)
        }
        if (nextTrack != null) {
            _activeTrack.value = nextTrack
            loadLyricsForTrack(nextTrack)
            if (fromCompletion) {
                playbackStore.dispatch(PlaybackEvent.EndOfTrack(nextTrack.id, nextTrack.durationMs))
            } else {
                playbackStore.dispatch(PlaybackEvent.SelectTrackAndPlay(nextTrack.id, nextTrack.durationMs))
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
        val track: TrackEntity = dao.getTrackById(trackId)
            ?: _activeTrack.value?.takeIf { it.id == trackId }
            ?: run {
                dispatch(PlaybackEvent.PlaybackFailed("404_TRACK_NOT_FOUND", "Track tidak ditemukan."))
                return
            }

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
                    val err = streamResult.exceptionOrNull()
                    if (playbackRequestSeq.get() == requestSeq) {
                        dispatch(
                            PlaybackEvent.PlaybackFailed(
                                "403_STREAM_RESOLVE",
                                "Gagal mengambil stream audio: ${err?.message ?: "coba lagi"}"
                            )
                        )
                    }
                    return
                }
                resolvedUri = stream.streamUrl
                updatedTrack = track.copy(
                    codec = stream.codec,
                    bitrateKbps = stream.bitrateKbps,
                    sampleRateHz = stream.sampleRateHz,
                    streamOrUri = stream.streamUrl,
                    streamExpiresAtMs = stream.expiresAtMs
                )
                dao.upsertTracks(listOf(updatedTrack))
            }
        }

        if (playbackRequestSeq.get() != requestSeq || resolvedUri.isNullOrBlank()) return
        if (!SecurityGuard.isAllowedStreamUri(resolvedUri)) {
            dispatch(PlaybackEvent.PlaybackFailed("SEC_UNTRUSTED_URI", "Sumber URI diblokir oleh kebijakan keamanan."))
            return
        }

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
            val ctrl = mediaController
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
                runCatching { dao.upsertTracks(listOf(updated)) }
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
            var tickCount = 0
            while (isActive) {
                val ctrl = mediaController
                val model = playbackStore.model.value
                if (ctrl != null && model.state == PlaybackLifecycleState.PLAYING) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: model.durationMs
                    _playbackPositionMs.value = pos
                    if (dur != model.durationMs && _activeTrack.value != null) {
                        _activeTrack.value = _activeTrack.value?.copy(durationMs = dur)
                    }
                    // Dispatch heavier Mobius store update only once per second to stop full-app recomposition storms
                    if (tickCount % 5 == 0 || dur != model.durationMs) {
                        playbackStore.dispatch(PlaybackEvent.ProgressTick(pos, dur))
                    }
                    tickCount++
                } else if (model.state != PlaybackLifecycleState.PLAYING &&
                    model.state != PlaybackLifecycleState.BUFFERING
                ) {
                    break
                }
                delay(200L)
            }
        }
    }

    private fun loadLyricsForTrack(track: TrackEntity) {
        lyricJob?.cancel()
        lyricJob = viewModelScope.launch {
            _lyricsState.value = LyricsUiState(isLoading = true)
            val cached = dao.getLyric(track.id)
            if (cached != null) {
                val parsed = runCatching { LrcParser.parse(cached.rawLrcContent) }
                    .getOrElse { ParsedLyrics(SyncTier.NONE, emptyList()) }
                _lyricsState.value = LyricsUiState(
                    isLoading = false,
                    parsed = parsed,
                    origin = cached.sourceOrigin,
                    trackOffsetMs = cached.syncOffsetMs
                )
                if (parsed.tier == SyncTier.LINE || parsed.tier == SyncTier.WORD) {
                    return@launch
                }
            }

            // Try YouTube Music built-in lyrics first for YT_MUSIC, then LRCLIB fallback
            val fromYt = if (track.sourceType == SourceType.YT_MUSIC) {
                runCatching {
                    ytClient.fetchYouTubeMusicLyrics(track.externalId, userPrefs.value.chartRegion)
                }.getOrNull()
            } else {
                null
            }

            val remote = if (fromYt != null && fromYt.syncTier == SyncTier.LINE) {
                fromYt
            } else {
                runCatching {
                    lrclibClient.fetchLyrics(
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs
                    )
                }.getOrNull() ?: fromYt
            }

            if (remote != null) {
                val parsed = runCatching { LrcParser.parse(remote.rawContent) }
                    .getOrElse { ParsedLyrics(SyncTier.NONE, emptyList()) }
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

    fun adjustTrackLyricOffset(deltaMs: Int) {
        val track = _activeTrack.value ?: return
        val nextOffset = (_lyricsState.value.trackOffsetMs + deltaMs).coerceIn(-5000, 5000)
        _lyricsState.value = _lyricsState.value.copy(trackOffsetMs = nextOffset)
        viewModelScope.launch {
            val existing = dao.getLyric(track.id) ?: return@launch
            dao.upsertLyric(existing.copy(syncOffsetMs = nextOffset))
        }
    }

    fun updateBluetoothOffset(offsetMs: Int) {
        val clamped = offsetMs.coerceIn(0, 600)
        _bluetoothOffsetMs.value = clamped
        val route = routeMonitor.currentRoute.value
        viewModelScope.launch {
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

    fun resetBluetoothOffsets() {
        _bluetoothOffsetMs.value = 0
        viewModelScope.launch {
            dao.clearBluetoothOffsets()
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

    fun setScreenSecurity(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setScreenSecurityEnabled(enabled) }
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

    // Playlists
    fun createPlaylist(rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            showBanner("Nama playlist wajib 1-80 karakter.")
            return
        }
        val now = System.currentTimeMillis()
        val id = "pl:${UUID.randomUUID()}"
        viewModelScope.launch {
            dao.upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = trimmed,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            showBanner("Playlist \"$trimmed\" dibuat.")
        }
    }

    fun selectPlaylist(playlistId: String?) {
        _selectedPlaylistId.value = playlistId
    }

    fun addTrackToPlaylist(playlistId: String, track: TrackEntity) {
        viewModelScope.launch {
            runCatching {
                dao.upsertTracks(listOf(track))
                val nextOrder = dao.getNextPlaylistSortOrder(playlistId)
                dao.insertPlaylistTrack(
                    PlaylistTrackEntity(
                        id = UUID.randomUUID().toString(),
                        playlistId = playlistId,
                        trackId = track.id,
                        sortOrder = nextOrder,
                        addedAtMs = System.currentTimeMillis()
                    )
                )
            }.onSuccess {
                showBanner("\"${track.title}\" ditambahkan ke playlist.")
            }.onFailure {
                showBanner("Gagal menambahkan lagu ke playlist.")
            }
        }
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

    fun removePlaylistEntry(entryId: String) {
        viewModelScope.launch { runCatching { dao.deletePlaylistTrack(entryId) } }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            runCatching { dao.deletePlaylist(playlistId) }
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
            val local = runCatching {
                dao.searchLocalTracksRaw(escapeSqlLike(trimmed), false)
            }.getOrDefault(emptyList())
            if (local.isNotEmpty()) {
                _studioSearchResults.value = local
            }
            val online = runCatching {
                ytClient.search(trimmed, SearchFilterMode.SONGS, userPrefs.value.chartRegion).tracks
            }.getOrDefault(emptyList())
            if (online.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { dao.upsertTracks(online) }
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
            launch(Dispatchers.IO) { runCatching { dao.upsertTracks(listOf(track)) } }
            studioEngine.loadTrackToDeck(isDeckA, track)
        }
    }

    fun exportStudioMix(rawTitle: String) {
        val validation = OfflineCacheManager.validateExportFilename(rawTitle)
        if (validation is FilenameValidationResult.Invalid) {
            _mixRenderError.value = "${validation.code}: ${validation.message}"
            return
        }
        val cleanName = (validation as FilenameValidationResult.Valid).sanitizedName
        _mixRenderError.value = null

        val workRequest = OneTimeWorkRequestBuilder<MixRenderWorker>()
            .setInputData(workDataOf(MixRenderWorker.KEY_EXPORT_FILENAME to cleanName))
            .build()

        val wm = WorkManager.getInstance(getApplication())
        wm.enqueueUniqueWork("spofy_mix_render", ExistingWorkPolicy.KEEP, workRequest)
        _mixRenderStatus.value = "Merender \"$cleanName.wav\" ke Music/Spofy..."

        viewModelScope.launch {
            wm.getWorkInfoByIdFlow(workRequest.id).collectLatest { info ->
                if (info == null) return@collectLatest
                when (info.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        _mixRenderStatus.value = "Mix \"$cleanName.wav\" tersimpan di Music/Spofy/."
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
            dao.upsertTracks(listOf(track))
            dao.upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = trimmed,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            dao.insertPlaylistTrack(
                PlaylistTrackEntity(
                    id = UUID.randomUUID().toString(),
                    playlistId = id,
                    trackId = track.id,
                    sortOrder = 0,
                    addedAtMs = now
                )
            )
            showBanner("\"${track.title}\" ditambahkan ke \"$trimmed\"")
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
                runCatching { dao.upsertTracks(listOf(track)) }
            }
            showBanner("\"${track.title}\" ditambahkan ke Lagu yang Disukai")
        } else {
            showBanner("\"${track.title}\" dihapus dari Lagu yang Disukai")
        }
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

    private fun recordRecentTrack(track: TrackEntity) {
        val entry = RecentSearchEntry(
            key = "tr:${track.id}",
            title = track.title,
            subtitle = "Lagu · ${track.artist}",
            artworkUri = track.artworkUri,
            isArtist = false,
            trackId = track.id
        )
        pushRecentSearch(entry)
    }

    private fun recordRecentArtist(artist: ArtistSummary) {
        val cleanName = artist.name.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        val entry = RecentSearchEntry(
            key = "ar:${cleanName.lowercase()}",
            title = cleanName.ifBlank { artist.name },
            subtitle = "Artis",
            artworkUri = artist.artworkUri,
            isArtist = true,
            artistUrl = artist.url
        )
        pushRecentSearch(entry)
    }

    private fun pushRecentSearch(entry: RecentSearchEntry) {
        val updated = (listOf(entry) + _recentSearches.value.filterNot { it.key == entry.key }).take(14)
        _recentSearches.value = updated
        saveRecentSearches(updated)
    }

    private fun loadRecentSearches(): List<RecentSearchEntry> = runCatching {
        val raw = recentPrefs.getString("items_json", null) ?: return emptyList()
        val arr = org.json.JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    RecentSearchEntry(
                        key = obj.optString("key"),
                        title = obj.optString("title"),
                        subtitle = obj.optString("subtitle"),
                        artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() },
                        isArtist = obj.optBoolean("isArtist", false),
                        artistUrl = obj.optString("artistUrl").takeIf { it.isNotBlank() },
                        trackId = obj.optString("trackId").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun saveRecentSearches(items: List<RecentSearchEntry>) {
        runCatching {
            val arr = org.json.JSONArray()
            items.forEach { e ->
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
        progressJob?.cancel()
        studioEngine.stopPlayback()
        routeMonitor.release()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
