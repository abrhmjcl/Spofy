package com.spofy.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spofy.app.core.design.LocalIsPlaybackPlaying
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.core.design.SpofyTheme
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.HomeFilterMode
import com.spofy.app.ui.LyricsUiState
import com.spofy.app.ui.PlaylistAddPolicy
import com.spofy.app.ui.SpofyViewModel
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SoftLiquidDroplet
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.liquidTabSelectionMotion
import com.spofy.app.ui.components.rememberEffectivePlaybackMs
import com.spofy.app.ui.components.rememberSmoothPositionMs
import com.spofy.app.ui.components.resolveActiveLyricIndex
import com.spofy.app.ui.components.tactileClickable
import com.spofy.app.ui.screens.DiagnosticsAndEqSheetContent
import com.spofy.app.ui.screens.FavoritesDetailOverlay
import com.spofy.app.ui.screens.FullSettingsOverlayScreen
import com.spofy.app.ui.screens.HomeScreen
import com.spofy.app.ui.screens.LibraryScreen
import com.spofy.app.ui.screens.ListeningStatsOverlayScreen
import com.spofy.app.ui.screens.NowPlayingPane
import com.spofy.app.ui.screens.PlaylistDetailOverlay
import com.spofy.app.ui.screens.ProfileOverlayScreen
import com.spofy.app.ui.screens.RecentsOverlayScreen
import com.spofy.app.ui.screens.SearchDetailModalSheet
import com.spofy.app.ui.screens.SearchScreen
import com.spofy.app.ui.screens.SettingsSheetContent
import com.spofy.app.ui.screens.StudioScreen
import com.spofy.app.ui.screens.TrackActionsSheetContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.spofy_activity_enter, R.anim.spofy_activity_exit)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.spofy_activity_enter, R.anim.spofy_activity_exit)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.spofy_activity_enter, R.anim.spofy_activity_exit)
        }
        enableHighRefreshRate()
        enableEdgeToEdge()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val spofyViewModel: SpofyViewModel = viewModel()
            val prefs by spofyViewModel.userPrefs.collectAsStateWithLifecycle()

            SpofyTheme(darkTheme = prefs.darkTheme) {
                SpofyAppShell(viewModel = spofyViewModel)
            }
        }
    }

    private fun enableHighRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (bestMode.refreshRate > currentMode.refreshRate) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                }
            }
        }
    }
}

private enum class SpofyTab(val title: String, val navLabel: String, val icon: ImageVector) {
    HOME("Spofy", "Home", Icons.Rounded.Home),
    SEARCH("Cari", "Cari", Icons.Rounded.Search),
    LIBRARY("Koleksi Kamu", "Koleksi", Icons.Rounded.LibraryMusic),
    STUDIO("Studio", "Studio", Icons.Rounded.GraphicEq)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpofyAppShell(viewModel: SpofyViewModel) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()

    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val favoriteTrackIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val activeTrack by viewModel.activeTrack.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val bluetoothOffsetMs by viewModel.bluetoothOffsetMs.collectAsStateWithLifecycle()
    val signalPath by viewModel.signalPath.collectAsStateWithLifecycle()
    val outputRoute by viewModel.outputRoute.collectAsStateWithLifecycle()
    val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val localScanRunning by viewModel.localScanRunning.collectAsStateWithLifecycle()
    val mixRenderStatus by viewModel.mixRenderStatus.collectAsStateWithLifecycle()
    val mixRenderError by viewModel.mixRenderError.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val selectedPlaylistTracks by viewModel.selectedPlaylistTracks.collectAsStateWithLifecycle()
    val allPlaylistTracksMap by viewModel.allPlaylistTracksMap.collectAsStateWithLifecycle()
    val selectedPlaylistTransitions by viewModel.selectedPlaylistTransitions.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val statsRangeDays by viewModel.statsRangeDays.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val statsTopTracks by viewModel.statsTopTracks.collectAsStateWithLifecycle()
    val topArtists by viewModel.topArtists.collectAsStateWithLifecycle()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
    val sleepTimerEndOfTrack by viewModel.sleepTimerEndOfTrack.collectAsStateWithLifecycle()
    val activeTransitionCtx by viewModel.activePlaylistTransitionContext.collectAsStateWithLifecycle()
    val categoryHubState by viewModel.categoryHubState.collectAsStateWithLifecycle()
    val offlineAssets by viewModel.offlineAssets.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val mixExports by viewModel.mixExports.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val studioSearchResults by viewModel.studioSearchResults.collectAsStateWithLifecycle()
    val studioSearchLoading by viewModel.studioSearchLoading.collectAsStateWithLifecycle()
    val playlistRecommendations by viewModel.playlistRecommendations.collectAsStateWithLifecycle()
    val playlistRecommendationsLoading by viewModel.playlistRecommendationsLoading.collectAsStateWithLifecycle()
    val autoQueueLoading by viewModel.autoQueueLoading.collectAsStateWithLifecycle()

    val saveableStateHolder = rememberSaveableStateHolder()
    val homeListState = rememberLazyListState()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = SpofyTab.entries.getOrElse(selectedTabIndex) { SpofyTab.HOME }
    var libraryInitialSubTab by rememberSaveable { mutableIntStateOf(0) }
    var libraryCreateTrigger by rememberSaveable { mutableIntStateOf(0) }

    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    var showFavoritesView by rememberSaveable { mutableStateOf(false) }
    var showProfileOverlay by rememberSaveable { mutableStateOf(false) }
    var showStatsOverlay by rememberSaveable { mutableStateOf(false) }
    var showRecentsOverlay by rememberSaveable { mutableStateOf(false) }
    var showFullSettingsOverlay by rememberSaveable { mutableStateOf(false) }
    var lastOverlayIsPlaylist by remember { mutableStateOf(false) }
    var lastOverlayPlaylistId by remember { mutableStateOf<String?>(null) }
    var isEditingPlaylistOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(showFavoritesView, selectedPlaylistId) {
        if (selectedPlaylistId != null) {
            lastOverlayIsPlaylist = true
            lastOverlayPlaylistId = selectedPlaylistId
        } else {
            isEditingPlaylistOverlay = false
            if (showFavoritesView) {
                lastOverlayIsPlaylist = false
            }
        }
    }
    var prevSelectedTab by remember { mutableStateOf(selectedTab) }
    LaunchedEffect(selectedTabIndex) {
        if (prevSelectedTab == SpofyTab.STUDIO && selectedTab != SpofyTab.STUDIO) {
            viewModel.disposeStudioPreview("tab_switch")
        }
        prevSelectedTab = selectedTab
        if (selectedTab != SpofyTab.LIBRARY) {
            showFavoritesView = false
            isEditingPlaylistOverlay = false
            libraryCreateTrigger = 0
            viewModel.selectPlaylist(null)
        }
    }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var actionTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var actionPlaylistContext by remember { mutableStateOf<Triple<String, String, String>?>(null) } // entryId, trackTitle, playlistName
    var lastRemoveActionMs by remember { mutableStateOf(0L) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    BackHandler(enabled = !drawerState.isOpen && selectedTab != SpofyTab.HOME) {
        selectedTabIndex = SpofyTab.HOME.ordinal
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(4_000L)
            viewModel.dismissBanner()
        }
    }

    val availableStudioTracks = remember(queue, homeState.tracks, localTracks, mixExports) {
        (queue + localTracks + mixExports + homeState.tracks).distinctBy { it.id }
    }

