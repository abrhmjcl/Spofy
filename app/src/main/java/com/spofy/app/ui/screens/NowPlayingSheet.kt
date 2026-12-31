package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.State
import android.util.LruCache
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.spofy.app.BuildConfig
import com.spofy.app.core.design.LocalSpofyColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.drawable.BitmapDrawable
import android.graphics.Color as AndroidColor
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.ArtistAboutState
import com.spofy.app.ui.LyricsUiState
import com.spofy.app.ui.MixArtworkState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.rememberEffectivePlaybackMs
import com.spofy.app.ui.components.rememberSmoothPositionMs
import com.spofy.app.ui.components.resolveActiveLyricIndex
import com.spofy.app.ui.components.tactileClickable
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalHazeApi::class)
@Composable
fun NowPlayingPane(
    track: TrackEntity?,
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    queue: List<TrackEntity>,
    reduceMotion: Boolean,
    showDismissHandle: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onCycleMode: () -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onPinOffline: (TrackEntity) -> Unit,
    isOfflineCached: Boolean = false,
    onRemoveOffline: (TrackEntity) -> Unit = {},
    onOpenDiagnostics: () -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
    onPlayQueueTrack: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier,
    onMoveQueueItemById: ((String, String?) -> Unit)? = null,
    onToggleShuffle: () -> Unit = onCycleMode,
    onCycleRepeat: () -> Unit = onCycleMode,
    sleepTimerRemainingMs: Long? = null,
    sleepTimerEndOfTrack: Boolean = false,
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onToggleTranslateLyrics: () -> Unit = {},
    playlists: List<PlaylistEntity> = emptyList(),
    isFavorite: Boolean = false,
    isSaved: Boolean = isFavorite,
    savedTrackIds: Set<String> = emptySet(),
    onToggleFavorite: (TrackEntity) -> Unit = {},
    onOpenSaveToPlaylist: (TrackEntity) -> Unit = onToggleFavorite,
    onAddToPlaylist: (String, TrackEntity) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (String, TrackEntity) -> Unit = { _, _ -> },
    onOpenArtist: (String) -> Unit = {},
    artistAbout: ArtistAboutState = ArtistAboutState(),
    positionMsFlow: StateFlow<Long>? = null,
    autoQueueLoading: Boolean = false,
    nextTrack: TrackEntity? = null,
    mixBlendDurationSec: Int = 0,
    isMixing: Boolean = false,
    mixArtworkState: MixArtworkState = MixArtworkState(),
    isPlaylistMixMode: Boolean = false,
    isPlaylistContext: Boolean = false,
    playlistAutoplayEnabled: Boolean = true,
    onTogglePlaylistAutoplay: (Boolean) -> Unit = {},
    navDirection: Int = 1,
    isVisible: Boolean = true,
    onExitComplete: () -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val upcomingCount = remember(queue, track?.id) {
        val unique = queue.distinctBy { it.id }
        val activeId = track?.id
        val curIdx = if (activeId != null) unique.indexOfFirst { it.id == activeId } else -1
        if (curIdx >= 0) (unique.size - curIdx - 1).coerceAtLeast(0)
        else unique.count { it.id != activeId }
    }
    var innerTab by remember { mutableIntStateOf(0) } // 0 = Spotify Liquid Player, 1 = Full Lyrics, 2 = Queue
    var menuExpanded by remember { mutableStateOf(false) }

    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view, isVisible) {
        if (!isVisible) return@DisposableEffect onDispose {}
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val prevLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (prevLight != null) {
                controller.isAppearanceLightStatusBars = prevLight
            }
        }
    }

    BackHandler(enabled = showDismissHandle && isVisible && innerTab != 0) {
        innerTab = 0
    }
    BackHandler(enabled = showDismissHandle && isVisible && innerTab == 0) {
        onDismiss()
    }

    val context = LocalContext.current
    val artUrl = track?.artworkUri
    var visualMixPreviewActive by remember { mutableStateOf(false) }
    val visualMixPreviewProgress = remember { Animatable(0f) }
    val canPreviewMixVisual = BuildConfig.DEBUG &&
        isPlaylistMixMode &&
        track != null &&
        nextTrack != null &&
        nextTrack.id != track.id
    LaunchedEffect(visualMixPreviewActive, track?.id, nextTrack?.id, isPlaylistMixMode, mixArtworkState.isActive) {
        if (!BuildConfig.DEBUG || !isPlaylistMixMode || mixArtworkState.isActive || track == null || nextTrack == null || nextTrack.id == track.id) {
            visualMixPreviewActive = false
            visualMixPreviewProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (visualMixPreviewActive) {
            visualMixPreviewProgress.snapTo(0f)
            visualMixPreviewProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 7_500, easing = LinearEasing)
            )
            delay(350L)
            visualMixPreviewActive = false
            visualMixPreviewProgress.snapTo(0f)
        }
    }
    val effectiveMixArtworkState = if (
        BuildConfig.DEBUG &&
        visualMixPreviewActive &&
        !mixArtworkState.isActive &&
        isPlaylistMixMode &&
        track != null &&
        nextTrack != null &&
        nextTrack.id != track.id
    ) {
        MixArtworkState(
            isActive = true,
            fromTrack = track,
            toTrack = nextTrack,
            progress = visualMixPreviewProgress.value,
            promoteThresholdFrac = 0.78f
        )
    } else {
        mixArtworkState
    }
    val mixDualBackdropActive = isPlaylistMixMode &&
        effectiveMixArtworkState.isActive &&
        !reduceMotion &&
        playbackState.playbackMode != PlaybackMode.REPEAT_ONE
    val palettePrimaryArtUrl = if (mixDualBackdropActive && effectiveMixArtworkState.fromTrack != null) {
        effectiveMixArtworkState.fromTrack.artworkUri
    } else {
        artUrl
    }
    val mixPairToTrack = if (isPlaylistMixMode) (effectiveMixArtworkState.toTrack ?: nextTrack) else null
    val mixToArtUrl = mixPairToTrack?.artworkUri
    var ambientTopTarget by remember { mutableStateOf(Color(0xFF1A2A24)) }
    var ambientMidTarget by remember { mutableStateOf(Color(0xFF121619)) }
    var primaryTrailTargets by remember { mutableStateOf(Color(0xFFE6ECF2) to Color(0xFF7B8FA6)) }
    var mixToTopTarget by remember { mutableStateOf<Color?>(null) }
    var mixToMidTarget by remember { mutableStateOf<Color?>(null) }
    var secondaryTrailTargets by remember { mutableStateOf<Pair<Color, Color>?>(null) }

    LaunchedEffect(palettePrimaryArtUrl) {
        if (palettePrimaryArtUrl.isNullOrBlank()) {
            ambientTopTarget = Color(0xFF162C22)
            ambientMidTarget = Color(0xFF0E1314)
            primaryTrailTargets = Color(0xFF39E58C) to Color(0xFF1D8C6E)
            return@LaunchedEffect
        }
        val extracted = extractAmbientAndTrailPalette(context, palettePrimaryArtUrl)
        if (extracted != null) {
            ambientTopTarget = extracted.ambientTop
            ambientMidTarget = extracted.ambientMid
            primaryTrailTargets = extracted.trailAccent1 to extracted.trailAccent2
        }
    }

    LaunchedEffect(mixToArtUrl) {
        if (mixToArtUrl.isNullOrBlank()) {
            mixToTopTarget = null
            mixToMidTarget = null
            secondaryTrailTargets = null
            return@LaunchedEffect
        }
        val extracted = extractAmbientAndTrailPalette(context, mixToArtUrl)
        if (extracted != null) {
            mixToTopTarget = extracted.ambientTop
            mixToMidTarget = extracted.ambientMid
            secondaryTrailTargets = extracted.trailAccent1 to extracted.trailAccent2
        } else {
            mixToTopTarget = null
            mixToMidTarget = null
            secondaryTrailTargets = null
        }
    }

    val ambientTopState = animateColorAsState(ambientTopTarget, tween(360), label = "AmbientTop")
    val ambientMidState = animateColorAsState(ambientMidTarget, tween(360), label = "AmbientMid")
    val resolvedMixToTop = mixToTopTarget ?: ambientTopTarget
    val resolvedMixToMid = mixToMidTarget ?: ambientMidTarget
    val mixToTopState = animateColorAsState(resolvedMixToTop, tween(420), label = "MixToAmbientTop")
    val mixToMidState = animateColorAsState(resolvedMixToMid, tween(420), label = "MixToAmbientMid")
    val resolvedTrailArgb = remember(primaryTrailTargets, secondaryTrailTargets) {
        val pairA = primaryTrailTargets.first.toArgbInt() to primaryTrailTargets.second.toArgbInt()
        val pairB = (secondaryTrailTargets ?: primaryTrailTargets).let { it.first.toArgbInt() to it.second.toArgbInt() }
        resolveFourTrailColorsArgb(pairA, pairB)
    }
    val trailColorA1State = animateColorAsState(Color(resolvedTrailArgb[0]), tween(420), label = "TrailA1")
    val trailColorA2State = animateColorAsState(Color(resolvedTrailArgb[1]), tween(420), label = "TrailA2")
    val trailColorB1State = animateColorAsState(Color(resolvedTrailArgb[2]), tween(420), label = "TrailB1")
    val trailColorB2State = animateColorAsState(Color(resolvedTrailArgb[3]), tween(420), label = "TrailB2")
    val mixDualBackdropAlphaState = animateFloatAsState(
        targetValue = if (mixDualBackdropActive) 1f else 0f,
        animationSpec = if (mixDualBackdropActive) {
            tween(900, easing = FastOutSlowInEasing)
        } else {
            tween(1100, easing = FastOutSlowInEasing)
        },
        label = "MixDualBackdropAlpha"
    )
    val lyricsHazeState = remember { HazeState() }
    val isLowRamDevice = remember(context) {
        context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
    }
    val lyricsHazeStyle = remember {
        HazeStyle(
            backgroundColor = Color(0xFF0E1014),
            tints = listOf(HazeTint(Color(0x8A0D0F14))),
            blurRadius = 22.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xBF101217))
        )
    }

    // Single-owner sheet offset: synchronous 1:1 finger tracking during drag + single smooth open/close transition.
    val dismissScope = rememberCoroutineScope()
    val dismissDensity = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val fallbackHeightPx = remember(dismissDensity, screenHeightDp) {
        with(dismissDensity) { (screenHeightDp.dp + 120.dp).toPx() }
    }
    val dismissThresholdPx = remember(dismissDensity) { with(dismissDensity) { 120.dp.toPx() } }
    val sheetPullCornerShape = remember { RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var sheetOffsetPx by remember {
        mutableFloatStateOf(if (showDismissHandle) fallbackHeightPx else 0f)
    }
    var pendingExitVelocityY by remember { mutableFloatStateOf(0f) }
    var dismissDispatched by remember { mutableStateOf(false) }
    var sheetAnimJob by remember { mutableStateOf<Job?>(null) }
    val latestIsVisible by rememberUpdatedState(isVisible)
    val latestInnerTab by rememberUpdatedState(innerTab)
    val latestMenuExpanded by rememberUpdatedState(menuExpanded)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnExitComplete by rememberUpdatedState(onExitComplete)
    val latestReduceMotion by rememberUpdatedState(reduceMotion)

    val cancelSheetAnim: () -> Unit = remember {
        {
            sheetAnimJob?.cancel()
            sheetAnimJob = null
        }
    }

    LaunchedEffect(isVisible, showDismissHandle) {
        if (!showDismissHandle) {
            cancelSheetAnim()
            sheetOffsetPx = 0f
            return@LaunchedEffect
        }
        cancelSheetAnim()
        if (isVisible) {
            dismissDispatched = false
            pendingExitVelocityY = 0f
            val start = sheetOffsetPx.coerceIn(0f, sheetHeightPx.coerceAtLeast(fallbackHeightPx))
            if (latestReduceMotion || start <= 0.5f) {
                sheetOffsetPx = 0f
            } else {
                animate(
                    initialValue = start,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = 560f,
                        visibilityThreshold = 0.5f
                    )
                ) { value, _ ->
                    sheetOffsetPx = value.coerceAtLeast(0f)
                }
                sheetOffsetPx = 0f
            }
        } else {
            val targetY = sheetHeightPx.coerceAtLeast(fallbackHeightPx)
            val start = sheetOffsetPx.coerceIn(0f, targetY)
            val exitVelocity = pendingExitVelocityY
            pendingExitVelocityY = 0f
            if (latestReduceMotion || start >= targetY - 1f) {
                sheetOffsetPx = targetY
            } else {
                val remainingFrac = ((targetY - start) / targetY.coerceAtLeast(1f)).coerceIn(0.05f, 1f)
                val baseMs = (remainingFrac * 220f).roundToInt().coerceIn(110, 220)
                val durationMs = if (exitVelocity > 1600f) (baseMs * 0.72f).roundToInt().coerceIn(90, 170) else baseMs
                animate(
                    initialValue = start,
                    targetValue = targetY,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                ) { value, _ ->
                    sheetOffsetPx = value.coerceIn(0f, targetY)
                }
                sheetOffsetPx = targetY
            }
            latestOnExitComplete()
        }
    }

    val settleOrDismiss: (Float) -> Unit = remember(showDismissHandle, dismissThresholdPx) {
        { velocityY: Float ->
            if (showDismissHandle && latestIsVisible && !dismissDispatched) {
                cancelSheetAnim()
                val shouldClose = velocityY > 850f || (sheetOffsetPx > dismissThresholdPx && velocityY > -550f)
                if (shouldClose) {
                    dismissDispatched = true
                    pendingExitVelocityY = velocityY
                    latestOnDismiss()
                } else if (sheetOffsetPx > 0f) {
                    val start = sheetOffsetPx
                    if (latestReduceMotion) {
                        sheetOffsetPx = 0f
                    } else {
                        sheetAnimJob = dismissScope.launch {
                            try {
                                animate(
                                    initialValue = start,
                                    targetValue = 0f,
                                    initialVelocity = velocityY.coerceIn(-2500f, 1500f),
                                    animationSpec = spring(
                                        dampingRatio = 0.88f,
                                        stiffness = 560f,
                                        visibilityThreshold = 0.5f
                                    )
                                ) { value, _ ->
                                    sheetOffsetPx = value.coerceAtLeast(0f)
                                }
                                sheetOffsetPx = 0f
                            } finally {
                                sheetAnimJob = null
                            }
                        }
                    }
                }
            }
        }
    }

    val playerDismissNestedScroll = remember(showDismissHandle, fallbackHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!showDismissHandle || !latestIsVisible || latestInnerTab != 0 || latestMenuExpanded) {
                    return Offset.Zero
                }
                if (sheetOffsetPx > 0f && available.y < 0f) {
                    cancelSheetAnim()
                    val cur = sheetOffsetPx
                    val next = (cur + available.y).coerceAtLeast(0f)
                    sheetOffsetPx = next
                    return Offset(0f, next - cur)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!showDismissHandle || !latestIsVisible || latestInnerTab != 0 || latestMenuExpanded) {
                    return Offset.Zero
                }
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    cancelSheetAnim()
                    val maxY = sheetHeightPx.coerceAtLeast(fallbackHeightPx)
                    val next = (sheetOffsetPx + available.y).coerceIn(0f, maxY)
                    sheetOffsetPx = next
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!showDismissHandle || !latestIsVisible || latestInnerTab != 0 || latestMenuExpanded) {
                    return Velocity.Zero
                }
                if (sheetOffsetPx > 0f) {
                    settleOrDismiss(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (showDismissHandle) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val h = sheetHeightPx.coerceAtLeast(fallbackHeightPx)
                        val openFraction = (1f - (sheetOffsetPx / h)).coerceIn(0f, 1f)
                        alpha = openFraction * 0.58f
                    }
                    .background(Color.Black)
            )
        }

        val isSheetPulled by remember(showDismissHandle) {
            derivedStateOf { showDismissHandle && sheetOffsetPx > 1f }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    translationY = if (showDismissHandle) sheetOffsetPx.coerceAtLeast(0f) else 0f
                }
                .nestedScroll(playerDismissNestedScroll)
                .pointerInput(showDismissHandle) {
                    if (!showDismissHandle) return@pointerInput
                    awaitPointerEventScope {
                        var wasPressed = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val anyPressed = event.changes.any { it.pressed }
                            if (wasPressed && !anyPressed && latestIsVisible && !dismissDispatched && sheetOffsetPx > 0f && sheetAnimJob?.isActive != true) {
                                settleOrDismiss(0f)
                            }
                            wasPressed = anyPressed
                        }
                    }
                }
                .then(
                    if (isVisible) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isSheetPulled) Modifier.clip(sheetPullCornerShape) else Modifier)
                .background(Color(0xFF0A0B0E))
        ) {
        // Backdrop source layer: animate artwork and haze wash strictly in lockstep (0f <-> 1f)
        // so returning from Lyrics never flashes the sharp unblurred album cover behind the Player.
        val lyricsBackdropAlpha by animateFloatAsState(
            targetValue = if (innerTab == 1) 1f else 0f,
            animationSpec = tween(if (reduceMotion) 1 else 240, easing = FastOutSlowInEasing),
            label = "LyricsBackdropAlpha"
        )
        var keepLyricsArtMounted by remember { mutableStateOf(innerTab == 1) }
        LaunchedEffect(innerTab) {
            if (innerTab == 1) {
                keepLyricsArtMounted = true
            } else {
                delay(if (reduceMotion) 10L else 280L)
                keepLyricsArtMounted = false
            }
        }
        val lyricsBackdropActive = innerTab == 1 || keepLyricsArtMounted || lyricsBackdropAlpha > 0.005f
        val mixProgressState = rememberUpdatedState(effectiveMixArtworkState.progress)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (lyricsBackdropActive && !isLowRamDevice) Modifier.hazeSource(state = lyricsHazeState) else Modifier)
        ) {
            AmbientBackdropLayer(
                topColorState = ambientTopState,
                midColorState = ambientMidState,
                mixSecondTopState = mixToTopState,
                mixSecondMidState = mixToMidState,
                trailColorA1State = trailColorA1State,
                trailColorA2State = trailColorA2State,
                trailColorB1State = trailColorB1State,
                trailColorB2State = trailColorB2State,
                mixBlendAlphaState = mixDualBackdropAlphaState,
                mixProgressState = mixProgressState,
                isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING,
                reduceMotion = reduceMotion,
                modifier = Modifier.fillMaxSize()
            )
            if (lyricsBackdropActive && !artUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(artUrl) {
                        ImageRequest.Builder(context)
                            .data(artUrl)
                            .size(192, 192)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 0.42f * lyricsBackdropAlpha
                            scaleX = 1.18f
                            scaleY = 1.18f
                        }
                )
            }
        }

        // Subtle hazy glass wash across the full expanded lyrics view (locked to lyricsBackdropAlpha)
        if (lyricsBackdropActive) {
            if (isLowRamDevice) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = lyricsBackdropAlpha }
                        .background(Color(0xB80E1014))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = lyricsBackdropAlpha }
                        .hazeEffect(state = lyricsHazeState, style = lyricsHazeStyle) {
                            inputScale = HazeInputScale.Fixed(0.18f)
                        }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // 1:1 Spotify Now Playing Top Bar (drag downward from header always dismisses player)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(showDismissHandle, isVisible, innerTab, menuExpanded, fallbackHeightPx) {
                        if (!showDismissHandle || !isVisible || innerTab != 0 || menuExpanded) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                cancelSheetAnim()
                                velocityTracker.resetTracking()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val maxY = sheetHeightPx.coerceAtLeast(fallbackHeightPx)
                                sheetOffsetPx = (sheetOffsetPx + dragAmount).coerceIn(0f, maxY)
                            },
                            onDragEnd = {
                                val vy = velocityTracker.calculateVelocity().y
                                settleOrDismiss(vy)
                            },
                            onDragCancel = {
                                settleOrDismiss(0f)
                            }
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (innerTab != 0) {
                    IconButton(
                        onClick = { innerTab = 0 },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke Player",
                            tint = Color.White
                        )
                    }
                } else if (showDismissHandle) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Tutup Now Playing",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                AnimatedContent(
                    targetState = innerTab,
                    transitionSpec = {
                        if (reduceMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        else fadeIn(tween(180, delayMillis = 70, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110, easing = FastOutSlowInEasing))
                    },
                    label = "NowPlayingHeaderContext",
                    modifier = Modifier.weight(1f)
                ) { activeMode ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (activeMode) {
                            1 -> {
                                Text(
                                    text = track?.title.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track?.artist.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB3B3BC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            2 -> {
                                Text(
                                    text = "Antrean Putar",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$upcomingCount lagu berikutnya",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB3B3BC)
                                )
                            }
                            else -> {
                                val sourceContext = when (track?.sourceType) {
                                    SourceType.LOCAL_SAF -> "MEMUTAR DARI PUSTAKA LOKAL"
                                    SourceType.MIX_EXPORT -> "MEMUTAR DARI STUDIO MIX"
                                    else -> "SEDANG DIPUTAR"
                                }
                                Text(
                                    text = sourceContext,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 1.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = Color(0xFFC8C8D0),
                                    maxLines = 1
                                )
                                val cleanAlbum = track?.album?.takeIf {
                                    it.isNotBlank() && it != "&" && it.length > 1
                                }
                                Text(
                                    text = cleanAlbum ?: track?.artist ?: "Spofy",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = if (track != null) {
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(track.artist) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opsi pemutar",
                        tint = Color.White
                    )
                }
            }

            if (menuExpanded) {
                ModalBottomSheet(
                    onDismissRequest = { menuExpanded = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Color(0xFF1F1F1F),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 16.dp)
                    ) {
                        if (track != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF2D2D32)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
                                    SpofyArtworkImage(
                                        uri = track.artworkUri,
                                        contentDescription = track.title,
                                        sizeDp = 56.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFB3B3B3),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        PlayerMenuSheetRow(Icons.Rounded.Lyrics, "Lirik") {
                            menuExpanded = false
                            innerTab = 1
                        }
                        PlayerMenuSheetRow(Icons.AutoMirrored.Rounded.QueueMusic, "Buka Antrean ($upcomingCount)") {
                            menuExpanded = false
                            innerTab = 2
                        }
                        PlayerMenuSheetRow(Icons.Rounded.Tune, "Equalizer & Sinyal Audio") {
                            menuExpanded = false
                            onOpenDiagnostics()
                        }
                        if (canPreviewMixVisual) {
                            PlayerMenuSheetRow(
                                icon = Icons.Rounded.AllInclusive,
                                label = if (visualMixPreviewActive) "Hentikan pratinjau animasi Mix" else "Pratinjau animasi Mix (Debug)",
                                iconTint = Color(0xFF1ED760),
                                labelColor = Color(0xFF1ED760)
                            ) {
                                menuExpanded = false
                                visualMixPreviewActive = !visualMixPreviewActive
                            }
                        }
                        if (track != null) {
                            PlayerMenuSheetRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Tambahkan ke playlist") {
                                menuExpanded = false
                                onOpenSaveToPlaylist(track)
                            }
                            if (isOfflineCached) {
                                PlayerMenuSheetRow(
                                    icon = Icons.Rounded.DeleteOutline,
                                    label = "Hapus dari offline",
                                    iconTint = colors.errorPrimary,
                                    labelColor = colors.errorPrimary
                                ) {
                                    menuExpanded = false
                                    onRemoveOffline(track)
                                }
                            } else {
                                PlayerMenuSheetRow(Icons.Rounded.DownloadForOffline, "Simpan offline") {
                                    menuExpanded = false
                                    onPinOffline(track)
                                }
                            }
                        }
                    }
                }
            }

            if (track == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "Belum ada lagu diputar",
                        message = "Pilih lagu dari Home, Cari, atau pustaka lokal Anda.",
                        icon = Icons.Rounded.MusicNote
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = if (innerTab == 1) 1 else 0,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else if (targetState == 1) {
                                (slideInVertically(
                                    animationSpec = tween(240, delayMillis = 70, easing = FastOutSlowInEasing),
                                    initialOffsetY = { (it * 0.16f).toInt() }
                                ) + fadeIn(tween(200, delayMillis = 70, easing = FastOutSlowInEasing))) togetherWith
                                    (fadeOut(tween(120, easing = FastOutSlowInEasing)) + scaleOut(
                                        targetScale = 0.96f,
                                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                                    ))
                            } else {
                                (fadeIn(tween(220, delayMillis = 90, easing = FastOutSlowInEasing)) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = tween(220, delayMillis = 90, easing = FastOutSlowInEasing)
                                )) togetherWith (slideOutVertically(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    targetOffsetY = { (it * 0.16f).toInt() }
                                ) + fadeOut(tween(130, easing = FastOutSlowInEasing)))
                            }
                        },
                        label = "NowPlayingBodyTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { modeIdx ->
                        when (modeIdx) {
                            1 -> Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                KaraokeLyricsTab(
                                    track = track,
                                    playbackState = playbackState,
                                    positionMsFlow = positionMsFlow,
                                    lyricsState = lyricsState,
                                    bluetoothOffsetMs = bluetoothOffsetMs,
                                    reduceMotion = reduceMotion,
                                    onSeek = onSeek,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSkipPrev = onSkipPrev,
                                    onSkipNext = onSkipNext,
                                    onAdjustLyricOffset = onAdjustLyricOffset,
                                    onToggleTranslateLyrics = onToggleTranslateLyrics,
                                    onOpenBluetoothCalibration = onOpenDiagnostics
                                )
                            }

                            else -> SpotifyLiquidPlayerContent(
                                track = track,
                                playbackState = playbackState,
                                positionMsFlow = positionMsFlow,
                                lyricsState = lyricsState,
                                bluetoothOffsetMs = bluetoothOffsetMs,
                                queueSize = upcomingCount,
                                reduceMotion = reduceMotion,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeek = onSeek,
                                onSkipNext = onSkipNext,
                                onSkipPrev = onSkipPrev,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onOpenDiagnostics = onOpenDiagnostics,
                                onOpenLyrics = { innerTab = 1 },
                                onOpenQueue = { innerTab = 2 },
                                onToggleTranslateLyrics = onToggleTranslateLyrics,
                                isFavorite = isSaved,
                                savedTrackIds = savedTrackIds,
                                onToggleFavorite = { onOpenSaveToPlaylist(it) },
                                onOpenPlaylistPicker = { onOpenSaveToPlaylist(it) },
                                ambientTopColor = ambientTopTarget,
                                mixSecondTopColor = mixToTopState.value,
                                artistAbout = artistAbout,
                                nextTrack = nextTrack,
                                mixBlendDurationSec = mixBlendDurationSec,
                                isEngineMixing = isMixing,
                                mixArtworkState = effectiveMixArtworkState,
                                isPlaylistMixMode = isPlaylistMixMode,
                                navDirection = navDirection,
                                onOpenArtist = onOpenArtist
                            )
                        }
                    }

                }
            }
        }

        // Spotify-style Antrean expandable sheet (half-screen -> full-screen over unchanged Now Playing)
        if (track != null) {
            androidx.compose.animation.AnimatedVisibility(
                visible = innerTab == 2,
                enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(tween(160)),
                exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(180)
                ) + fadeOut(tween(140)),
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                QueueTabContent(
                    activeTrack = track,
                    playbackState = playbackState,
                    queue = queue,
                    autoQueueLoading = autoQueueLoading,
                    isPlaylistContext = isPlaylistContext,
                    playlistAutoplayEnabled = playlistAutoplayEnabled,
                    onTogglePlaylistAutoplay = onTogglePlaylistAutoplay,
                    reduceMotion = reduceMotion,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                    onDismissQueue = { innerTab = 0 },
                    onTogglePlayPause = onTogglePlayPause,
                    onToggleShuffle = onToggleShuffle,
                    onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                    onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                    onCancelSleepTimer = onCancelSleepTimer,
                    onPlay = {
                        onPlayQueueTrack(it)
                        innerTab = 0
                    },
                    onMove = onMoveQueueItem,
                    onMoveById = onMoveQueueItemById,
                    onRemove = onRemoveQueueItem,
                    onOpenArtist = onOpenArtist
                )
            }
        }
        }
        }
    }
}

