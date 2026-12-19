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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.layout.ContentScale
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.core.design.SpofyTheme
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.HomeFilterMode
import com.spofy.app.ui.LyricsUiState
import com.spofy.app.ui.SpofyViewModel
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SoftLiquidDroplet
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.liquidTabSelectionMotion
import com.spofy.app.ui.components.rememberEffectivePlaybackMs
import com.spofy.app.ui.components.rememberSmoothPositionMs
import com.spofy.app.ui.components.resolveActiveLyricIndex
import com.spofy.app.ui.components.tactileClickable
import com.spofy.app.ui.screens.DiagnosticsAndEqSheetContent
import com.spofy.app.ui.screens.FavoritesDetailOverlay
import com.spofy.app.ui.screens.HomeScreen
import com.spofy.app.ui.screens.LibraryScreen
import com.spofy.app.ui.screens.NowPlayingPane
import com.spofy.app.ui.screens.PlaylistDetailOverlay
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
        setContent {
            val spofyViewModel: SpofyViewModel = viewModel()
            val prefs by spofyViewModel.userPrefs.collectAsStateWithLifecycle()

            LaunchedEffect(prefs.screenSecurityEnabled) {
                if (prefs.screenSecurityEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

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
    val offlineAssets by viewModel.offlineAssets.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val mixExports by viewModel.mixExports.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val studioSearchResults by viewModel.studioSearchResults.collectAsStateWithLifecycle()
    val studioSearchLoading by viewModel.studioSearchLoading.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = SpofyTab.entries.getOrElse(selectedTabIndex) { SpofyTab.HOME }
    var libraryInitialSubTab by rememberSaveable { mutableIntStateOf(0) }
    var libraryCreateTrigger by rememberSaveable { mutableIntStateOf(0) }

    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    var showFavoritesView by rememberSaveable { mutableStateOf(false) }
    var lastOverlayIsPlaylist by remember { mutableStateOf(false) }
    var lastOverlayPlaylistId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showFavoritesView, selectedPlaylistId) {
        if (selectedPlaylistId != null) {
            lastOverlayIsPlaylist = true
            lastOverlayPlaylistId = selectedPlaylistId
        } else if (showFavoritesView) {
            lastOverlayIsPlaylist = false
        }
    }
    LaunchedEffect(selectedTabIndex) {
        if (selectedTab != SpofyTab.LIBRARY) {
            showFavoritesView = false
            viewModel.selectPlaylist(null)
        }
    }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var actionTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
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

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = if (prefs.darkTheme) SpofyBrandAccents.DrawerSurface else colors.surface,
                drawerContentColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(0.82f)
            ) {
                SpofyDrawerContent(
                    darkTheme = prefs.darkTheme,
                    routeLabel = if (outputRoute.isBluetooth) {
                        "${outputRoute.displayName} (${bluetoothOffsetMs} ms)"
                    } else {
                        outputRoute.displayName
                    },
                    dspBypass = prefs.dspBypass,
                    onRecentPlayed = {
                        scope.launch { drawerState.close() }
                        viewModel.setHomeFilter(HomeFilterMode.PERSONAL_TOP)
                        selectedTabIndex = SpofyTab.HOME.ordinal
                    },
                    onOpenDiagnostics = {
                        scope.launch { drawerState.close() }
                        showDiagnosticsSheet = true
                    },
                    onOpenLocalLibrary = {
                        scope.launch { drawerState.close() }
                        libraryInitialSubTab = 2
                        selectedTabIndex = SpofyTab.LIBRARY.ordinal
                    },
                    onOpenStudio = {
                        scope.launch { drawerState.close() }
                        selectedTabIndex = SpofyTab.STUDIO.ordinal
                    },
                    onToggleTheme = {
                        viewModel.setDarkTheme(!prefs.darkTheme)
                    },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        showSettingsSheet = true
                    }
                )
            }
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            val isTabletRail = maxWidth >= 600.dp && maxWidth < 840.dp
            val isDesktopTwoPane = maxWidth >= 840.dp
            val hasMiniPlayer = activeTrack != null && !isDesktopTwoPane
            val bottomReserve = when {
                isDesktopTwoPane -> 24.dp
                isTabletRail -> if (hasMiniPlayer) 104.dp else 24.dp
                else -> if (hasMiniPlayer) 178.dp else 100.dp
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isTabletRail || isDesktopTwoPane) {
                    SpofyNavigationRail(
                        selectedTab = selectedTab,
                        reduceMotion = reduceMotion,
                        onSelectTab = { selectedTabIndex = it.ordinal },
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        onOpenSettings = { showSettingsSheet = true }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(if (isDesktopTwoPane) 0.62f else 1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SpofyTopHeader(
                            selectedTab = selectedTab,
                            dspActive = !prefs.dspBypass,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onOpenDiagnostics = { showDiagnosticsSheet = true },
                            onQuickSearch = { selectedTabIndex = SpofyTab.SEARCH.ordinal },
                            onQuickCreatePlaylist = { libraryCreateTrigger++ }
                        )

                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                } else {
                                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    (slideInHorizontally(
                                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                                        initialOffsetX = { (it * 0.045f * dir).toInt() }
                                    ) + fadeIn(tween(150, easing = FastOutSlowInEasing))) togetherWith (slideOutHorizontally(
                                        animationSpec = tween(130, easing = FastOutSlowInEasing),
                                        targetOffsetX = { -(it * 0.035f * dir).toInt() }
                                    ) + fadeOut(tween(120, easing = FastOutSlowInEasing)))
                                }
                            },
                            label = "MainTabTransition",
                            modifier = Modifier.weight(1f)
                        ) { tab ->
                            when (tab) {
                                SpofyTab.HOME -> HomeScreen(
                                    homeState = homeState,
                                    chartRegion = prefs.chartRegion,
                                    activeTrackId = activeTrack?.id,
                                    reduceMotion = reduceMotion,
                                    bottomReserve = bottomReserve,
                                    onSelectFilter = viewModel::setHomeFilter,
                                    onSelectRegion = viewModel::setChartRegion,
                                    onRefresh = { viewModel.loadHomeCharts(forceRefresh = true) },
                                    onPlayTrack = viewModel::playTrack,
                                    onOpenTrackActions = { actionTargetTrack = it },
                                    onOpenOfflineLibrary = {
                                        libraryInitialSubTab = 1
                                        selectedTabIndex = SpofyTab.LIBRARY.ordinal
                                    },
                                    onOpenArtist = viewModel::openArtistByName
                                )

                                SpofyTab.SEARCH -> SearchScreen(
                                    state = searchState,
                                    recentSearches = recentSearches,
                                    activeTrackId = activeTrack?.id,
                                    reduceMotion = reduceMotion,
                                    bottomReserve = bottomReserve,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onSelectFilter = viewModel::updateSearchFilter,
                                    onToggleLosslessLocal = viewModel::toggleLosslessLocalOnly,
                                    onOpenAlbum = viewModel::openAlbumDetail,
                                    onOpenArtist = viewModel::openArtistDetail,
                                    onOpenArtistByName = viewModel::openArtistByName,
                                    onOpenRecentEntry = viewModel::openRecentEntry,
                                    onRemoveRecentEntry = viewModel::removeRecentSearch,
                                    onCloseDetail = viewModel::closeSearchDetail,
                                    onPlayTrack = viewModel::playTrack,
                                    onOpenTrackActions = { actionTargetTrack = it },
                                    hostDetailSheetExternally = true
                                )

                                SpofyTab.LIBRARY -> LibraryScreen(
                                    playlists = playlists,
                                    selectedPlaylistId = selectedPlaylistId,
                                    selectedPlaylistTracks = selectedPlaylistTracks,
                                    favoriteTracks = favoriteTracks,
                                    offlineAssets = offlineAssets,
                                    localTracks = localTracks,
                                    mixExports = mixExports,
                                    cacheQuotaBytes = prefs.cacheQuotaBytes,
                                    localScanRunning = localScanRunning,
                                    activeTrackId = activeTrack?.id,
                                    reduceMotion = reduceMotion,
                                    bottomReserve = bottomReserve,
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
                                    onPlayTrack = viewModel::playTrack,
                                    onOpenTrackActions = { actionTargetTrack = it },
                                    onOpenArtist = viewModel::openArtistByName,
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    availableAddTracks = availableStudioTracks,
                                    initialSubTab = libraryInitialSubTab,
                                    createDialogSignal = libraryCreateTrigger,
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
                                    onSelectPreset = viewModel.studioEngine::applyPreset,
                                    onSelectBars = viewModel.studioEngine::setTransitionBars,
                                    onSelectVolumeStyle = viewModel.studioEngine::selectVolumeStyle,
                                    onSelectEqStyle = viewModel.studioEngine::selectEqStyle,
                                    onSelectFilterStyle = viewModel.studioEngine::selectFilterStyle,
                                    onSelectEffectStyle = viewModel.studioEngine::selectEffectStyle,
                                    onSelectLoopingStyle = viewModel.studioEngine::selectLoopingStyle,
                                    onToggleBeatmatching = viewModel.studioEngine::setBeatmatchingEnabled,
                                    onCustomVolumeMidpoint = viewModel.studioEngine::setCustomVolumeMidpoint,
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
                                    onExportMix = viewModel::exportStudioMix,
                                    onlineSearchResults = studioSearchResults,
                                    onlineSearchLoading = studioSearchLoading,
                                    onSearchOnlineTracks = viewModel::searchTracksForStudio,
                                    onClearOnlineSearch = viewModel::clearStudioSearch
                                )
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
                                onClose = { viewModel.selectPlaylist(null) },
                                onRenamePlaylist = viewModel::renamePlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onMovePlaylistTrack = viewModel::movePlaylistEntry,
                                onRemovePlaylistTrack = viewModel::removePlaylistEntry,
                                onDownloadTracksOffline = viewModel::pinTracksOffline,
                                onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                onPlayTrack = viewModel::playTrack,
                                onOpenTrackActions = { actionTargetTrack = it },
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
                                onOpenTrackActions = { actionTargetTrack = it },
                                onOpenArtist = viewModel::openArtistByName
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = statusBanner != null,
                        enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                        exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                bottom = when {
                                    isDesktopTwoPane -> 16.dp
                                    isTabletRail -> if (hasMiniPlayer) 96.dp else 16.dp
                                    else -> if (hasMiniPlayer) 168.dp else 90.dp
                                }
                            )
                    ) {
                        statusBanner?.let { msg ->
                            StatusBannerPill(
                                message = msg,
                                onDismiss = viewModel::dismissBanner
                            )
                        }
                    }

                    if (!isDesktopTwoPane) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Transparent,
                                            0.18f to colors.background.copy(alpha = 0.94f),
                                            1.00f to colors.background
                                        )
                                    )
                                )
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activeTrack?.let { track ->
                                    FloatingMiniPlayerDock(
                                        track = track,
                                        playbackState = playbackState,
                                        positionMsFlow = viewModel.playbackPositionMs,
                                        lyricsState = lyricsState,
                                        bluetoothOffsetMs = bluetoothOffsetMs,
                                        reduceMotion = reduceMotion,
                                        onOpenNowPlaying = { showNowPlayingSheet = true },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipPrev = viewModel::skipPrevious,
                                        onSkipNext = viewModel::skipNext
                                    )
                                }

                                if (!isTabletRail) {
                                    FloatingGlassBottomNavBar(
                                        selectedTab = selectedTab,
                                        reduceMotion = reduceMotion,
                                        onSelectTab = { selectedTabIndex = it.ordinal }
                                    )
                                }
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
                        reduceMotion = reduceMotion,
                        showDismissHandle = false,
                        onDismiss = {},
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeek = viewModel::seekTo,
                        onSkipNext = viewModel::skipNext,
                        onSkipPrev = viewModel::skipPrevious,
                        onCycleMode = viewModel::cyclePlaybackMode,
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

    AnimatedVisibility(
        visible = showNowPlayingSheet,
        enter = if (reduceMotion) {
            fadeIn(tween(1))
        } else {
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it }
            ) + fadeIn(tween(220))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(1))
        } else {
            slideOutVertically(
                animationSpec = tween(220),
                targetOffsetY = { it }
            ) + fadeOut(tween(180))
        },
        modifier = Modifier.fillMaxSize()
    ) {
        NowPlayingPane(
            track = activeTrack,
            playbackState = playbackState,
            lyricsState = lyricsState,
            bluetoothOffsetMs = bluetoothOffsetMs,
            queue = queue,
            reduceMotion = reduceMotion,
            showDismissHandle = true,
            onDismiss = { showNowPlayingSheet = false },
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeek = viewModel::seekTo,
            onSkipNext = viewModel::skipNext,
            onSkipPrev = viewModel::skipPrevious,
            onCycleMode = viewModel::cyclePlaybackMode,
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

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            SettingsSheetContent(
                prefs = prefs,
                onDarkThemeToggle = viewModel::setDarkTheme,
                onScreenSecurityToggle = viewModel::setScreenSecurity,
                onCacheQuotaSelect = viewModel::setCacheQuota,
                onResetBluetoothOffsets = viewModel::resetBluetoothOffsets,
                onClose = { showSettingsSheet = false }
            )
        }
    }

    actionTargetTrack?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { actionTargetTrack = null },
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
                onClose = { actionTargetTrack = null }
            )
        }
    }

    var lastDetailState by remember { mutableStateOf(searchState) }
    LaunchedEffect(searchState) {
        if (searchState.detailTitle != null) {
            lastDetailState = searchState
        }
    }

    AnimatedVisibility(
        visible = searchState.detailTitle != null,
        enter = if (reduceMotion) {
            fadeIn(tween(1))
        } else {
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetX = { it }
            ) + fadeIn(tween(240, easing = FastOutSlowInEasing))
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
            reduceMotion = reduceMotion,
            onCloseDetail = viewModel::closeSearchDetail,
            onPlayTrack = viewModel::playTrack,
            onOpenTrackActions = { actionTargetTrack = it },
            onOpenAlbum = viewModel::openAlbumDetail
        )
    }
}