    CompositionLocalProvider(
        LocalIsPlaybackPlaying provides (playbackState.state == PlaybackLifecycleState.PLAYING)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = if (prefs.darkTheme) SpofyBrandAccents.DrawerSurface else colors.surface,
                drawerContentColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(0.82f)
            ) {
                SpofyDrawerContent(
                    isDrawerOpen = drawerState.targetValue == DrawerValue.Open || drawerState.currentValue == DrawerValue.Open,
                    profileName = prefs.profileName,
                    onViewProfile = {
                        scope.launch { drawerState.close() }
                        showProfileOverlay = true
                    },
                    onRecentPlayed = {
                        scope.launch { drawerState.close() }
                        showRecentsOverlay = true
                    },
                    onOpenStats = {
                        scope.launch { drawerState.close() }
                        showStatsOverlay = true
                    },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        showFullSettingsOverlay = true
                    }
                )
            }
        }
    ) {
        val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            val isTabletRail = screenWidthDp >= 600.dp && screenWidthDp < 840.dp
            val isDesktopTwoPane = screenWidthDp >= 840.dp
            val hasMiniPlayer = activeTrack != null && !isDesktopTwoPane
            val navBarInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val density = LocalDensity.current
            val fallbackBottomReserve = when {
                isDesktopTwoPane -> 24.dp
                isTabletRail -> navBarInsetDp + (if (hasMiniPlayer) 108.dp else 24.dp)
                else -> navBarInsetDp + (if (hasMiniPlayer) 190.dp else 108.dp)
            }
            var measuredBottomDockDp by remember { mutableStateOf(0.dp) }
            val bottomReserve = when {
                isDesktopTwoPane -> 24.dp
                measuredBottomDockDp > 0.dp -> measuredBottomDockDp + 4.dp
                else -> fallbackBottomReserve
            }

            // Video-matched Liquid Glass dock morph state:
            // Expanded (1f) = full mini-player stacked above full-width nav bar.
            // Collapsed (0f) = compact circular artwork puck with progress ring beside narrower nav bar.
            var isDockExpanded by remember { mutableStateOf(true) }
            LaunchedEffect(selectedTabIndex, activeTrack?.id) {
                isDockExpanded = true
            }
            val dockExpandAnim = remember { androidx.compose.animation.core.Animatable(1f) }
            LaunchedEffect(isDockExpanded, hasMiniPlayer, reduceMotion) {
                val target = if (!hasMiniPlayer || isDockExpanded) 1f else 0f
                if (reduceMotion) {
                    dockExpandAnim.snapTo(target)
                } else {
                    dockExpandAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.84f,
                            stiffness = 380f
                        )
                    )
                }
            }
            val collapseThresholdPx = with(density) { 36.dp.toPx() }
            val expandThresholdPx = with(density) { 20.dp.toPx() }
            val dockScrollConnection = remember(collapseThresholdPx, expandThresholdPx) {
                object : NestedScrollConnection {
                    private var downAccum = 0f
                    private var upAccum = 0f
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (consumed.y < -1f) {
                            downAccum += -consumed.y
                            upAccum = 0f
                            if (downAccum > collapseThresholdPx && isDockExpanded) {
                                isDockExpanded = false
                                downAccum = 0f
                            }
                        } else if (consumed.y > 1f) {
                            upAccum += consumed.y
                            downAccum = 0f
                            if (upAccum > expandThresholdPx && !isDockExpanded) {
                                isDockExpanded = true
                                upAccum = 0f
                            }
                        }
                        return Offset.Zero
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isTabletRail || isDesktopTwoPane) {
                    SpofyNavigationRail(
                        selectedTab = selectedTab,
                        reduceMotion = reduceMotion,
                        onSelectTab = { selectedTabIndex = it.ordinal },
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        onOpenSettings = { showFullSettingsOverlay = true }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(if (isDesktopTwoPane) 0.62f else 1f)
                        .fillMaxHeight()
                        .nestedScroll(dockScrollConnection)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (selectedTab == SpofyTab.STUDIO) {
                            SpofyTopHeader(
                                selectedTab = selectedTab,
                                dspActive = !prefs.dspBypass,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenDiagnostics = { showDiagnosticsSheet = true },
                                onQuickSearch = { selectedTabIndex = SpofyTab.SEARCH.ordinal },
                                onQuickCreatePlaylist = { libraryCreateTrigger++ }
                            )
                        } else {
                            Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars))
                        }

                        // Warm tab container via SaveableStateHolder (instant 0ms switch, preserves scroll positions)
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            saveableStateHolder.SaveableStateProvider(selectedTab.name) {
                                when (selectedTab) {
                                    SpofyTab.HOME -> HomeScreen(
                                        homeState = homeState,
                                        chartRegion = prefs.chartRegion,
                                        activeTrackId = activeTrack?.id,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        profileName = prefs.profileName,
                                        profileAvatarAccent = prefs.profileAvatarAccent,
                                        playlists = playlists,
                                        playlistTracksMap = allPlaylistTracksMap,
                                        recentHistory = recentHistory,
                                        favoriteTracks = favoriteTracks,
                                        offlineAssets = offlineAssets,
                                        localTracks = localTracks,
                                        listState = homeListState,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onOpenEq = { showDiagnosticsSheet = true },
                                        onSelectFilter = viewModel::setHomeFilter,
                                        onSelectRegion = viewModel::setChartRegion,
                                        onRefresh = { viewModel.loadHomeCharts(forceRefresh = true) },
                                        onPlayTrack = { tr, q -> viewModel.playTrack(tr, q) },
                                        onPlayTopTrack = { row ->
                                            val match = (homeState.tracks + localTracks + favoriteTracks).firstOrNull { it.id == row.trackId }
                                            if (match != null) {
                                                viewModel.playTrack(match)
                                            } else {
                                                viewModel.updateSearchQuery(row.title)
                                                selectedTabIndex = SpofyTab.SEARCH.ordinal
                                            }
                                        },
                                        onOpenTrackActions = {
                                            actionPlaylistContext = null
                                            actionTargetTrack = it
                                        },
                                        onOpenPlaylist = { plId ->
                                            libraryInitialSubTab = 0
                                            selectedTabIndex = SpofyTab.LIBRARY.ordinal
                                            viewModel.selectPlaylist(plId)
                                        },
                                        onOpenRecents = { showRecentsOverlay = true },
                                        onOpenOfflineLibrary = {
                                            libraryInitialSubTab = 1
                                            selectedTabIndex = SpofyTab.LIBRARY.ordinal
                                        },
                                        onOpenFavorites = {
                                            libraryInitialSubTab = 0
                                            selectedTabIndex = SpofyTab.LIBRARY.ordinal
                                            viewModel.selectPlaylist(null)
                                            showFavoritesView = true
                                        },
                                        onOpenArtist = viewModel::openArtistByName
                                    )

                                    SpofyTab.SEARCH -> SearchScreen(
                                        state = searchState,
                                        recentSearches = recentSearches,
                                        favoriteTrackIds = favoriteTrackIds,
                                        activeTrackId = activeTrack?.id,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        profileName = prefs.profileName,
                                        profileAvatarAccent = prefs.profileAvatarAccent,
                                        categoryHubState = categoryHubState,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onOpenCategoryHub = viewModel::openSearchCategoryHub,
                                        onCloseCategoryHub = viewModel::closeSearchCategoryHub,
                                        onClearAllRecents = viewModel::clearAllRecentSearches,
                                        onQueryChange = viewModel::updateSearchQuery,
                                        onSelectFilter = viewModel::updateSearchFilter,
                                        onToggleLosslessLocal = viewModel::toggleLosslessLocalOnly,
                                        onOpenAlbum = viewModel::openAlbumDetail,
                                        onOpenArtist = viewModel::openArtistDetail,
                                        onOpenArtistByName = viewModel::openArtistByName,
                                        onOpenRecentEntry = viewModel::openRecentEntry,
                                        onRemoveRecentEntry = viewModel::removeRecentSearch,
                                        onCloseDetail = viewModel::closeSearchDetail,
                                        onPlayTrack = { tr, q -> viewModel.playTrack(tr, q) },
                                        onOpenTrackActions = {
                                            actionPlaylistContext = null
                                            actionTargetTrack = it
                                        },
                                        onToggleFavoriteTrack = viewModel::toggleFavorite,
                                        onToggleFavoriteRecent = viewModel::toggleFavoriteRecentEntry,
                                        hostDetailSheetExternally = true
                                    )

                                    SpofyTab.LIBRARY -> LibraryScreen(
                                        playlists = playlists,
                                        selectedPlaylistId = selectedPlaylistId,
                                        selectedPlaylistTracks = selectedPlaylistTracks,
                                        playlistTracksMap = allPlaylistTracksMap,
                                        favoriteTracks = favoriteTracks,
                                        offlineAssets = offlineAssets,
                                        localTracks = localTracks,
                                        mixExports = mixExports,
                                        cacheQuotaBytes = prefs.cacheQuotaBytes,
                                        localScanRunning = localScanRunning,
                                        activeTrackId = activeTrack?.id,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        profileName = prefs.profileName,
                                        profileAvatarAccent = prefs.profileAvatarAccent,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onCreatePlaylist = viewModel::createPlaylist,
                                        onRenamePlaylist = viewModel::renamePlaylist,
                                        onSelectPlaylist = viewModel::selectPlaylist,
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onMovePlaylistTrack = viewModel::movePlaylistEntry,
                                        onRemovePlaylistTrack = viewModel::removePlaylistEntry,
                                        onDownloadTracksOffline = viewModel::pinTracksOffline,
                                        onDeleteOfflineAsset = viewModel::unpinOrDeleteOffline,
                                        onClearUnpinnedCache = viewModel::clearUnpinnedCache,
                                        onScanMediaStore = viewModel::scanDeviceMediaStore,
                                        onScanSafTree = viewModel::scanSafFolder,
                                        onPlayTrack = { tr, q -> viewModel.playTrack(tr, q) },
                                        onOpenTrackActions = {
                                            actionPlaylistContext = null
                                            actionTargetTrack = it
                                        },
                                        onOpenArtist = viewModel::openArtistByName,
                                        onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                        availableAddTracks = availableStudioTracks,
                                        initialSubTab = libraryInitialSubTab,
                                        createDialogSignal = libraryCreateTrigger,
                                        onConsumeCreateDialogSignal = { libraryCreateTrigger = 0 },
                                        onOpenFavorites = {
                                            viewModel.selectPlaylist(null)
                                            showFavoritesView = true
                                        }
                                    )

                                    SpofyTab.STUDIO -> StudioScreen(
                                        studioState = studioState,
                                        availableTracks = availableStudioTracks,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        mixRenderStatus = mixRenderStatus,
                                        mixRenderError = mixRenderError,
                                        onLoadDeck = viewModel::loadStudioDeck,
                                        onSelectPreset = viewModel.studioEngine::selectPreset,
                                        onSelectBars = viewModel.studioEngine::setTransitionBars,
                                        onSelectVolumeStyle = viewModel.studioEngine::selectVolumeStyle,
                                        onSelectBassStyle = viewModel.studioEngine::selectBassStyle,
                                        onSelectEqStyle = viewModel.studioEngine::selectEqStyle,
                                        onSelectFilterStyle = viewModel.studioEngine::selectFilterStyle,
                                        onSelectEffectStyle = viewModel.studioEngine::selectEffectStyle,
                                        onSelectLoopingStyle = viewModel.studioEngine::selectLoopingStyle,
                                        onSelectLoopTarget = viewModel.studioEngine::selectLoopTarget,
                                        onToggleBeatmatching = viewModel.studioEngine::setBeatmatchingEnabled,
                                        onCustomVolumeMidpoint = viewModel.studioEngine::setCustomVolumeMidpoint,
                                        onCustomVolumeFloorBChange = viewModel.studioEngine::setCustomVolumeFloorB,
                                        onCustomEqSwapPos = viewModel.studioEngine::setCustomEqSwapPos,
                                        onCustomFilterIntensity = viewModel.studioEngine::setCustomFilterIntensity,
                                        onCustomEffectMix = viewModel.studioEngine::setCustomEffectMix,
                                        onUndo = viewModel.studioEngine::undo,
                                        onRedo = viewModel.studioEngine::redo,
                                        onScrubPlayhead = viewModel.studioEngine::scrubPlayhead,
                                        onSlipDeckOffset = viewModel.studioEngine::shiftDeckOffset,
                                        onResetOffsets = viewModel.studioEngine::resetDeckOffsets,
                                        onResetTransition = viewModel.studioEngine::resetTransition,
                                        onTogglePlay = viewModel.studioEngine::togglePlayPause,
                                        onExportMix = { title, leadSec, tailSec ->
                                            viewModel.exportStudioMix(title, leadSec, tailSec)
                                        },
                                        onClearMixError = viewModel::clearMixMessages,
                                        estimateExportDurationMs = viewModel.studioEngine::estimateExportDurationMs,
                                        onlineSearchResults = studioSearchResults,
                                        onlineSearchLoading = studioSearchLoading,
                                        onSearchOnlineTracks = viewModel::searchTracksForStudio,
                                        onClearOnlineSearch = viewModel::clearStudioSearch,
                                        playheadStateFlow = viewModel.studioPlayheadState,
                                        onBeginWaveformDrag = viewModel.studioEngine::beginWaveformDrag,
                                        onCommitWaveformDrag = viewModel.studioEngine::commitWaveformDrag,
                                        onTogglePreviewLoop = viewModel.studioEngine::setPreviewLoopEnabled,
                                        onDisposePreview = { viewModel.disposeStudioPreview("studio_tab_unmount") },
                                        onSaveAndPlayPlaylistTransition = viewModel::saveAndPlayPlaylistTransition
                                    )
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedTab == SpofyTab.LIBRARY && (showFavoritesView || selectedPlaylistId != null),
                        enter = if (reduceMotion) {
                            fadeIn(tween(1))
                        } else {
                            slideInHorizontally(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                                initialOffsetX = { (it * 0.24f).toInt() }
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing)) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            )
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(1))
                        } else {
                            slideOutHorizontally(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetOffsetX = { (it * 0.24f).toInt() }
                            ) + fadeOut(tween(160)) + scaleOut(
                                targetScale = 0.97f,
                                animationSpec = tween(160)
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val showPlaylistNow = when {
                            selectedPlaylistId != null -> true
                            showFavoritesView -> false
                            else -> lastOverlayIsPlaylist
                        }
                        val renderPlaylistId = selectedPlaylistId ?: if (showPlaylistNow) lastOverlayPlaylistId else null
                        if (showPlaylistNow && renderPlaylistId != null) {
                            PlaylistDetailOverlay(
                                playlistId = renderPlaylistId,
                                playlists = playlists,
                                selectedPlaylistTracks = selectedPlaylistTracks,
                                availableAddTracks = availableStudioTracks,
                                activeTrackId = activeTrack?.id,
                                reduceMotion = reduceMotion,
                                bottomReserve = bottomReserve,
                                profileName = prefs.profileName,
                                transitionsMap = selectedPlaylistTransitions,
                                onlineAddResults = studioSearchResults,
                                onlineAddLoading = studioSearchLoading,
                                recommendedTracks = playlistRecommendations,
                                recommendedLoading = playlistRecommendationsLoading,
                                onSearchOnlineForAdd = viewModel::searchTracksForStudio,
                                onClearOnlineSearch = {
                                    viewModel.clearStudioSearch()
                                },
                                onLoadRecommendations = { forceRefresh ->
                                    viewModel.loadPlaylistRecommendations(
                                        playlistId = renderPlaylistId,
                                        currentTracks = selectedPlaylistTracks.map { it.track },
                                        refresh = forceRefresh
                                    )
                                },
                                onToggleMixMode = viewModel::togglePlaylistMixMode,
                                onSortByBpmKey = viewModel::sortPlaylistByBpmKey,
                                onOpenTransitionEditor = viewModel::openPlaylistTransitionEditor,
                                onShowMessage = viewModel::showBanner,
                                onClose = { viewModel.selectPlaylist(null) },
                                onRenamePlaylist = viewModel::renamePlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onMovePlaylistTrack = viewModel::movePlaylistEntry,
                                onCommitPlaylistEdits = viewModel::commitPlaylistEdits,
                                onEditingPlaylistChanged = { isEditingPlaylistOverlay = it },
                                onRemovePlaylistTrack = { entryId, title, plName ->
                                    viewModel.removePlaylistEntry(entryId, title, plName)
                                },
                                onDownloadTracksOffline = viewModel::pinTracksOffline,
                                onAddTrackToPlaylist = { plId, track, onResult ->
                                    viewModel.addTrackToPlaylist(plId, track, onResult)
                                },
                                onPlayTrack = { tr, q, mixPlId, blendSec ->
                                    viewModel.playTrack(tr, q, fromMixedPlaylistId = mixPlId, mixedBlendSec = blendSec)
                                },
                                onOpenTrackActions = {
                                    actionPlaylistContext = null
                                    actionTargetTrack = it
                                },
                                onOpenPlaylistTrackActions = { row, plName ->
                                    actionPlaylistContext = Triple(row.entryId, row.track.title, plName)
                                    actionTargetTrack = row.track
                                },
                                onOpenArtist = viewModel::openArtistByName
                            )
                        } else {
                            FavoritesDetailOverlay(
                                favoriteTracks = favoriteTracks,
                                activeTrackId = activeTrack?.id,
                                reduceMotion = reduceMotion,
                                bottomReserve = bottomReserve,
                                onClose = { showFavoritesView = false },
                                onDownloadTracksOffline = viewModel::pinTracksOffline,
                                onPlayTrack = viewModel::playTrack,
                                onOpenTrackActions = {
                                    actionPlaylistContext = null
                                    actionTargetTrack = it
                                },
                                onOpenArtist = viewModel::openArtistByName
                            )
                        }
                    }

                    if (!isDesktopTwoPane && !isEditingPlaylistOverlay) {
                        val stableDockReserve = navBarInsetDp + when {
                            isTabletRail && hasMiniPlayer -> 92.dp
                            isTabletRail -> 20.dp
                            hasMiniPlayer -> 166.dp
                            else -> 102.dp
                        }
                        LaunchedEffect(stableDockReserve) {
                            measuredBottomDockDp = stableDockReserve
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Transparent,
                                            0.22f to colors.background.copy(alpha = 0.88f),
                                            1.00f to colors.background
                                        )
                                    )
                                )
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 8.dp)
                        ) {
                            val currentTrack = activeTrack
                            if (isTabletRail) {
                                currentTrack?.let { track ->
                                    FloatingMiniPlayerDock(
                                        track = track,
                                        playbackState = playbackState,
                                        positionMsFlow = viewModel.playbackPositionMs,
                                        lyricsState = lyricsState,
                                        bluetoothOffsetMs = bluetoothOffsetMs,
                                        reduceMotion = reduceMotion,
                                        tickersActive = !showNowPlayingSheet && !showProfileOverlay && !showStatsOverlay && !showRecentsOverlay && !showFullSettingsOverlay,
                                        onOpenNowPlaying = { showNowPlayingSheet = true },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipPrev = viewModel::skipPrevious,
                                        onSkipNext = viewModel::skipNext
                                    )
                                }
                            } else {
                                LiquidMorphingBottomDock(
                                    selectedTab = selectedTab,
                                    activeTrack = currentTrack,
                                    playbackState = playbackState,
                                    positionMsFlow = viewModel.playbackPositionMs,
                                    lyricsState = lyricsState,
                                    bluetoothOffsetMs = bluetoothOffsetMs,
                                    reduceMotion = reduceMotion,
                                    tickersActive = !showNowPlayingSheet && !showProfileOverlay && !showStatsOverlay && !showRecentsOverlay && !showFullSettingsOverlay,
                                    expandProgressState = dockExpandAnim.asState(),
                                    onSelectTab = {
                                        isDockExpanded = true
                                        selectedTabIndex = it.ordinal
                                    },
                                    onOpenNowPlaying = { showNowPlayingSheet = true },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSkipPrev = viewModel::skipPrevious,
                                    onSkipNext = viewModel::skipNext
                                )
                            }
                        }
                    }
                }

                if (isDesktopTwoPane) {
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(colors.divider)
                    )
                    NowPlayingPane(
                        track = activeTrack,
                        playbackState = playbackState,
                        lyricsState = lyricsState,
                        bluetoothOffsetMs = bluetoothOffsetMs,
                        queue = queue,
                        autoQueueLoading = autoQueueLoading,
                        reduceMotion = reduceMotion,
                        showDismissHandle = false,
                        onDismiss = {},
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeek = viewModel::seekTo,
                        onSkipNext = viewModel::skipNext,
                        onSkipPrev = viewModel::skipPrevious,
                        onCycleMode = viewModel::cyclePlaybackMode,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onCycleRepeat = viewModel::cycleRepeatMode,
                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                        sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                        onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                        onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                        onCancelSleepTimer = viewModel::cancelSleepTimer,
                        onPinOffline = viewModel::pinTrackOffline,
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        onAdjustLyricOffset = viewModel::adjustTrackLyricOffset,
                        onPlayQueueTrack = { viewModel.playTrack(it, queue) },
                        onMoveQueueItem = viewModel::moveQueueItem,
                        onRemoveQueueItem = viewModel::removeFromQueue,
                        playlists = playlists,
                        isFavorite = activeTrack?.id in favoriteTrackIds,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onAddToPlaylist = viewModel::addTrackToPlaylist,
                        onCreatePlaylistAndAdd = viewModel::createPlaylistAndAddTrack,
                        onOpenArtist = viewModel::openArtistByName,
                        positionMsFlow = viewModel.playbackPositionMs,
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    // Registered after ModalNavigationDrawer content so an open drawer always intercepts Back first.
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    AnimatedVisibility(
        visible = showNowPlayingSheet,
        enter = if (reduceMotion) {
            fadeIn(tween(1))
        } else {
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = 880f
                ),
                initialOffsetY = { it }
            ) + fadeIn(tween(150))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(1))
        } else {
            slideOutVertically(
                animationSpec = tween(180),
                targetOffsetY = { it }
            ) + fadeOut(tween(140))
        },
        modifier = Modifier.fillMaxSize()
    ) {
        NowPlayingPane(
            track = activeTrack,
            playbackState = playbackState,
            lyricsState = lyricsState,
            bluetoothOffsetMs = bluetoothOffsetMs,
            queue = queue,
            autoQueueLoading = autoQueueLoading,
            reduceMotion = reduceMotion,
            showDismissHandle = true,
            onDismiss = { showNowPlayingSheet = false },
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeek = viewModel::seekTo,
            onSkipNext = viewModel::skipNext,
            onSkipPrev = viewModel::skipPrevious,
            onCycleMode = viewModel::cyclePlaybackMode,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerEndOfTrack = sleepTimerEndOfTrack,
            onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
            onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
            onCancelSleepTimer = viewModel::cancelSleepTimer,
            onPinOffline = viewModel::pinTrackOffline,
            onOpenDiagnostics = {
                showNowPlayingSheet = false
                showDiagnosticsSheet = true
            },
            onAdjustLyricOffset = viewModel::adjustTrackLyricOffset,
            onPlayQueueTrack = { viewModel.playTrack(it, queue) },
            onMoveQueueItem = viewModel::moveQueueItem,
            onRemoveQueueItem = viewModel::removeFromQueue,
            playlists = playlists,
            isFavorite = activeTrack?.id in favoriteTrackIds,
            onToggleFavorite = viewModel::toggleFavorite,
            onAddToPlaylist = viewModel::addTrackToPlaylist,
            onCreatePlaylistAndAdd = viewModel::createPlaylistAndAddTrack,
            onOpenArtist = { artist ->
                viewModel.openArtistByName(artist)
            },
            positionMsFlow = viewModel.playbackPositionMs,
            modifier = Modifier.fillMaxSize()
        )
    }

    if (showDiagnosticsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDiagnosticsSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            DiagnosticsAndEqSheetContent(
                prefs = prefs,
                signalPath = signalPath,
                outputRoute = outputRoute,
                bluetoothOffsetMs = bluetoothOffsetMs,
                onBandChange = viewModel::setEqBand,
                onResetEq = viewModel::resetEqBands,
                onLoudnessToggle = viewModel::setLoudnessNorm,
                onBypassToggle = viewModel::setDspBypass,
                onVocalReductionChange = viewModel::setVocalReduction,
                onBluetoothOffsetChange = viewModel::updateBluetoothOffset,
                onClose = { showDiagnosticsSheet = false }
            )
        }
    }

    actionTargetTrack?.let { target ->
        val plCtx = actionPlaylistContext
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                actionTargetTrack = null
                actionPlaylistContext = null
            },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            TrackActionsSheetContent(
                track = target,
                playlists = playlists,
                onPlayNow = { viewModel.playTrack(target) },
                onAddToQueue = { viewModel.addToQueue(target) },
                onAddToPlaylist = { playlistId -> viewModel.addTrackToPlaylist(playlistId, target) },
                onPinOffline = { viewModel.pinTrackOffline(target) },
                onLoadToDeckA = {
                    viewModel.loadStudioDeck(isDeckA = true, track = target)
                    viewModel.showBanner("\"${target.title}\" dimuat ke Studio Deck A")
                },
                onLoadToDeckB = {
                    viewModel.loadStudioDeck(isDeckA = false, track = target)
                    viewModel.showBanner("\"${target.title}\" dimuat ke Studio Deck B")
                },
                isFavorite = target.id in favoriteTrackIds,
                onToggleFavorite = { viewModel.toggleFavorite(target) },
                onOpenArtist = { viewModel.openArtistByName(target.artist) },
                removeFromPlaylistLabel = plCtx?.let { "Hapus dari ${it.third}" },
                onRemoveFromPlaylist = plCtx?.let { (entryId, trackTitle, playlistName) ->
                    {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (PlaylistAddPolicy.canTriggerAction(lastRemoveActionMs, now)) {
                            lastRemoveActionMs = now
                            viewModel.removePlaylistEntry(entryId, trackTitle, playlistName)
                        }
                    }
                },
                onClose = {
                    actionTargetTrack = null
                    actionPlaylistContext = null
                }
            )
        }
    }

    var lastDetailState by remember { mutableStateOf(searchState) }
    LaunchedEffect(searchState) {
        if (searchState.detailTitle != null) {
            lastDetailState = searchState
        }
    }

    // Step 1 Overlays: View Profile, Listening Stats, Chronological Recents, Categorized Settings
    // All drawer destinations use smooth horizontal liquid slide + fade transitions.
    AnimatedVisibility(
        visible = showProfileOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInHorizontally(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            initialOffsetX = { (it * 0.24f).toInt() }
        ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutHorizontally(
            animationSpec = tween(180, easing = FastOutSlowInEasing),
            targetOffsetX = { (it * 0.24f).toInt() }
        ) + fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        BackHandler(enabled = showProfileOverlay) { showProfileOverlay = false }
        ProfileOverlayScreen(
            prefs = prefs,
            playlists = playlists,
            playlistTracksMap = allPlaylistTracksMap,
            topArtists = topArtists,
            favoriteCount = favoriteTracks.size,
            onBack = { showProfileOverlay = false },
            onSaveProfile = viewModel::updateProfile,
            onOpenSettings = { showProfileOverlay = false; showFullSettingsOverlay = true },
            onOpenPlaylist = { plId ->
                showProfileOverlay = false
                libraryInitialSubTab = 0
                selectedTabIndex = SpofyTab.LIBRARY.ordinal
                viewModel.selectPlaylist(plId)
            },
            onManagePlaylists = {
                showProfileOverlay = false
                libraryInitialSubTab = 0
                selectedTabIndex = SpofyTab.LIBRARY.ordinal
            },
            onArtistClick = { artist ->
                showProfileOverlay = false
                viewModel.openArtistByName(artist)
            },
            onOpenStats = { showProfileOverlay = false; showStatsOverlay = true }
        )
    }

    AnimatedVisibility(
        visible = showStatsOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInHorizontally(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            initialOffsetX = { (it * 0.24f).toInt() }
        ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutHorizontally(
            animationSpec = tween(180, easing = FastOutSlowInEasing),
            targetOffsetX = { (it * 0.24f).toInt() }
        ) + fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        BackHandler(enabled = showStatsOverlay) { showStatsOverlay = false }
        val statsNavPad = 24.dp
        ListeningStatsOverlayScreen(
            rangeDays = statsRangeDays,
            stats = listeningStats,
            topTracks = statsTopTracks,
            topArtists = topArtists,
            reduceMotion = reduceMotion,
            bottomContentPadding = statsNavPad,
            onBack = { showStatsOverlay = false },
            onSelectRangeDays = viewModel::setStatsRangeDays,
            onPlayTopTrack = { row ->
                val match = (homeState.tracks + localTracks + favoriteTracks).firstOrNull { it.id == row.trackId }
                if (match != null) {
                    viewModel.playTrack(match)
                    showStatsOverlay = false
                } else {
                    viewModel.playTrackByIdIfCached(row.trackId) {
                        viewModel.showBanner("Lagu belum tersimpan di cache lokal.")
                    }
                    showStatsOverlay = false
                }
            },
            onArtistClick = { artist ->
                showStatsOverlay = false
                viewModel.openArtistByName(artist)
            }
        )
    }

    AnimatedVisibility(
        visible = showRecentsOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInHorizontally(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            initialOffsetX = { (it * 0.24f).toInt() }
        ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutHorizontally(
            animationSpec = tween(180, easing = FastOutSlowInEasing),
            targetOffsetX = { (it * 0.24f).toInt() }
        ) + fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        BackHandler(enabled = showRecentsOverlay) { showRecentsOverlay = false }
        RecentsOverlayScreen(
            history = recentHistory,
            onBack = { showRecentsOverlay = false },
            onPlayTrack = { tr -> viewModel.playTrack(tr) }
        )
    }

    AnimatedVisibility(
        visible = showFullSettingsOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInHorizontally(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            initialOffsetX = { (it * 0.24f).toInt() }
        ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutHorizontally(
            animationSpec = tween(180, easing = FastOutSlowInEasing),
            targetOffsetX = { (it * 0.24f).toInt() }
        ) + fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        BackHandler(enabled = showFullSettingsOverlay) { showFullSettingsOverlay = false }
        val totalCache = remember(offlineAssets) { offlineAssets.sumOf { it.asset.fileSizeBytes } }
        FullSettingsOverlayScreen(
            prefs = prefs,
            totalCacheBytes = totalCache,
            reduceMotion = reduceMotion,
            onBack = { showFullSettingsOverlay = false },
            onOpenProfile = { showFullSettingsOverlay = false; showProfileOverlay = true },
            onOpenEqualizer = { showFullSettingsOverlay = false; showDiagnosticsSheet = true },
            onToggleDarkTheme = viewModel::setDarkTheme,
            onToggleLoudnessNorm = viewModel::setLoudnessNorm,
            onToggleDspBypass = viewModel::setDspBypass,
            onSetCacheQuota = viewModel::setCacheQuota,
            onClearUnpinnedCache = viewModel::clearUnpinnedCache,
            onResetBtOffsets = viewModel::resetBluetoothOffsets,
            onSetChartRegion = viewModel::setChartRegion
        )
    }

    // Step 4 Overlay: Playlist Transition Editor reusing StudioScreen in Save-to-Playlist mode
    if (activeTransitionCtx != null) {
        BackHandler { viewModel.cancelPlaylistTransitionEdit() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            StudioScreen(
                studioState = studioState,
                availableTracks = availableStudioTracks,
                reduceMotion = reduceMotion,
                bottomReserve = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp,
                mixRenderStatus = null,
                mixRenderError = null,
                onLoadDeck = viewModel::loadStudioDeck,
                onSelectPreset = viewModel.studioEngine::selectPreset,
                onSelectBars = viewModel.studioEngine::setTransitionBars,
                onSelectVolumeStyle = viewModel.studioEngine::selectVolumeStyle,
                onSelectBassStyle = viewModel.studioEngine::selectBassStyle,
                onSelectEqStyle = viewModel.studioEngine::selectEqStyle,
                onSelectFilterStyle = viewModel.studioEngine::selectFilterStyle,
                onSelectEffectStyle = viewModel.studioEngine::selectEffectStyle,
                onSelectLoopingStyle = viewModel.studioEngine::selectLoopingStyle,
                onSelectLoopTarget = viewModel.studioEngine::selectLoopTarget,
                onToggleBeatmatching = viewModel.studioEngine::setBeatmatchingEnabled,
                onCustomVolumeMidpoint = viewModel.studioEngine::setCustomVolumeMidpoint,
                onCustomVolumeFloorBChange = viewModel.studioEngine::setCustomVolumeFloorB,
                onCustomEqSwapPos = viewModel.studioEngine::setCustomEqSwapPos,
                onCustomFilterIntensity = viewModel.studioEngine::setCustomFilterIntensity,
                onCustomEffectMix = viewModel.studioEngine::setCustomEffectMix,
                onUndo = viewModel.studioEngine::undo,
                onRedo = viewModel.studioEngine::redo,
                onScrubPlayhead = viewModel.studioEngine::scrubPlayhead,
                onSlipDeckOffset = viewModel.studioEngine::shiftDeckOffset,
                onResetOffsets = viewModel.studioEngine::resetDeckOffsets,
                onResetTransition = viewModel.studioEngine::resetTransition,
                onTogglePlay = viewModel.studioEngine::togglePlayPause,
                onExportMix = { _, _, _ -> },
                playheadStateFlow = viewModel.studioPlayheadState,
                playlistTransitionContext = activeTransitionCtx,
                onSavePlaylistTransition = viewModel::saveActivePlaylistTransition,
                onCancelPlaylistTransition = viewModel::cancelPlaylistTransitionEdit,
                onBeginWaveformDrag = viewModel.studioEngine::beginWaveformDrag,
                onCommitWaveformDrag = viewModel.studioEngine::commitWaveformDrag,
                onTogglePreviewLoop = viewModel.studioEngine::setPreviewLoopEnabled,
                onDisposePreview = { viewModel.disposeStudioPreview("transition_editor_unmount") },
                onSaveAndPlayPlaylistTransition = viewModel::saveAndPlayPlaylistTransition
            )
        }
    }

    AnimatedVisibility(
        visible = searchState.detailTitle != null,
        enter = if (reduceMotion) {
            fadeIn(tween(1))
        } else {
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 800f),
                initialOffsetX = { it }
            ) + fadeIn(tween(180, easing = FastOutSlowInEasing))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(1))
        } else {
            slideOutHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                targetOffsetX = { it }
            ) + fadeOut(tween(180))
        },
        modifier = Modifier.fillMaxSize()
    ) {
        val displayState = if (searchState.detailTitle != null) searchState else lastDetailState
        SearchDetailModalSheet(
            state = displayState,
            activeTrackId = activeTrack?.id,
            favoriteTrackIds = favoriteTrackIds,
            reduceMotion = reduceMotion,
            onCloseDetail = viewModel::closeSearchDetail,
            onPlayTrack = viewModel::playTrack,
            onOpenTrackActions = {
                actionPlaylistContext = null
                actionTargetTrack = it
            },
            onToggleFavoriteTrack = viewModel::toggleFavorite,
            onOpenAlbum = viewModel::openAlbumDetail
        )
    }

    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val isBannerDesktop = screenWidthDp >= 840
    val isBannerTabletRail = screenWidthDp in 600..839
    val bannerBottomPadding = when {
        showNowPlayingSheet -> 28.dp
        isBannerDesktop -> 16.dp
        isBannerTabletRail -> if (activeTrack != null) 96.dp else 16.dp
        else -> if (activeTrack != null) 168.dp else 90.dp
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = statusBanner != null,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, bottom = bannerBottomPadding)
        ) {
            statusBanner?.let { msg ->
                StatusBannerPill(
                    message = msg,
                    onDismiss = viewModel::dismissBanner
                )
            }
        }
    }
    }
    }
}