@Composable
private fun PlayerMenuSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconTint: Color = Color.White.copy(alpha = 0.88f),
    labelColor: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DualMixArtworkStage(
    track: TrackEntity,
    nextTrack: TrackEntity?,
    playbackState: PlaybackSessionModel,
    mixArtworkState: MixArtworkState,
    isPlaylistMixMode: Boolean,
    navDirection: Int,
    ambientTopColor: Color,
    mixSecondTopColor: Color = ambientTopColor,
    artScale: Float,
    reduceMotion: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    horizontalInsetDp: androidx.compose.ui.unit.Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val canDual = !reduceMotion &&
        isPlaylistMixMode &&
        playbackState.playbackMode != com.spofy.app.core.state.PlaybackMode.REPEAT_ONE
    val studioFrom = mixArtworkState.fromTrack ?: track
    val studioTo = mixArtworkState.toTrack ?: nextTrack
    val mixPairKey = if (mixArtworkState.isActive && studioTo != null && studioTo.id != studioFrom.id) {
        "${studioFrom.id}->${studioTo.id}"
    } else {
        null
    }
    // Waveform-energy-driven promotion threshold computed by DualDeckStudioEngine across the real mix window.
    val promoteThresholdFrac = mixArtworkState.promoteThresholdFrac.coerceIn(0.22f, 0.85f)
    val promoteEarlyNow = mixArtworkState.isActive && mixPairKey != null && mixArtworkState.progress >= promoteThresholdFrac

    // Double-buffered persistent artwork slots (Slot A & Slot B) so Next/Prev/Promote NEVER swap URIs
    // inside an active AsyncImage and NEVER unmount the landed cover — zero-frame artwork blink.
    var stageMode by remember { mutableIntStateOf(0) } // 0=SINGLE, 1=SIDE_BY_SIDE, 2=PROMOTING
    var frontIsSlotA by remember { mutableStateOf(true) }
    var slotATrack by remember { mutableStateOf(track) }
    var slotBTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var promotedPairKey by remember { mutableStateOf<String?>(null) }
    var isSwipeActive by remember { mutableStateOf(false) }
    var activeSwipeDir by remember { mutableIntStateOf(1) }

    val outgoingTrack = if (frontIsSlotA) slotATrack else (slotBTrack ?: slotATrack)
    val incomingTrack = if (frontIsSlotA) slotBTrack else slotATrack

    fun setOutgoing(t: TrackEntity) {
        if (frontIsSlotA) slotATrack = t else slotBTrack = t
    }
    fun setIncoming(t: TrackEntity?) {
        if (frontIsSlotA) slotBTrack = t else if (t != null) slotATrack = t
    }

    val wantsSideBySide = canDual &&
        mixArtworkState.isActive &&
        mixPairKey != null &&
        !promoteEarlyNow &&
        promotedPairKey != mixPairKey
    val awaitPromotedTrackCatchup = promotedPairKey != null &&
        mixArtworkState.isActive &&
        mixPairKey == promotedPairKey

    val density = LocalDensity.current
    val context = LocalContext.current
    val preloadSizePx = remember(sizeDp, density) { with(density) { sizeDp.roundToPx().coerceAtLeast(32) } }

    // Warm both Coil memory cache and the hidden back slot texture before any skip or Studio mix starts.
    LaunchedEffect(nextTrack?.id, nextTrack?.artworkUri, preloadSizePx, context, stageMode, isSwipeActive, frontIsSlotA) {
        val upcoming = nextTrack
        val nextUri = upcoming?.artworkUri
        if (!nextUri.isNullOrBlank()) {
            val resolved = com.spofy.app.ui.components.optimizeArtworkUrlForSize(nextUri, preloadSizePx)
            val req = ImageRequest.Builder(context)
                .data(resolved)
                .memoryCacheKey(resolved)
                .size(preloadSizePx, preloadSizePx)
                .precision(Precision.INEXACT)
                .build()
            coil.Coil.imageLoader(context).enqueue(req)
        }
        if (stageMode == 0 && !isSwipeActive && upcoming != null && upcoming.id != outgoingTrack.id && incomingTrack?.id != upcoming.id) {
            setIncoming(upcoming)
        }
    }

    // Measured silky horizontal glide from the 0.25x slow-motion prototype:
    // L1 glides left & shrinks 1.00->0.475 FIRST (~190 ms head start).
    // L2 enters from offscreen right AT LARGE 0.96 scale (1.76x taller than L1 mid-flight)
    // and shrinks smoothly in exact lockstep with its X glide down to 0.475 beside L1.
    // Resolve pushes L1 left first, then L2 glides back to center (0.475->1.00).
    val silkySpring = remember {
        spring<Float>(dampingRatio = 0.96f, stiffness = 175f)
    }
    val entryL1Curve = remember { CubicBezierEasing(0.28f, 0.0f, 0.14f, 1.0f) }
    val entryL2Curve = remember { CubicBezierEasing(0.26f, 0.0f, 0.14f, 1.0f) }
    val swipeSpring = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 340f)
    }
    val l1Alpha = remember { Animatable(1.0f) }
    val l1SlideFraction = remember { Animatable(0f) }
    val l2Alpha = remember { Animatable(0.0f) }
    val l2SlideFraction = remember { Animatable(0f) }
    val swipeProgress = remember { Animatable(0f) }

    val latestNavDir by rememberUpdatedState(if (navDirection >= 0) 1 else -1)

    LaunchedEffect(canDual, wantsSideBySide, promoteEarlyNow, mixArtworkState.isActive, mixPairKey, track.id, studioFrom.id, studioTo?.id) {
        if (!mixArtworkState.isActive && promotedPairKey != null) {
            promotedPairKey = null
        }

        if (reduceMotion) {
            setOutgoing(track)
            setIncoming(null)
            stageMode = 0
            isSwipeActive = false
            promotedPairKey = null
            l1SlideFraction.snapTo(0f)
            l1Alpha.snapTo(1.0f)
            l2SlideFraction.snapTo(0f)
            l2Alpha.snapTo(0.0f)
            swipeProgress.snapTo(0f)
            return@LaunchedEffect
        }

        when {
            stageMode == 2 -> {
                val targetIncoming = incomingTrack
                val keepPromoting = targetIncoming != null && (
                    track.id == targetIncoming.id ||
                        (promotedPairKey != null && mixArtworkState.isActive && mixPairKey == promotedPairKey)
                    )
                if (keepPromoting) {
                    coroutineScope {
                        launch { l1SlideFraction.animateTo(2f, silkySpring) }
                        launch { l1Alpha.animateTo(0.0f, tween(300, easing = FastOutSlowInEasing)) }
                        launch {
                            delay(85L)
                            l2SlideFraction.animateTo(2f, silkySpring)
                        }
                        launch { l2Alpha.animateTo(1.0f, tween(160, easing = FastOutSlowInEasing)) }
                    }
                    // Atomic double-buffer flip: landed slot becomes the front slot with zero AsyncImage re-bind.
                    frontIsSlotA = !frontIsSlotA
                } else {
                    setOutgoing(track)
                }
                isSwipeActive = false
                l1SlideFraction.snapTo(0f)
                l1Alpha.snapTo(1.0f)
                l2SlideFraction.snapTo(0f)
                l2Alpha.snapTo(0.0f)
                swipeProgress.snapTo(0f)
                stageMode = 0
            }
            wantsSideBySide -> {
                isSwipeActive = false
                swipeProgress.snapTo(0f)
                val enteringSideBySide = stageMode != 1
                if (enteringSideBySide) {
                    if (outgoingTrack.id != studioFrom.id) setOutgoing(studioFrom)
                    setIncoming(studioTo)
                    l1SlideFraction.snapTo(0f)
                    l1Alpha.snapTo(1.0f)
                    l2SlideFraction.snapTo(0f)
                    l2Alpha.snapTo(1.0f)
                    stageMode = 1
                } else {
                    if (outgoingTrack.id != studioFrom.id) setOutgoing(studioFrom)
                    if (incomingTrack?.id != studioTo?.id) setIncoming(studioTo)
                }
                coroutineScope {
                    launch { l1SlideFraction.animateTo(1f, tween(660, easing = entryL1Curve)) }
                    launch { l1Alpha.animateTo(1.0f, tween(180, easing = FastOutSlowInEasing)) }
                    launch { l2Alpha.snapTo(1.0f) }
                    if (enteringSideBySide) {
                        launch {
                            delay(190L)
                            l2SlideFraction.animateTo(1f, tween(860, easing = entryL2Curve))
                        }
                    } else {
                        launch { l2SlideFraction.animateTo(1f, silkySpring) }
                    }
                }
            }
            stageMode == 1 -> {
                val targetIncoming = incomingTrack
                val shouldPromote = targetIncoming != null && (track.id == targetIncoming.id || promoteEarlyNow)
                if (shouldPromote) {
                    if (promoteEarlyNow) {
                        promotedPairKey = mixPairKey
                    }
                    stageMode = 2
                    coroutineScope {
                        launch { l1SlideFraction.animateTo(2f, silkySpring) }
                        launch { l1Alpha.animateTo(0.0f, tween(300, easing = FastOutSlowInEasing)) }
                        launch {
                            delay(85L)
                            l2SlideFraction.animateTo(2f, silkySpring)
                        }
                        launch { l2Alpha.animateTo(1.0f, tween(160, easing = FastOutSlowInEasing)) }
                    }
                    frontIsSlotA = !frontIsSlotA
                    l1SlideFraction.snapTo(0f)
                    l1Alpha.snapTo(1.0f)
                    l2SlideFraction.snapTo(0f)
                    l2Alpha.snapTo(0.0f)
                    stageMode = 0
                } else if (track.id == outgoingTrack.id) {
                    coroutineScope {
                        launch { l1SlideFraction.animateTo(0f, silkySpring) }
                        launch { l1Alpha.animateTo(1.0f, tween(200, easing = FastOutSlowInEasing)) }
                        launch { l2SlideFraction.animateTo(0f, silkySpring) }
                    }
                    l2Alpha.snapTo(0.0f)
                    stageMode = 0
                } else {
                    // User jumped to an unrelated track mid-mix: switch with smooth double-buffered 2D swipe.
                    val dir = latestNavDir
                    setIncoming(track)
                    activeSwipeDir = dir
                    isSwipeActive = true
                    stageMode = 0
                    l1SlideFraction.snapTo(0f)
                    l1Alpha.snapTo(1.0f)
                    l2SlideFraction.snapTo(0f)
                    l2Alpha.snapTo(1.0f)
                    swipeProgress.snapTo(0f)
                    swipeProgress.animateTo(1f, swipeSpring)
                    frontIsSlotA = !frontIsSlotA
                    isSwipeActive = false
                    swipeProgress.snapTo(0f)
                }
            }
            stageMode == 0 && track.id != outgoingTrack.id && !awaitPromotedTrackCatchup -> {
                // Smooth 2D horizontal swipe matching Next (+1: slide left) or Previous (-1: slide right).
                val continuingSameSwipe = isSwipeActive && incomingTrack?.id == track.id
                if (!continuingSameSwipe) {
                    val dir = latestNavDir
                    if (isSwipeActive && incomingTrack != null && incomingTrack.id != track.id) {
                        frontIsSlotA = !frontIsSlotA
                    }
                    setIncoming(track)
                    activeSwipeDir = dir
                    isSwipeActive = true
                    l1SlideFraction.snapTo(0f)
                    l1Alpha.snapTo(1.0f)
                    l2SlideFraction.snapTo(0f)
                    l2Alpha.snapTo(1.0f)
                    swipeProgress.snapTo(0f)
                }
                swipeProgress.animateTo(1f, swipeSpring)
                frontIsSlotA = !frontIsSlotA
                isSwipeActive = false
                swipeProgress.snapTo(0f)
            }
        }
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val gapPx = remember(density) { with(density) { 14.dp.toPx() } }
    val edgeBleedPadPx = remember(density) { with(density) { 16.dp.toPx() } }
    val horizontalInsetPx = remember(density, horizontalInsetDp) { with(density) { horizontalInsetDp.toPx() } }

    // Full-bleed viewport width so incoming artwork glides cleanly from outside the screen edges.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = artScale
                scaleY = artScale
            },
        contentAlignment = Alignment.Center
    ) {
        val fullW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val artCardPx = (fullW - horizontalInsetPx * 2f).coerceAtLeast(1f)
        val artCardDp = with(density) { artCardPx.toDp() }
        val sideScale = 0.475f
        val l2EntryScale = 1.05f
        val sideCardPx = artCardPx * sideScale
        val sideHalfOffsetPx = sideCardPx * 0.5f + gapPx * 0.5f
        val offscreenRightPx = fullW * 0.5f + artCardPx * (l2EntryScale * 0.5f) + edgeBleedPadPx
        val offscreenLeftPx = -(fullW * 0.5f + sideCardPx * 0.5f + edgeBleedPadPx)
        val swipeDistancePx = artCardPx + horizontalInsetPx + with(density) { 12.dp.toPx() }
        val showMixLayers = stageMode != 0 || wantsSideBySide

        // Persistent double-buffered slots (A and B) stay mounted so landed artwork NEVER blinks.
        val slotATrackResolved = slotATrack
        val slotBTrackResolved = slotBTrack ?: (if (wantsSideBySide) studioTo else nextTrack)
        val slotAIsFront = frontIsSlotA
        val slotAVisible = slotAIsFront || isSwipeActive || (canDual && showMixLayers)
        val slotBVisible = slotBTrackResolved != null && (!slotAIsFront || isSwipeActive || (canDual && showMixLayers))
        val slotAPlaceholder = (if (slotAIsFront) ambientTopColor else mixSecondTopColor).copy(alpha = 0.35f)
        val slotBPlaceholder = (if (!slotAIsFront) ambientTopColor else mixSecondTopColor).copy(alpha = 0.35f)

        // Slot A
        Box(
            modifier = Modifier
                .zIndex(if (!slotAIsFront) 1f else 0f)
                .size(artCardDp)
                .graphicsLayer {
                    if (!slotAVisible) {
                        alpha = 0f
                        translationX = offscreenRightPx
                        scaleX = 1.0f
                        scaleY = 1.0f
                        shadowElevation = 0f
                    } else if (slotAIsFront) {
                        if (isSwipeActive) {
                            val p = swipeProgress.value
                            translationX = -activeSwipeDir * swipeDistancePx * p
                            scaleX = 1.0f
                            scaleY = 1.0f
                            alpha = 1.0f
                            shadowElevation = 10.dp.toPx()
                        } else {
                            val f = l1SlideFraction.value
                            val s = if (f <= 1f) {
                                1.0f + (sideScale - 1.0f) * f
                            } else {
                                sideScale + (0.44f - sideScale) * (f - 1f)
                            }
                            translationX = if (f <= 1f) {
                                -sideHalfOffsetPx * f
                            } else {
                                -sideHalfOffsetPx + (offscreenLeftPx + sideHalfOffsetPx) * (f - 1f)
                            }
                            scaleX = s
                            scaleY = s
                            alpha = l1Alpha.value
                            shadowElevation = 14.dp.toPx()
                        }
                    } else {
                        if (isSwipeActive) {
                            val p = swipeProgress.value
                            translationX = activeSwipeDir * swipeDistancePx * (1f - p)
                            scaleX = 1.0f
                            scaleY = 1.0f
                            alpha = 1.0f
                            shadowElevation = 10.dp.toPx()
                        } else {
                            val f = l2SlideFraction.value
                            val s = if (f <= 1f) {
                                l2EntryScale + (sideScale - l2EntryScale) * f
                            } else {
                                sideScale + (1.0f - sideScale) * (f - 1f)
                            }
                            translationX = if (f <= 1f) {
                                offscreenRightPx + (sideHalfOffsetPx - offscreenRightPx) * f
                            } else {
                                sideHalfOffsetPx * (2f - f)
                            }
                            scaleX = s
                            scaleY = s
                            alpha = if (f <= 0.001f && stageMode == 1) 0f else l2Alpha.value
                            shadowElevation = 14.dp.toPx()
                        }
                    }
                    this.shape = shape
                    this.clip = false
                }
                .clip(shape)
                .background(slotAPlaceholder),
            contentAlignment = Alignment.Center
        ) {
            if (!slotATrackResolved.artworkUri.isNullOrBlank()) {
                SpofyArtworkImage(
                    uri = slotATrackResolved.artworkUri,
                    contentDescription = "Artwork ${slotATrackResolved.title}",
                    sizeDp = sizeDp,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF9A9AA6),
                    modifier = Modifier.size(if (sizeDp > 330.dp) 72.dp else 56.dp)
                )
            }
        }

        // Slot B
        if (slotBTrackResolved != null) {
            Box(
                modifier = Modifier
                    .zIndex(if (slotAIsFront) 1f else 0f)
                    .size(artCardDp)
                    .graphicsLayer {
                        if (!slotBVisible) {
                            alpha = 0f
                            translationX = offscreenRightPx
                            scaleX = 1.0f
                            scaleY = 1.0f
                            shadowElevation = 0f
                        } else if (!slotAIsFront) {
                            if (isSwipeActive) {
                                val p = swipeProgress.value
                                translationX = -activeSwipeDir * swipeDistancePx * p
                                scaleX = 1.0f
                                scaleY = 1.0f
                                alpha = 1.0f
                                shadowElevation = 10.dp.toPx()
                            } else {
                                val f = l1SlideFraction.value
                                val s = if (f <= 1f) {
                                    1.0f + (sideScale - 1.0f) * f
                                } else {
                                    sideScale + (0.44f - sideScale) * (f - 1f)
                                }
                                translationX = if (f <= 1f) {
                                    -sideHalfOffsetPx * f
                                } else {
                                    -sideHalfOffsetPx + (offscreenLeftPx + sideHalfOffsetPx) * (f - 1f)
                                }
                                scaleX = s
                                scaleY = s
                                alpha = l1Alpha.value
                                shadowElevation = 14.dp.toPx()
                            }
                        } else {
                            if (isSwipeActive) {
                                val p = swipeProgress.value
                                translationX = activeSwipeDir * swipeDistancePx * (1f - p)
                                scaleX = 1.0f
                                scaleY = 1.0f
                                alpha = 1.0f
                                shadowElevation = 10.dp.toPx()
                            } else {
                                val f = l2SlideFraction.value
                                val s = if (f <= 1f) {
                                    l2EntryScale + (sideScale - l2EntryScale) * f
                                } else {
                                    sideScale + (1.0f - sideScale) * (f - 1f)
                                }
                                translationX = if (f <= 1f) {
                                    offscreenRightPx + (sideHalfOffsetPx - offscreenRightPx) * f
                                } else {
                                    sideHalfOffsetPx * (2f - f)
                                }
                                scaleX = s
                                scaleY = s
                                alpha = if (f <= 0.001f && stageMode == 1) 0f else l2Alpha.value
                                shadowElevation = 14.dp.toPx()
                            }
                        }
                        this.shape = shape
                        this.clip = false
                    }
                    .clip(shape)
                    .background(slotBPlaceholder),
                contentAlignment = Alignment.Center
            ) {
                if (!slotBTrackResolved.artworkUri.isNullOrBlank()) {
                    SpofyArtworkImage(
                        uri = slotBTrackResolved.artworkUri,
                        contentDescription = "Artwork ${slotBTrackResolved.title}",
                        sizeDp = sizeDp,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF9A9AA6),
                        modifier = Modifier.size(if (sizeDp > 330.dp) 72.dp else 56.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotifyLiquidPlayerContent(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>?,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    queueSize: Int,
    reduceMotion: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleTranslateLyrics: () -> Unit = {},
    isFavorite: Boolean = false,
    savedTrackIds: Set<String> = emptySet(),
    onToggleFavorite: (TrackEntity) -> Unit = {},
    onOpenPlaylistPicker: (TrackEntity) -> Unit = {},
    ambientTopColor: Color = Color(0xFF1F222A),
    mixSecondTopColor: Color = ambientTopColor,
    artistAbout: ArtistAboutState = ArtistAboutState(),
    nextTrack: TrackEntity? = null,
    mixBlendDurationSec: Int = 0,
    isEngineMixing: Boolean = false,
    mixArtworkState: MixArtworkState = MixArtworkState(),
    isPlaylistMixMode: Boolean = false,
    isPlaylistContext: Boolean = false,
    playlistAutoplayEnabled: Boolean = true,
    onTogglePlaylistAutoplay: (Boolean) -> Unit = {},
    navDirection: Int = 1,
    onOpenArtist: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var controlsColumnTopInScrollPx by remember(track.id) { mutableIntStateOf(0) }
    var transportBottomInControlsPx by remember(track.id) { mutableIntStateOf(0) }
    var stickyHeaderHeightPx by remember { mutableIntStateOf(0) }
    val fallbackStickyThresholdPx = remember(density) { with(density) { 540.dp.roundToPx() } }
    val stickyHeaderMarginPx = remember(density) { with(density) { 4.dp.roundToPx() } }
    // Appear strictly after the inline big Play button scrolls completely beneath the sticky bar.
    val showStickyMiniHeader by remember {
        derivedStateOf {
            val measuredBottom = controlsColumnTopInScrollPx + transportBottomInControlsPx
            val triggerPx = if (controlsColumnTopInScrollPx > 0 && transportBottomInControlsPx > 0) {
                (measuredBottom - stickyHeaderHeightPx + stickyHeaderMarginPx).coerceAtLeast(1)
            } else {
                fallbackStickyThresholdPx
            }
            scrollState.value >= triggerPx
        }
    }
    // Switch track metadata mid-hold while both covers are still side by side (matching video 00:01 -> 00:02).
    val promoteThresholdFrac = mixArtworkState.promoteThresholdFrac.coerceIn(0.22f, 0.85f)
    val metaSwitchThreshold = (promoteThresholdFrac * 0.45f).coerceIn(0.18f, 0.42f)
    val promotedColorTarget = if (isPlaylistMixMode && mixArtworkState.isActive && mixArtworkState.progress >= metaSwitchThreshold) {
        mixSecondTopColor
    } else {
        ambientTopColor
    }
    val activeContentTopColor by animateColorAsState(
        targetValue = promotedColorTarget,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "ActiveContentTopColor"
    )
    val stickyHeaderBg = lerp(activeContentTopColor, Color(0xFF0A0B0E), 0.30f)
    val lyricCardBg = lerp(activeContentTopColor, Color(0xFF2E2E2E), 0.72f)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val totalMs = (if (playbackState.durationMs > 0L) playbackState.durationMs else track.durationMs).coerceAtLeast(1L)
    val liveLines = lyricsState.parsed.lines

    val displayedTrack = if (isPlaylistMixMode && mixArtworkState.isActive) {
        if (mixArtworkState.progress >= metaSwitchThreshold) {
            mixArtworkState.toTrack ?: track
        } else {
            mixArtworkState.fromTrack ?: track
        }
    } else {
        track
    }
    val displayedIsSaved = if (displayedTrack.id == track.id) {
        isFavorite
    } else {
        displayedTrack.id in savedTrackIds
    }

    val hasPlaybackError = playbackState.state == PlaybackLifecycleState.ERROR && playbackState.errorMessage != null
    val artWidthFraction by animateFloatAsState(
        targetValue = if (hasPlaybackError) 0.76f else 1.0f,
        animationSpec = if (reduceMotion) tween(1) else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "ArtErrorFitFraction"
    )
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying || reduceMotion) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "ArtBreathingScale"
    )

    val cfg = LocalConfiguration.current
    val isCompactLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenHeightDp < 600

    if (isCompactLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            DualMixArtworkStage(
                track = track,
                nextTrack = nextTrack,
                playbackState = playbackState,
                mixArtworkState = mixArtworkState,
                isPlaylistMixMode = isPlaylistMixMode,
                navDirection = navDirection,
                ambientTopColor = ambientTopColor,
                mixSecondTopColor = mixSecondTopColor,
                artScale = artScale,
                reduceMotion = reduceMotion,
                sizeDp = 320.dp,
                cornerRadius = 12.dp,
                horizontalInsetDp = 0.dp,
                modifier = Modifier
                    .fillMaxHeight(0.88f)
                    .aspectRatio(1f)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = displayedTrack.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = displayedTrack.artist,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                            color = Color(0xFFB8B8C2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(displayedTrack.artist) }
                                .padding(vertical = 2.dp)
                        )
                    }
                    IconButton(
                        onClick = { onOpenPlaylistPicker(displayedTrack) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (displayedIsSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                            contentDescription = if (displayedIsSaved) "Tersimpan di playlist atau disukai" else "Tambahkan ke playlist atau disukai",
                            tint = if (displayedIsSaved) Color(0xFF1ED760) else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                PlayerProgressSection(
                    trackId = track.id,
                    playbackState = playbackState,
                    positionMsFlow = positionMsFlow,
                    lyricsState = lyricsState,
                    bluetoothOffsetMs = bluetoothOffsetMs,
                    isPlaying = isPlaying,
                    totalMs = totalMs,
                    isDragging = isDragging,
                    dragFraction = dragFraction,
                    onDraggingChange = { isDragging = it },
                    onDragFractionChange = { dragFraction = it },
                    onSeek = onSeek
                )

                Spacer(modifier = Modifier.height(6.dp))

                PlayerTransportControls(
                    playbackState = playbackState,
                    reduceMotion = reduceMotion,
                    isPlaylistMixMode = isPlaylistMixMode,
                    onToggleShuffle = onToggleShuffle,
                    onSkipPrev = onSkipPrev,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipNext = onSkipNext,
                    onCycleRepeat = onCycleRepeat
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenDiagnostics)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SpeakerGroup,
                            contentDescription = "Perangkat Audio & EQ",
                            tint = Color(0xFF1ED760),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Audio & Equalizer",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFE0E0E6)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenLyrics, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = "Lirik",
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = onOpenQueue, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Antrean ($queueSize)",
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // Full-width artwork stage: Studio-timed Side-by-Side on mixed playlists, fast 2D swipe elsewhere
        DualMixArtworkStage(
            track = track,
            nextTrack = nextTrack,
            playbackState = playbackState,
            mixArtworkState = mixArtworkState,
            isPlaylistMixMode = isPlaylistMixMode,
            navDirection = navDirection,
            ambientTopColor = ambientTopColor,
            mixSecondTopColor = mixSecondTopColor,
            artScale = artScale,
            reduceMotion = reduceMotion,
            sizeDp = 360.dp,
            cornerRadius = 16.dp,
            horizontalInsetDp = if (hasPlaybackError) 56.dp else 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (hasPlaybackError) 4.dp else 8.dp)
                .graphicsLayer {
                    val measuredBottom = controlsColumnTopInScrollPx + transportBottomInControlsPx
                    val denom = (if (measuredBottom > 0) measuredBottom else fallbackStickyThresholdPx)
                        .toFloat()
                        .coerceAtLeast(1f)
                    val p = (scrollState.value.toFloat() / denom).coerceIn(0f, 1f)
                    val scrollScale = 1f - p * 0.14f
                    scaleX = scrollScale
                    scaleY = scrollScale
                    alpha = 1f - p * 0.45f
                    translationY = p * 22.dp.toPx()
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onPlaced { coords ->
                    val topY = coords.positionInParent().y.roundToInt()
                    if (topY > 0 && topY != controlsColumnTopInScrollPx) {
                        controlsColumnTopInScrollPx = topY
                    }
                }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

        Spacer(modifier = Modifier.height(14.dp))

        // Spotify Mix Track Info Row: small rounded thumbnail + Title/Artist (switches to Track 2 while both covers stay side by side) + Save Check
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedContent(
                targetState = displayedTrack,
                transitionSpec = {
                    if (reduceMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    else fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(180, easing = FastOutSlowInEasing))
                },
                label = "MixTrackMetaCrossfade",
                modifier = Modifier.weight(1f)
            ) { meta ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF23252A)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!meta.artworkUri.isNullOrBlank()) {
                            SpofyArtworkImage(
                                uri = meta.artworkUri,
                                contentDescription = "Thumbnail ${meta.title}",
                                sizeDp = 44.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color(0xFF9A9AA6),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = meta.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = meta.artist,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                            color = Color(0xFFB8B8C2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(meta.artist) }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = { onOpenPlaylistPicker(displayedTrack) },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (displayedIsSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                    contentDescription = if (displayedIsSaved) "Tersimpan di playlist atau disukai" else "Tambahkan ke playlist atau disukai",
                    tint = if (displayedIsSaved) Color(0xFF1ED760) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        if (hasPlaybackError) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = colors.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = playbackState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                        color = colors.onError,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = colors.errorPrimary,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause)
                    ) {
                        Text(
                            text = "Coba Lagi",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onErrorPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Sleek Thin Spotify Liquid Glass Scrubber + Timestamps (isolated leaf prevents full-player recomposition at 15 Hz)
        PlayerProgressSection(
            trackId = track.id,
            playbackState = playbackState,
            positionMsFlow = positionMsFlow,
            lyricsState = lyricsState,
            bluetoothOffsetMs = bluetoothOffsetMs,
            isPlaying = isPlaying,
            totalMs = totalMs,
            isDragging = isDragging,
            dragFraction = dragFraction,
            onDraggingChange = { isDragging = it },
            onDragFractionChange = { dragFraction = it },
            onSeek = onSeek
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Spotify Borderless Open Transport Controls with Apple Liquid Glass Crystal Halo Play Circle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onPlaced { coords ->
                    val bottomY = (coords.positionInParent().y + coords.size.height).roundToInt()
                    if (bottomY > 0 && bottomY != transportBottomInControlsPx) {
                        transportBottomInControlsPx = bottomY
                    }
                }
        ) {
            PlayerTransportControls(
                playbackState = playbackState,
                reduceMotion = reduceMotion,
                isPlaylistMixMode = isPlaylistMixMode,
                onToggleShuffle = onToggleShuffle,
                onSkipPrev = onSkipPrev,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                onCycleRepeat = onCycleRepeat
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom Utility Row (matching Spotify's Output / Share / Queue strip)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenDiagnostics)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SpeakerGroup,
                    contentDescription = "Perangkat Audio & EQ",
                    tint = Color(0xFF1ED760),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Audio & Equalizer",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFE0E0E6)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenQueue, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Antrean ($queueSize)",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Spotify-matched Pratinjau lirik card (translate circle top-right, 5 bold lines, white pill bottom-left)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(lyricCardBg)
                .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenLyrics)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pratinjau lirik",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                    val isTranslatedActive = lyricsState.showTranslation && lyricsState.translationError == null
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .tactileClickable(
                                reduceMotion = reduceMotion,
                                enabled = liveLines.isNotEmpty()
                            ) { onToggleTranslateLyrics() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (lyricsState.isTranslating) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 1.8.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = if (isTranslatedActive) "Tampilkan lirik asli" else "Terjemahkan lirik",
                                tint = when {
                                    isTranslatedActive -> colors.accentPrimary
                                    lyricsState.showTranslation -> Color(0xFFFF7B7B)
                                    else -> Color.White.copy(alpha = 0.92f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                when {
                    lyricsState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Mengambil lirik tersinkronisasi...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFC4C4CC)
                            )
                        }
                    }
                    liveLines.isEmpty() -> {
                        Text(
                            text = lyricsState.errorMessage ?: "Lirik belum tersedia untuk lagu ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC4C4CC),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        PlayerLyricsPreviewLines(
                            trackId = track.id,
                            playbackState = playbackState,
                            positionMsFlow = positionMsFlow,
                            lyricsState = lyricsState,
                            bluetoothOffsetMs = bluetoothOffsetMs,
                            isPlaying = isPlaying,
                            reduceMotion = reduceMotion
                        )
                    }
                }

                Surface(
                    color = Color.White,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = "Tampilkan lirik",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }

        // Spotify-style enlarged Tentang artis card (hero banner + verified name + real subscriber count & bio)
        if (track.artist.isNotBlank()) {
            val matchesTrackArtist = artistAbout.artistName.equals(track.artist, ignoreCase = true) ||
                artistAbout.artistName.isNotBlank() && track.artist.contains(artistAbout.artistName, ignoreCase = true)
            val heroArtUri = (if (matchesTrackArtist) artistAbout.artworkUri else null)
                ?.takeIf { it.isNotBlank() }
                ?: track.artworkUri
            val subscriberLabel = if (matchesTrackArtist && artistAbout.subscriberCount > 0L) {
                val count = artistAbout.subscriberCount
                val jt = count / 1_000_000.0
                if (jt >= 1.0) "%.1f jt pelanggan".format(jt) else "${count / 1_000L} rb pelanggan"
            } else null
            val bioText = if (matchesTrackArtist) artistAbout.description.trim() else ""

            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF212124),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(track.artist) }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp)
                            .background(Color(0xFF2C2C30))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.4f),
                            modifier = Modifier
                                .size(56.dp)
                                .align(Alignment.Center)
                        )
                        if (!heroArtUri.isNullOrBlank()) {
                            SpofyArtworkImage(
                                uri = heroArtUri,
                                contentDescription = track.artist,
                                sizeDp = 400.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color(0xB3000000), Color.Transparent)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0xE6212124))
                                    )
                                )
                        )
                        Text(
                            text = "Tentang artis",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Artis terverifikasi",
                                tint = Color(0xFF4BA3FF),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (subscriberLabel != null) {
                            Text(
                                text = subscriberLabel,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                ),
                                color = Color(0xFFE0E0E5)
                            )
                        }
                        if (bioText.isNotBlank()) {
                            Text(
                                text = bioText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                ),
                                color = Color(0xFFB8B8C0),
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (matchesTrackArtist && artistAbout.isLoading) {
                                    "Memuat profil artis..."
                                } else {
                                    "Jelajahi lagu populer, album, dan rilis terbaru dari ${track.artist}."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                ),
                                color = Color(0xFFB8B8C0),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = "Lihat profil artis",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                ),
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Buka halaman artis",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        }
    }

        // Spotify-parity sticky compact mini-header + white bottom progress hairline on scroll
        AnimatedVisibility(
            visible = showStickyMiniHeader,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { stickyHeaderHeightPx = it.height }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(stickyHeaderBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onOpenPlaylistPicker(displayedTrack) }, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = if (displayedIsSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                            contentDescription = if (displayedIsSaved) "Tersimpan di playlist atau disukai" else "Tambahkan ke playlist atau disukai",
                            tint = if (displayedIsSaved) Color(0xFF1ED760) else Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                StickyHeaderProgressBar(
                    trackId = track.id,
                    playbackState = playbackState,
                    positionMsFlow = positionMsFlow,
                    lyricsState = lyricsState,
                    bluetoothOffsetMs = bluetoothOffsetMs,
                    isPlaying = isPlaying,
                    totalMs = totalMs,
                    isDragging = isDragging,
                    dragFraction = dragFraction
                )
            }
        }
    }
}