@Composable
private fun SpofyDrawerContent(
    darkTheme: Boolean,
    routeLabel: String,
    dspBypass: Boolean,
    onRecentPlayed: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenStudio: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            ProfileAvatarButton(onClick = {})
            Column {
                Text(
                    text = "Spofy Personal",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = "Katalog Musik + Lokal • Offline Siap",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(4.dp))

        DrawerActionRow(Icons.Rounded.History, "Baru Diputar & Top Songs", onRecentPlayed)
        DrawerActionRow(
            Icons.Rounded.Equalizer,
            if (dspBypass) "Equalizer Bypass · $routeLabel" else "Equalizer Aktif · $routeLabel",
            onOpenDiagnostics
        )
        DrawerActionRow(Icons.Rounded.FolderOpen, "Pindai Audio Lokal & SAF", onOpenLocalLibrary)
        DrawerActionRow(Icons.Rounded.GraphicEq, "Studio Dual-Deck Mixer", onOpenStudio)
        DrawerActionRow(
            if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
            if (darkTheme) "Ganti ke Cool Quartz Light" else "Ganti ke Spotify Obsidian Dark",
            onToggleTheme
        )
        DrawerActionRow(Icons.Rounded.Settings, "Pengaturan & Kuota Cache", onOpenSettings)
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary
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
private fun FloatingGlassBottomNavBar(
    selectedTab: SpofyTab,
    reduceMotion: Boolean,
    onSelectTab: (SpofyTab) -> Unit
) {
    val colors = LocalSpofyColors.current
    val tabs = SpofyTab.entries

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .liquidGlassContainer(colors = colors, shape = CircleShape, elevation = 0.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        val segmentWidth = maxWidth / tabs.size
        val animatedIdx by animateFloatAsState(
            targetValue = selectedTab.ordinal.toFloat(),
            animationSpec = if (reduceMotion) tween(1) else spring(
                dampingRatio = 0.68f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "NavDropletIndex"
        )
        val distanceFromRest = kotlin.math.abs(animatedIdx - selectedTab.ordinal.toFloat()).coerceIn(0f, 1f)
        val dropletStretchX = if (reduceMotion) 1f else 1f + distanceFromRest * 0.16f
        val dropletSquashY = if (reduceMotion) 1f else 1f - distanceFromRest * 0.06f

        SoftLiquidDroplet(
            accentStart = colors.accentTint,
            accentEnd = colors.accentPrimary,
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = size.width * animatedIdx
                    scaleX = dropletStretchX
                    scaleY = dropletSquashY
                    transformOrigin = TransformOrigin.Center
                }
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) colors.textPrimary else colors.textSecondary,
                    animationSpec = if (reduceMotion) tween(1) else tween(200),
                    label = "NavIconTint"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) colors.textPrimary else colors.textSecondary,
                    animationSpec = if (reduceMotion) tween(1) else tween(200),
                    label = "NavLabelColor"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion) { onSelectTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.navLabel,
                        tint = iconTint,
                        modifier = Modifier
                            .size(21.dp)
                            .liquidTabSelectionMotion(selected = isSelected, reduceMotion = reduceMotion)
                    )
                    Text(
                        text = tab.navLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = labelColor,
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
                            AsyncImage(
                                model = artUri,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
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
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                    )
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

            MiniPlayerProgressBar(
                positionMsFlow = positionMsFlow,
                durationMs = duration,
                color = colors.accentTint,
                trackColor = colors.surfaceMuted
            )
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
                text = "Gagal memutar · Ketuk untuk coba ulang",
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
private fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    color: Color,
    trackColor: Color
) {
    val posMs by positionMsFlow.collectAsStateWithLifecycle()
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