@Composable
private fun SpofyDrawerContent(
    isDrawerOpen: Boolean,
    profileName: String,
    onViewProfile: () -> Unit,
    onRecentPlayed: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current

    val drawerProgress = remember { androidx.compose.animation.core.Animatable(if (isDrawerOpen) 1f else 0f) }
    LaunchedEffect(isDrawerOpen, reduceMotion) {
        if (reduceMotion) {
            drawerProgress.snapTo(if (isDrawerOpen) 1f else 0f)
        } else if (isDrawerOpen) {
            drawerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            )
        } else {
            drawerProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 12.dp, bottom = 12.dp)
    ) {
        // Flat Spotify drawer profile header with Spofy logo & staggered GPU entrance
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = (drawerProgress.value / 0.55f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                    alpha = eased
                    translationX = -(1f - eased) * 26.dp.toPx()
                }
                .tactileClickable(reduceMotion = reduceMotion, onClick = onViewProfile)
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.spofy_logo),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        val p = (drawerProgress.value / 0.55f).coerceIn(0f, 1f)
                        val s = 0.88f + 0.12f * p
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = profileName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Lihat profil",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = colors.textSecondary
                )
            }
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.divider,
            modifier = Modifier
                .padding(vertical = 8.dp)
                .graphicsLayer {
                    alpha = (drawerProgress.value / 0.45f).coerceIn(0f, 1f)
                }
        )

        // Single non-redundant entry point per destination (no loops or bottom-nav duplicates)
        DrawerActionRow(0, drawerProgress.asState(), reduceMotion, Icons.Rounded.History, "Baru Diputar", onRecentPlayed)
        DrawerActionRow(1, drawerProgress.asState(), reduceMotion, Icons.AutoMirrored.Rounded.TrendingUp, "Statistik Mendengarkan", onOpenStats)
        DrawerActionRow(2, drawerProgress.asState(), reduceMotion, Icons.Rounded.Settings, "Pengaturan", onOpenSettings)
    }
}