@Composable
private fun KaraokeLyricsTab(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>?,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
    onToggleTranslateLyrics: () -> Unit = {},
    onOpenBluetoothCalibration: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var manualPauseAutoScroll by remember(track.id) { mutableStateOf(false) }
    var showSyncControls by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        listState.scrollToItem(0)
    }

    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val totalMs = (if (playbackState.durationMs > 0L) playbackState.durationMs else track.durationMs).coerceAtLeast(1L)
    val effectivePosState = if (positionMsFlow != null) {
        rememberSmoothPositionMs(positionMsFlow, isPlaying, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs = 66L, trackKey = track.id)
    } else {
        rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs, throttleMs = 66L)
    }
    val lines = lyricsState.parsed.lines
    // derivedStateOf guarantees KaraokeLyricsTab recomposes only when the active line changes, not at 15 Hz
    val rawActiveIdx by remember(effectivePosState, lyricsState) {
        derivedStateOf {
            resolveActiveLyricIndex(lyricsState, effectivePosState.value)
        }
    }
    val isSynced = lyricsState.parsed.tier != SyncTier.PLAIN && lines.isNotEmpty()
    // For synced lyrics, keep intro gracefully lit on line 0; for unsynced plain lyrics stay completely still.
    val visualFocusIdx = if (isSynced) {
        if (rawActiveIdx >= 0) rawActiveIdx else if (lines.isNotEmpty()) 0 else -1
    } else {
        -1
    }

    LaunchedEffect(rawActiveIdx, manualPauseAutoScroll, isSynced) {
        if (isSynced && !manualPauseAutoScroll && rawActiveIdx >= 0 && rawActiveIdx < lines.size) {
            val viewportH = listState.layoutInfo.viewportSize.height
            val centerOffset = if (viewportH > 0) -(viewportH / 3) else 0
            listState.animateScrollToItem(rawActiveIdx, scrollOffset = centerOffset)
        }
    }

    val userDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(userDragged) {
        if (userDragged) {
            manualPauseAutoScroll = true
        } else if (manualPauseAutoScroll) {
            delay(4_000L)
            manualPauseAutoScroll = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (lyricsState.isLoading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        } else if (lines.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    title = "Lirik tidak tersedia",
                    message = lyricsState.errorMessage ?: "Lirik tersinkronisasi belum tersedia untuk lagu ini.",
                    icon = Icons.Rounded.Lyrics
                )
            }
        } else {
            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 56.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (!isSynced) {
                        item(key = "plain_lyrics_notice", contentType = "notice") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "Lirik tidak tersinkronisasi",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    itemsIndexed(
                        items = lines,
                        key = { idx, line -> "lyr_${idx}_${line.startMs}" },
                        contentType = { _, _ -> "lyric_line" }
                    ) { idx, line ->
                        val isActive = isSynced && idx == rawActiveIdx
                        val isIntroFocus = isSynced && rawActiveIdx < 0 && idx == 0
                        val dist = if (visualFocusIdx >= 0) kotlin.math.abs(idx - visualFocusIdx) else 3
                        val targetScale = when {
                            reduceMotion || !isSynced -> 1.0f
                            isActive -> 1.0f
                            isIntroFocus -> 0.98f
                            dist == 1 -> 0.94f
                            dist == 2 -> 0.91f
                            else -> 0.89f
                        }
                        val targetAlpha = when {
                            !isSynced -> 0.90f
                            isActive -> 1.0f
                            isIntroFocus -> 0.82f
                            dist == 1 -> 0.54f
                            dist == 2 -> 0.34f
                            else -> 0.20f
                        }

                        val lineScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = if (reduceMotion) tween(1) else spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessLow
                            ),
                            label = "SpicetifyLineScale"
                        )
                        val lineAlpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = if (reduceMotion) tween(1) else tween(300),
                            label = "SpicetifyLineAlpha"
                        )
                        val lineShiftY by animateDpAsState(
                            targetValue = if (isActive && !reduceMotion) (-2).dp else 0.dp,
                            animationSpec = if (reduceMotion) tween(1) else spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessLow
                            ),
                            label = "SpicetifyLineShift"
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = lineScale
                                    scaleY = lineScale
                                    alpha = lineAlpha
                                    translationY = lineShiftY.toPx()
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = isSynced) { onSeek(line.startMs) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            val lyricStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = if (!isSynced) 21.sp else if (isActive || isIntroFocus) 27.sp else 24.sp,
                                lineHeight = if (!isSynced) 29.sp else if (isActive || isIntroFocus) 35.sp else 32.sp,
                                fontWeight = if (!isSynced) FontWeight.SemiBold else FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp
                            )
                            val translatedLine = if (lyricsState.showTranslation) {
                                lyricsState.translatedLines.getOrNull(idx)?.takeIf { it.isNotBlank() && !it.equals(line.text.trim(), ignoreCase = true) }
                            } else {
                                null
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (isActive && isSynced) {
                                    ActiveKaraokeLyricText(
                                        text = line.text,
                                        startMs = line.startMs,
                                        endMs = line.endMs,
                                        effectivePosState = effectivePosState,
                                        style = lyricStyle
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        style = lyricStyle,
                                        color = Color.White
                                    )
                                }
                                if (translatedLine != null) {
                                    Text(
                                        text = translatedLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = if (isActive || isIntroFocus) 16.sp else 14.sp,
                                            lineHeight = if (isActive || isIntroFocus) 22.sp else 19.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = Color.White.copy(alpha = if (isActive || isIntroFocus) 0.78f else 0.50f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isSynced && manualPauseAutoScroll && rawActiveIdx >= 0) {
                    Surface(
                        color = Color.White,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .tactileClickable(reduceMotion = reduceMotion) {
                                manualPauseAutoScroll = false
                            }
                    ) {
                        Text(
                            text = "Lanjutkan ke baris aktif",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Subtle inline retry pill positioned cleanly above the progress bar (never blocks lyrics at top)
        AnimatedVisibility(
            visible = lines.isNotEmpty() && lyricsState.showTranslation && !lyricsState.translationError.isNullOrBlank(),
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onToggleTranslateLyrics)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Gagal memuat terjemahan",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Coba lagi",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.accentPrimary
                    )
                }
            }
        }

        // Collapsible floating Sync drawer (replaces clunky permanent debug bar)
        AnimatedVisibility(visible = showSyncControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onAdjustLyricOffset(-100) }) {
                        Text("-100", color = Color.White)
                    }
                    Text(
                        text = "${lyricsState.trackOffsetMs} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    TextButton(onClick = { onAdjustLyricOffset(+100) }) {
                        Text("+100", color = Color.White)
                    }
                }
                TextButton(onClick = onOpenBluetoothCalibration) {
                    Text("BT ${bluetoothOffsetMs} ms", color = colors.accentPrimary)
                }
            }
        }

        // Clean Spotify/Spicetify bottom mini-transport inside lyrics view (isolated progress leaf)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LyricsBottomProgressBar(
                effectivePosState = effectivePosState,
                trackOffsetMs = lyricsState.trackOffsetMs,
                bluetoothOffsetMs = bluetoothOffsetMs,
                totalMs = totalMs
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (showSyncControls) 0.22f else 0.10f))
                            .tactileClickable(reduceMotion = reduceMotion) { showSyncControls = !showSyncControls }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (lyricsState.trackOffsetMs == 0) "Sync" else "Sync ${lyricsState.trackOffsetMs}ms",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    IconButton(onClick = onSkipPrev, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    val isTranslatedActive = lyricsState.showTranslation && lyricsState.translationError == null
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, enabled = lines.isNotEmpty()) {
                                onToggleTranslateLyrics()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (lyricsState.isTranslating) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = if (isTranslatedActive) "Tampilkan lirik asli" else "Terjemahkan lirik",
                                    tint = when {
                                        isTranslatedActive -> Color(0xFF1ED760)
                                        lyricsState.showTranslation -> Color(0xFFFF7B7B)
                                        else -> Color.White.copy(alpha = 0.72f)
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                                if (isTranslatedActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1ED760))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueTabContent(
    activeTrack: TrackEntity,
    playbackState: PlaybackSessionModel,
    queue: List<TrackEntity>,
    autoQueueLoading: Boolean,
    isPlaylistContext: Boolean = false,
    playlistAutoplayEnabled: Boolean = true,
    onTogglePlaylistAutoplay: (Boolean) -> Unit = {},
    reduceMotion: Boolean,
    sleepTimerRemainingMs: Long?,
    sleepTimerEndOfTrack: Boolean,
    onDismissQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onPlay: (TrackEntity) -> Unit,
    onMove: (Int, Int) -> Unit,
    onMoveById: ((String, String?) -> Unit)? = null,
    onRemove: (String) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val uniqueQueue = remember(queue) { queue.distinctBy { it.id } }
    val upcomingQueue = remember(uniqueQueue, activeTrack.id) {
        val curIdx = uniqueQueue.indexOfFirst { it.id == activeTrack.id }
        if (curIdx >= 0) uniqueQueue.drop(curIdx + 1)
        else uniqueQueue.filterNot { it.id == activeTrack.id }
    }
    val latestUpcomingQueue by rememberUpdatedState(upcomingQueue)
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val isShuffle = playbackState.playbackMode == PlaybackMode.SHUFFLE
    val isTimerActive = sleepTimerRemainingMs != null || sleepTimerEndOfTrack
    var showTimerSheet by remember { mutableStateOf(false) }

    var draggedTrackId by remember { mutableStateOf<String?>(null) }
    var dragInitialTopPx by remember { mutableFloatStateOf(0f) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var dragItemHeightPx by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    var dragStartUpIdx by remember { mutableIntStateOf(-1) }
    var localUpcoming by remember { mutableStateOf(upcomingQueue) }
    val latestLocalUpcoming by rememberUpdatedState(localUpcoming)
    var pendingDropIds by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(upcomingQueue, draggedTrackId) {
        if (draggedTrackId != null && upcomingQueue.none { it.id == draggedTrackId }) {
            draggedTrackId = null
            dragStartUpIdx = -1
            dragDeltaY = 0f
        }
        if (draggedTrackId == null) {
            val expected = pendingDropIds
            if (expected == null || upcomingQueue.map { it.id } == expected) {
                pendingDropIds = null
                localUpcoming = upcomingQueue
            } else {
                // Fallback sync in case parent rejected or altered the move
                delay(350L)
                if (draggedTrackId == null) {
                    pendingDropIds = null
                    localUpcoming = upcomingQueue
                }
            }
        }
    }
    val latestQueue by rememberUpdatedState(queue)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnMoveById by rememberUpdatedState(onMoveById)
    val listState = rememberLazyListState()
    val sheetScope = rememberCoroutineScope()
    // Single synchronous offset relative to half-screen (0f = half, -travelPx = full, +collapsedPx = dismissed).
    var sheetOffsetFromHalfPx by remember { mutableFloatStateOf(0f) }
    var isQueueMostlyExpanded by remember { mutableStateOf(false) }
    var queueAnimJob by remember { mutableStateOf<Job?>(null) }
    var queueDismissDispatched by remember { mutableStateOf(false) }
    var lastSwapWallMs by remember { mutableLongStateOf(0L) }
    val maxAutoScrollEdgePx = remember(density) { with(density) { 22.dp.toPx() } }
    val collapsedAutoMinPxPerSec = remember(density) { with(density) { 22.dp.toPx() } }
    val collapsedAutoMaxPxPerSec = remember(density) { with(density) { 76.dp.toPx() } }
    val expandedAutoMinPxPerSec = remember(density) { with(density) { 28.dp.toPx() } }
    val expandedAutoMaxPxPerSec = remember(density) { with(density) { 120.dp.toPx() } }

    LaunchedEffect(draggedTrackId) {
        val activeDragId = draggedTrackId ?: return@LaunchedEffect
        val key = "q_$activeDragId"
        var lastNanos = 0L
        while (draggedTrackId == activeDragId) {
            val frameNanos = withFrameNanos { it }
            val dtSec = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.004f, 0.032f)
            lastNanos = frameNanos
            val layout = listState.layoutInfo
            val viewportH = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val info = layout.visibleItemsInfo.firstOrNull { it.key == key }
            val itemH = info?.size?.toFloat() ?: dragItemHeightPx
            if (info != null) dragItemHeightPx = itemH
            // Require meaningful drag distance before arming auto-scroll so half-screen 1-row drags never run away
            if (kotlin.math.abs(dragDeltaY) < itemH * 0.45f) continue
            val edgeZone = maxAutoScrollEdgePx.coerceAtMost(viewportH * 0.12f)
            val maxTop = (layout.viewportEndOffset - itemH).coerceAtLeast(layout.viewportStartOffset.toFloat())
            val desiredTop = (dragInitialTopPx + dragDeltaY).coerceIn(layout.viewportStartOffset.toFloat(), maxTop)
            val topDist = (desiredTop - layout.viewportStartOffset).coerceAtLeast(0f)
            val bottomDist = (layout.viewportEndOffset - (desiredTop + itemH)).coerceAtLeast(0f)
            val isExpanded = isQueueMostlyExpanded
            val minSpeed = if (isExpanded) expandedAutoMinPxPerSec else collapsedAutoMinPxPerSec
            val maxSpeed = if (isExpanded) expandedAutoMaxPxPerSec else collapsedAutoMaxPxPerSec
            val speedPxPerSec = when {
                topDist < edgeZone && dragDeltaY < 0f && listState.canScrollBackward -> {
                    val t = (1f - topDist / edgeZone).coerceIn(0f, 1f)
                    -(minSpeed + (maxSpeed - minSpeed) * t * t)
                }
                bottomDist < edgeZone && dragDeltaY > 0f && listState.canScrollForward -> {
                    val t = (1f - bottomDist / edgeZone).coerceIn(0f, 1f)
                    minSpeed + (maxSpeed - minSpeed) * t * t
                }
                else -> 0f
            }
            if (speedPxPerSec != 0f) {
                listState.scrollBy(speedPxPerSec * dtSec)
            }
        }
    }

    val contextLabel = activeTrack.album.ifBlank { activeTrack.artist }
    val timerLabel = when {
        sleepTimerEndOfTrack -> "Akhir lagu"
        sleepTimerRemainingMs != null -> {
            val mins = ((sleepTimerRemainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
            "$mins mnt"
        }
        else -> "Pengatur Waktu"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val collapsedPx = maxHeightPx * 0.59f
        val expandedPx = (maxHeightPx - with(density) { 6.dp.toPx() }).coerceAtLeast(collapsedPx)
        val travelPx = (expandedPx - collapsedPx).coerceAtLeast(1f)

        fun setQueueOffset(rawOffset: Float) {
            val clamped = rawOffset.coerceIn(-travelPx, collapsedPx)
            sheetOffsetFromHalfPx = clamped
            isQueueMostlyExpanded = clamped <= -travelPx * 0.5f
        }

        fun cancelQueueAnim() {
            queueAnimJob?.cancel()
            queueAnimJob = null
        }

        fun animateQueueTo(targetOffset: Float, dismissAfter: Boolean = false, durationMs: Int = 200) {
            cancelQueueAnim()
            if (dismissAfter) {
                if (queueDismissDispatched) return
                queueDismissDispatched = true
            }
            val safeTarget = targetOffset.coerceIn(-travelPx, collapsedPx)
            val start = sheetOffsetFromHalfPx
            if (reduceMotion || kotlin.math.abs(safeTarget - start) < 1f) {
                setQueueOffset(safeTarget)
                if (dismissAfter) onDismissQueue()
                return
            }
            queueAnimJob = sheetScope.launch {
                val spec = if (dismissAfter) {
                    tween<Float>(durationMillis = durationMs)
                } else {
                    spring<Float>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
                }
                animate(
                    initialValue = start,
                    targetValue = safeTarget,
                    animationSpec = spec
                ) { value, _ ->
                    setQueueOffset(value)
                }
                setQueueOffset(safeTarget)
                if (dismissAfter) {
                    onDismissQueue()
                }
            }
        }

        fun settleQueueSheet(velocityY: Float) {
            if (queueDismissDispatched) return
            val cur = sheetOffsetFromHalfPx
            val dismissThreshold = collapsedPx * 0.24f
            when {
                cur > dismissThreshold || (cur >= 0f && velocityY > 750f) -> {
                    animateQueueTo(targetOffset = collapsedPx, dismissAfter = true, durationMs = 170)
                }
                cur < 0f -> {
                    val target = when {
                        velocityY < -600f -> -travelPx
                        velocityY > 600f -> 0f
                        cur <= -travelPx * 0.35f -> -travelPx
                        else -> 0f
                    }
                    animateQueueTo(targetOffset = target)
                }
                cur > 0f -> {
                    animateQueueTo(targetOffset = 0f)
                }
            }
        }

        val queueNestedScroll = remember(travelPx, collapsedPx, reduceMotion) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (draggedTrackId != null || queueDismissDispatched) return Offset.Zero
                    val cur = sheetOffsetFromHalfPx
                    // Finger dragged UP while below full-screen -> pull dismissed/half sheet smoothly up to full first
                    if (available.y < 0f && cur > -travelPx) {
                        cancelQueueAnim()
                        val next = (cur + available.y).coerceAtLeast(-travelPx)
                        setQueueOffset(next)
                        return Offset(0f, next - cur)
                    }
                    // Finger dragged DOWN while at very top of queue and expanded -> collapse full sheet back to half
                    val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                    if (available.y > 0f && atTop && cur < 0f) {
                        cancelQueueAnim()
                        val next = (cur + available.y).coerceAtMost(collapsedPx)
                        setQueueOffset(next)
                        return Offset(0f, next - cur)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (draggedTrackId != null || queueDismissDispatched) return Offset.Zero
                    // Unconsumed downward drag at top of half-sheet smoothly pulls it toward dismiss
                    if (available.y > 0f && source == NestedScrollSource.UserInput) {
                        cancelQueueAnim()
                        val next = (sheetOffsetFromHalfPx + available.y).coerceIn(-travelPx, collapsedPx)
                        setQueueOffset(next)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (draggedTrackId != null || queueDismissDispatched) return Velocity.Zero
                    val cur = sheetOffsetFromHalfPx
                    if (cur != -travelPx && cur != 0f) {
                        settleQueueSheet(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        // Tapping the empty area above the half-sheet dismisses Antrean smoothly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateQueueTo(collapsedPx, dismissAfter = true, durationMs = 170) }
                )
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(with(density) { expandedPx.toDp() })
                .graphicsLayer {
                    translationY = (travelPx + sheetOffsetFromHalfPx).coerceIn(0f, expandedPx)
                }
                .nestedScroll(queueNestedScroll)
                .pointerInput(travelPx, collapsedPx) {
                    awaitPointerEventScope {
                        var wasPressed = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val anyPressed = event.changes.any { it.pressed }
                            if (wasPressed && !anyPressed && draggedTrackId == null && !queueDismissDispatched && queueAnimJob?.isActive != true) {
                                val cur = sheetOffsetFromHalfPx
                                if (cur != -travelPx && cur != 0f) {
                                    settleQueueSheet(0f)
                                }
                            }
                            wasPressed = anyPressed
                        }
                    }
                }
        ) {
        Surface(
            color = Color(0xFF1A1A1A),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Drag handle header: drag up expands to full, drag down collapses to half or dismisses smoothly
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(travelPx, collapsedPx, reduceMotion) {
                            var startOffset = 0f
                            var totalDy = 0f
                            var lastUptimeMs = 0L
                            var estVelocityY = 0f
                            detectVerticalDragGestures(
                                onDragStart = {
                                    cancelQueueAnim()
                                    startOffset = sheetOffsetFromHalfPx
                                    totalDy = 0f
                                    lastUptimeMs = android.os.SystemClock.uptimeMillis()
                                    estVelocityY = 0f
                                },
                                onVerticalDrag = { _, dy ->
                                    totalDy += dy
                                    val nowMs = android.os.SystemClock.uptimeMillis()
                                    val dtSec = ((nowMs - lastUptimeMs) / 1000f).coerceIn(0.008f, 0.080f)
                                    val instVel = dy / dtSec
                                    estVelocityY = estVelocityY * 0.45f + instVel * 0.55f
                                    lastUptimeMs = nowMs
                                    setQueueOffset(startOffset + totalDy)
                                },
                                onDragEnd = {
                                    val stale = (android.os.SystemClock.uptimeMillis() - lastUptimeMs) > 100L
                                    settleQueueSheet(if (stale) 0f else estVelocityY)
                                },
                                onDragCancel = {
                                    settleQueueSheet(0f)
                                }
                            )
                        }
                        .clickable {
                            if (sheetOffsetFromHalfPx > -travelPx * 0.5f) {
                                animateQueueTo(targetOffset = -travelPx)
                            } else {
                                animateQueueTo(targetOffset = collapsedPx, dismissAfter = true, durationMs = 170)
                            }
                        }
                        .padding(top = 10.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF666666))
                    )
                }

                // Title + context + optional playlist autoplay toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Antrean",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color(0xFFB3B3B3), fontWeight = FontWeight.Normal)) {
                                    append("Memutar ")
                                }
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                                    append(contextLabel)
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isPlaylistContext) {
                        val accentGreen = Color(0xFF1ED760)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(19.dp))
                                .background(
                                    if (playlistAutoplayEnabled) accentGreen.copy(alpha = 0.16f)
                                    else Color(0xFF2A2A2A)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (playlistAutoplayEnabled) accentGreen.copy(alpha = 0.55f)
                                    else Color(0xFF424242),
                                    shape = RoundedCornerShape(19.dp)
                                )
                                .clickable { onTogglePlaylistAutoplay(!playlistAutoplayEnabled) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (playlistAutoplayEnabled) Icons.Rounded.AllInclusive else Icons.Rounded.Repeat,
                                contentDescription = if (playlistAutoplayEnabled) "Autoplay playlist aktif" else "Autoplay playlist nonaktif",
                                tint = if (playlistAutoplayEnabled) accentGreen else Color(0xFFB3B3B3),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (playlistAutoplayEnabled) "Autoplay: ON" else "Autoplay: OFF",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                color = if (playlistAutoplayEnabled) accentGreen else Color(0xFFE0E0E0),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Active track row (flat, green equalizer + title, white circular play/pause)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF282828)),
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
                            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF1ED760), modifier = Modifier.size(22.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniEqualizerBars(
                                color = Color(0xFF1ED760),
                                isAnimating = isPlaying
                            )
                            Text(
                                text = activeTrack.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = Color(0xFF1ED760),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = activeTrack.artist,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                            color = Color(0xFFB3B3B3),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(activeTrack.artist) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Subheader matching Spotify ("Shuffling dari:" / "Berikutnya:") without divider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isShuffle) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = Color(0xFFB3B3B3),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Shuffling dari:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB3B3B3)
                        )
                    } else {
                        Text(
                            text = "Berikutnya:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB3B3B3)
                        )
                    }
                    if (autoQueueLoading) {
                        Spacer(modifier = Modifier.weight(1f))
                        CircularProgressIndicator(
                            color = Color(0xFF1ED760),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Upcoming tracks list with 3-bar drag reorder handle + swipe left to remove
                if (localUpcoming.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 104.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        EmptyStateCard(
                            title = "Belum ada lagu berikutnya",
                            message = "Tambahkan lagu ke antrean dari Home atau Cari."
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 104.dp)
                    ) {
                        // Stable non-draggable anchor prevents LazyColumn from re-anchoring scroll offset when swapping row 0
                        item(key = "q_top_anchor", contentType = "anchor") {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        itemsIndexed(
                            items = localUpcoming,
                            key = { _, t -> "q_${t.id}" },
                            contentType = { _, _ -> "queue_row" }
                        ) { _, item ->
                            val isDragged = draggedTrackId == item.id
                            val itemKey = "q_${item.id}"
                            val latestDraggedTrackId by rememberUpdatedState(draggedTrackId)
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { valState ->
                                    if (latestDraggedTrackId == null && valState == SwipeToDismissBoxValue.EndToStart) {
                                        onRemove(item.id)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            )
                            val showDeleteBg by remember(dismissState) {
                                derivedStateOf {
                                    draggedTrackId == null &&
                                        runCatching { dismissState.requireOffset() }.getOrDefault(0f) < -8f
                                }
                            }
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                enableDismissFromEndToStart = draggedTrackId == null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragged) 10f else 0f)
                                    .let { base ->
                                        if (isDragged) {
                                            base
                                        } else {
                                            base.animateItem(
                                                fadeInSpec = null,
                                                fadeOutSpec = null,
                                                placementSpec = spring(
                                                    dampingRatio = 0.92f,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                    .graphicsLayer {
                                        if (isDragged) {
                                            val layout = listState.layoutInfo
                                            val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                            if (info != null) {
                                                val maxTop = (layout.viewportEndOffset - info.size)
                                                    .coerceAtLeast(layout.viewportStartOffset)
                                                val clampedDesiredTop = (dragInitialTopPx + dragDeltaY)
                                                    .coerceIn(layout.viewportStartOffset.toFloat(), maxTop.toFloat())
                                                translationY = clampedDesiredTop - info.offset.toFloat()
                                            } else {
                                                translationY = dragDeltaY
                                            }
                                            scaleX = 1.015f
                                            scaleY = 1.015f
                                            shadowElevation = 10.dp.toPx()
                                        } else {
                                            translationY = 0f
                                            scaleX = 1f
                                            scaleY = 1f
                                            shadowElevation = 0f
                                        }
                                    },
                                backgroundContent = {
                                    if (showDeleteBg) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xFF4A1D22))
                                                .padding(end = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus dari antrean",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isDragged) Color(0xFF282828) else Color(0xFF1A1A1A))
                                        .clickable(enabled = draggedTrackId == null) { onPlay(item) }
                                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF282828)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!item.artworkUri.isNullOrBlank()) {
                                            SpofyArtworkImage(
                                                uri = item.artworkUri,
                                                contentDescription = null,
                                                sizeDp = 56.dp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF9898A2), modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.artist,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                                            color = Color(0xFFB3B3B3),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(item.artist) }
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pointerInput(item.id) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        val startInfo = listState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.key == itemKey }
                                                        draggedTrackId = item.id
                                                        dragStartUpIdx = latestLocalUpcoming.indexOfFirst { it.id == item.id }
                                                        dragInitialTopPx = startInfo?.offset?.toFloat() ?: 0f
                                                        if (startInfo != null) dragItemHeightPx = startInfo.size.toFloat()
                                                        dragDeltaY = 0f
                                                    },
                                                    onDragEnd = {
                                                        val startIdx = dragStartUpIdx
                                                        val layout = listState.layoutInfo
                                                        val endInfo = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                                        val endItemH = endInfo?.size?.toFloat() ?: dragItemHeightPx
                                                        val endMaxTop = (layout.viewportEndOffset - endItemH)
                                                            .coerceAtLeast(layout.viewportStartOffset.toFloat())
                                                        val endClampedTop = (dragInitialTopPx + dragDeltaY)
                                                            .coerceIn(layout.viewportStartOffset.toFloat(), endMaxTop)
                                                        val baseList = latestLocalUpcoming
                                                        val curEndIdx = baseList.indexOfFirst { it.id == item.id }
                                                        // If user dropped right at the top/bottom edge, guarantee final swap with index 0 or lastIndex.
                                                        val finalList = when {
                                                            curEndIdx == 1 && endClampedTop <= layout.viewportStartOffset + 6f -> {
                                                                baseList.toMutableList().apply {
                                                                    val moved = removeAt(curEndIdx)
                                                                    add(0, moved)
                                                                }.also { localUpcoming = it }
                                                            }
                                                            curEndIdx == baseList.lastIndex - 1 && baseList.size > 1 && endClampedTop >= endMaxTop - 6f -> {
                                                                baseList.toMutableList().apply {
                                                                    val moved = removeAt(curEndIdx)
                                                                    add(size, moved)
                                                                }.also { localUpcoming = it }
                                                            }
                                                            else -> baseList
                                                        }
                                                        val finalIdx = finalList.indexOfFirst { it.id == item.id }
                                                        if (startIdx >= 0 && finalIdx >= 0 && startIdx != finalIdx) {
                                                            val insertBeforeId = finalList.getOrNull(finalIdx + 1)?.id
                                                            pendingDropIds = finalList.map { it.id }
                                                            val moveByIdFn = latestOnMoveById
                                                            if (moveByIdFn != null) {
                                                                moveByIdFn(item.id, insertBeforeId)
                                                            } else {
                                                                val qNow = latestQueue
                                                                val fromQ = qNow.indexOfFirst { it.id == item.id }
                                                                if (fromQ >= 0) {
                                                                    val withoutMoved = qNow.toMutableList().apply { removeAt(fromQ) }
                                                                    val toQ = if (insertBeforeId != null) {
                                                                        withoutMoved.indexOfFirst { it.id == insertBeforeId }
                                                                    } else {
                                                                        val prevId = finalList.getOrNull(finalIdx - 1)?.id
                                                                        val prevPos = prevId?.let { id -> withoutMoved.indexOfFirst { it.id == id } } ?: -1
                                                                        if (prevPos >= 0) prevPos + 1 else -1
                                                                    }
                                                                    if (toQ in qNow.indices && fromQ != toQ) {
                                                                        latestOnMove(fromQ, toQ)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        draggedTrackId = null
                                                        dragStartUpIdx = -1
                                                        dragDeltaY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggedTrackId = null
                                                        dragStartUpIdx = -1
                                                        dragDeltaY = 0f
                                                        localUpcoming = latestUpcomingQueue
                                                    },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        val layout = listState.layoutInfo
                                                        val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                                        val itemH = info?.size?.toFloat() ?: dragItemHeightPx
                                                        if (info != null) dragItemHeightPx = itemH
                                                        val maxTop = (layout.viewportEndOffset - itemH)
                                                            .coerceAtLeast(layout.viewportStartOffset.toFloat())
                                                        val minDelta = layout.viewportStartOffset.toFloat() - dragInitialTopPx
                                                        val maxDelta = maxTop - dragInitialTopPx
                                                        dragDeltaY = (dragDeltaY + dragAmount).coerceIn(minDelta, maxDelta)
                                                        val clampedTop = (dragInitialTopPx + dragDeltaY)
                                                            .coerceIn(layout.viewportStartOffset.toFloat(), maxTop)
                                                        val clampedBottom = clampedTop + itemH
                                                        val curList = latestLocalUpcoming
                                                        val curIdx = curList.indexOfFirst { it.id == item.id }
                                                        if (curIdx == -1) return@detectVerticalDragGestures

                                                        val prevTrack = curList.getOrNull(curIdx - 1)
                                                        val prevInfo = prevTrack?.let { pt ->
                                                            layout.visibleItemsInfo.firstOrNull { it.key == "q_${pt.id}" }
                                                        }
                                                        val nextTrack = curList.getOrNull(curIdx + 1)
                                                        val nextInfo = nextTrack?.let { nt ->
                                                            layout.visibleItemsInfo.firstOrNull { it.key == "q_${nt.id}" }
                                                        }

                                                        val nowMs = android.os.SystemClock.uptimeMillis()
                                                        // Edge-reachable thresholds avoid the viewportStartOffset clamp blocking swaps into row 0 / last row.
                                                        val atTopEdge = prevInfo != null && clampedTop <= layout.viewportStartOffset + 4f
                                                        val atBottomEdge = nextInfo != null && clampedTop >= maxTop - 4f
                                                        val isEdgeSnap = atTopEdge || atBottomEdge
                                                        if (!isEdgeSnap && nowMs - lastSwapWallMs < 80L) return@detectVerticalDragGestures
                                                        val swapTargetIdx = when {
                                                            prevInfo != null && (atTopEdge || clampedTop < prevInfo.offset + prevInfo.size * 0.35f) -> curIdx - 1
                                                            nextInfo != null && (atBottomEdge || clampedBottom > nextInfo.offset + nextInfo.size * 0.65f) -> curIdx + 1
                                                            else -> -1
                                                        }
                                                        if (swapTargetIdx in curList.indices && swapTargetIdx != curIdx) {
                                                            val mutable = curList.toMutableList()
                                                            val moved = mutable.removeAt(curIdx)
                                                            mutable.add(swapTargetIdx, moved)
                                                            localUpcoming = mutable
                                                            lastSwapWallMs = nowMs
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Reorder,
                                            contentDescription = "Geser urutan ${item.title}",
                                            tint = if (isDragged) Color.White else Color(0xFF6F6F6F),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Bottom 2-button bar pinned above the navigation bar in both half- and full-screen (matches Spotify)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = sheetOffsetFromHalfPx.coerceAtLeast(0f)
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF1A1A1A))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val shuffleColor by animateColorAsState(
                    targetValue = if (isShuffle) Color(0xFF1ED760) else Color.White,
                    animationSpec = tween(160),
                    label = "QueueShuffleTint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(66.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2A2A2A))
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onToggleShuffle),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = shuffleColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Shuffle",
                        style = MaterialTheme.typography.labelLarge,
                        color = shuffleColor
                    )
                }

                val timerColor by animateColorAsState(
                    targetValue = if (isTimerActive) Color(0xFF1ED760) else Color.White,
                    animationSpec = tween(160),
                    label = "QueueTimerTint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(66.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2A2A2A))
                        .tactileClickable(reduceMotion = reduceMotion) { showTimerSheet = true },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Pengatur Waktu",
                        tint = timerColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = timerLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = timerColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showTimerSheet) {
        val timerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTimerSheet = false },
            sheetState = timerSheetState,
            containerColor = Color(0xFF1F1F1F)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = "Pengatur Waktu Tidur",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                val minuteChoices = listOf(5, 10, 15, 30, 45, 60)
                minuteChoices.forEach { mins ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSetSleepTimerMinutes(mins)
                                showTimerSheet = false
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$mins menit",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSetSleepTimerEndOfTrack()
                            showTimerSheet = false
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Akhir lagu ini",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (sleepTimerEndOfTrack) Color(0xFF1ED760) else Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    if (sleepTimerEndOfTrack) {
                        Icon(Icons.Rounded.Check, null, tint = Color(0xFF1ED760))
                    }
                }
                if (isTimerActive) {
                    HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onCancelSleepTimer()
                                showTimerSheet = false
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Matikan pengatur waktu",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFE06D78)
                        )
                    }
                }
            }
        }
    }
}

