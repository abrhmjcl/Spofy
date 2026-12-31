package com.spofy.app

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.spofy.app.core.queue.PlaylistPlaybackHelper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spofy.app.core.design.CompactDockMotion
import com.spofy.app.core.design.LocalIsOverlayCoveringMainContent
import com.spofy.app.core.design.LocalIsPlaybackPlaying
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.core.design.SpofyTheme
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.ui.LyricsUiState
import com.spofy.app.ui.PlaylistAddPolicy
import com.spofy.app.ui.SpofyViewModel
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.PlaylistCollageArtwork
import com.spofy.app.ui.components.ProfileAvatarImageOrLogo
import com.spofy.app.ui.components.SoftLiquidDroplet
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.liquidTabSelectionMotion
import com.spofy.app.ui.components.rememberLiquidGlassHazeStyle
import com.spofy.app.ui.components.rememberSmoothPositionMs
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import com.spofy.app.ui.components.resolveActiveLyricIndex
import com.spofy.app.ui.components.tactileClickable
import com.spofy.app.ui.screens.AddArtistPickerOverlay
import com.spofy.app.ui.screens.CreatePlaylistNameOverlay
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
import com.spofy.app.ui.screens.StudioScreen
import com.spofy.app.ui.screens.Top50ChartOverlay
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
            val darkTheme by spofyViewModel.darkTheme.collectAsStateWithLifecycle()

            SpofyTheme(darkTheme = darkTheme) {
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
    LIBRARY("Koleksi Kamu", "Koleksi", Icons.Rounded.LibraryMusic)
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
    val activeArtistAbout by viewModel.activeArtistAbout.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val bluetoothOffsetMs by viewModel.bluetoothOffsetMs.collectAsStateWithLifecycle()
    val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val localScanRunning by viewModel.localScanRunning.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val selectedPlaylistTracks by viewModel.selectedPlaylistTracks.collectAsStateWithLifecycle()
    val allPlaylistTracksMap by viewModel.allPlaylistTracksMap.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val activePlaylistContextId by viewModel.activePlaylistContextId.collectAsStateWithLifecycle()
    val activeTransitionCtx by viewModel.activePlaylistTransitionContext.collectAsStateWithLifecycle()
    val categoryHubState by viewModel.categoryHubState.collectAsStateWithLifecycle()
    val top50State by viewModel.top50State.collectAsStateWithLifecycle()
    val offlineAssets by viewModel.offlineAssets.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val mixExports by viewModel.mixExports.collectAsStateWithLifecycle()
    val autoQueueLoading by viewModel.autoQueueLoading.collectAsStateWithLifecycle()

    val saveableStateHolder = rememberSaveableStateHolder()
    val homeListState = rememberLazyListState()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex !in SpofyTab.entries.indices) {
            selectedTabIndex = SpofyTab.HOME.ordinal
        }
    }
    val selectedTab = SpofyTab.entries.getOrElse(selectedTabIndex) { SpofyTab.HOME }
    var libraryInitialSubTab by rememberSaveable { mutableIntStateOf(0) }
    var libraryCreateTrigger by rememberSaveable { mutableIntStateOf(0) }

    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    var showFavoritesView by rememberSaveable { mutableStateOf(false) }
    var showProfileOverlay by rememberSaveable { mutableStateOf(false) }
    var showStatsOverlay by rememberSaveable { mutableStateOf(false) }
    var showRecentsOverlay by rememberSaveable { mutableStateOf(false) }
    var showFullSettingsOverlay by rememberSaveable { mutableStateOf(false) }
    var showCreatePlaylistOverlay by rememberSaveable { mutableStateOf(false) }
    var createPlaylistInitialMixed by rememberSaveable { mutableStateOf(false) }
    var showAddArtistOverlay by rememberSaveable { mutableStateOf(false) }
    var dockHeightPx by remember { mutableIntStateOf(0) }
    var lastOverlayIsPlaylist by remember { mutableStateOf(false) }
    var lastOverlayPlaylistId by remember { mutableStateOf<String?>(null) }
    var isEditingPlaylistOverlay by remember { mutableStateOf(false) }
    var isEditingFavoritesOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(showFavoritesView, selectedPlaylistId) {
        if (selectedPlaylistId != null) {
            lastOverlayIsPlaylist = true
            lastOverlayPlaylistId = selectedPlaylistId
            isEditingFavoritesOverlay = false
        } else {
            isEditingPlaylistOverlay = false
            if (showFavoritesView) {
                lastOverlayIsPlaylist = false
            } else {
                isEditingFavoritesOverlay = false
            }
        }
    }
    LaunchedEffect(selectedTabIndex) {
        if (selectedTab != SpofyTab.LIBRARY) {
            showFavoritesView = false
            isEditingPlaylistOverlay = false
            isEditingFavoritesOverlay = false
            libraryCreateTrigger = 0
            viewModel.selectPlaylist(null)
        }
    }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var actionTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var saveToPlaylistTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var saveSheetTitle by remember { mutableStateOf("Tersimpan di") }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistDraftName by remember { mutableStateOf("") }
    var actionPlaylistContext by remember { mutableStateOf<Triple<String, String, String>?>(null) } // entryId, trackTitle, playlistName
    var lastRemoveActionMs by remember { mutableLongStateOf(0L) }
    val cachedOfflineTrackIds = remember(offlineAssets) {
        offlineAssets
            .filter { it.asset.status == OfflineStatus.CACHED_VERIFIED }
            .mapTo(mutableSetOf()) { it.asset.trackId }
    }
    val savedTrackIds = remember(favoriteTrackIds, allPlaylistTracksMap) {
        buildSet {
            addAll(favoriteTrackIds)
            allPlaylistTracksMap.values.forEach { rows ->
                rows.forEach { add(it.track.id) }
            }
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val rootFocusManager = LocalFocusManager.current
    val rootKeyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showNowPlayingSheet, drawerState.isOpen, selectedTabIndex) {
        if (showNowPlayingSheet || drawerState.isOpen || selectedTab != SpofyTab.SEARCH) {
            rootFocusManager.clearFocus(force = true)
            rootKeyboardController?.hide()
        }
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

    val dockHazeState = remember { HazeState() }
    val dockExpandAnim = remember { androidx.compose.animation.core.Animatable(1f) }
    val dockArtworkRotationState = rememberSaveable { mutableFloatStateOf(0f) }
    val browseArtworks = remember(homeState.tracks, recentHistory, favoriteTracks) {
        (favoriteTracks.mapNotNull { it.artworkUri } +
            recentHistory.mapNotNull { it.track.artworkUri } +
            homeState.tracks.mapNotNull { it.artworkUri })
            .filter { it.isNotBlank() }
            .distinct()
            .take(22)
    }

    val hasFullOverlay = showNowPlayingSheet ||
        showProfileOverlay ||
        showStatsOverlay ||
        showRecentsOverlay ||
        showFullSettingsOverlay ||
        showFavoritesView ||
        showCreatePlaylistOverlay ||
        showAddArtistOverlay ||
        isEditingPlaylistOverlay ||
        isEditingFavoritesOverlay ||
        activeTransitionCtx != null ||
        searchState.detailTitle != null ||
        categoryHubState != null ||
        top50State != null ||
        selectedPlaylistId != null

    CompositionLocalProvider(
        LocalIsPlaybackPlaying provides (playbackState.state == PlaybackLifecycleState.PLAYING)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen || !hasFullOverlay,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = if (prefs.darkTheme) SpofyBrandAccents.DrawerSurface else colors.surface,
                drawerContentColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(0.82f)
            ) {
                SpofyDrawerContent(
                    isDrawerOpen = drawerState.targetValue == DrawerValue.Open || drawerState.currentValue == DrawerValue.Open,
                    profileName = prefs.profileName,
                    profileAvatarPath = prefs.profileAvatarPath,
                    navbarStyle = prefs.navbarStyle,
                    onSelectNavbarStyle = viewModel::setNavbarStyle,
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
        val cfg = LocalConfiguration.current
        val screenWidthDp = cfg.screenWidthDp.dp
        val isLandscapePhone = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            cfg.screenHeightDp < 600 &&
            cfg.screenWidthDp >= 560
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            val isDesktopTwoPane = !isLandscapePhone && screenWidthDp >= 840.dp
            val isTabletRail = !isLandscapePhone && !isDesktopTwoPane && screenWidthDp >= 600.dp
            val hasMiniPlayer = activeTrack != null && !isDesktopTwoPane && !isLandscapePhone
            val navBarInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val density = LocalDensity.current
            // Video-matched Liquid Glass dock morph state:
            // Expanded (1f) = full mini-player stacked above full-width nav bar.
            // Collapsed (0f) = compact circular artwork puck with progress ring beside narrower nav bar.
            // Keep scroll-frame mutable fields in a plain holder (not Compose State) so scrolling triggers
            // zero root SpofyAppShell recompositions; only dockScrollProgress drives GPU graphicsLayer/layout.
            var settledDockExpanded by remember { mutableStateOf(true) }
            val dockScrollProgress = remember { mutableFloatStateOf(1f) }
            val dockCtrl = remember {
                object {
                    var isExpanded: Boolean = true
                    var collapseDelayJob: kotlinx.coroutines.Job? = null
                    var expandDelayJob: kotlinx.coroutines.Job? = null
                    var idleExpandJob: kotlinx.coroutines.Job? = null

                    fun cancelPending() {
                        collapseDelayJob?.cancel()
                        expandDelayJob?.cancel()
                        idleExpandJob?.cancel()
                    }

                    fun expandImmediately() {
                        cancelPending()
                        dockScrollProgress.floatValue = 1f
                        isExpanded = true
                    }

                    fun scheduleIdleExpand(active: Boolean) {
                        idleExpandJob?.cancel()
                        if (!active) return
                        idleExpandJob = scope.launch {
                            delay(2_000L)
                            while (homeListState.isScrollInProgress) {
                                delay(250L)
                            }
                            if (dockScrollProgress.floatValue < 0.99f || !isExpanded) {
                                collapseDelayJob?.cancel()
                                expandDelayJob?.cancel()
                                dockScrollProgress.floatValue = 1f
                                isExpanded = true
                            }
                        }
                    }
                }
            }
            val latestHasMiniPlayer by rememberUpdatedState(hasMiniPlayer)
            LaunchedEffect(selectedTabIndex, activeTrack?.id) {
                dockCtrl.expandImmediately()
                dockCtrl.scheduleIdleExpand(hasMiniPlayer)
            }
            LaunchedEffect(hasMiniPlayer) {
                if (!hasMiniPlayer) {
                    dockCtrl.cancelPending()
                    settledDockExpanded = true
                } else {
                    dockCtrl.scheduleIdleExpand(true)
                    // Wait until active Home scroll settles so contentPadding never re-measures mid-fling.
                    while (true) {
                        snapshotFlow { homeListState.isScrollInProgress }.first { !it }
                        delay(280L)
                        if (!homeListState.isScrollInProgress) {
                            settledDockExpanded = dockCtrl.isExpanded
                        }
                        snapshotFlow { homeListState.isScrollInProgress }.first { it }
                    }
                }
            }
            val bottomReserve = when {
                isLandscapePhone -> navBarInsetDp + 18.dp
                isDesktopTwoPane -> 24.dp
                isTabletRail -> navBarInsetDp + (if (hasMiniPlayer) 112.dp else 24.dp)
                hasMiniPlayer && settledDockExpanded -> navBarInsetDp + 168.dp
                else -> navBarInsetDp + 104.dp
            }
            LaunchedEffect(hasMiniPlayer, reduceMotion) {
                if (!hasMiniPlayer) {
                    dockCtrl.expandImmediately()
                    dockExpandAnim.snapTo(1f)
                    return@LaunchedEffect
                }
                snapshotFlow { dockScrollProgress.floatValue }
                    .collectLatest { target ->
                        if (reduceMotion) {
                            dockExpandAnim.snapTo(target)
                        } else {
                            // Smooth fluid follower spring: gentle deceleration, redirects mid-flight with zero stutter
                            dockExpandAnim.animateTo(
                                targetValue = target,
                                animationSpec = spring(
                                    dampingRatio = 0.90f,
                                    stiffness = 165f
                                )
                            )
                        }
                    }
            }
            val collapseDeadzonePx = with(density) { 48.dp.toPx() }
            val collapseSpanPx = with(density) { 210.dp.toPx() }
            val expandDeadzonePx = with(density) { 22.dp.toPx() }
            val expandSpanPx = with(density) { 120.dp.toPx() }
            val dockScrollConnection = remember(collapseDeadzonePx, collapseSpanPx, expandDeadzonePx, expandSpanPx) {
                object : NestedScrollConnection {
                    private var downAccum = 0f
                    private var upAccum = 0f
                    private var collapseArmed = false
                    private var lastScrollEventMs = 0L

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        val nowMs = android.os.SystemClock.uptimeMillis()
                        if (nowMs - lastScrollEventMs > 600L) {
                            downAccum = 0f
                            upAccum = 0f
                            collapseArmed = dockScrollProgress.floatValue < 0.99f
                        }
                        lastScrollEventMs = nowMs
                        // Reset idle timer without mutating Compose State so scrolling triggers zero shell recompositions.
                        dockCtrl.scheduleIdleExpand(latestHasMiniPlayer)

                        if (consumed.y < -1f) {
                            val dy = -consumed.y
                            downAccum += dy
                            upAccum = 0f
                            dockCtrl.expandDelayJob?.cancel()

                            if (downAccum >= collapseDeadzonePx) {
                                if (!collapseArmed) {
                                    if (dockCtrl.collapseDelayJob?.isActive != true) {
                                        // Scroll-adaptive grace pause: fast flicks wait ~95ms, calm scrolls ~185ms
                                        val graceMs = when {
                                            dy > 42f -> 95L
                                            dy > 20f -> 135L
                                            else -> 185L
                                        }
                                        dockCtrl.collapseDelayJob = scope.launch {
                                            delay(graceMs)
                                            collapseArmed = true
                                            val cur = dockScrollProgress.floatValue
                                            if (cur > 0.01f) {
                                                dockScrollProgress.floatValue = (cur - 0.14f).coerceAtLeast(0f)
                                                dockCtrl.isExpanded = dockScrollProgress.floatValue > 0.45f
                                            }
                                        }
                                    }
                                } else {
                                    val next = (dockScrollProgress.floatValue - dy / collapseSpanPx).coerceIn(0f, 1f)
                                    dockScrollProgress.floatValue = next
                                    if (next < 0.45f) dockCtrl.isExpanded = false
                                }
                            }
                        } else if (consumed.y > 1f) {
                            val dy = consumed.y
                            upAccum += dy
                            downAccum = 0f
                            collapseArmed = false
                            dockCtrl.collapseDelayJob?.cancel()

                            if (upAccum >= expandDeadzonePx) {
                                if (dockCtrl.expandDelayJob?.isActive != true && dockScrollProgress.floatValue < 0.99f) {
                                    dockCtrl.expandDelayJob = scope.launch {
                                        delay(45L)
                                        val next = (dockScrollProgress.floatValue + (dy / expandSpanPx).coerceAtLeast(0.22f)).coerceIn(0f, 1f)
                                        dockScrollProgress.floatValue = next
                                        if (next > 0.5f) dockCtrl.isExpanded = true
                                    }
                                } else if (dockScrollProgress.floatValue < 1f) {
                                    val next = (dockScrollProgress.floatValue + dy / expandSpanPx).coerceIn(0f, 1f)
                                    dockScrollProgress.floatValue = next
                                    if (next > 0.5f) dockCtrl.isExpanded = true
                                }
                            }
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        val cur = dockScrollProgress.floatValue
                        if (cur in 0.02f..0.98f) {
                            dockCtrl.collapseDelayJob?.cancel()
                            dockCtrl.expandDelayJob?.cancel()
                            val target = when {
                                consumed.y < -900f -> 0f
                                consumed.y > 600f -> 1f
                                cur < 0.58f -> 0f
                                else -> 1f
                            }
                            dockScrollProgress.floatValue = target
                            dockCtrl.isExpanded = target >= 0.5f
                            collapseArmed = target < 0.5f
                        } else if (cur > 0.98f && downAccum >= collapseDeadzonePx && consumed.y < -450f) {
                            // Keep a quick intentional flick graceful: short delay before smoothly gliding into puck.
                            dockCtrl.expandDelayJob?.cancel()
                            if (dockCtrl.collapseDelayJob?.isActive != true) {
                                dockCtrl.collapseDelayJob = scope.launch {
                                    delay(115L)
                                    collapseArmed = true
                                    dockScrollProgress.floatValue = 0f
                                    dockCtrl.isExpanded = false
                                }
                            }
                        } else if (cur < 0.02f && upAccum >= expandDeadzonePx && consumed.y > 300f) {
                            dockCtrl.collapseDelayJob?.cancel()
                            dockCtrl.expandDelayJob?.cancel()
                            dockScrollProgress.floatValue = 1f
                            dockCtrl.isExpanded = true
                            collapseArmed = false
                        } else {
                            dockCtrl.collapseDelayJob?.cancel()
                            dockCtrl.expandDelayJob?.cancel()
                            dockCtrl.isExpanded = cur >= 0.5f
                            collapseArmed = cur < 0.5f
                        }
                        downAccum = 0f
                        upAccum = 0f
                        dockCtrl.scheduleIdleExpand(latestHasMiniPlayer)
                        return Velocity.Zero
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isLandscapePhone) {
                    SpofyLandscapeSidebar(
                        selectedTab = selectedTab,
                        activeTrack = activeTrack,
                        playbackState = playbackState,
                        positionMsFlow = viewModel.playbackPositionMs,
                        isSaved = activeTrack?.id in savedTrackIds,
                        reduceMotion = reduceMotion,
                        onSelectTab = { selectedTabIndex = it.ordinal },
                        onCreatePlaylist = {
                            createPlaylistInitialMixed = false
                            showCreatePlaylistOverlay = true
                        },
                        onOpenSettings = { showFullSettingsOverlay = true },
                        onOpenNowPlaying = { showNowPlayingSheet = true },
                        onToggleSave = {
                            activeTrack?.let { tr ->
                                saveSheetTitle = "Tersimpan di"
                                saveToPlaylistTargetTrack = tr
                            }
                        },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSkipPrev = viewModel::skipPrevious,
                        onSkipNext = viewModel::skipNext
                    )
                } else if (isTabletRail || isDesktopTwoPane) {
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
                        .then(
                            if (isLandscapePhone) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
                            } else {
                                Modifier
                            }
                        )
                        .nestedScroll(dockScrollConnection)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .hazeSource(state = dockHazeState)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars))

                        // Keep visited root tabs composed so tab switches never tear down & rebuild LazyColumns or double-blur Haze.
                        val visitedTabs = remember { androidx.compose.runtime.mutableStateMapOf(0 to true) }
                        LaunchedEffect(selectedTabIndex) {
                            visitedTabs[selectedTabIndex] = true
                        }
                        // Pause equalizer animations only on hidden root tabs so overlays keep animating normally.
                        CompositionLocalProvider(
                            LocalIsOverlayCoveringMainContent provides hasFullOverlay
                        ) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            SpofyTab.entries.forEach { tab ->
                                val tabIdx = tab.ordinal
                                if (visitedTabs[tabIdx] != true) return@forEach
                                val isSelectedTab = tabIdx == selectedTabIndex
                                val tabAlpha by animateFloatAsState(
                                    targetValue = if (isSelectedTab) 1f else 0f,
                                    animationSpec = if (reduceMotion) tween(1) else tween(90, easing = FastOutSlowInEasing),
                                    label = "TabAlpha_$tabIdx"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .layout { measurable, constraints ->
                                            if (!isSelectedTab && tabAlpha <= 0.01f) {
                                                // Keep composition alive in memory with zero draw, zero Haze capture, zero hit-testing.
                                                layout(constraints.maxWidth, constraints.maxHeight) {}
                                            } else {
                                                val placeable = measurable.measure(constraints)
                                                layout(placeable.width, placeable.height) {
                                                    placeable.place(0, 0)
                                                }
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = tabAlpha
                                        }
                                ) {
                                saveableStateHolder.SaveableStateProvider(tab.name) {
                                    when (tab) {
                                    SpofyTab.HOME -> HomeScreen(
                                        homeState = homeState,
                                        chartRegion = prefs.chartRegion,
                                        activeTrackId = activeTrack?.id,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        profileName = prefs.profileName,
                                        profileAvatarAccent = prefs.profileAvatarAccent,
                                        profileAvatarPath = prefs.profileAvatarPath,
                                        playlists = playlists,
                                        playlistTracksMap = allPlaylistTracksMap,
                                        recentHistory = recentHistory,
                                        favoriteTracks = favoriteTracks,
                                        favoriteTrackIds = savedTrackIds,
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
                                            val match = (homeState.tracks + localTracks + mixExports + favoriteTracks).firstOrNull { it.id == row.trackId }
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
                                        onToggleFavoriteTrack = {
                                            saveSheetTitle = "Tersimpan di"
                                            saveToPlaylistTargetTrack = it
                                        },
                                        onOpenAlbum = viewModel::openAlbumDetail,
                                        onOpenLikedAlbum = viewModel::openAlbumFromTrack,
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
                                        onOpenArtist = viewModel::openArtistByName,
                                        onOpenTopChart = { _, query, _ ->
                                            viewModel.openTop50Chart(query)
                                        }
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
                                        profileAvatarPath = prefs.profileAvatarPath,
                                        categoryHubState = categoryHubState,
                                        isTabActive = selectedTab == SpofyTab.SEARCH && !hasFullOverlay,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onOpenCategoryHub = viewModel::openSearchCategoryHub,
                                        onCloseCategoryHub = viewModel::closeSearchCategoryHub,
                                        onClearAllRecents = viewModel::clearAllRecentSearches,
                                        onQueryChange = viewModel::updateSearchQuery,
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
                                        onSetFavoriteTracks = viewModel::setFavoritesBatch,
                                        savedAlbums = prefs.savedAlbums,
                                        onToggleSaveAlbum = viewModel::toggleSaveAlbum,
                                        savedTrackIds = savedTrackIds,
                                        browseArtworks = browseArtworks,
                                        onOpenSaveToPlaylist = {
                                            saveSheetTitle = "Tersimpan di"
                                            saveToPlaylistTargetTrack = it
                                        },
                                        onOpenSaveToPlaylistRecent = { entry ->
                                            viewModel.resolveRecentTrack(entry) {
                                                saveSheetTitle = "Tersimpan di"
                                                saveToPlaylistTargetTrack = it
                                            }
                                        },
                                        onToggleFavoriteRecent = viewModel::toggleFavoriteRecentEntry,
                                        hostDetailSheetExternally = true
                                    )

                                    SpofyTab.LIBRARY -> LibraryScreen(
                                        playlists = playlists,
                                        selectedPlaylistId = selectedPlaylistId,
                                        selectedPlaylistTracks = selectedPlaylistTracks,
                                        playlistTracksMap = allPlaylistTracksMap,
                                        favoriteTracks = favoriteTracks,
                                        savedAlbums = prefs.savedAlbums,
                                        followedArtists = prefs.followedArtists,
                                        offlineAssets = offlineAssets,
                                        offlineTrackOrder = prefs.offlineTrackOrder,
                                        localTracks = localTracks,
                                        mixExports = mixExports,
                                        cacheQuotaBytes = prefs.cacheQuotaBytes,
                                        localScanRunning = localScanRunning,
                                        activeTrackId = activeTrack?.id,
                                        reduceMotion = reduceMotion,
                                        bottomReserve = bottomReserve,
                                        profileName = prefs.profileName,
                                        profileAvatarAccent = prefs.profileAvatarAccent,
                                        profileAvatarPath = prefs.profileAvatarPath,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onOpenCreatePlaylistOverlay = { mixed ->
                                            createPlaylistInitialMixed = mixed
                                            showCreatePlaylistOverlay = true
                                        },
                                        onOpenAddArtistOverlay = { showAddArtistOverlay = true },
                                        onOpenAlbum = viewModel::openAlbumDetail,
                                        onRemoveSavedAlbum = viewModel::removeSavedAlbum,
                                        onUnfollowArtist = { artistName ->
                                            viewModel.saveFollowedArtists(
                                                prefs.followedArtists.filterNot {
                                                    it.name.equals(artistName, ignoreCase = true)
                                                }
                                            )
                                        },
                                        onCreatePlaylist = viewModel::createPlaylist,
                                        onRenamePlaylist = viewModel::renamePlaylist,
                                        onSelectPlaylist = viewModel::selectPlaylist,
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onMovePlaylistTrack = viewModel::movePlaylistEntry,
                                        onRemovePlaylistTrack = viewModel::removePlaylistEntry,
                                        onDownloadTracksOffline = viewModel::pinTracksOffline,
                                        onDeleteOfflineAsset = { id ->
                                            val title = offlineAssets.firstOrNull { it.asset.trackId == id }?.title
                                            viewModel.unpinOrDeleteOffline(id, title)
                                        },
                                        onToggleOfflinePin = viewModel::toggleOfflinePin,
                                        onMoveOfflineOrder = viewModel::saveOfflineTrackOrder,
                                        onPlayOfflineTrack = viewModel::playOfflineTrack,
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
                                        },
                                        isTabActive = selectedTab == SpofyTab.LIBRARY && !hasFullOverlay
                                    )
                                }
                                }
                                }
                            }
                        }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedTab == SpofyTab.HOME && top50State != null,
                        enter = if (reduceMotion) {
                            fadeIn(tween(1))
                        } else {
                            slideInHorizontally(
                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                initialOffsetX = { it / 2 }
                            ) + fadeIn(tween(160))
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(1))
                        } else {
                            slideOutHorizontally(
                                animationSpec = tween(180),
                                targetOffsetX = { it / 2 }
                            ) + fadeOut(tween(120))
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val activeTop50 = top50State
                        if (activeTop50 != null) {
                            BackHandler(enabled = true) {
                                viewModel.closeTop50Chart()
                            }
                            Top50ChartOverlay(
                                state = activeTop50,
                                activeTrackId = activeTrack?.id,
                                bottomReserve = bottomReserve,
                                onBack = viewModel::closeTop50Chart,
                                onPlayTrack = { tr, list -> viewModel.playTrack(tr, list) },
                                onShufflePlay = { list ->
                                    val shuffled = list.shuffled()
                                    shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled) }
                                },
                                onOpenTrackActions = {
                                    actionPlaylistContext = null
                                    actionTargetTrack = it
                                },
                                onDownloadOffline = viewModel::pinTracksOffline,
                                onSaveChartAsPlaylist = viewModel::saveTracksAsNewPlaylist
                            )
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
                            val selectedPlaylistTransitions by viewModel.selectedPlaylistTransitions.collectAsStateWithLifecycle()
                            val activeMixPlaylistIdOverlay by viewModel.activePlaylistAutomixId.collectAsStateWithLifecycle()
                            val studioSearchResults by viewModel.studioSearchResults.collectAsStateWithLifecycle()
                            val studioSearchLoading by viewModel.studioSearchLoading.collectAsStateWithLifecycle()
                            val playlistRecommendations by viewModel.playlistRecommendations.collectAsStateWithLifecycle()
                            val playlistRecommendationsLoading by viewModel.playlistRecommendationsLoading.collectAsStateWithLifecycle()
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
                                isMixContextActive = activeMixPlaylistIdOverlay == renderPlaylistId,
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
                                onEnsurePlaylistMixActive = viewModel::ensurePlaylistMixActive,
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
                                onPlayTrack = { tr, q, mixPlId, blendSec, fromPlId ->
                                    viewModel.playTrack(
                                        track = tr,
                                        queueContext = q,
                                        fromMixedPlaylistId = mixPlId,
                                        mixedBlendSec = blendSec,
                                        fromPlaylistId = fromPlId
                                    )
                                },
                                onTogglePlayPause = viewModel::togglePlayPause,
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
                            val studioSearchResults by viewModel.studioSearchResults.collectAsStateWithLifecycle()
                            val studioSearchLoading by viewModel.studioSearchLoading.collectAsStateWithLifecycle()
                            val playlistRecommendations by viewModel.playlistRecommendations.collectAsStateWithLifecycle()
                            val playlistRecommendationsLoading by viewModel.playlistRecommendationsLoading.collectAsStateWithLifecycle()
                            FavoritesDetailOverlay(
                                favoriteTracks = favoriteTracks,
                                playlists = playlists,
                                availableAddTracks = availableStudioTracks,
                                onlineAddResults = studioSearchResults,
                                onlineAddLoading = studioSearchLoading,
                                recommendedTracks = playlistRecommendations,
                                recommendedLoading = playlistRecommendationsLoading,
                                activeTrackId = activeTrack?.id,
                                reduceMotion = reduceMotion,
                                bottomReserve = bottomReserve,
                                onClose = { showFavoritesView = false },
                                onSearchOnlineForAdd = viewModel::searchTracksForStudio,
                                onClearOnlineSearch = viewModel::clearStudioSearch,
                                onLoadRecommendations = { forceRefresh ->
                                    viewModel.loadPlaylistRecommendations(
                                        playlistId = com.spofy.app.ui.SpofyViewModel.FAVORITES_RECOMMENDATION_KEY,
                                        currentTracks = favoriteTracks,
                                        refresh = forceRefresh
                                    )
                                },
                                onAddTrackToFavorites = viewModel::addTrackToFavorites,
                                onCommitFavoriteEdits = viewModel::commitFavoriteEdits,
                                onAddTracksToPlaylist = viewModel::addTracksToPlaylistBatch,
                                onAddToQueueBatch = viewModel::addToQueueBatch,
                                onRemoveFavoritesBatch = { tracks -> viewModel.setFavoritesBatch(tracks, liked = false) },
                                onEditingOrSelectingChanged = { isEditingFavoritesOverlay = it },
                                onDownloadTracksOffline = viewModel::pinTracksOffline,
                                onPlayTrack = viewModel::playTrack,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onOpenTrackActions = {
                                    actionPlaylistContext = null
                                    actionTargetTrack = it
                                },
                                onOpenArtist = viewModel::openArtistByName
                            )
                        }
                    }
                    }

                    val overlayCoversDockNow = showNowPlayingSheet ||
                        showProfileOverlay ||
                        showStatsOverlay ||
                        showRecentsOverlay ||
                        showFullSettingsOverlay ||
                        showCreatePlaylistOverlay ||
                        showAddArtistOverlay ||
                        isEditingPlaylistOverlay ||
                        isEditingFavoritesOverlay ||
                        activeTransitionCtx != null ||
                        searchState.detailTitle != null
                    if (!isDesktopTwoPane && !isLandscapePhone && !overlayCoversDockNow) {
                        val dockTickersActive = !overlayCoversDockNow && top50State == null && categoryHubState == null
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .onSizeChanged { dockHeightPx = it.height }
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp)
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
                                        tickersActive = dockTickersActive,
                                        hazeState = dockHazeState,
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
                                    navbarStyle = prefs.navbarStyle,
                                    reduceMotion = reduceMotion,
                                    tickersActive = dockTickersActive,
                                    expandProgressState = dockExpandAnim.asState(),
                                    artworkRotationState = dockArtworkRotationState,
                                    hazeState = dockHazeState,
                                    onSelectTab = {
                                        dockCtrl.expandImmediately()
                                        dockCtrl.scheduleIdleExpand(hasMiniPlayer)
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
                    LaunchedEffect(activeTrack?.id) {
                        activeTrack?.let { viewModel.loadActiveArtistAbout(it) }
                    }
                    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
                    val sleepTimerEndOfTrack by viewModel.sleepTimerEndOfTrack.collectAsStateWithLifecycle()
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(colors.divider)
                    )
                    val activeMixPlaylistId by viewModel.activePlaylistAutomixId.collectAsStateWithLifecycle()
                    val isEngineMixing by viewModel.isMixing.collectAsStateWithLifecycle()
                    val mixArtworkState by viewModel.mixArtworkState.collectAsStateWithLifecycle()
                    val lastNavDirection by viewModel.lastNavDirection.collectAsStateWithLifecycle()
                    val activeMixBlendSec = remember(activeMixPlaylistId, playlists) {
                        if (activeMixPlaylistId == null) 0
                        else playlists.firstOrNull { it.id == activeMixPlaylistId }?.blendDurationSec?.coerceIn(4, 24) ?: 10
                    }
                    val nextUpTrack = remember(queue, activeTrack?.id, playbackState.playbackMode, activePlaylistContextId, prefs.playlistAutoplayEnabled) {
                        val cur = activeTrack ?: return@remember null
                        PlaylistPlaybackHelper.resolveNextTrack(
                            queue = queue,
                            curTrackId = cur.id,
                            mode = playbackState.playbackMode,
                            playlistId = activePlaylistContextId,
                            playlistAutoplayEnabled = prefs.playlistAutoplayEnabled
                        )?.takeIf { it.id != cur.id }
                    }
                    NowPlayingPane(
                        track = activeTrack,
                        playbackState = playbackState,
                        lyricsState = lyricsState,
                        bluetoothOffsetMs = bluetoothOffsetMs,
                        queue = queue,
                        autoQueueLoading = autoQueueLoading,
                        nextTrack = nextUpTrack,
                        mixBlendDurationSec = activeMixBlendSec,
                        isMixing = isEngineMixing,
                        mixArtworkState = mixArtworkState,
                        isPlaylistMixMode = activeMixPlaylistId != null,
                        isPlaylistContext = activePlaylistContextId != null,
                        playlistAutoplayEnabled = prefs.playlistAutoplayEnabled,
                        onTogglePlaylistAutoplay = viewModel::setPlaylistAutoplay,
                        navDirection = lastNavDirection,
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
                        isOfflineCached = activeTrack?.id in cachedOfflineTrackIds,
                        onRemoveOffline = { tr -> viewModel.unpinOrDeleteOffline(tr.id, tr.title) },
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        onAdjustLyricOffset = viewModel::adjustTrackLyricOffset,
                        onToggleTranslateLyrics = viewModel::toggleLyricsTranslation,
                        onPlayQueueTrack = {
                            viewModel.playTrack(
                                it,
                                queue,
                                fromMixedPlaylistId = viewModel.activePlaylistAutomixId.value,
                                fromPlaylistId = viewModel.activePlaylistContextId.value
                            )
                        },
                        onMoveQueueItem = viewModel::moveQueueItem,
                        onMoveQueueItemById = viewModel::moveQueueItemById,
                        onRemoveQueueItem = viewModel::removeFromQueue,
                        playlists = playlists,
                        isFavorite = activeTrack?.id in favoriteTrackIds,
                        isSaved = activeTrack?.id in savedTrackIds,
                        savedTrackIds = savedTrackIds,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onOpenSaveToPlaylist = {
                            saveSheetTitle = "Simpan di"
                            saveToPlaylistTargetTrack = it
                        },
                        onAddToPlaylist = viewModel::addTrackToPlaylist,
                        onCreatePlaylistAndAdd = viewModel::createPlaylistAndAddTrack,
                        onOpenArtist = viewModel::openArtistByName,
                        artistAbout = activeArtistAbout,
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

    var keepNowPlayingMounted by remember { mutableStateOf(showNowPlayingSheet) }
    LaunchedEffect(showNowPlayingSheet, activeTrack?.id) {
        if (showNowPlayingSheet) {
            keepNowPlayingMounted = true
            activeTrack?.let { viewModel.loadActiveArtistAbout(it) }
        }
    }

    if (showNowPlayingSheet || keepNowPlayingMounted) {
        val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
        val sleepTimerEndOfTrack by viewModel.sleepTimerEndOfTrack.collectAsStateWithLifecycle()
        val activeMixPlaylistIdSheet by viewModel.activePlaylistAutomixId.collectAsStateWithLifecycle()
        val isEngineMixingSheet by viewModel.isMixing.collectAsStateWithLifecycle()
        val mixArtworkStateSheet by viewModel.mixArtworkState.collectAsStateWithLifecycle()
        val lastNavDirectionSheet by viewModel.lastNavDirection.collectAsStateWithLifecycle()
        val activeMixBlendSecSheet = remember(activeMixPlaylistIdSheet, playlists) {
            if (activeMixPlaylistIdSheet == null) 0
            else playlists.firstOrNull { it.id == activeMixPlaylistIdSheet }?.blendDurationSec?.coerceIn(4, 24) ?: 10
        }
        val nextUpTrackSheet = remember(queue, activeTrack?.id, playbackState.playbackMode, activePlaylistContextId, prefs.playlistAutoplayEnabled) {
            val cur = activeTrack ?: return@remember null
            PlaylistPlaybackHelper.resolveNextTrack(
                queue = queue,
                curTrackId = cur.id,
                mode = playbackState.playbackMode,
                playlistId = activePlaylistContextId,
                playlistAutoplayEnabled = prefs.playlistAutoplayEnabled
            )?.takeIf { it.id != cur.id }
        }
        NowPlayingPane(
            track = activeTrack,
            playbackState = playbackState,
            lyricsState = lyricsState,
            bluetoothOffsetMs = bluetoothOffsetMs,
            queue = queue,
            autoQueueLoading = autoQueueLoading,
            nextTrack = nextUpTrackSheet,
            mixBlendDurationSec = activeMixBlendSecSheet,
            isMixing = isEngineMixingSheet,
            mixArtworkState = mixArtworkStateSheet,
            isPlaylistMixMode = activeMixPlaylistIdSheet != null,
            isPlaylistContext = activePlaylistContextId != null,
            playlistAutoplayEnabled = prefs.playlistAutoplayEnabled,
            onTogglePlaylistAutoplay = viewModel::setPlaylistAutoplay,
            navDirection = lastNavDirectionSheet,
            reduceMotion = reduceMotion,
            showDismissHandle = true,
            onDismiss = { showNowPlayingSheet = false },
            onExitComplete = {
                if (!showNowPlayingSheet) {
                    keepNowPlayingMounted = false
                }
            },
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
            isOfflineCached = activeTrack?.id in cachedOfflineTrackIds,
            onRemoveOffline = { tr -> viewModel.unpinOrDeleteOffline(tr.id, tr.title) },
            onOpenDiagnostics = {
                showNowPlayingSheet = false
                showDiagnosticsSheet = true
            },
            onAdjustLyricOffset = viewModel::adjustTrackLyricOffset,
            onToggleTranslateLyrics = viewModel::toggleLyricsTranslation,
            onPlayQueueTrack = {
                viewModel.playTrack(
                    it,
                    queue,
                    fromMixedPlaylistId = viewModel.activePlaylistAutomixId.value,
                    fromPlaylistId = viewModel.activePlaylistContextId.value
                )
            },
            onMoveQueueItem = viewModel::moveQueueItem,
            onMoveQueueItemById = viewModel::moveQueueItemById,
            onRemoveQueueItem = viewModel::removeFromQueue,
            playlists = playlists,
            isFavorite = activeTrack?.id in favoriteTrackIds,
            isSaved = activeTrack?.id in savedTrackIds,
            savedTrackIds = savedTrackIds,
            onToggleFavorite = viewModel::toggleFavorite,
            onOpenSaveToPlaylist = {
                saveSheetTitle = "Simpan di"
                saveToPlaylistTargetTrack = it
            },
            onAddToPlaylist = viewModel::addTrackToPlaylist,
            onCreatePlaylistAndAdd = viewModel::createPlaylistAndAddTrack,
            onOpenArtist = { artist ->
                viewModel.openArtistByName(artist)
            },
            artistAbout = activeArtistAbout,
            positionMsFlow = viewModel.playbackPositionMs,
            isVisible = showNowPlayingSheet,
            modifier = Modifier.fillMaxSize()
        )
    }

    if (showDiagnosticsSheet) {
        val signalPath by viewModel.signalPath.collectAsStateWithLifecycle()
        val outputRoute by viewModel.outputRoute.collectAsStateWithLifecycle()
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
                onApplyPreset = viewModel::setEqPresetBands,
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
                isOfflineCached = target.id in cachedOfflineTrackIds,
                onRemoveOffline = { viewModel.unpinOrDeleteOffline(target.id, target.title) },
                onOpenSaveToPlaylist = {
                    saveSheetTitle = "Simpan di"
                    saveToPlaylistTargetTrack = target
                },
                onLoadToDeckA = null,
                onLoadToDeckB = null,
                isFavorite = target.id in favoriteTrackIds,
                onToggleFavorite = { viewModel.toggleFavorite(target) },
                onOpenArtist = { viewModel.openArtistForTrack(target) },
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

    // Spotify-exact "Tersimpan di" sheet triggered by (+) / green check on songs
    saveToPlaylistTargetTrack?.let { target ->
        val saveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isLiked = target.id in favoriteTrackIds
        val isDarkSheet = colors.background.luminance() < 0.5f
        ModalBottomSheet(
            onDismissRequest = { saveToPlaylistTargetTrack = null },
            sheetState = saveSheetState,
            containerColor = if (isDarkSheet) Color(0xFF1F1F1F) else colors.surface,
            scrimColor = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = saveSheetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Playlist baru",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.accentPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                newPlaylistDraftName = ""
                                showNewPlaylistDialog = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.48f).dp.coerceIn(140.dp, 360.dp)),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "save-liked-row", contentType = "liked_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.toggleFavorite(target) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LikedGradientSquareBadge(size = 48.dp, cornerRadius = 6.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lagu yang Disukai",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                contentDescription = if (isLiked) "Hapus dari Lagu yang Disukai" else "Tambahkan ke Lagu yang Disukai",
                                tint = if (isLiked) colors.accentPrimary else colors.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    items(
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist_pick_row" }
                    ) { pl ->
                        val plRows = allPlaylistTracksMap[pl.id].orEmpty()
                        val existingRow = plRows.firstOrNull { it.track.id == target.id }
                        val inPlaylist = existingRow != null
                        val arts = remember(plRows) { plRows.asSequence().mapNotNull { it.track.artworkUri }.filter { it.isNotBlank() }.distinct().take(4).toList() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (existingRow != null) {
                                        viewModel.removePlaylistEntry(existingRow.entryId, target.title, pl.name, playlistId = pl.id)
                                    } else {
                                        viewModel.addTrackToPlaylist(pl.id, target)
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PlaylistCollageArtwork(artworkUris = arts, size = 48.dp, cornerRadius = 6.dp, isMixed = pl.automixEnabled)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${plRows.size} lagu",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (inPlaylist) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                contentDescription = if (inPlaylist) "Hapus dari ${pl.name}" else "Tambahkan ke ${pl.name}",
                                tint = if (inPlaylist) colors.accentPrimary else colors.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewPlaylistDialog) {
        val targetForNewPl = saveToPlaylistTargetTrack
        val canCreate = newPlaylistDraftName.trim().isNotEmpty()
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            containerColor = colors.surface,
            title = { Text("Playlist baru", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpofyInputField(
                        value = newPlaylistDraftName,
                        onValueChange = { newPlaylistDraftName = it.trimStart().take(80) },
                        placeholder = "Nama playlist baru..."
                    )
                    Text(
                        text = "${newPlaylistDraftName.length}/80",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canCreate,
                    onClick = {
                        val trimmed = newPlaylistDraftName.trim()
                        if (trimmed.isNotEmpty() && targetForNewPl != null) {
                            viewModel.createPlaylistAndAddTrack(trimmed, targetForNewPl)
                        }
                        showNewPlaylistDialog = false
                    }
                ) {
                    Text(
                        text = "Buat",
                        color = if (canCreate) colors.accentPrimary else colors.textSecondary.copy(alpha = 0.45f),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) {
                    Text("Batal", color = colors.textSecondary)
                }
            }
        )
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
        val topArtists by viewModel.topArtists.collectAsStateWithLifecycle()
        ProfileOverlayScreen(
            prefs = prefs,
            playlists = playlists,
            playlistTracksMap = allPlaylistTracksMap,
            topArtists = topArtists,
            favoriteCount = favoriteTracks.size,
            onBack = { showProfileOverlay = false },
            onSaveProfile = viewModel::updateProfile,
            onPickAvatar = viewModel::updateProfileAvatar,
            onRemoveAvatar = viewModel::clearProfileAvatar,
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
        val statsRangeDays by viewModel.statsRangeDays.collectAsStateWithLifecycle()
        val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
        val statsTopTracks by viewModel.statsTopTracks.collectAsStateWithLifecycle()
        val topArtists by viewModel.topArtists.collectAsStateWithLifecycle()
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
                val match = (homeState.tracks + localTracks + mixExports + favoriteTracks).firstOrNull { it.id == row.trackId }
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
        visible = showCreatePlaylistOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.96f),
        exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f),
        modifier = Modifier.fillMaxSize()
    ) {
        CreatePlaylistNameOverlay(
            defaultNumber = playlists.size + 1,
            reduceMotion = reduceMotion,
            initialIsMixed = createPlaylistInitialMixed,
            onDismiss = { showCreatePlaylistOverlay = false },
            onCreate = { name, isMixed ->
                viewModel.createPlaylist(name, isMixed)
                showCreatePlaylistOverlay = false
            }
        )
    }

    AnimatedVisibility(
        visible = showAddArtistOverlay,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            initialOffsetY = { (it * 0.25f).toInt() }
        ) + fadeIn(tween(180)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(
            animationSpec = tween(160),
            targetOffsetY = { (it * 0.25f).toInt() }
        ) + fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        val artistPickerResults by viewModel.artistPickerResults.collectAsStateWithLifecycle()
        val artistPickerLoading by viewModel.artistPickerLoading.collectAsStateWithLifecycle()
        val artistPickerError by viewModel.artistPickerError.collectAsStateWithLifecycle()
        AddArtistPickerOverlay(
            existingFollowed = prefs.followedArtists,
            candidates = artistPickerResults,
            isLoading = artistPickerLoading,
            errorMessage = artistPickerError,
            reduceMotion = reduceMotion,
            onSearchQueryChange = viewModel::searchArtistsForPicker,
            onRetry = viewModel::searchArtistsForPicker,
            onSave = { selected ->
                viewModel.saveFollowedArtists(selected)
                showAddArtistOverlay = false
            },
            onDismiss = { showAddArtistOverlay = false }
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
            onTogglePlaylistAutoplay = viewModel::setPlaylistAutoplay,
            onSetCacheQuota = viewModel::setCacheQuota,
            onClearUnpinnedCache = viewModel::clearUnpinnedCache,
            onResetBtOffsets = viewModel::resetBluetoothOffsets,
            onSetChartRegion = viewModel::setChartRegion
        )
    }

    // Step 4 Overlay: Playlist Transition Editor reusing StudioScreen with smooth modal slide-up transition
    var lastTransitionCtx by remember { mutableStateOf(activeTransitionCtx) }
    LaunchedEffect(activeTransitionCtx) {
        if (activeTransitionCtx != null) {
            lastTransitionCtx = activeTransitionCtx
        }
    }
    AnimatedVisibility(
        visible = activeTransitionCtx != null,
        enter = if (reduceMotion) {
            fadeIn(tween(1))
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f),
                initialOffsetY = { (it * 0.28f).toInt() }
            ) + fadeIn(tween(200, easing = FastOutSlowInEasing))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(1))
        } else {
            slideOutVertically(
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                targetOffsetY = { (it * 0.28f).toInt() }
            ) + fadeOut(tween(150))
        },
        modifier = Modifier.fillMaxSize()
    ) {
        val displayTransitionCtx = activeTransitionCtx ?: lastTransitionCtx
        if (displayTransitionCtx != null) {
            val studioState by viewModel.studioState.collectAsStateWithLifecycle()
            BackHandler(enabled = activeTransitionCtx != null) { viewModel.cancelPlaylistTransitionEdit() }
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
                    onLoadDeck = null,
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
                    onTogglePlay = viewModel::toggleStudioPreviewPlayback,
                    onExportMix = { _, _, _ -> },
                    playheadStateFlow = viewModel.studioPlayheadState,
                    playlistTransitionContext = displayTransitionCtx,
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
        val detailBottomReserve = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp
        SearchDetailModalSheet(
            state = displayState,
            activeTrackId = activeTrack?.id,
            favoriteTrackIds = favoriteTrackIds,
            savedTrackIds = savedTrackIds,
            reduceMotion = reduceMotion,
            bottomReserve = detailBottomReserve,
            onCloseDetail = viewModel::closeSearchDetail,
            onPlayTrack = viewModel::playTrack,
            onOpenTrackActions = {
                actionPlaylistContext = null
                actionTargetTrack = it
            },
            onToggleFavoriteTrack = viewModel::toggleFavorite,
            onSetFavoriteTracks = viewModel::setFavoritesBatch,
            savedAlbums = prefs.savedAlbums,
            onToggleSaveAlbum = viewModel::toggleSaveAlbum,
            onOpenSaveToPlaylist = {
                saveSheetTitle = "Tersimpan di"
                saveToPlaylistTargetTrack = it
            },
            onOpenAlbum = viewModel::openAlbumDetail,
            onOpenArtistByName = viewModel::openArtistByName,
            onDownloadTracksOffline = viewModel::pinTracksOffline
        )
    }

    val bannerCfg = androidx.compose.ui.platform.LocalConfiguration.current
    val screenWidthDp = bannerCfg.screenWidthDp
    val isBannerLandscapePhone = bannerCfg.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        bannerCfg.screenHeightDp < 600 &&
        screenWidthDp >= 560
    val isBannerDesktop = !isBannerLandscapePhone && screenWidthDp >= 840
    val isBannerTabletRail = !isBannerLandscapePhone && screenWidthDp in 600..839
    val overlayCoversBottomDock = showNowPlayingSheet ||
        showProfileOverlay ||
        showStatsOverlay ||
        showRecentsOverlay ||
        showFullSettingsOverlay ||
        showCreatePlaylistOverlay ||
        showAddArtistOverlay ||
        isEditingPlaylistOverlay ||
        isEditingFavoritesOverlay ||
        activeTransitionCtx != null ||
        searchState.detailTitle != null
    val bannerDensity = LocalDensity.current
    val navInsetBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val measuredDockHeightDp = with(bannerDensity) { dockHeightPx.toDp() }
    val bannerBottomPadding = when {
        overlayCoversBottomDock -> 18.dp
        isBannerLandscapePhone -> 14.dp
        isBannerDesktop -> 18.dp
        isBannerTabletRail -> if (activeTrack != null) {
            (measuredDockHeightDp - navInsetBottomDp + 8.dp).coerceIn(76.dp, 120.dp)
        } else 18.dp
        activeTrack != null -> 80.dp
        else -> 80.dp
    }
    val bannerStartPadding = if (isBannerLandscapePhone && !overlayCoversBottomDock) 234.dp else 14.dp
    val bannerHazeState = if (!overlayCoversBottomDock && !isBannerDesktop && !isBannerLandscapePhone) dockHazeState else null
    val followMorphDock = !overlayCoversBottomDock && !isBannerLandscapePhone && !isBannerDesktop && !isBannerTabletRail && activeTrack != null
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = statusBanner != null,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .graphicsLayer {
                    // Read dockExpandAnim strictly in draw/layer phase so SpofyAppShell never recomposes per morph frame!
                    translationY = if (followMorphDock) {
                        val liftP = (dockExpandAnim.value.coerceIn(0f, 1f) / 0.45f).coerceIn(0f, 1f)
                        -(72f * liftP).dp.toPx()
                    } else 0f
                }
                .padding(start = bannerStartPadding, end = 14.dp, bottom = bannerBottomPadding)
        ) {
            statusBanner?.let { msg ->
                StatusBannerPill(
                    message = msg,
                    hazeState = bannerHazeState,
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
    profileAvatarPath: String? = null,
    navbarStyle: Int = UserPreferences.NAVBAR_STYLE_CLASSIC,
    onSelectNavbarStyle: (Int) -> Unit = {},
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
            ProfileAvatarImageOrLogo(
                avatarPath = profileAvatarPath,
                size = 48.dp,
                modifier = Modifier.graphicsLayer {
                    val p = (drawerProgress.value / 0.55f).coerceIn(0f, 1f)
                    val s = 0.88f + 0.12f * p
                    scaleX = s
                    scaleY = s
                }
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

        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.divider,
            modifier = Modifier
                .padding(vertical = 10.dp)
                .graphicsLayer {
                    alpha = (drawerProgress.value / 0.45f).coerceIn(0f, 1f)
                }
        )

        Text(
            text = "Gaya Navigasi",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary,
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .graphicsLayer {
                    alpha = (drawerProgress.value / 0.55f).coerceIn(0f, 1f)
                }
        )

        Column(modifier = Modifier.selectableGroup()) {
            DrawerNavbarRadioRow(
                orderIndex = 3,
                progress = drawerProgress.asState(),
                reduceMotion = reduceMotion,
                title = "Klasik (Piringan)",
                subtitle = "Navbar geser dan piringan album berputar",
                selected = navbarStyle == UserPreferences.NAVBAR_STYLE_CLASSIC,
                onClick = { onSelectNavbarStyle(UserPreferences.NAVBAR_STYLE_CLASSIC) }
            )
            DrawerNavbarRadioRow(
                orderIndex = 4,
                progress = drawerProgress.asState(),
                reduceMotion = reduceMotion,
                title = "Ringkas (Dock)",
                subtitle = "Home, mini-player, dan Cari satu baris",
                selected = navbarStyle == UserPreferences.NAVBAR_STYLE_COMPACT_DOCK,
                onClick = { onSelectNavbarStyle(UserPreferences.NAVBAR_STYLE_COMPACT_DOCK) }
            )
        }
    }
}

@Composable
private fun DrawerNavbarRadioRow(
    orderIndex: Int,
    progress: androidx.compose.runtime.State<Float>,
    reduceMotion: Boolean,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .graphicsLayer {
                if (reduceMotion) {
                    alpha = 1f
                    translationX = 0f
                } else {
                    val start = (0.07f * orderIndex).coerceAtMost(0.35f)
                    val p = ((progress.value - start) / 0.50f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                    alpha = eased
                    translationX = -(1f - eased) * 28.dp.toPx()
                }
            }
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.accentPrimary,
                unselectedColor = colors.textSecondary
            )
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun LiquidMorphingBottomDock(
    selectedTab: SpofyTab,
    activeTrack: TrackEntity?,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    navbarStyle: Int = UserPreferences.NAVBAR_STYLE_CLASSIC,
    reduceMotion: Boolean,
    tickersActive: Boolean,
    expandProgressState: androidx.compose.runtime.State<Float>,
    artworkRotationState: MutableFloatState? = null,
    hazeState: HazeState? = null,
    onSelectTab: (SpofyTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val isCompactDockStyle = navbarStyle == UserPreferences.NAVBAR_STYLE_COMPACT_DOCK
    val hasTrack = activeTrack != null

    val duration = if (activeTrack != null) {
        playbackState.durationMs.coerceAtLeast(activeTrack.durationMs).coerceAtLeast(1L)
    } else 1L
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val isError = playbackState.state == PlaybackLifecycleState.ERROR

    // Continuous vinyl rotation for collapsed circular puck; freezes at exact angle when paused
    // and preserves angle across scroll expand/collapse and recompositions.
    val isPuckCollapsed by remember(isCompactDockStyle) {
        derivedStateOf { !isCompactDockStyle && expandProgressState.value < 0.35f }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, artworkRotationState, isPlaying, hasTrack, tickersActive, reduceMotion, isPuckCollapsed) {
        val rotState = artworkRotationState ?: return@LaunchedEffect
        if (!isPlaying || !hasTrack || !tickersActive || reduceMotion || !isPuckCollapsed) {
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            val degreesPerSec = 24f // 15s per full revolution
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    rotState.floatValue = (rotState.floatValue + degreesPerSec * dtSec) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    // Pure GPU crossfade + vertical/scale transition: fixed-size layouts mean zero per-frame relayout
    // and zero per-frame Haze RenderTarget buffer reallocation during scroll collapse/expand.
    val glassHazeStyle = rememberLiquidGlassHazeStyle(colors)
    val hasActiveTrack = activeTrack != null
    val isPuckVisible by remember(hasActiveTrack) {
        derivedStateOf { hasActiveTrack && expandProgressState.value < 0.99f }
    }
    val isMiniBarVisible by remember(hasActiveTrack) {
        derivedStateOf { hasActiveTrack && expandProgressState.value > 0.01f }
    }
    val showExpandedBar by remember(hasActiveTrack) {
        derivedStateOf { hasActiveTrack && expandProgressState.value > 0.35f }
    }
    val showCollapsedRow by remember(hasActiveTrack) {
        derivedStateOf { hasActiveTrack && expandProgressState.value < 0.60f }
    }
    val controlsEnabled by remember {
        derivedStateOf { expandProgressState.value > 0.65f }
    }
    val marqueeActive by remember(tickersActive) {
        derivedStateOf { tickersActive && expandProgressState.value > 0.92f }
    }

    if (isCompactDockStyle && activeTrack != null) {
        CompactMorphingBottomDockContent(
            selectedTab = selectedTab,
            activeTrack = activeTrack,
            playbackState = playbackState,
            positionMsFlow = positionMsFlow,
            lyricsState = lyricsState,
            bluetoothOffsetMs = bluetoothOffsetMs,
            reduceMotion = reduceMotion,
            tickersActive = tickersActive,
            expandProgressState = expandProgressState,
            hazeState = hazeState,
            onSelectTab = onSelectTab,
            onOpenNowPlaying = onOpenNowPlaying,
            onTogglePlayPause = onTogglePlayPause,
            onSkipPrev = onSkipPrev,
            onSkipNext = onSkipNext
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (hasTrack) 136.dp else 64.dp)
    ) {
        val compactReservePx = with(density) { 72.dp.roundToPx() }
        // Single navbar instance: shrinks horizontally in Classic mode, fades smoothly into compact row in Compact Dock mode.
        val isExpandedNavVisible by remember(isCompactDockStyle, hasActiveTrack) {
            derivedStateOf { !isCompactDockStyle || !hasActiveTrack || expandProgressState.value > 0.01f }
        }
        if (isExpandedNavVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val p = if (hasActiveTrack && !isCompactDockStyle) expandProgressState.value.coerceIn(0f, 1f) else 1f
                        val endTrimPx = (compactReservePx * (1f - p)).roundToInt().coerceIn(0, compactReservePx)
                        val navWidth = (constraints.maxWidth - endTrimPx).coerceAtLeast(1)
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = navWidth, maxWidth = navWidth)
                        )
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .graphicsLayer {
                        if (isCompactDockStyle && hasActiveTrack) {
                            val p = expandProgressState.value.coerceIn(0f, 1f)
                            val a = ((p - 0.15f) / 0.55f).coerceIn(0f, 1f)
                            alpha = a
                            translationY = (1f - a) * 14.dp.toPx()
                            val s = 0.94f + 0.06f * a
                            scaleX = s
                            scaleY = s
                        }
                    }
            ) {
                FloatingGlassBottomNavBar(
                    selectedTab = selectedTab,
                    reduceMotion = reduceMotion,
                    hazeState = hazeState,
                    onSelectTab = onSelectTab
                )
            }
        }

        if (activeTrack != null) {
            // Fixed-size full-width mini-player capsule above navbar (GPU slide + subtle scale + fade)
            if (isMiniBarVisible) {
                val capsuleCornerShape = remember { RoundedCornerShape(32.dp) }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(64.dp)
                        .graphicsLayer {
                            val p = expandProgressState.value.coerceIn(0f, 1f)
                            val a = ((p - 0.30f) / 0.55f).coerceIn(0f, 1f)
                            alpha = a
                            translationY = (1f - a) * 28.dp.toPx()
                            val s = 0.92f + 0.08f * a
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.92f, 0.85f)
                        }
                        .clip(capsuleCornerShape)
                        .then(
                            if (hazeState != null) {
                                Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                                    inputScale = HazeInputScale.Fixed(0.25f)
                                }
                            } else {
                                Modifier.liquidGlassContainer(colors = colors, shape = capsuleCornerShape)
                            }
                        )
                        .clickable(enabled = showExpandedBar, onClick = onOpenNowPlaying)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 12.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!activeTrack.artworkUri.isNullOrBlank()) {
                                SpofyArtworkImage(
                                    uri = activeTrack.artworkUri,
                                    contentDescription = activeTrack.title,
                                    sizeDp = 40.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTrack.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (marqueeActive && !reduceMotion) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                            )
                            if (tickersActive && showExpandedBar) {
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

                    if (tickersActive && showExpandedBar) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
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
            }

            if (!isCompactDockStyle && isPuckVisible) {
                // Fixed-size 64dp spinning vinyl puck with progress ring beside compact navbar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(64.dp)
                        .graphicsLayer {
                            val p = expandProgressState.value.coerceIn(0f, 1f)
                            val a = ((0.55f - p) / 0.45f).coerceIn(0f, 1f)
                            alpha = a
                            val s = 0.82f + 0.18f * a
                            scaleX = s
                            scaleY = s
                            translationY = -p * 16.dp.toPx()
                        }
                        .clip(CircleShape)
                        .then(
                            if (hazeState != null) {
                                Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                                    inputScale = HazeInputScale.Fixed(0.25f)
                                }
                            } else {
                                Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                            }
                        )
                        .clickable(enabled = showCollapsedRow, onClick = onOpenNowPlaying),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .graphicsLayer {
                                val rotState = artworkRotationState
                                rotationZ = if (rotState != null) rotState.floatValue % 360f else 0f
                            }
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!activeTrack.artworkUri.isNullOrBlank()) {
                            SpofyArtworkImage(
                                uri = activeTrack.artworkUri,
                                contentDescription = activeTrack.title,
                                sizeDp = 42.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    MorphingPuckProgressRing(
                        positionMsFlow = positionMsFlow,
                        durationMs = duration,
                        isPlaying = isPlaying && hasTrack && tickersActive && showCollapsedRow,
                        ringAlpha = 1f,
                        color = colors.accentPrimary,
                        isDark = colors.background.luminance() < 0.5f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/**
 * Option 2 (Compact Dock) single-layer morph: Home and Search icons physically glide between
 * the expanded 3-tab navbar slots and the collapsed left/right circular dock buttons while the
 * single mini-player capsule descends between them. Zero duplicate icons or fade ghosting.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun CompactMorphingBottomDockContent(
    selectedTab: SpofyTab,
    activeTrack: TrackEntity,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    tickersActive: Boolean,
    expandProgressState: androidx.compose.runtime.State<Float>,
    hazeState: HazeState?,
    onSelectTab: (SpofyTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val glassHazeStyle = rememberLiquidGlassHazeStyle(colors)
    val capsuleShape = remember { RoundedCornerShape(32.dp) }
    val tabs = SpofyTab.entries
    val animatedIdxState = animateFloatAsState(
        targetValue = selectedTab.ordinal.toFloat(),
        animationSpec = if (reduceMotion) tween(1) else tween(
            durationMillis = 175,
            easing = FastOutSlowInEasing
        ),
        label = "CompactNavDropletIndex"
    )

    val duration = playbackState.durationMs.coerceAtLeast(activeTrack.durationMs).coerceAtLeast(1L)
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val isError = playbackState.state == PlaybackLifecycleState.ERROR

    val showExpandedPill by remember {
        derivedStateOf { expandProgressState.value > 0.54f }
    }
    val showSideCircles by remember {
        derivedStateOf { expandProgressState.value < 0.64f }
    }
    val showLibraryTab by remember {
        derivedStateOf { expandProgressState.value > 0.70f }
    }
    val showSkipControls by remember {
        derivedStateOf { expandProgressState.value > 0.38f }
    }
    val marqueeActive by remember(tickersActive) {
        derivedStateOf { tickersActive && expandProgressState.value > 0.96f }
    }

    val circlePx = with(density) { 62.dp.toPx() }
    val navPadXPx = with(density) { 6.dp.toPx() }
    val gapPx = with(density) { 8.dp.toPx() }
    val totalHeightPx = with(density) { 136.dp.toPx() }
    val miniCollapsedHeightPx = with(density) { 62.dp.toPx() }
    val miniExpandedHeightPx = with(density) { 64.dp.toPx() }
    val miniTopCollapsedPx = totalHeightPx - miniCollapsedHeightPx
    val skipBtnWidthPx = with(density) { 36.dp.toPx() }
    val labelLiftPx = with(density) { 8.dp.toPx() }
    val labelDropPx = with(density) { 12.dp.toPx() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(136.dp)
    ) {
        val fullW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val innerNavW = (fullW - navPadXPx * 2f).coerceAtLeast(1f)
        val tabW = innerNavW / 3f
        val tabWDp = with(density) { tabW.toDp() }
        val expandedLibraryLeftPx = navPadXPx + tabW * 2f
        val homeSelected = selectedTab == SpofyTab.HOME
        val searchSelected = selectedTab == SpofyTab.SEARCH
        val librarySelected = selectedTab == SpofyTab.LIBRARY

        // Layer 1a: Expanded full-width navbar glass shell (dissolves cleanly as Home/Search split out).
        if (showExpandedPill) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(64.dp)
                    .graphicsLayer {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        alpha = f.navPillAlpha
                    }
                    .clip(CircleShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                                inputScale = HazeInputScale.Fixed(0.25f)
                            }
                        } else {
                            Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                SoftLiquidDroplet(
                    accentStart = colors.accentPrimary,
                    accentEnd = colors.accentPrimary,
                    modifier = Modifier
                        .fillMaxWidth(1f / tabs.size.toFloat())
                        .fillMaxHeight()
                        .graphicsLayer {
                            val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                            translationX = size.width * animatedIdxState.value
                            alpha = f.earlyOutAlpha
                            val s = 0.88f + 0.12f * f.earlyOutAlpha
                            scaleX = s
                            scaleY = s
                        }
                )
            }
        }

        // Layer 1b: Individual circular glass shells tracking the sliding Home and Search buttons via layout offset.
        if (showSideCircles) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(62.dp)
                    .offset {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        IntOffset((f.homeCenterX - circlePx * 0.5f).roundToInt(), 0)
                    }
                    .graphicsLayer {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        alpha = f.sideCircleAlpha
                    }
                    .clip(CircleShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                                inputScale = HazeInputScale.Fixed(0.25f)
                            }
                        } else {
                            Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                        }
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(62.dp)
                    .offset {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        IntOffset((f.searchCenterX - circlePx * 0.5f).roundToInt(), 0)
                    }
                    .graphicsLayer {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        alpha = f.sideCircleAlpha
                    }
                    .clip(CircleShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                                inputScale = HazeInputScale.Fixed(0.25f)
                            }
                        } else {
                            Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                        }
                    )
            )
        }

        // Layer 2: Single mini-player capsule gliding down and narrowing between Home and Search circles.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .layout { measurable, constraints ->
                    val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                    val sidePadPx = ((circlePx + gapPx) * f.miniCollapseT).roundToInt()
                    val capW = (constraints.maxWidth - sidePadPx * 2).coerceAtLeast(1)
                    val capH = (miniExpandedHeightPx + (miniCollapsedHeightPx - miniExpandedHeightPx) * f.miniCollapseT)
                        .roundToInt()
                        .coerceAtLeast(1)
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = capW, maxWidth = capW, minHeight = capH, maxHeight = capH)
                    )
                    layout(constraints.maxWidth, capH) {
                        placeable.placeRelative(sidePadPx, 0)
                    }
                }
                .graphicsLayer {
                    val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                    translationY = miniTopCollapsedPx * f.miniCollapseT
                }
                .clip(capsuleShape)
                .then(
                    if (hazeState != null) {
                        Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                            inputScale = HazeInputScale.Fixed(0.25f)
                        }
                    } else {
                        Modifier.liquidGlassContainer(colors = colors, shape = capsuleShape)
                    }
                )
                .clickable(onClick = onOpenNowPlaying)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 11.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    if (!activeTrack.artworkUri.isNullOrBlank()) {
                        SpofyArtworkImage(
                            uri = activeTrack.artworkUri,
                            contentDescription = activeTrack.title,
                            sizeDp = 40.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeTrack.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (marqueeActive && !reduceMotion) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                    )
                    // Fixed 16.dp height prevents vertical title flicker when switching between artist and lyric strip.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (tickersActive) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    alpha = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx).earlyOutAlpha
                                }
                            ) {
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
                            }
                        }
                        Text(
                            text = activeTrack.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                alpha = if (tickersActive) {
                                    1f - CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx).earlyOutAlpha
                                } else {
                                    1f
                                }
                            }
                        )
                    }
                }

                if (showSkipControls) {
                    IconButton(
                        onClick = onSkipPrev,
                        enabled = expandProgressState.value > 0.70f,
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                                val w = (skipBtnWidthPx * f.skipButtonsAlpha).roundToInt().coerceAtLeast(0)
                                val h = skipBtnWidthPx.roundToInt().coerceAtLeast(1)
                                val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h))
                                layout(w, h) { p.placeRelative(0, 0) }
                            }
                            .graphicsLayer {
                                val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                                alpha = f.skipButtonsAlpha
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Lagu sebelumnya",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(40.dp)
                ) {
                    when {
                        isBuffering -> CircularProgressIndicator(
                            modifier = Modifier.size(19.dp),
                            color = colors.accentPrimary,
                            strokeWidth = 2.3.dp
                        )
                        isPlaying -> Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Jeda",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Putar",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                if (showSkipControls) {
                    IconButton(
                        onClick = onSkipNext,
                        enabled = expandProgressState.value > 0.70f,
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                                val w = (skipBtnWidthPx * f.skipButtonsAlpha).roundToInt().coerceAtLeast(0)
                                val h = skipBtnWidthPx.roundToInt().coerceAtLeast(1)
                                val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h))
                                layout(w, h) { p.placeRelative(0, 0) }
                            }
                            .graphicsLayer {
                                val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                                alpha = f.skipButtonsAlpha
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Lagu berikutnya",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            if (tickersActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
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

        // Layer 3: Single sliding Home icon button (always mounted, zero fade ghosting).
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(62.dp)
                .offset {
                    val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                    IntOffset((f.homeCenterX - circlePx * 0.5f).roundToInt(), 0)
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onSelectTab(SpofyTab.HOME) }
                .semantics {
                    role = Role.Tab
                    selected = homeSelected
                },
            contentAlignment = Alignment.Center
        ) {
            val overlapHome = (1f - abs(animatedIdxState.value - SpofyTab.HOME.ordinal.toFloat())).coerceIn(0f, 1f)
            val frameHome = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
            val expandedFgHome = lerp(colors.textPrimary.copy(alpha = 0.78f), colors.onAccent, overlapHome)
            val collapsedFgHome = if (homeSelected) colors.accentPrimary else colors.textPrimary.copy(alpha = 0.88f)
            val tintHome = lerp(collapsedFgHome, expandedFgHome, frameHome.earlyOutAlpha)
            val iconScaleHome = 1.18f - 0.18f * frameHome.earlyOutAlpha
            Icon(
                imageVector = SpofyTab.HOME.icon,
                contentDescription = SpofyTab.HOME.navLabel,
                tint = tintHome,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer {
                        scaleX = iconScaleHome
                        scaleY = iconScaleHome
                        translationY = -labelLiftPx * frameHome.earlyOutAlpha
                    }
            )
            if (showLibraryTab) {
                Text(
                    text = SpofyTab.HOME.navLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (homeSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = expandedFgHome,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        translationY = labelDropPx
                        alpha = frameHome.earlyOutAlpha
                    }
                )
            }
        }

        // Single sliding Search icon button (glides horizontally from center tab to right circle).
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(62.dp)
                .offset {
                    val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                    IntOffset((f.searchCenterX - circlePx * 0.5f).roundToInt(), 0)
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onSelectTab(SpofyTab.SEARCH) }
                .semantics {
                    role = Role.Tab
                    selected = searchSelected
                },
            contentAlignment = Alignment.Center
        ) {
            val overlapSearch = (1f - abs(animatedIdxState.value - SpofyTab.SEARCH.ordinal.toFloat())).coerceIn(0f, 1f)
            val frameSearch = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
            val expandedFgSearch = lerp(colors.textPrimary.copy(alpha = 0.78f), colors.onAccent, overlapSearch)
            val collapsedFgSearch = if (searchSelected) colors.accentPrimary else colors.textPrimary.copy(alpha = 0.88f)
            val tintSearch = lerp(collapsedFgSearch, expandedFgSearch, frameSearch.earlyOutAlpha)
            val iconScaleSearch = 1.18f - 0.18f * frameSearch.earlyOutAlpha
            Icon(
                imageVector = SpofyTab.SEARCH.icon,
                contentDescription = SpofyTab.SEARCH.navLabel,
                tint = tintSearch,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer {
                        scaleX = iconScaleSearch
                        scaleY = iconScaleSearch
                        translationY = -labelLiftPx * frameSearch.earlyOutAlpha
                    }
            )
            if (showLibraryTab) {
                Text(
                    text = SpofyTab.SEARCH.navLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (searchSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = expandedFgSearch,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        translationY = labelDropPx
                        alpha = frameSearch.earlyOutAlpha
                    }
                )
            }
        }

        // Koleksi tab tucks cleanly out early so Search glides smoothly across the right half.
        if (showLibraryTab) {
            val overlapLib = (1f - abs(animatedIdxState.value - SpofyTab.LIBRARY.ordinal.toFloat())).coerceIn(0f, 1f)
            val fgLib = lerp(colors.textPrimary.copy(alpha = 0.78f), colors.onAccent, overlapLib)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(tabWDp)
                    .height(64.dp)
                    .graphicsLayer {
                        val f = CompactDockMotion.evaluate(expandProgressState.value, fullW, circlePx, navPadXPx)
                        translationX = expandedLibraryLeftPx
                        translationY = (1f - f.earlyOutAlpha) * 10.dp.toPx()
                        val s = 0.90f + 0.10f * f.earlyOutAlpha
                        scaleX = s
                        scaleY = s
                        alpha = f.earlyOutAlpha
                    }
                    .clip(CircleShape)
                    .clickable(
                        enabled = expandProgressState.value > 0.65f,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectTab(SpofyTab.LIBRARY) }
                    .semantics {
                        role = Role.Tab
                        selected = librarySelected
                    }
            ) {
                Icon(
                    imageVector = SpofyTab.LIBRARY.icon,
                    contentDescription = SpofyTab.LIBRARY.navLabel,
                    tint = fgLib,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = SpofyTab.LIBRARY.navLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (librarySelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = fgLib,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun FloatingGlassBottomNavBar(
    selectedTab: SpofyTab,
    reduceMotion: Boolean,
    hazeState: HazeState? = null,
    onSelectTab: (SpofyTab) -> Unit
) {
    val colors = LocalSpofyColors.current
    val glassHazeStyle = rememberLiquidGlassHazeStyle(colors)
    val tabs = SpofyTab.entries
    val animatedIdxState = animateFloatAsState(
        targetValue = selectedTab.ordinal.toFloat(),
        animationSpec = if (reduceMotion) tween(1) else tween(
            durationMillis = 175,
            easing = FastOutSlowInEasing
        ),
        label = "NavDropletIndex"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CircleShape)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                        inputScale = HazeInputScale.Fixed(0.25f)
                    }
                } else {
                    Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                }
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        SoftLiquidDroplet(
            accentStart = colors.accentPrimary,
            accentEnd = colors.accentPrimary,
            modifier = Modifier
                .fillMaxWidth(1f / tabs.size.toFloat())
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = size.width * animatedIdxState.value
                }
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val inactiveFg = colors.textPrimary.copy(alpha = 0.78f)
                val activeFg = colors.onAccent
                val overlapFraction = (1f - abs(animatedIdxState.value - tab.ordinal.toFloat())).coerceIn(0f, 1f)
                val fgColor = lerp(inactiveFg, activeFg, overlapFraction)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.navLabel,
                        tint = fgColor,
                        modifier = Modifier.size(21.dp)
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

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun FloatingMiniPlayerDock(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    tickersActive: Boolean = true,
    hazeState: HazeState? = null,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val glassHazeStyle = rememberLiquidGlassHazeStyle(colors)
    val shape = RoundedCornerShape(22.dp)
    val duration = playbackState.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val isError = playbackState.state == PlaybackLifecycleState.ERROR

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = glassHazeStyle) {
                        inputScale = HazeInputScale.Fixed(0.25f)
                    }
                } else {
                    Modifier.liquidGlassContainer(colors = colors, shape = shape)
                }
            )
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
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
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
                        modifier = if (tickersActive && !reduceMotion) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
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
    val lines = lyricsState.parsed.lines
    val isSynced = lyricsState.parsed.tier != com.spofy.app.data.db.SyncTier.PLAIN && lines.isNotEmpty()
    val effectivePosState = rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying && isSynced && !isBuffering && !isError,
        trackOffsetMs = lyricsState.trackOffsetMs,
        bluetoothOffsetMs = bluetoothOffsetMs,
        throttleMs = 140L
    )
    // Only recompose AnimatedContent when the active line index changes, not on every 75ms position tick
    val activeIdx by remember(effectivePosState, lyricsState) {
        derivedStateOf {
            resolveActiveLyricIndex(lyricsState, effectivePosState.value)
        }
    }
    val activeLine = if (activeIdx >= 0) lines.getOrNull(activeIdx) else lines.firstOrNull()
    val lineText = activeLine?.text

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
                text = "Gagal memutar · Ketuk untuk coba lagi",
                style = MaterialTheme.typography.bodySmall,
                color = colors.errorPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            stateKey.startsWith("LYR:") -> {
                MiniPlayerActiveLyricLine(
                    rawLine = stateKey.removePrefix("LYR:"),
                    activeIdx = activeIdx,
                    activeLineStartMs = activeLine?.startMs ?: 0L,
                    activeLineEndMs = activeLine?.endMs ?: 0L,
                    isPlaying = isPlaying,
                    isSynced = isSynced,
                    positionMsFlow = positionMsFlow,
                    effectivePosState = effectivePosState,
                    trackOffsetMs = lyricsState.trackOffsetMs,
                    bluetoothOffsetMs = bluetoothOffsetMs,
                    reduceMotion = reduceMotion
                )
            }
            else -> Text(
                text = stateKey.removePrefix("ART:"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (!reduceMotion) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )
        }
    }
}

@Composable
private fun MiniPlayerActiveLyricLine(
    rawLine: String,
    activeIdx: Int,
    activeLineStartMs: Long,
    activeLineEndMs: Long,
    isPlaying: Boolean,
    isSynced: Boolean,
    positionMsFlow: StateFlow<Long>,
    effectivePosState: androidx.compose.runtime.State<Long>,
    trackOffsetMs: Int,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean
) {
    val colors = LocalSpofyColors.current
    val lineProgress = if (isSynced && activeIdx >= 0) {
        val dur = (activeLineEndMs - activeLineStartMs).coerceAtLeast(1L)
        ((effectivePosState.value - activeLineStartMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val words = remember(rawLine) { rawLine.split(" ") }
    val litWordCount = (words.size * lineProgress).toInt().coerceIn(0, words.size)
    val partialFrac = ((words.size * lineProgress) - litWordCount).coerceIn(0f, 1f)
    val panAnim = remember { Animatable(0f) }
    var textWidthPx by remember(rawLine) { mutableFloatStateOf(0f) }
    var boxWidthPx by remember(rawLine) { mutableFloatStateOf(0f) }
    val needsPan = textWidthPx > boxWidthPx + 2f
    LaunchedEffect(rawLine, activeIdx, isPlaying, isSynced, activeLineStartMs, activeLineEndMs, needsPan) {
        if (!isSynced || activeIdx < 0 || !needsPan) {
            panAnim.snapTo(0f)
            return@LaunchedEffect
        }
        val dur = (activeLineEndMs - activeLineStartMs).coerceAtLeast(400L)
        val curEffective = (positionMsFlow.value + trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()).coerceAtLeast(0L)
        val curProg = ((curEffective - activeLineStartMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        panAnim.snapTo(curProg)
        if (isPlaying && !reduceMotion && curProg < 1f) {
            val remainingMs = ((1f - curProg) * dur).toInt().coerceAtLeast(120)
            panAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing)
            )
        }
    }
    val partialStep = (partialFrac * 8f).toInt()
    val isDarkBg = colors.background.luminance() < 0.5f
    val baseAccent = if (isDarkBg) colors.accentTint else colors.accentPrimary
    val annotated = remember(rawLine, words, isSynced, activeIdx, litWordCount, partialStep, baseAccent) {
        val stepFrac = partialStep / 8f
        buildAnnotatedString {
            words.forEachIndexed { wIdx, word ->
                val a = when {
                    !isSynced || activeIdx < 0 -> 1.0f
                    wIdx < litWordCount -> 1.0f
                    wIdx == litWordCount -> 0.42f + 0.58f * stepFrac
                    else -> 0.42f
                }
                withStyle(SpanStyle(color = baseAccent.copy(alpha = a))) {
                    append(word)
                    if (wIdx < words.lastIndex) append(' ')
                }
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
            tint = baseAccent,
            modifier = Modifier.size(13.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .onSizeChanged { boxWidthPx = it.width.toFloat() }
        ) {
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { layout ->
                    textWidthPx = layout.size.width.toFloat()
                },
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        val overflow = (textWidthPx - boxWidthPx).coerceAtLeast(0f)
                        val p = ((panAnim.value - 0.12f) / 0.78f).coerceIn(0f, 1f)
                        translationX = -overflow * p
                    }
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
    val effectivePosMsState = rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        trackOffsetMs = 0,
        bluetoothOffsetMs = 0,
        throttleMs = 250L
    )
    val safeDur = durationMs.coerceAtLeast(1L).toFloat()
    Box(
        modifier = modifier.drawBehind {
            val trackFraction = (effectivePosMsState.value.toFloat() / safeDur).coerceIn(0f, 1f)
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
    val posMsState = rememberSmoothPositionMs(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        trackOffsetMs = 0,
        bluetoothOffsetMs = 0,
        throttleMs = 250L
    )
    val safeDur = durationMs.coerceAtLeast(1L).toFloat()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .drawBehind {
                val progress = (posMsState.value.toFloat() / safeDur).coerceIn(0f, 1f)
                drawRect(color = trackColor, size = size)
                if (progress > 0f) {
                    drawRect(color = color, size = Size(size.width * progress, size.height))
                }
            }
    )
}

@Composable
private fun SpofyLandscapeSidebar(
    selectedTab: SpofyTab,
    activeTrack: TrackEntity?,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>,
    isSaved: Boolean,
    reduceMotion: Boolean,
    onSelectTab: (SpofyTab) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onToggleSave: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val sidebarBg = if (isDark) Color(0xFF000000) else colors.surface
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isBuffering = playbackState.state == PlaybackLifecycleState.BUFFERING
    val duration = if (activeTrack != null) {
        playbackState.durationMs.coerceAtLeast(activeTrack.durationMs).coerceAtLeast(1L)
    } else 1L

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(220.dp)
                .fillMaxHeight()
                .background(sidebarBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start + WindowInsetsSides.Bottom))
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                SpofyTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val fg = if (isSelected) colors.textPrimary else colors.textSecondary
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .tactileClickable(reduceMotion = reduceMotion) { onSelectTab(tab) }
                            .padding(horizontal = 10.dp)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            }
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = if (tab == SpofyTab.LIBRARY) "Koleksi Kamu" else tab.navLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onCreatePlaylist)
                        .padding(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = "Buat",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenSettings)
                        .padding(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            if (activeTrack != null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenNowPlaying),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!activeTrack.artworkUri.isNullOrBlank()) {
                                    SpofyArtworkImage(
                                        uri = activeTrack.artworkUri,
                                        contentDescription = activeTrack.title,
                                        sizeDp = 48.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTrack.title,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeTrack.artist,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onToggleSave,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                    contentDescription = if (isSaved) "Tersimpan" else "Simpan ke playlist",
                                    tint = if (isSaved) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        MiniPlayerProgressBar(
                            positionMsFlow = positionMsFlow,
                            durationMs = duration,
                            isPlaying = isPlaying,
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceMuted
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onSkipPrev,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Lagu sebelumnya",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color.White else colors.textPrimary)
                                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    isBuffering -> CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = if (isDark) Color.Black else Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    isPlaying -> Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = "Jeda",
                                        tint = if (isDark) Color.Black else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Putar",
                                        tint = if (isDark) Color.Black else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSkipNext,
                                modifier = Modifier.size(40.dp)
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

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun StatusBannerPill(
    message: String,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val bannerShape = remember { RoundedCornerShape(12.dp) }
    val bannerHazeStyle = remember(isDark, colors.background) {
        if (isDark) {
            HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(Color(0xA6181A1E))),
                blurRadius = 20.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(Color(0xE6222428))
            )
        } else {
            HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(Color(0xD8F2F5FA))),
                blurRadius = 20.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(Color(0xF0F2F5FA))
            )
        }
    }
    val textColor = if (isDark) Color.White else colors.textPrimary
    val closeTint = if (isDark) Color.White.copy(alpha = 0.80f) else colors.textSecondary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = bannerHazeStyle) {
                        inputScale = HazeInputScale.Fixed(0.25f)
                    }
                } else {
                    Modifier.background(
                        color = if (isDark) Color(0xE6222428) else Color(0xF0F2F5FA),
                        shape = bannerShape
                    )
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup pemberitahuan",
                    tint = closeTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