@Composable
private fun DrawerActionRow(
    orderIndex: Int,
    progress: androidx.compose.runtime.State<Float>,
    reduceMotion: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                if (reduceMotion) {
                    alpha = 1f
                    translationX = 0f
                } else {
                    val start = (0.08f * orderIndex).coerceAtMost(0.35f)
                    val p = ((progress.value - start) / 0.50f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                    alpha = eased
                    translationX = -(1f - eased) * 28.dp.toPx()
                }
            }
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpofyTopHeader(
    selectedTab: SpofyTab,
    dspActive: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onQuickSearch: () -> Unit,
    onQuickCreatePlaylist: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                ProfileAvatarButton(onClick = onOpenDrawer)
                Text(
                    text = selectedTab.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = selectedTab == SpofyTab.LIBRARY,
                    enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)) + expandHorizontally(),
                    exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(150)) + shrinkHorizontally()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onQuickSearch, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Cari lagu",
                                tint = colors.textPrimary
                            )
                        }
                        IconButton(onClick = onQuickCreatePlaylist, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Buat playlist baru",
                                tint = colors.textPrimary
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = "Buka Equalizer dan Sinyal Audio",
                        tint = if (dspActive) colors.accentPrimary else colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidMorphingBottomDock(
    selectedTab: SpofyTab,
    activeTrack: TrackEntity?,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    tickersActive: Boolean,
    expandProgressState: androidx.compose.runtime.State<Float>,
    onSelectTab: (SpofyTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val navHeightPx = with(density) { 64.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val puckSizePx = with(density) { 64.dp.roundToPx() }
    val hasTrack = activeTrack != null

    val duration = if (activeTrack != null) {
        playbackState.durationMs.coerceAtLeast(activeTrack.durationMs).coerceAtLeast(1L)
    } else 1L
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val isError = playbackState.state == PlaybackLifecycleState.ERROR

    // Single layout pass drives both navbar width & mini-player puck->capsule morph without parent relayouts!
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (hasTrack) 136.dp else 64.dp)
    ) {
        // Bottom Nav Pill — smoothly narrows right-side once puck clears vertically so labels never collide!
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .layout { measurable, constraints ->
                    val p = if (hasTrack) expandProgressState.value.coerceIn(0f, 1f) else 1f
                    val navP = ((p - 0.14f) / 0.86f).coerceIn(0f, 1f)
                    val reserveRight = ((puckSizePx + gapPx) * (1f - navP)).roundToInt()
                    val navW = (constraints.maxWidth - reserveRight).coerceAtLeast(puckSizePx * 2)
                    val placeable = measurable.measure(
                        Constraints.fixed(width = navW, height = navHeightPx)
                    )
                    layout(constraints.maxWidth, navHeightPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
        ) {
            FloatingGlassBottomNavBar(
                selectedTab = selectedTab,
                reduceMotion = reduceMotion,
                onSelectTab = onSelectTab
            )
        }

        // Morphing Mini-Player: exact video choreography — puck lifts above navbar FIRST, then widens left!
        if (activeTrack != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val p = expandProgressState.value.coerceIn(0f, 1f)
                        val liftP = (p / 0.58f).coerceIn(0f, 1f)
                        val widthP = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        val safeMaxW = constraints.maxWidth.coerceAtLeast(1)
                        val minW = puckSizePx.coerceAtMost(safeMaxW)
                        val curW = (minW + (safeMaxW - minW) * widthP).roundToInt()
                            .coerceIn(minW, safeMaxW)
                        val curX = safeMaxW - curW
                        val curY = ((navHeightPx + gapPx) * (1f - liftP)).roundToInt()
                        val placeable = measurable.measure(
                            Constraints.fixed(width = curW, height = navHeightPx)
                        )
                        layout(safeMaxW, navHeightPx + gapPx + navHeightPx) {
                            placeable.placeRelative(curX, curY)
                        }
                    }
            ) {
                val p = expandProgressState.value.coerceIn(0f, 1f)
                val widthP = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                val cornerDp = (32f - 10f * widthP).dp
                val artCornerDp = (24f - 14f * widthP).dp
                val contentAlpha = ((widthP - 0.22f) / 0.55f).coerceIn(0f, 1f)
                val ringAlpha = (1f - widthP * 3.0f).coerceIn(0f, 1f)
                val capsuleShape = RoundedCornerShape(cornerDp)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassContainer(colors = colors, shape = capsuleShape, elevation = 0.dp)
                        .clip(capsuleShape)
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenNowPlaying)
                ) {
                    // Artwork sits centered at p=0 (8dp inset on 64dp puck) and stays at 8dp start inset at p=1!
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 8.dp)
                            .size(48.dp)
                            .clip(RoundedCornerShape(artCornerDp))
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = activeTrack.artworkUri to activeTrack.id,
                            transitionSpec = {
                                if (reduceMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                else (fadeIn(tween(200)) + scaleIn(initialScale = 0.88f)) togetherWith fadeOut(tween(140))
                            },
                            label = "MorphArtwork"
                        ) { (artUri, _) ->
                            if (!artUri.isNullOrBlank()) {
                                SpofyArtworkImage(
                                    uri = artUri,
                                    contentDescription = activeTrack.title,
                                    sizeDp = 48.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Title / lyrics / transport fade + slide smoothly inside expanded capsule
                    if (contentAlpha > 0.01f) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 66.dp, end = 6.dp)
                                .graphicsLayer {
                                    alpha = contentAlpha
                                    translationX = (1f - contentAlpha) * 14.dp.toPx()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTrack.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (tickersActive && p > 0.92f) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                                )
                                if (tickersActive) {
                                    MiniPlayerLyricStrip(
                                        artist = activeTrack.artist,
                                        isBuffering = isBuffering,
                                        isError = isError,
                                        isPlaying = isPlaying,
                                        positionMsFlow = positionMsFlow,
                                        lyricsState = lyricsState,
                                        bluetoothOffsetMs = bluetoothOffsetMs,
                                        reduceMotion = reduceMotion
                                    )
                                } else {
                                    Text(
                                        text = activeTrack.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val controlsEnabled = p > 0.72f
                            IconButton(
                                onClick = onSkipPrev,
                                enabled = controlsEnabled,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Lagu sebelumnya",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                enabled = controlsEnabled,
                                modifier = Modifier.size(40.dp)
                            ) {
                                when {
                                    isBuffering -> CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = colors.accentPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                    isPlaying -> Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = "Jeda",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(25.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Putar",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSkipNext,
                                enabled = controlsEnabled,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Lagu berikutnya",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        // Thin bottom progress hairline fades in as capsule finishes expanding
                        if (tickersActive && p > 0.45f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = ((p - 0.45f) / 0.50f).coerceIn(0f, 1f) }
                            ) {
                                MiniPlayerProgressBar(
                                    positionMsFlow = positionMsFlow,
                                    durationMs = duration,
                                    isPlaying = isPlaying && tickersActive,
                                    color = colors.accentPrimary,
                                    trackColor = colors.surfaceMuted
                                )
                            }
                        }
                    }

                    if (ringAlpha > 0.01f) {
                        MorphingPuckProgressRing(
                            positionMsFlow = positionMsFlow,
                            durationMs = duration,
                            isPlaying = isPlaying && hasTrack && tickersActive,
                            ringAlpha = ringAlpha,
                            color = colors.accentPrimary,
                            isDark = colors.background.luminance() < 0.5f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingGlassBottomNavBar(
    selectedTab: SpofyTab,
    reduceMotion: Boolean,
    onSelectTab: (SpofyTab) -> Unit
) {
    val colors = LocalSpofyColors.current
    val tabs = SpofyTab.entries
    val animatedIdxState = animateFloatAsState(
        targetValue = selectedTab.ordinal.toFloat(),
        animationSpec = if (reduceMotion) tween(1) else spring(
            dampingRatio = 0.88f,
            stiffness = 950f
        ),
        label = "NavDropletIndex"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .liquidGlassContainer(colors = colors, shape = CircleShape, elevation = 0.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        SoftLiquidDroplet(
            accentStart = colors.accentTint,
            accentEnd = colors.accentPrimary,
            modifier = Modifier
                .fillMaxWidth(1f / tabs.size.toFloat())
                .fillMaxHeight()
                .graphicsLayer {
                    val idxVal = animatedIdxState.value
                    val dist = kotlin.math.abs(idxVal - selectedTab.ordinal.toFloat()).coerceIn(0f, 1f)
                    translationX = size.width * idxVal
                    scaleX = if (reduceMotion) 1f else 1f + dist * 0.12f
                    scaleY = if (reduceMotion) 1f else 1f - dist * 0.05f
                    transformOrigin = TransformOrigin.Center
                }
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val fgColor = if (isSelected) colors.textPrimary else colors.textSecondary
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable { onSelectTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.navLabel,
                        tint = fgColor,
                        modifier = Modifier
                            .size(21.dp)
                            .liquidTabSelectionMotion(selected = isSelected, reduceMotion = reduceMotion)
                    )
                    Text(
                        text = tab.navLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMiniPlayerDock(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    tickersActive: Boolean = true,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val shape = RoundedCornerShape(22.dp)
    val duration = playbackState.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val isError = playbackState.state == PlaybackLifecycleState.ERROR

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassContainer(colors = colors, shape = shape, elevation = 0.dp)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenNowPlaying)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedContent(
                    targetState = track.artworkUri to track.id,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.88f)) togetherWith fadeOut(tween(150))
                        }
                    },
                    label = "MiniPlayerArtwork"
                ) { (artUri, _) ->
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!artUri.isNullOrBlank()) {
                            SpofyArtworkImage(
                                uri = artUri,
                                contentDescription = track.title,
                                sizeDp = 48.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (tickersActive) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                    )
                    if (tickersActive) {
                        MiniPlayerLyricStrip(
                            artist = track.artist,
                            isBuffering = isBuffering,
                            isError = isError,
                            isPlaying = isPlaying,
                            positionMsFlow = positionMsFlow,
                            lyricsState = lyricsState,
                            bluetoothOffsetMs = bluetoothOffsetMs,
                            reduceMotion = reduceMotion
                        )
                    } else {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onSkipPrev,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Lagu sebelumnya",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.size(42.dp)
                    ) {
                        val iconState = when {
                            isBuffering -> 0
                            isPlaying -> 1
                            else -> 2
                        }
                        AnimatedContent(
                            targetState = iconState,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                } else {
                                    (scaleIn(initialScale = 0.72f, animationSpec = tween(180)) + fadeIn(tween(180))) togetherWith
                                        (scaleOut(targetScale = 0.72f, animationSpec = tween(130)) + fadeOut(tween(130)))
                                }
                            },
                            label = "MiniPlayerPlayIcon"
                        ) { mode ->
                            when (mode) {
                                0 -> CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = colors.accentPrimary,
                                    strokeWidth = 2.5.dp
                                )
                                1 -> Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Jeda",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Putar",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Lagu berikutnya",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (tickersActive) {
                MiniPlayerProgressBar(
                    positionMsFlow = positionMsFlow,
                    durationMs = duration,
                    isPlaying = isPlaying && tickersActive,
                    color = colors.accentTint,
                    trackColor = colors.surfaceMuted
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerLyricStrip(
    artist: String,
    isBuffering: Boolean,
    isError: Boolean,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean
) {
    val colors = LocalSpofyColors.current
    val effectivePosMs by rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        trackOffsetMs = lyricsState.trackOffsetMs,
        bluetoothOffsetMs = bluetoothOffsetMs,
        throttleMs = 50L
    )
    val lines = lyricsState.parsed.lines
    val isSynced = lyricsState.parsed.tier != com.spofy.app.data.db.SyncTier.PLAIN && lines.isNotEmpty()
    val activeIdx = remember(effectivePosMs, lines, lyricsState.parsed.tier) {
        resolveActiveLyricIndex(lyricsState, effectivePosMs)
    }
    val activeLine = if (activeIdx >= 0) lines.getOrNull(activeIdx) else lines.firstOrNull()
    val lineText = activeLine?.text
    val lineProgress = if (isSynced && activeIdx >= 0 && activeLine != null) {
        val dur = (activeLine.endMs - activeLine.startMs).coerceAtLeast(1L)
        ((effectivePosMs - activeLine.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    val subtitleKey = when {
        isBuffering -> "BUF"
        isError -> "ERR"
        !lineText.isNullOrBlank() -> "LYR:$lineText"
        else -> "ART:$artist"
    }

    AnimatedContent(
        targetState = subtitleKey,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
            } else {
                (slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(160)))
            }
        },
        label = "MiniPlayerKaraokeSubtitle"
    ) { stateKey ->
        when {
            stateKey == "BUF" -> Text(
                text = "Memuat lagu...",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            stateKey == "ERR" -> Text(
                text = "Gagal memutar · Buka player untuk coba ulang",
                style = MaterialTheme.typography.bodySmall,
                color = colors.errorPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            stateKey.startsWith("LYR:") -> {
                val rawLine = stateKey.removePrefix("LYR:")
                val words = remember(rawLine) { rawLine.split(" ") }
                val litWordCount = (words.size * lineProgress).toInt().coerceIn(0, words.size)
                val partialFrac = ((words.size * lineProgress) - litWordCount).coerceIn(0f, 1f)
                val scrollState = rememberScrollState()
                LaunchedEffect(rawLine) {
                    scrollState.scrollTo(0)
                }
                LaunchedEffect(lineProgress, rawLine) {
                    val maxPx = scrollState.maxValue
                    if (maxPx > 0) {
                        val target = (maxPx * ((lineProgress - 0.12f) / 0.78f).coerceIn(0f, 1f)).toInt()
                        scrollState.scrollTo(target)
                    }
                }
                val annotated = buildAnnotatedString {
                    words.forEachIndexed { wIdx, word ->
                        val a = when {
                            !isSynced || activeIdx < 0 -> 1.0f
                            wIdx < litWordCount -> 1.0f
                            wIdx == litWordCount -> 0.42f + 0.58f * partialFrac
                            else -> 0.42f
                        }
                        withStyle(SpanStyle(color = colors.accentTint.copy(alpha = a))) {
                            append(word)
                            if (wIdx < words.lastIndex) append(' ')
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.accentTint,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scrollState, enabled = false)
                    )
                }
            }
            else -> Text(
                text = stateKey.removePrefix("ART:"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
            )
        }
    }
}

@Composable
private fun MorphingPuckProgressRing(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    ringAlpha: Float,
    color: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val effectivePosMs by rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        trackOffsetMs = 0,
        bluetoothOffsetMs = 0,
        throttleMs = 120L
    )
    val trackFraction = (effectivePosMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = modifier.drawBehind {
            // Draw strictly as a circle hugging the 64dp artwork puck (never stretches to an oval!)
            val strokePx = 2.4.dp.toPx()
            val ringDia = size.height - strokePx - 3.dp.toPx()
            val inset = (size.height - ringDia) / 2f
            val arcSize = Size(ringDia, ringDia)
            val trackRingBase = if (isDark) {
                Color.White.copy(alpha = 0.16f * ringAlpha)
            } else {
                Color.Black.copy(alpha = 0.14f * ringAlpha)
            }
            drawArc(
                color = trackRingBase,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = color.copy(alpha = ringAlpha),
                startAngle = -90f,
                sweepAngle = 360f * trackFraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    )
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    color: Color,
    trackColor: Color
) {
    val posMs by rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        trackOffsetMs = 0,
        bluetoothOffsetMs = 0,
        throttleMs = 120L
    )
    val progress = (posMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp),
        color = color,
        trackColor = trackColor
    )
}

@Composable
private fun SpofyNavigationRail(
    selectedTab: SpofyTab,
    reduceMotion: Boolean,
    onSelectTab: (SpofyTab) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalSpofyColors.current

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight()
                .background(colors.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpofyTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) colors.accentPrimary.copy(alpha = 0.20f) else Color.Transparent
                            )
                            .tactileClickable(reduceMotion = reduceMotion) { onSelectTab(tab) }
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            }
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.navLabel,
                            tint = if (isSelected) colors.accentPrimary else colors.textSecondary,
                            modifier = Modifier.liquidTabSelectionMotion(selected = isSelected, reduceMotion = reduceMotion)
                        )
                        Text(
                            text = tab.navLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = "Equalizer",
                        tint = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan",
                        tint = colors.textPrimary
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .width(0.5.dp)
                .fillMaxHeight()
                .background(colors.divider)
        )
    }
}

@Composable
private fun StatusBannerPill(
    message: String,
    onDismiss: () -> Unit
) {
    val colors = LocalSpofyColors.current

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.5.dp, colors.divider),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup pemberitahuan",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