private val ambientColorCache = LruCache<String, Pair<Color, Color>>(32)
private val trailColorCache = LruCache<String, Pair<Color, Color>>(32)

@Composable
private fun PlayerProgressSection(
    trackId: String,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>?,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    isPlaying: Boolean,
    totalMs: Long,
    isDragging: Boolean,
    dragFraction: Float,
    onDraggingChange: (Boolean) -> Unit,
    onDragFractionChange: (Float) -> Unit,
    onSeek: (Long) -> Unit
) {
    val effectivePosMs by if (positionMsFlow != null) {
        rememberSmoothPositionMs(positionMsFlow, isPlaying, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs = 66L, trackKey = trackId)
    } else {
        rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs, throttleMs = 66L)
    }
    val rawPosMs = if (positionMsFlow != null) {
        (effectivePosMs - lyricsState.trackOffsetMs.toLong() + bluetoothOffsetMs.toLong()).coerceIn(0L, totalMs)
    } else {
        playbackState.positionMs.coerceIn(0L, totalMs)
    }
    val currentMs = if (isDragging) (dragFraction * totalMs).toLong() else rawPosMs
    val playFraction = if (isDragging) dragFraction else (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    PlayerScrubberBar(
        trackId = trackId,
        totalMs = totalMs,
        playFraction = playFraction,
        currentMs = currentMs,
        isDragging = isDragging,
        onDraggingChange = onDraggingChange,
        onDragFractionChange = onDragFractionChange,
        onSeek = onSeek
    )
}

@Composable
private fun StickyHeaderProgressBar(
    trackId: String,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>?,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    isPlaying: Boolean,
    totalMs: Long,
    isDragging: Boolean,
    dragFraction: Float
) {
    val effectivePosMs by if (positionMsFlow != null) {
        rememberSmoothPositionMs(positionMsFlow, isPlaying, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs = 100L, trackKey = trackId)
    } else {
        rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs, throttleMs = 100L)
    }
    val rawPosMs = if (positionMsFlow != null) {
        (effectivePosMs - lyricsState.trackOffsetMs.toLong() + bluetoothOffsetMs.toLong()).coerceIn(0L, totalMs)
    } else {
        playbackState.positionMs.coerceIn(0L, totalMs)
    }
    val playFraction = if (isDragging) dragFraction else (rawPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Color.White.copy(alpha = 0.22f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(playFraction.coerceIn(0f, 1f))
                .height(2.dp)
                .background(Color.White)
        )
    }
}

@Composable
private fun PlayerLyricsPreviewLines(
    trackId: String,
    playbackState: PlaybackSessionModel,
    positionMsFlow: StateFlow<Long>?,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    isPlaying: Boolean,
    reduceMotion: Boolean
) {
    val liveLines = lyricsState.parsed.lines
    val effectivePosState = if (positionMsFlow != null) {
        rememberSmoothPositionMs(positionMsFlow, isPlaying, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs = 66L, trackKey = trackId)
    } else {
        rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs, throttleMs = 66L)
    }
    val liveLineIdx by remember(effectivePosState, lyricsState) {
        derivedStateOf {
            resolveActiveLyricIndex(lyricsState, effectivePosState.value)
        }
    }
    val isSynced = lyricsState.parsed.tier != SyncTier.PLAIN && liveLineIdx >= 0
    val centerIdx = liveLineIdx.coerceAtLeast(0)
    val startIdx = if (centerIdx > 0 && isSynced) (centerIdx - 1).coerceAtLeast(0) else centerIdx
    val previewIndices = (startIdx until (startIdx + 5).coerceAtMost(liveLines.size)).toList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 176.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        previewIndices.forEach { idx ->
            val lineObj = liveLines[idx]
            val isCurrent = idx == centerIdx
            val isPast = isSynced && idx < centerIdx
            val shownText = if (lyricsState.showTranslation) {
                lyricsState.translatedLines.getOrNull(idx)
                    ?.takeIf { it.isNotBlank() && !it.equals(lineObj.text.trim(), ignoreCase = true) }
                    ?: lineObj.text
            } else {
                lineObj.text
            }
            if (isCurrent) {
                AnimatedContent(
                    targetState = shownText,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (slideInVertically(tween(200)) { it / 3 } + fadeIn(tween(200))) togetherWith
                                (slideOutVertically(tween(140)) { -it / 4 } + fadeOut(tween(140)))
                        }
                    },
                    label = "PlayerCardLiveLyric",
                    modifier = Modifier.fillMaxWidth()
                ) { lineText ->
                    val style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 19.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isSynced) {
                        ActiveKaraokeLyricText(
                            text = lineText,
                            startMs = lineObj.startMs,
                            endMs = lineObj.endMs,
                            effectivePosState = effectivePosState,
                            style = style,
                            maxLines = 2
                        )
                    } else {
                        Text(
                            text = lineText,
                            style = style,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Text(
                    text = shownText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isPast) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ActiveKaraokeLyricText(
    text: String,
    startMs: Long,
    endMs: Long,
    effectivePosState: State<Long>,
    style: androidx.compose.ui.text.TextStyle,
    maxLines: Int = Int.MAX_VALUE
) {
    val lineDuration = (endMs - startMs).coerceAtLeast(1L)
    val lineProgress = ((effectivePosState.value - startMs).toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
    val words = remember(text) { text.split(" ") }
    val litWordCount = (words.size * lineProgress).toInt().coerceIn(0, words.size)
    val partialStep = (((words.size * lineProgress) - litWordCount).coerceIn(0f, 1f) * 8f).toInt()
    val annotated = remember(text, litWordCount, partialStep) {
        val partialWordFrac = partialStep / 8f
        buildAnnotatedString {
            words.forEachIndexed { wIdx, word ->
                val wordAlpha = when {
                    wIdx < litWordCount -> 1.0f
                    wIdx == litWordCount -> 0.36f + 0.64f * partialWordFrac
                    else -> 0.36f
                }
                withStyle(SpanStyle(color = Color.White.copy(alpha = wordAlpha))) {
                    append(word)
                    if (wIdx < words.lastIndex) append(' ')
                }
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun LyricsBottomProgressBar(
    effectivePosState: State<Long>,
    trackOffsetMs: Int,
    bluetoothOffsetMs: Int,
    totalMs: Long
) {
    val clampedPos = (effectivePosState.value - trackOffsetMs.toLong() + bluetoothOffsetMs.toLong()).coerceIn(0L, totalMs)
    val frac = (clampedPos.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.22f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .height(3.5.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(formatDurationClock(clampedPos), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
        Text(formatDurationClock(totalMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
    }
}

@Composable
private fun PlayerScrubberBar(
    trackId: String,
    totalMs: Long,
    playFraction: Float,
    currentMs: Long,
    isDragging: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onDragFractionChange: (Float) -> Unit,
    onSeek: (Long) -> Unit
) {
    val thumbSize by animateDpAsState(
        targetValue = if (isDragging) 15.dp else 11.dp,
        animationSpec = spring(dampingRatio = 0.72f),
        label = "ScrubberThumbSize"
    )
    val latestTotalMs by rememberUpdatedState(totalMs)
    val latestDragFraction = remember { mutableFloatStateOf(playFraction) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(trackId) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek((f * latestTotalMs).toLong())
                }
            }
            .pointerInput(trackId) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestDragFraction.floatValue = f
                        onDragFractionChange(f)
                        onDraggingChange(true)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestDragFraction.floatValue = f
                        onDragFractionChange(f)
                    },
                    onDragEnd = {
                        onSeek((latestDragFraction.floatValue * latestTotalMs).toLong())
                        onDraggingChange(false)
                    },
                    onDragCancel = { onDraggingChange(false) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
        ) {
            val trackH = if (isDragging) 4.5.dp.toPx() else 3.2.dp.toPx()
            val cy = size.height / 2f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH, trackH)
            )
            val activeW = size.width * playFraction
            if (activeW > 0f) {
                drawRoundRect(
                    color = if (isDragging) Color(0xFF1ED760) else Color.White,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(activeW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
            }
            drawCircle(
                color = Color.White,
                radius = thumbSize.toPx() / 2f,
                center = Offset(activeW.coerceIn(0f, size.width), cy)
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = formatDurationClock(currentMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = Color(0xFFB3B3BC)
        )
        Text(
            text = formatDurationClock(totalMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = Color(0xFFB3B3BC)
        )
    }
}

@Composable
private fun PlayerTransportControls(
    playbackState: PlaybackSessionModel,
    reduceMotion: Boolean,
    isPlaylistMixMode: Boolean = false,
    onToggleShuffle: () -> Unit,
    onSkipPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val isShuffle = playbackState.playbackMode == PlaybackMode.SHUFFLE
        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (isShuffle) Color(0xFF1ED760) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(24.dp)
                )
                if (isShuffle) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1ED760))
                    )
                }
            }
        }

        IconButton(onClick = onSkipPrev, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous track",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }

        if (isPlaylistMixMode) {
            val neonGreen = Color(0xFF1ED760)
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .drawWithCache {
                        val outerR = (size.minDimension / 2f).coerceAtLeast(1f)
                        val haloBrush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to neonGreen.copy(alpha = 0.82f),
                                0.62f to neonGreen.copy(alpha = 0.50f),
                                0.84f to neonGreen.copy(alpha = 0.16f),
                                1.0f to Color.Transparent
                            ),
                            radius = outerR
                        )
                        val discBrush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF47564E),
                                Color(0xFF1F2723),
                                Color(0xFF121714)
                            )
                        )
                        val discHighlight = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(outerR * 0.65f, outerR * 0.55f),
                            radius = outerR * 0.9f
                        )
                        val outerRingStroke = Stroke(width = 2.8.dp.toPx())
                        val innerBevelStroke = Stroke(width = 1.dp.toPx())
                        onDrawBehind {
                            drawCircle(brush = haloBrush, radius = outerR)
                            drawCircle(brush = discBrush, radius = outerR * 0.78f)
                            drawCircle(brush = discHighlight, radius = outerR * 0.78f)
                            drawCircle(color = neonGreen, radius = outerR * 0.84f, style = outerRingStroke)
                            drawCircle(color = Color.White.copy(alpha = 0.28f), radius = outerR * 0.75f, style = innerBevelStroke)
                        }
                    }
                    .clip(CircleShape)
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                when (playbackState.state) {
                    PlaybackLifecycleState.BUFFERING -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(26.dp)
                    )
                    PlaybackLifecycleState.PLAYING -> Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = "Pause",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(10.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White, Color(0xFFE7EAEE))
                        )
                    )
                    .border(0.8.dp, Color.White, CircleShape)
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                when (playbackState.state) {
                    PlaybackLifecycleState.BUFFERING -> CircularProgressIndicator(
                        color = Color(0xFF121215),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(26.dp)
                    )
                    PlaybackLifecycleState.PLAYING -> Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = "Pause",
                        tint = Color(0xFF0C0C0E),
                        modifier = Modifier.size(32.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color(0xFF0C0C0E),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next track",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }

        val isRepeat = playbackState.playbackMode == PlaybackMode.REPEAT_ALL ||
            playbackState.playbackMode == PlaybackMode.REPEAT_ONE
        IconButton(onClick = onCycleRepeat, modifier = Modifier.size(48.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (playbackState.playbackMode == PlaybackMode.REPEAT_ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Repeat mode",
                    tint = if (isRepeat) Color(0xFF1ED760) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(24.dp)
                )
                if (isRepeat) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1ED760))
                    )
                }
            }
        }
    }
}

private data class AmbientPaletteBundle(
    val ambientTop: Color,
    val ambientMid: Color,
    val trailAccent1: Color,
    val trailAccent2: Color
)

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

private suspend fun extractAmbientAndTrailPalette(
    context: Context,
    artUrl: String
): AmbientPaletteBundle? {
    val cachedAmbient = ambientColorCache.get(artUrl)
    val cachedTrail = trailColorCache.get(artUrl)
    if (cachedAmbient != null && cachedTrail != null) {
        return AmbientPaletteBundle(cachedAmbient.first, cachedAmbient.second, cachedTrail.first, cachedTrail.second)
    }
    return withContext(Dispatchers.IO) {
        runCatching {
            val loader = coil.Coil.imageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(artUrl)
                .size(16, 16)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .build()
            val result = loader.execute(req)
            val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                ?: return@runCatching null
            val w = bmp.width
            val h = bmp.height
            val total = w * h
            if (total == 0) return@runCatching null
            val pixels = IntArray(total)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            var rSum = 0L; var gSum = 0L; var bSum = 0L
            for (px in pixels) {
                rSum += AndroidColor.red(px)
                gSum += AndroidColor.green(px)
                bSum += AndroidColor.blue(px)
            }
            val hsv = FloatArray(3)
            AndroidColor.RGBToHSV((rSum / total).toInt(), (gSum / total).toInt(), (bSum / total).toInt(), hsv)
            val sat = hsv[1].coerceIn(0.28f, 0.65f)
            val topColor = Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, hsv[2].coerceIn(0.26f, 0.42f))))
            val midColor = Color(AndroidColor.HSVToColor(floatArrayOf((hsv[0] + 18f) % 360f, sat * 0.72f, 0.16f)))
            ambientColorCache.put(artUrl, topColor to midColor)

            val trailPair = extractAlbumAccentPairArgb(pixels)
            val t1 = Color(trailPair.first)
            val t2 = Color(trailPair.second)
            trailColorCache.put(artUrl, t1 to t2)

            AmbientPaletteBundle(topColor, midColor, t1, t2)
        }.getOrNull()
    }
}

@Composable
private fun AmbientBackdropLayer(
    topColorState: State<Color>,
    midColorState: State<Color>,
    mixSecondTopState: State<Color>,
    mixSecondMidState: State<Color>,
    trailColorA1State: State<Color>,
    trailColorA2State: State<Color>,
    trailColorB1State: State<Color>,
    trailColorB2State: State<Color>,
    mixBlendAlphaState: State<Float>,
    mixProgressState: State<Float>,
    isPlaying: Boolean = true,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val overlayActive by remember(reduceMotion, mixBlendAlphaState) {
        derivedStateOf { !reduceMotion && mixBlendAlphaState.value > 0.005f }
    }
    val ambientMotionActive = !reduceMotion && isPlaying
    // Read driftPhaseState strictly inside graphicsLayer so cached brushes animate smoothly with zero per-frame allocations.
    val driftPhaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ambientMotionActive) {
        if (!ambientMotionActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (lastNanos != 0L) {
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                driftPhaseState.floatValue += dt
            }
            lastNanos = now
        }
    }

    val topA = topColorState.value
    val midA = midColorState.value
    val topB = mixSecondTopState.value
    val midB = mixSecondMidState.value
    val glowA = trailColorA1State.value
    val glowA2 = trailColorA2State.value
    val glowB = trailColorB1State.value
    val glowB2 = trailColorB2State.value

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val orbSinglePrimaryDp = maxWidth * 1.18f
        val orbSingleAccentDp = maxWidth * 1.04f
        val orbDualPoolDp = maxWidth * 1.24f
        val orbDualBridgeDp = maxWidth * 1.14f
        val orbDualWispDp = maxWidth * 0.96f

        // Dark moody base keeps contrast high so drifting album glows remain clearly visible.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val baseGrad = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to lerp(Color(0xFF0A0B0E), topA, 0.54f),
                            0.52f to lerp(Color(0xFF08090C), midA, 0.35f),
                            1.0f to Color(0xFF06070A)
                        )
                    )
                    onDrawBehind {
                        drawRect(brush = baseGrad)
                    }
                }
        )

        // Single-album drifting orbs hit pure transparent at their square boundary (zero edge seams).
        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .requiredSize(orbSinglePrimaryDp)
                .graphicsLayer {
                    val p = driftPhaseState.floatValue
                    val breathe = 0.90f + 0.22f * sin(p * 0.78f)
                    scaleX = breathe
                    scaleY = breathe
                    translationX = -wPx * 0.06f + sin(p * 0.84f) * (wPx * 0.26f)
                    translationY = hPx * 0.02f + cos(p * 0.64f) * (hPx * 0.11f)
                    alpha = 0.82f + 0.18f * sin(p * 0.82f)
                }
                .drawWithCache {
                    val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val softTopGlow = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to lerp(topA, glowA, 0.38f).copy(alpha = 0.56f),
                            0.42f to lerp(topA, glowA, 0.22f).copy(alpha = 0.28f),
                            0.76f to topA.copy(alpha = 0.08f),
                            1.0f to Color.Transparent
                        ),
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = softTopGlow, radius = r, center = c)
                    }
                }
        )

        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .requiredSize(orbSingleAccentDp)
                .graphicsLayer {
                    val p = driftPhaseState.floatValue
                    val breathe = 0.88f + 0.24f * cos(p * 0.70f)
                    scaleX = breathe
                    scaleY = breathe
                    translationX = wPx * 0.08f + cos(p * 0.72f) * (wPx * 0.28f)
                    translationY = hPx * 0.14f + sin(p * 0.58f) * (hPx * 0.12f)
                    alpha = 0.76f + 0.24f * cos(p * 0.76f)
                }
                .drawWithCache {
                    val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val softAccentGlow = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to lerp(glowA2, topA, 0.25f).copy(alpha = 0.45f),
                            0.44f to glowA2.copy(alpha = 0.21f),
                            0.78f to topA.copy(alpha = 0.05f),
                            1.0f to Color.Transparent
                        ),
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = softAccentGlow, radius = r, center = c)
                    }
                }
        )

        // Mix transition dual-album moving ambience: GPU-only alpha/drift updates (zero per-tick Brush reallocation).
        if (overlayActive) {
            val dualBaseA = lerp(Color(0xFF090A0D), topA, 0.48f)
            val dualMidA = lerp(Color(0xFF07080B), midA, 0.33f)
            val dualBaseB = lerp(Color(0xFF090A0D), topB, 0.48f)
            val dualMidB = lerp(Color(0xFF07080B), midB, 0.33f)
            val fusedPoolColor = lerp(lerp(glowA, topA, 0.30f), lerp(glowB, topB, 0.30f), 0.50f)
            val fusedWispColor = lerp(glowA2, glowB2, 0.50f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = mixBlendAlphaState.value.coerceIn(0f, 1f)
                    }
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val dualGradA = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to dualBaseA,
                                    0.50f to dualMidA,
                                    1.0f to Color(0xFF06070A)
                                )
                            )
                            onDrawBehind {
                                drawRect(brush = dualGradA)
                            }
                        }
                )
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = mixProgressState.value.coerceIn(0f, 1f)
                        }
                        .drawWithCache {
                            val dualGradB = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to dualBaseB,
                                    0.50f to dualMidB,
                                    1.0f to Color(0xFF06070A)
                                )
                            )
                            onDrawBehind {
                                drawRect(brush = dualGradB)
                            }
                        }
                )

                // Track 1 color pool stays anchored to the left half behind Left cover and blends inward.
                Spacer(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .requiredSize(orbDualPoolDp)
                        .graphicsLayer {
                            val p = driftPhaseState.floatValue
                            val mixShift = mixProgressState.value.coerceIn(0f, 1f)
                            val breathe = 0.94f + 0.16f * sin(p * 0.68f)
                            scaleX = breathe
                            scaleY = breathe
                            translationX = -wPx * 0.33f + sin(p * 0.78f) * (wPx * 0.10f)
                            translationY = -hPx * 0.02f + cos(p * 0.56f) * (hPx * 0.07f)
                            alpha = (0.96f - 0.14f * mixShift) * (0.86f + 0.14f * sin(p * 0.74f))
                        }
                        .drawWithCache {
                            val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                            val c = Offset(size.width * 0.5f, size.height * 0.5f)
                            val leftPool = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to lerp(topA, glowA, 0.38f).copy(alpha = 0.68f),
                                    0.45f to lerp(topA, glowA, 0.20f).copy(alpha = 0.37f),
                                    0.78f to topA.copy(alpha = 0.11f),
                                    1.0f to Color.Transparent
                                ),
                                center = c,
                                radius = r
                            )
                            onDrawBehind {
                                drawCircle(brush = leftPool, radius = r, center = c)
                            }
                        }
                )

                // Track 2 color pool stays anchored to the right half behind Right cover and blends inward.
                Spacer(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .requiredSize(orbDualPoolDp)
                        .graphicsLayer {
                            val p = driftPhaseState.floatValue
                            val mixShift = mixProgressState.value.coerceIn(0f, 1f)
                            val breathe = 0.94f + 0.16f * cos(p * 0.64f)
                            scaleX = breathe
                            scaleY = breathe
                            translationX = wPx * 0.33f + cos(p * 0.72f) * (wPx * 0.10f)
                            translationY = -hPx * 0.01f + sin(p * 0.54f) * (hPx * 0.07f)
                            alpha = (0.88f + 0.12f * mixShift) * (0.86f + 0.14f * cos(p * 0.70f))
                        }
                        .drawWithCache {
                            val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                            val c = Offset(size.width * 0.5f, size.height * 0.5f)
                            val rightPool = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to lerp(topB, glowB, 0.38f).copy(alpha = 0.66f),
                                    0.45f to lerp(topB, glowB, 0.20f).copy(alpha = 0.35f),
                                    0.78f to topB.copy(alpha = 0.10f),
                                    1.0f to Color.Transparent
                                ),
                                center = c,
                                radius = r
                            )
                            onDrawBehind {
                                drawCircle(brush = rightPool, radius = r, center = c)
                            }
                        }
                )

                // Central fused bridge pool smoothly binds Track 1 and Track 2 hues together.
                Spacer(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .requiredSize(orbDualBridgeDp)
                        .graphicsLayer {
                            val p = driftPhaseState.floatValue
                            val breathe = 0.88f + 0.26f * sin(p * 0.74f)
                            scaleX = breathe
                            scaleY = breathe
                            translationX = sin(p * 0.64f) * (wPx * 0.18f)
                            translationY = hPx * 0.08f + cos(p * 0.78f) * (hPx * 0.09f)
                            alpha = 0.76f + 0.24f * sin(p * 0.90f)
                        }
                        .drawWithCache {
                            val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                            val c = Offset(size.width * 0.5f, size.height * 0.5f)
                            val bridgePool = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to fusedPoolColor.copy(alpha = 0.46f),
                                    0.48f to fusedPoolColor.copy(alpha = 0.21f),
                                    0.80f to fusedPoolColor.copy(alpha = 0.05f),
                                    1.0f to Color.Transparent
                                ),
                                center = c,
                                radius = r
                            )
                            onDrawBehind {
                                drawCircle(brush = bridgePool, radius = r, center = c)
                            }
                        }
                )

                // Secondary faster-drifting wisp makes subtle motion legible even on dark album covers.
                Spacer(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .requiredSize(orbDualWispDp)
                        .graphicsLayer {
                            val p = driftPhaseState.floatValue
                            rotationZ = 22f * sin(p * 0.58f)
                            scaleX = 1.38f
                            scaleY = 0.88f
                            translationX = cos(p * 1.08f) * (wPx * 0.28f)
                            translationY = hPx * 0.16f + sin(p * 0.84f) * (hPx * 0.10f)
                            alpha = 0.72f + 0.28f * cos(p * 0.96f)
                        }
                        .drawWithCache {
                            val r = (size.minDimension * 0.5f).coerceAtLeast(1f)
                            val c = Offset(size.width * 0.5f, size.height * 0.5f)
                            val wispGlow = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to fusedWispColor.copy(alpha = 0.35f),
                                    0.50f to fusedWispColor.copy(alpha = 0.13f),
                                    1.0f to Color.Transparent
                                ),
                                center = c,
                                radius = r
                            )
                            onDrawBehind {
                                drawCircle(brush = wispGlow, radius = r, center = c)
                            }
                        }
                )

                // Gentle top scrim keeps white header text crisp over album glows.
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val topScrim = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFF06070A).copy(alpha = 0.22f),
                                    0.16f to Color.Transparent,
                                    1.0f to Color.Transparent
                                )
                            )
                            onDrawBehind {
                                drawRect(brush = topScrim)
                            }
                        }
                )

                // Smooth bottom vignette keeps title, progress bar, and controls crisp.
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val bottomVignette = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    0.46f to Color.Transparent,
                                    0.78f to Color(0xFF07080A).copy(alpha = 0.76f),
                                    1.0f to Color(0xFF07080A).copy(alpha = 0.95f)
                                )
                            )
                            onDrawBehind {
                                drawRect(brush = bottomVignette)
                            }
                        }
                )
            }
        } else {
            // Subtle top scrim and bottom vignette for crisp contrast on single-album playback.
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topScrim = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFF06070A).copy(alpha = 0.24f),
                                0.16f to Color.Transparent,
                                0.48f to Color.Transparent,
                                0.80f to Color(0xFF07080A).copy(alpha = 0.68f),
                                1.0f to Color(0xFF07080A).copy(alpha = 0.92f)
                            )
                        )
                        onDrawBehind {
                            drawRect(brush = topScrim)
                        }
                    }
            )
        }
    }
}
