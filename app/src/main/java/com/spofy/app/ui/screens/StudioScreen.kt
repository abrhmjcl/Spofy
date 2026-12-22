package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.spofy.app.audio.studio.BassSwapStyle
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.EffectTransitionStyle
import com.spofy.app.audio.studio.EqTransitionStyle
import com.spofy.app.audio.studio.FilterBandMode
import com.spofy.app.audio.studio.FilterTransitionStyle
import com.spofy.app.audio.studio.LoopTarget
import com.spofy.app.audio.studio.LoopingTransitionStyle
import com.spofy.app.audio.studio.RgbWaveformBin
import com.spofy.app.audio.studio.StudioUiState
import com.spofy.app.audio.studio.TransitionCurveMath
import com.spofy.app.audio.studio.TransitionParamTab
import com.spofy.app.audio.studio.TransitionPreset
import com.spofy.app.audio.studio.VolumeTransitionStyle
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.SpofyArtworkImage
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.spofy.app.ui.components.SpofyConfirmDialog
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.tactileClickable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spofy.app.audio.studio.StudioPlayheadState
import com.spofy.app.ui.PlaylistTransitionEditContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

private const val MAX_STUDIO_DECODE_MS = 55_000L
private const val MIN_WINDOW_FRAC = 0.005f

private fun FilterTransitionStyle.compactRowLabel(): String = when (this) {
    FilterTransitionStyle.NONE -> "None"
    FilterTransitionStyle.LOW_PASS_OUT -> "LPF out"
    FilterTransitionStyle.LOW_PASS_IN -> "LPF in"
    FilterTransitionStyle.LPF_IN_LPF_OUT -> "LPF in · LPF out"
    FilterTransitionStyle.LPF_IN_HPF_OUT -> "LPF in · HPF out"
    FilterTransitionStyle.HIGH_PASS_OUT -> "HPF out"
    FilterTransitionStyle.HIGH_PASS_IN -> "HPF in"
    FilterTransitionStyle.HPF_IN_HPF_OUT -> "HPF in · HPF out"
    FilterTransitionStyle.HPF_IN_LPF_OUT -> "HPF in · LPF out"
    FilterTransitionStyle.HIGH_PASS_HALF_OUT -> "HPF half-out"
    FilterTransitionStyle.NOISE_OUT_END -> "Noise out end"
}

private fun oneBeatMs(bpmTenths: Int?, fallbackMs: Long = 500L): Long =
    if (bpmTenths != null && bpmTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS) {
        round(600_000.0 / bpmTenths.toDouble()).toLong().coerceAtLeast(100L)
    } else {
        fallbackMs
    }

private fun computeActualLoopRepeats(
    item: LoopingTransitionStyle,
    windowMs: Long,
    targetBpmTenths: Int?,
    fallbackBars: Int
): Int {
    if (item == LoopingTransitionStyle.NONE || item.barLength <= 0 || item.beats <= 0) return 0
    if (targetBpmTenths != null &&
        targetBpmTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS &&
        windowMs > 0L
    ) {
        val loopLenMs = item.beats * (600_000.0 / targetBpmTenths.toDouble())
        if (loopLenMs <= 0.0 || loopLenMs > windowMs.toDouble() + 1.0) return 0
        return floor((windowMs.toDouble() + 1.0) / loopLenMs).toInt()
    }
    return TransitionCurveMath.loopRepeatCount(item, fallbackBars)
}

private val VolumeBlue = Color(0xFF42A8E8)
private val BassCoral = Color(0xFFFF6B4A)
private val EqAmber = Color(0xFFE9BA2B)
private val FilterViolet = Color(0xFFD57AE8)
private val EffectWhite = Color(0xFFECECEE)
private val LoopGold = Color(0xFFE3A220)
private val WarningAmber = Color(0xFFF59E0B)
private val WaveHighBlue = Color(0xFF1D62ED)
private val WaveLowOrange = Color(0xFFB55D1C)
private val WaveMidCream = Color(0xFFE2DDD6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    studioState: StudioUiState,
    availableTracks: List<TrackEntity>,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    mixRenderStatus: String?,
    mixRenderError: String?,
    onLoadDeck: (Boolean, TrackEntity) -> Unit,
    onSelectPreset: (TransitionPreset) -> Unit,
    onSelectBars: (Int) -> Unit,
    onSelectVolumeStyle: (VolumeTransitionStyle) -> Unit,
    onSelectBassStyle: (BassSwapStyle) -> Unit = {},
    onSelectEqStyle: (EqTransitionStyle) -> Unit,
    onSelectFilterStyle: (FilterTransitionStyle) -> Unit,
    onSelectEffectStyle: (EffectTransitionStyle) -> Unit,
    onSelectLoopingStyle: (LoopingTransitionStyle) -> Unit,
    onSelectLoopTarget: (LoopTarget) -> Unit = {},
    onToggleBeatmatching: (Boolean) -> Unit,
    onCustomVolumeMidpoint: (Float) -> Unit,
    onCustomVolumeFloorBChange: (Float) -> Unit = {},
    onCustomEqSwapPos: (Float) -> Unit,
    onCustomFilterIntensity: (Float) -> Unit,
    onCustomEffectMix: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onScrubPlayhead: (Float) -> Unit,
    onSlipDeckOffset: (Boolean, Long) -> Unit = { _, _ -> },
    onResetOffsets: () -> Unit = {},
    onResetTransition: () -> Unit,
    onTogglePlay: () -> Unit,
    onExportMix: (String, Int, Int) -> Unit,
    onClearMixError: () -> Unit = {},
    estimateExportDurationMs: (Int, Int) -> Long = { _, _ -> 0L },
    onlineSearchResults: List<TrackEntity> = emptyList(),
    onlineSearchLoading: Boolean = false,
    onSearchOnlineTracks: (String) -> Unit = {},
    onClearOnlineSearch: () -> Unit = {},
    playheadStateFlow: StateFlow<StudioPlayheadState>? = null,
    playlistTransitionContext: PlaylistTransitionEditContext? = null,
    onSavePlaylistTransition: () -> Unit = {},
    onCancelPlaylistTransition: () -> Unit = {},
    onBeginWaveformDrag: () -> Boolean = { false },
    onCommitWaveformDrag: (isDeckA: Boolean, targetOffsetMs: Long, resumeIfWasPlaying: Boolean) -> Unit = { _, _, _ -> },
    onTogglePreviewLoop: (Boolean) -> Unit = {},
    onDisposePreview: () -> Unit = {},
    onSaveAndPlayPlaylistTransition: () -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val scope = rememberCoroutineScope()
    val latestOnDisposePreview by rememberUpdatedState(onDisposePreview)

    DisposableEffect(Unit) {
        onDispose { latestOnDisposePreview() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        latestOnDisposePreview()
    }

    var focusedParamTab by remember { mutableStateOf<TransitionParamTab?>(null) }
    var showBarLengthSheet by remember { mutableStateOf(false) }
    var showOverflowDeckSheet by remember { mutableStateOf(false) }
    var pickerForDeckA by remember { mutableStateOf<Boolean?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var exportTitle by remember { mutableStateOf("") }
    var exportLeadSec by remember { mutableIntStateOf(4) }
    var exportTailSec by remember { mutableIntStateOf(6) }

    BackHandler(enabled = showDiscardDialog) {
        showDiscardDialog = false
    }
    BackHandler(enabled = !showDiscardDialog && showSaveDialog) {
        showSaveDialog = false
    }
    BackHandler(enabled = !showDiscardDialog && !showSaveDialog && showBarLengthSheet) {
        showBarLengthSheet = false
    }
    BackHandler(enabled = !showDiscardDialog && !showSaveDialog && !showBarLengthSheet && showOverflowDeckSheet) {
        showOverflowDeckSheet = false
    }
    BackHandler(enabled = !showDiscardDialog && !showSaveDialog && !showBarLengthSheet && !showOverflowDeckSheet && pickerForDeckA != null) {
        pickerForDeckA = null
    }
    BackHandler(
        enabled = !showDiscardDialog &&
            !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            pickerForDeckA == null &&
            focusedParamTab != null
    ) {
        focusedParamTab = null
    }
    BackHandler(
        enabled = !showDiscardDialog &&
            !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            pickerForDeckA == null &&
            focusedParamTab == null &&
            playlistTransitionContext != null &&
            studioState.canUndo
    ) {
        showDiscardDialog = true
    }

    if (showDiscardDialog) {
        Dialog(onDismissRequest = { showDiscardDialog = false }) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Buang perubahan?",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Jika kamu kembali sekarang, perubahanmu akan hilang.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { showDiscardDialog = false },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Lanjut edit",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onCancelPlaylistTransition()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Buang",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }

    val hasBothDecks = studioState.deckATrack != null && studioState.deckBTrack != null

    // Inline expandable accordion replaces the bottom floating sheet so Deck A/B stays visible.
    val studioListState = rememberLazyListState()
    val studioScrolled by remember {
        derivedStateOf {
            studioListState.firstVisibleItemIndex > 0 || studioListState.firstVisibleItemScrollOffset > 80
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            state = studioListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 2.dp,
                bottom = bottomReserve + 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Chrome Bar matching Spotify Mix: [X / Reset] | [↺ | ↻] | [⋮] [Save]
            item(key = "spotify-mix-topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (playlistTransitionContext != null) {
                                if (studioState.canUndo) showDiscardDialog = true
                                else onCancelPlaylistTransition()
                            } else {
                                onResetTransition()
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (playlistTransitionContext != null) "Batal edit transisi" else "Reset transisi",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Contextual Liquid Glass Undo/Redo Pill (only visible once edits exist)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (studioState.canUndo || studioState.canRedo) {
                            Row(
                                modifier = Modifier
                                    .liquidGlassContainer(colors = colors, shape = CircleShape)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onUndo,
                                    enabled = studioState.canUndo,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Undo perubahan",
                                        tint = if (studioState.canUndo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onRedo,
                                    enabled = studioState.canRedo,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                                        contentDescription = "Redo perubahan",
                                        tint = if (studioState.canRedo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceMuted)
                                .tactileClickable(reduceMotion = reduceMotion) { showOverflowDeckSheet = true }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Menu lagu dan opsi transisi"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        val canSave = studioState.deckATrack != null && studioState.deckBTrack != null
                        val saveBg by animateColorAsState(
                            targetValue = if (canSave) colors.accentPrimary else colors.surfaceMuted,
                            animationSpec = tween(220),
                            label = "savePillColor"
                        )
                        Surface(
                            color = saveBg,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(40.dp)
                                .tactileClickable(reduceMotion = reduceMotion, enabled = canSave) {
                                    if (playlistTransitionContext != null) {
                                        onSavePlaylistTransition()
                                    } else {
                                        showSaveDialog = true
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            ) {
                                Text(
                                    text = "Simpan",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (canSave) colors.onAccent else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (studioState.errorMessage != null) {
                item(key = "studio-err") {
                    Surface(
                        color = colors.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = studioState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onError,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (mixRenderError != null && !showSaveDialog) {
                item(key = "studio-render-error") {
                    Surface(
                        color = colors.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = mixRenderError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onError,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (mixRenderStatus != null) {
                item(key = "studio-render-status") {
                    Surface(
                        color = colors.successContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = mixRenderStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSuccess,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Compact Deck A -> Deck B Selector Pills for quick track loading
            item(key = "deck-pair-strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactDeckBadgeButton(
                        deckTag = "Deck A",
                        track = studioState.deckATrack,
                        bpmTenths = studioState.deckABpmTenths,
                        keyLabel = studioState.deckAKeyLabel,
                        keyBg = colors.accentPrimary,
                        isLoading = studioState.deckALoading,
                        reduceMotion = reduceMotion,
                        onClick = { pickerForDeckA = true },
                        modifier = Modifier.weight(1f)
                    )
                    CompactDeckBadgeButton(
                        deckTag = "Deck B",
                        track = studioState.deckBTrack,
                        bpmTenths = studioState.deckBBpmTenths,
                        keyLabel = studioState.deckBKeyLabel,
                        keyBg = Color(0xFFF4B6C2),
                        isLoading = studioState.deckBLoading,
                        reduceMotion = reduceMotion,
                        onClick = { pickerForDeckA = false },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Dual-Waveform RGB Editor (empty state until both Deck A and Deck B are selected)
            item(key = "rgb-waveform-editor") {
                val deckA = studioState.deckATrack
                val deckB = studioState.deckBTrack
                if (deckA == null || deckB == null) {
                    StudioEmptyWaveformCard(
                        hasDeckA = deckA != null,
                        hasDeckB = deckB != null,
                        reduceMotion = reduceMotion,
                        onPickDeckA = { pickerForDeckA = true },
                        onPickDeckB = { pickerForDeckA = false }
                    )
                } else {
                    SpotifyDualWaveformWindow(
                        studioState = studioState,
                        playheadStateFlow = playheadStateFlow,
                        focusedTab = focusedParamTab,
                        reduceMotion = reduceMotion,
                        onTogglePlay = onTogglePlay,
                        onOpenBarsSheet = { showBarLengthSheet = true },
                        onScrubPlayhead = onScrubPlayhead,
                        onSlipDeckOffset = onSlipDeckOffset,
                        onResetOffsets = onResetOffsets,
                        onBeginWaveformDrag = onBeginWaveformDrag,
                        onCommitWaveformDrag = onCommitWaveformDrag,
                        onTogglePreviewLoop = onTogglePreviewLoop
                    )
                }
            }

            item(key = "presets-label") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (hasBothDecks) 1f else 0.42f)
                        .padding(top = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    Text(
                        text = "Preset",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary
                    )
                }
            }

                // 12 Spotify Presets Horizontal Strip with gliding crystal selection pill
                item(key = "presets-carousel") {
                    val presets = TransitionPreset.entries
                    val selectedPresetIdx = presets.indexOf(studioState.preset).coerceAtLeast(0)
                    val presetBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
                    val targetBounds = presetBounds[selectedPresetIdx]
                    val animX = remember { Animatable(0f) }
                    val animW = remember { Animatable(0f) }
                    var placedOnce by remember { mutableStateOf(false) }

                    val presetScrollState = rememberScrollState()
                    val presetLabels = remember { presets.map { it.label } }
                    val densityPreset = androidx.compose.ui.platform.LocalDensity.current

                    LaunchedEffect(selectedPresetIdx, targetBounds, reduceMotion) {
                        val (tx, tw) = targetBounds ?: return@LaunchedEffect
                        if (!placedOnce || reduceMotion) {
                            animX.snapTo(tx)
                            animW.snapTo(tw)
                            placedOnce = true
                        } else {
                            val glideSpec = spring<Float>(dampingRatio = 0.88f, stiffness = 620f)
                            kotlinx.coroutines.coroutineScope {
                                launch { animX.animateTo(tx, glideSpec) }
                                launch { animW.animateTo(tw, glideSpec) }
                            }
                        }
                        val padPx = with(densityPreset) { 24.dp.toPx() }
                        val maxScroll = presetScrollState.maxValue
                        if (maxScroll > 0) {
                            val vpEnd = presetScrollState.value + presetScrollState.viewportSize
                            val dest = when {
                                selectedPresetIdx == 0 -> 0
                                selectedPresetIdx == presets.lastIndex -> maxScroll
                                tx < presetScrollState.value + padPx * 0.5f -> (tx - padPx).coerceAtLeast(0f).toInt()
                                tx + tw > vpEnd - padPx * 0.5f -> (tx + tw + padPx - presetScrollState.viewportSize).toInt().coerceIn(0, maxScroll)
                                else -> null
                            }
                            if (dest != null) {
                                if (reduceMotion) presetScrollState.scrollTo(dest)
                                else presetScrollState.animateScrollTo(dest, tween(180))
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (hasBothDecks) 1f else 0.42f)
                            .horizontalScroll(presetScrollState)
                            .padding(horizontal = 2.dp)
                            .drawBehind {
                                val r = size.height / 2f
                                val corner = CornerRadius(r, r)
                                val idleColor = colors.surfaceMuted
                                presetBounds.values.forEach { (px, pw) ->
                                    if (pw > 1f) {
                                        drawRoundRect(
                                            color = idleColor,
                                            topLeft = Offset(px, 0f),
                                            size = Size(pw, size.height),
                                            cornerRadius = corner
                                        )
                                    }
                                }
                                val w = animW.value
                                if (placedOnce && w > 2f) {
                                    drawRoundRect(
                                        color = colors.accentPrimary,
                                        topLeft = Offset(animX.value, 0f),
                                        size = Size(w, size.height),
                                        cornerRadius = corner
                                    )
                                }
                            }
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            presets.forEachIndexed { idx, preset ->
                                val isSelected = idx == selectedPresetIdx
                                val cardTextColor by animateColorAsState(
                                    targetValue = if (isSelected) colors.onAccent else colors.textPrimary,
                                    animationSpec = if (reduceMotion) tween(1) else tween(140),
                                    label = "presetCardFg"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(42.dp)
                                        .onPlaced { coords ->
                                            val entry = coords.positionInParent().x to coords.size.width.toFloat()
                                            if (presetBounds[idx] != entry) {
                                                presetBounds[idx] = entry
                                            }
                                        }
                                        .clip(CircleShape)
                                        .clickable(
                                            enabled = hasBothDecks,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onSelectPreset(preset) }
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (preset == TransitionPreset.AUTO) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = null,
                                                tint = cardTextColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = cardTextColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Stacked 6 Color-Coded Rows with inline expandable option accordions (keeps Deck A/B unobstructed)
                item(key = "param-rows-stack") {
                    val isNoTransition = studioState.preset == TransitionPreset.NO_TRANSITION
                    val eqOverridesBass = hasBothDecks &&
                        !isNoTransition &&
                        studioState.bassStyle != BassSwapStyle.NONE &&
                        (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE ||
                            studioState.eqStyle == EqTransitionStyle.VOCAL_MID_DUCK)
                    val targetLoopBpm = if (studioState.loopTarget == LoopTarget.OUTRO_A) {
                        studioState.deckABpmTenths
                    } else {
                        studioState.deckBBpmTenths
                    }
                    val loopRepeats = computeActualLoopRepeats(
                        item = studioState.loopingStyle,
                        windowMs = studioState.transitionWindowMs,
                        targetBpmTenths = targetLoopBpm,
                        fallbackBars = studioState.transitionBars
                    )
                    val loopOverviewLabel = when {
                        isNoTransition -> "None"
                        studioState.loopingStyle != LoopingTransitionStyle.NONE && loopRepeats > 0 ->
                            "${studioState.loopingStyle.label} · ×$loopRepeats"
                        else -> studioState.loopingStyle.label
                    }

                    val effectBarColor = if (colors.background.luminance() < 0.5f) EffectWhite else Color(0xFF475569)
                    val paramEntries = listOf(
                        Triple(TransitionParamTab.VOLUME, if (isNoTransition) "None" else studioState.volumeStyle.label, VolumeBlue),
                        Triple(TransitionParamTab.BASS, if (isNoTransition) "None" else studioState.bassStyle.label, BassCoral),
                        Triple(TransitionParamTab.EQ, if (isNoTransition) "None" else studioState.eqStyle.label, EqAmber),
                        Triple(TransitionParamTab.FILTER, if (isNoTransition) "None" else studioState.filterStyle.compactRowLabel(), FilterViolet),
                        Triple(TransitionParamTab.EFFECTS, if (isNoTransition) "None" else studioState.effectStyle.label, effectBarColor),
                        Triple(TransitionParamTab.LOOPING, loopOverviewLabel, LoopGold)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        paramEntries.forEach { (tab, valueLabel, barColor) ->
                            val isSelectedTab = focusedParamTab == tab
                            val badge = if (tab == TransitionParamTab.EQ && eqOverridesBass) "Override Bass" else null
                            TransitionParameterRow(
                                title = tab.title,
                                valueLabel = valueLabel,
                                barColor = barColor,
                                reduceMotion = reduceMotion,
                                enabled = hasBothDecks,
                                dimmed = !hasBothDecks || isNoTransition,
                                expanded = isSelectedTab,
                                badgeText = badge,
                                badgeColor = BassCoral,
                                onClick = {
                                    focusedParamTab = tab
                                }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isNoTransition) 56.dp else 48.dp)
                                .alpha(if (hasBothDecks && !isNoTransition) 1f else 0.45f)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Beatmatching",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary
                                )
                                if (isNoTransition) {
                                    Text(
                                        text = "Beatmatch tidak tersedia",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary.copy(alpha = 0.7f)
                                    )
                                }
                            }
                            Switch(
                                checked = !isNoTransition && studioState.beatmatchingEnabled,
                                enabled = hasBothDecks && !isNoTransition,
                                onCheckedChange = onToggleBeatmatching,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onAccent,
                                    checkedTrackColor = colors.accentPrimary,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surfaceMuted
                                )
                            )
                        }

                        if (playlistTransitionContext != null) {
                            val canSavePair = studioState.deckATrack != null && studioState.deckBTrack != null
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = if (canSavePair) colors.accentPrimary.copy(alpha = 0.16f) else colors.surfaceMuted,
                                shape = CircleShape,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (canSavePair) colors.accentPrimary.copy(alpha = 0.55f) else colors.divider
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .tactileClickable(reduceMotion = reduceMotion, enabled = canSavePair) {
                                        onSaveAndPlayPlaylistTransition()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = if (canSavePair) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Simpan & Putar",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (canSavePair) colors.accentPrimary else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        AnimatedVisibility(
            visible = studioScrolled,
            enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { -it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = colors.divider,
                modifier = Modifier.fillMaxWidth()
            )
        }
        }

    // Elevated opaque modal bottom sheet for transition options (clean scrim, zero bleed-through over Deck A/B)
    val activeModalTab = focusedParamTab
    if (activeModalTab != null) {
        val paramSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val modalPagerState = rememberPagerState(
            initialPage = activeModalTab.ordinal,
            pageCount = { TransitionParamTab.entries.size }
        )
        LaunchedEffect(modalPagerState.settledPage) {
            val active = TransitionParamTab.entries.getOrNull(modalPagerState.settledPage)
            if (active != null && active != focusedParamTab) {
                focusedParamTab = active
            }
        }
        val isDarkSheet = colors.background.luminance() < 0.5f
        val sheetBg = if (isDarkSheet) Color(0xFF18191C) else colors.surface

        ModalBottomSheet(
            onDismissRequest = { focusedParamTab = null },
            sheetState = paramSheetState,
            containerColor = sheetBg,
            scrimColor = Color.Black.copy(alpha = 0.68f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textSecondary.copy(alpha = 0.45f))
                    )
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalPager(
                    state = modalPagerState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIdx ->
                    val tab = TransitionParamTab.entries[pageIdx]
                    InlineParameterOptionPanel(
                        tab = tab,
                        studioState = studioState,
                        reduceMotion = reduceMotion,
                        inModalSheet = true,
                        onSelectVolume = onSelectVolumeStyle,
                        onSelectBass = onSelectBassStyle,
                        onSelectEq = onSelectEqStyle,
                        onSelectFilter = onSelectFilterStyle,
                        onSelectEffect = onSelectEffectStyle,
                        onSelectLooping = onSelectLoopingStyle,
                        onSelectLoopTarget = onSelectLoopTarget,
                        onCustomVolumeMidpoint = onCustomVolumeMidpoint,
                        onCustomVolumeFloorBChange = onCustomVolumeFloorBChange,
                        onCustomEqSwapPos = onCustomEqSwapPos,
                        onCustomFilterIntensity = onCustomFilterIntensity,
                        onCustomEffectMix = onCustomEffectMix,
                        onClose = { focusedParamTab = null }
                    )
                }

                // 6 Page Indicator Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isDarkSheet) Color(0xFF26272B) else colors.surfaceMuted)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    TransitionParamTab.entries.forEachIndexed { idx, tab ->
                        val active = modalPagerState.targetPage == idx
                        val dotSize by animateDpAsState(
                            targetValue = if (active) 9.dp else 6.dp,
                            animationSpec = spring(dampingRatio = 0.72f),
                            label = "modalPagerDot"
                        )
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(
                                    if (active) colors.textPrimary else colors.textSecondary.copy(alpha = 0.40f)
                                )
                                .clickable {
                                    focusedParamTab = tab
                                    scope.launch { modalPagerState.animateScrollToPage(idx) }
                                }
                        )
                    }
                }
            }
        }
    }

    // Bar Length Selector Sheet (2, 4, 8, 16 bars with seconds, per-track %, and lock rules)
    if (showBarLengthSheet) {
        val barSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val baseWinMs = studioState.transitionWindowMs.coerceAtLeast(0L)
        val impliedZoneA = if (baseWinMs > 0L) baseWinMs + (-studioState.deckAMinOffsetMs.coerceAtMost(0L)) else 0L
        val impliedZoneB = if (baseWinMs > 0L) baseWinMs + studioState.deckBMaxOffsetMs.coerceAtLeast(0L) else 0L
        val rawDecodedCapA = studioState.deckADecodedDurationMs.takeIf { it > 0L } ?: MAX_STUDIO_DECODE_MS
        val rawDecodedCapB = studioState.deckBDecodedDurationMs.takeIf { it > 0L } ?: MAX_STUDIO_DECODE_MS
        val minDecodedCapMs = minOf(rawDecodedCapA, rawDecodedCapB)
        val rawDurAMs = studioState.deckATrack?.durationMs?.takeIf { it > 0L } ?: 0L
        val rawDurBMs = studioState.deckBTrack?.durationMs?.takeIf { it > 0L } ?: 0L
        val fallbackDurAMs = maxOf(
            studioState.deckADecodedDurationMs.takeIf { it > 0L } ?: 0L,
            impliedZoneA
        )
        val fallbackDurBMs = maxOf(
            studioState.deckBDecodedDurationMs.takeIf { it > 0L } ?: 0L,
            impliedZoneB
        )
        val durAMs = if (rawDurAMs > 0L) maxOf(rawDurAMs, impliedZoneA) else fallbackDurAMs
        val durBMs = if (rawDurBMs > 0L) maxOf(rawDurBMs, impliedZoneB) else fallbackDurBMs
        val shorterTrackMs = when {
            durAMs > 0L && durBMs > 0L -> minOf(durAMs, durBMs)
            durAMs > 0L -> durAMs
            durBMs > 0L -> durBMs
            else -> 0L
        }
        val hasLockedBars = listOf(2, 4, 8, 16).any { it !in studioState.allowedBars }
        ModalBottomSheet(
            onDismissRequest = { showBarLengthSheet = false },
            sheetState = barSheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(2, 4, 8, 16).forEach { barCount ->
                        val isAllowed = barCount in studioState.allowedBars
                        val selected = studioState.transitionBars == barCount
                        val previewMs = TransitionCurveMath.computeTransitionWindowMs(
                            bars = barCount,
                            durAMs = durAMs,
                            durBMs = durBMs,
                            bpmATenths = studioState.deckABpmTenths,
                            bpmBTenths = studioState.deckBBpmTenths,
                            maxUsableZoneMs = minDecodedCapMs
                        )
                        val secText = if (previewMs >= 1_000L) {
                            String.format(java.util.Locale.US, "%.1f dtk", previewMs / 1000f)
                        } else {
                            "${previewMs} ms"
                        }
                        val pctA = TransitionCurveMath.computeTrackPercentOfDuration(previewMs, durAMs)
                        val pctB = TransitionCurveMath.computeTrackPercentOfDuration(previewMs, durBMs)
                        val showSplitPct = pctA != null && pctB != null && abs(pctA - pctB) >= 0.1f
                        val pctText = when {
                            showSplitPct -> String.format(java.util.Locale.US, "A %.1f%% · B %.1f%%", pctA, pctB)
                            pctA != null -> String.format(java.util.Locale.US, "%.1f%%", pctA)
                            pctB != null -> String.format(java.util.Locale.US, "%.1f%%", pctB)
                            else -> null
                        }
                        val cardBg = when {
                            selected && isAllowed -> colors.textPrimary
                            isAllowed -> colors.surfaceMuted
                            else -> colors.surfaceMuted.copy(alpha = 0.55f)
                        }
                        val fgPrimary = when {
                            selected && isAllowed -> colors.surface
                            isAllowed -> colors.textPrimary
                            else -> colors.textPrimary.copy(alpha = 0.36f)
                        }
                        val fgSecondary = when {
                            selected && isAllowed -> colors.surface.copy(alpha = 0.72f)
                            isAllowed -> colors.textSecondary
                            else -> colors.textSecondary.copy(alpha = 0.38f)
                        }
                        Surface(
                            color = cardBg,
                            shape = RoundedCornerShape(12.dp),
                            border = if (!isAllowed) BorderStroke(0.6.dp, colors.divider) else null,
                            modifier = Modifier
                                .weight(1f)
                                .height(86.dp)
                                .tactileClickable(reduceMotion = reduceMotion, enabled = isAllowed) {
                                    onSelectBars(barCount)
                                    showBarLengthSheet = false
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 3.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (!isAllowed) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Terkunci",
                                            tint = fgPrimary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Text(
                                        text = "$barCount bars",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = fgPrimary,
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = secText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = fgSecondary,
                                    maxLines = 1
                                )
                                if (pctText != null) {
                                    Text(
                                        text = pctText,
                                        style = if (showSplitPct) {
                                            MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                letterSpacing = (-0.2).sp
                                            )
                                        } else {
                                            MaterialTheme.typography.labelSmall
                                        },
                                        color = fgSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                if (hasLockedBars) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(WarningAmber.copy(alpha = 0.14f))
                            .border(0.6.dp, WarningAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = studioState.barLockReason ?: "Selisih BPM terlalu jauh atau beatgrid belum stabil",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (colors.background.luminance() < 0.5f) Color(0xFFFDE68A) else Color(0xFF92400E)
                        )
                    }
                }
                val activeWinText = if (studioState.transitionWindowMs < 1_000L) {
                    "${studioState.transitionWindowMs} ms"
                } else {
                    String.format(java.util.Locale.US, "%.1f dtk", studioState.transitionWindowMs / 1000f)
                }
                val maxWinCapSec = DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS / 1000L
                val maxMixPct = (DualDeckStudioEngine.MAX_MIX_RATIO * 100f).toInt()
                val maxScrollPct = (DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO * 100f).toInt()
                val rawWinLimitMs = if (shorterTrackMs > 0L) {
                    minOf(
                        DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS,
                        (shorterTrackMs * DualDeckStudioEngine.MAX_MIX_RATIO).toLong()
                    )
                } else {
                    DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS
                }
                val decodedWinCapNote = if (minDecodedCapMs < rawWinLimitMs) {
                    val decSec = String.format(java.util.Locale.US, "%.0f", minDecodedCapMs / 1000f)
                    " (buffer $decSec dtk)"
                } else {
                    ""
                }
                val isScrollBufferCapped =
                    (studioState.targetMaxScrollZoneAMs > studioState.maxScrollZoneAMs && studioState.maxScrollZoneAMs > 0L) ||
                        (studioState.targetMaxScrollZoneBMs > studioState.maxScrollZoneBMs && studioState.maxScrollZoneBMs > 0L)
                val bufferNote = if (isScrollBufferCapped) {
                    val cappedScrollMs = listOfNotNull(
                        studioState.maxScrollZoneAMs.takeIf { studioState.targetMaxScrollZoneAMs > it && it > 0L },
                        studioState.maxScrollZoneBMs.takeIf { studioState.targetMaxScrollZoneBMs > it && it > 0L }
                    ).minOrNull() ?: MAX_STUDIO_DECODE_MS
                    val capSec = String.format(java.util.Locale.US, "%.0f", cappedScrollMs / 1000f)
                    " Ruang geser diselaraskan ke buffer $capSec dtk (target $maxScrollPct%)."
                } else {
                    ""
                }
                Text(
                    text = "Pilih panjang transisi (maks $maxWinCapSec dtk / $maxMixPct% lagu terpendek$decodedWinCapNote). Jendela aktif: $activeWinText.$bufferNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    // Overflow [⋮] Options Sheet: Pick Track A, Pick Track B, Reset Transition
    if (showOverflowDeckSheet) {
        val optSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOverflowDeckSheet = false },
            sheetState = optSheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Opsi transisi",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                if (playlistTransitionContext != null) {
                    val canSavePair = studioState.deckATrack != null && studioState.deckBTrack != null
                    Button(
                        onClick = {
                            showOverflowDeckSheet = false
                            onSaveAndPlayPlaylistTransition()
                        },
                        enabled = canSavePair,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Simpan & Putar",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Button(
                    onClick = {
                        showOverflowDeckSheet = false
                        pickerForDeckA = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceMuted,
                        contentColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Pilih Outgoing Track (Deck A)")
                }
                Button(
                    onClick = {
                        showOverflowDeckSheet = false
                        pickerForDeckA = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceMuted,
                        contentColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Pilih Incoming Track (Deck B)")
                }
                Button(
                    onClick = {
                        onResetTransition()
                        showOverflowDeckSheet = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.errorContainer,
                        contentColor = colors.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Reset transisi ke bawaan")
                }
            }
        }
    }

    if (showSaveDialog) {
        val estimatedTotalMs = remember(
            studioState.deckATrack?.id,
            studioState.deckBTrack?.id,
            studioState.transitionBars,
            studioState.deckABpmTenths,
            studioState.deckBBpmTenths,
            studioState.deckAOffsetMs,
            studioState.deckBOffsetMs,
            studioState.loopingStyle,
            studioState.loopTarget,
            exportLeadSec,
            exportTailSec
        ) {
            estimateExportDurationMs(exportLeadSec, exportTailSec)
        }
        val leadOptions = listOf(0, 4, 8, 15)
        val tailOptions = listOf(0, 6, 12, 20)
        val activeOffsetSummary = if (studioState.deckAOffsetMs != 0L || studioState.deckBOffsetMs != 0L) {
            String.format(
                java.util.Locale.US,
                "Offset A %+.1fs · B %+.1fs",
                studioState.deckAOffsetMs / 1000f,
                studioState.deckBOffsetMs / 1000f
            )
        } else {
            null
        }
        val activeLoopSummary = if (studioState.loopingStyle != LoopingTransitionStyle.NONE) {
            val targetShort = if (studioState.loopTarget == LoopTarget.OUTRO_A) "Outro A" else "Intro B"
            "Loop ${studioState.loopingStyle.label} ($targetShort)"
        } else {
            null
        }
        val exportSummaryText = listOfNotNull(
            "Transisi ${studioState.transitionBars} bar (${studioState.preset.label})",
            "Estimasi durasi: ${formatDurationClock(estimatedTotalMs)}",
            activeOffsetSummary,
            activeLoopSummary
        ).joinToString(" · ")
        SpofyConfirmDialog(
            title = "Export Transition Mix (.WAV)",
            confirmLabel = "Render WAV",
            onDismiss = {
                onClearMixError()
                showSaveDialog = false
            },
            onConfirm = {
                val trimmed = exportTitle.trim()
                val valid = com.spofy.app.data.cache.OfflineCacheManager.validateExportFilename(trimmed)
                onExportMix(trimmed, exportLeadSec, exportTailSec)
                if (valid is com.spofy.app.data.cache.FilenameValidationResult.Valid) {
                    showSaveDialog = false
                }
            }
        ) {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = exportSummaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                val studioDialogFieldBg = if (colors.background.luminance() < 0.5f) Color(0xFF2A2A2A) else colors.surfaceMuted
                SpofyInputField(
                    value = exportTitle,
                    onValueChange = {
                        exportTitle = it
                        if (mixRenderError != null) onClearMixError()
                    },
                    label = "Nama file mix (tanpa .wav)",
                    placeholder = "Spofy_Transition_01",
                    errorText = mixRenderError,
                    containerColor = studioDialogFieldBg
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Durasi sebelum transisi (Lead-in)", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        leadOptions.forEach { sec ->
                            val selected = exportLeadSec == sec
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) colors.accentPrimary else studioDialogFieldBg,
                                animationSpec = if (reduceMotion) tween(1) else tween(180),
                                label = "LeadPillBg"
                            )
                            val pillFg by animateColorAsState(
                                targetValue = if (selected) colors.onAccent else colors.textPrimary,
                                animationSpec = if (reduceMotion) tween(1) else tween(160),
                                label = "LeadPillFg"
                            )
                            Surface(
                                color = pillBg,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .tactileClickable(reduceMotion = reduceMotion) { exportLeadSec = sec }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${sec}s",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = pillFg
                                    )
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Durasi sesudah transisi (Tail-out)", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tailOptions.forEach { sec ->
                            val selected = exportTailSec == sec
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) colors.accentPrimary else studioDialogFieldBg,
                                animationSpec = if (reduceMotion) tween(1) else tween(180),
                                label = "TailPillBg"
                            )
                            val pillFg by animateColorAsState(
                                targetValue = if (selected) colors.onAccent else colors.textPrimary,
                                animationSpec = if (reduceMotion) tween(1) else tween(160),
                                label = "TailPillFg"
                            )
                            Surface(
                                color = pillBg,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .tactileClickable(reduceMotion = reduceMotion) { exportTailSec = sec }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${sec}s",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = pillFg
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pickerForDeckA?.let { isDeckA ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var pickerQuery by remember(isDeckA) { mutableStateOf("") }
        val trimmedQuery = pickerQuery.trim()
        val localFiltered = remember(availableTracks, trimmedQuery) {
            val distinct = availableTracks.distinctBy { it.id }
            if (trimmedQuery.isBlank()) {
                distinct
            } else {
                distinct.filter {
                    it.title.contains(trimmedQuery, ignoreCase = true) ||
                        it.artist.contains(trimmedQuery, ignoreCase = true)
                }
            }
        }
        val mergedTracks = remember(localFiltered, onlineSearchResults, trimmedQuery) {
            if (trimmedQuery.length >= 2) {
                (localFiltered + onlineSearchResults).distinctBy { it.id }
            } else {
                localFiltered
            }
        }

        ModalBottomSheet(
            onDismissRequest = {
                onClearOnlineSearch()
                pickerForDeckA = null
            },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isDeckA) "Pilih Outgoing Track (Deck A)" else "Pilih Incoming Track (Deck B)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )

                // Soft frosted glass search bar inside Deck picker
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .liquidGlassContainer(colors = colors, shape = CircleShape, elevation = 0.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (pickerQuery.isEmpty()) {
                            Text(
                                text = "Cari lagu atau artis untuk Deck ${if (isDeckA) "A" else "B"}...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = pickerQuery,
                            onValueChange = { next ->
                                pickerQuery = next
                                onSearchOnlineTracks(next)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accentPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (onlineSearchLoading) {
                        CircularProgressIndicator(
                            color = colors.accentPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (pickerQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                pickerQuery = ""
                                onClearOnlineSearch()
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Hapus pencarian",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (mergedTracks.isEmpty() && !onlineSearchLoading) {
                    EmptyStateCard(
                        title = if (trimmedQuery.isBlank()) "Belum ada track tersedia" else "Lagu tidak ditemukan",
                        message = if (trimmedQuery.isBlank()) {
                            "Ketik judul lagu atau nama artis di bar pencarian di atas."
                        } else {
                            "Tidak ada hasil cocok untuk \"$trimmedQuery\"."
                        }
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(360.dp)) {
                        items(mergedTracks, key = { it.id }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .tactileClickable(reduceMotion) {
                                        onLoadDeck(isDeckA, track)
                                        onClearOnlineSearch()
                                        pickerForDeckA = null
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary)
                                    if (!track.artworkUri.isNullOrBlank()) {
                                        SpofyArtworkImage(
                                            uri = track.artworkUri,
                                            contentDescription = null,
                                            sizeDp = 44.dp,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = if (track.durationMs > 0L) {
                                        "${track.artist} · ${formatDurationClock(track.durationMs)}"
                                    } else {
                                        track.artist
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDeckBadgeButton(
    deckTag: String,
    track: TrackEntity?,
    bpmTenths: Int?,
    keyLabel: String,
    keyBg: Color,
    isLoading: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.6.dp, colors.divider),
        modifier = modifier
            .height(50.dp)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.accentPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else if (!track?.artworkUri.isNullOrBlank()) {
                    SpofyArtworkImage(
                        uri = track?.artworkUri,
                        contentDescription = track?.title,
                        sizeDp = 32.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isLoading -> "Memuat..."
                        track != null -> track.title
                        else -> deckTag
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoading) {
                        Text(
                            text = "Menganalisis BPM & key...",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (track != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(keyBg)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = keyLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (keyBg.luminance() > 0.45f) Color.Black else Color.White
                            )
                        }
                        Text(
                            text = bpmTenths?.let { "${(it / 10f).toInt()} bpm" } ?: "-- bpm",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = "Pilih lagu",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioEmptyWaveformCard(
    hasDeckA: Boolean,
    hasDeckB: Boolean,
    reduceMotion: Boolean,
    onPickDeckA: () -> Unit,
    onPickDeckB: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val subtitle = when {
        !hasDeckA && !hasDeckB -> "Pilih lagu outro untuk Deck A dan lagu intro untuk Deck B agar waveform serta kontrol transisi aktif."
        hasDeckA && !hasDeckB -> "Deck A siap. Pilih lagu berikutnya untuk Deck B agar zona mix 15% dapat ditampilkan."
        else -> "Deck B siap. Pilih lagu sebelumnya untuk Deck A agar zona mix 15% dapat ditampilkan."
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 218.dp)
            .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(18.dp))
            .border(0.8.dp, colors.divider, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.accentPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "Pilih minimal 2 lagu (Deck A & Deck B) untuk memulai Mix",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                val deckAMissing = !hasDeckA
                Surface(
                    color = if (deckAMissing) colors.accentPrimary else colors.surfaceMuted,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(40.dp)
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onPickDeckA)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = if (deckAMissing) "Pilih Deck A" else "Ganti Deck A",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (deckAMissing) colors.onAccent else colors.textPrimary
                        )
                    }
                }
                val deckBMissing = !hasDeckB
                Surface(
                    color = if (deckBMissing) colors.accentPrimary else colors.surfaceMuted,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(40.dp)
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onPickDeckB)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = if (deckBMissing) "Pilih Deck B" else "Ganti Deck B",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (deckBMissing) colors.onAccent else colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

private fun sampleRgbWaveAt(samples: List<RgbWaveformBin>, normPos: Float): RgbWaveformBin {
    if (samples.isEmpty()) return RgbWaveformBin(0f, 0f, 0f)
    if (samples.size == 1) return samples[0]
    val scaled = normPos.coerceIn(0f, 1f) * (samples.size - 1)
    val lo = scaled.toInt().coerceIn(0, samples.size - 1)
    val hi = (lo + 1).coerceAtMost(samples.size - 1)
    val frac = (scaled - lo).coerceIn(0f, 1f)
    val a = samples[lo]
    val b = samples[hi]
    return RgbWaveformBin(
        low = a.low + (b.low - a.low) * frac,
        mid = a.mid + (b.mid - a.mid) * frac,
        high = a.high + (b.high - a.high) * frac
    )
}

private fun formatMaxZoneBadge(
    maxZoneMs: Float,
    targetScrollMs: Long,
    decodedCapMs: Long = MAX_STUDIO_DECODE_MS
): String {
    val sec = maxZoneMs / 1000f
    val secText = if (maxZoneMs < 10_000f) {
        String.format(java.util.Locale.US, "%.1fs", sec)
    } else {
        String.format(java.util.Locale.US, "%.0fs", sec)
    }
    val isBufferCapped = targetScrollMs > maxZoneMs + 100f ||
        (decodedCapMs > 0L && maxZoneMs <= decodedCapMs.toFloat() + 1f && targetScrollMs > decodedCapMs + 100L)
    val maxScrollPct = (DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO * 100f).toInt()
    return if (isBufferCapped) {
        "Geser $secText (buffer)"
    } else {
        "Geser $secText ($maxScrollPct%)"
    }
}

@Composable
private fun SpotifyDualWaveformWindow(
    studioState: StudioUiState,
    playheadStateFlow: StateFlow<StudioPlayheadState>?,
    focusedTab: TransitionParamTab?,
    reduceMotion: Boolean,
    onTogglePlay: () -> Unit,
    onOpenBarsSheet: () -> Unit,
    onScrubPlayhead: (Float) -> Unit,
    onSlipDeckOffset: (Boolean, Long) -> Unit,
    onResetOffsets: () -> Unit,
    onBeginWaveformDrag: () -> Boolean,
    onCommitWaveformDrag: (Boolean, Long, Boolean) -> Unit,
    onTogglePreviewLoop: (Boolean) -> Unit
) {
    val colors = LocalSpofyColors.current
    val scope = rememberCoroutineScope()
    val waveA = studioState.deckAWaveform
    val waveB = studioState.deckBWaveform
    val isDeckALoadingWave = studioState.deckALoading
    val isDeckBLoadingWave = studioState.deckBLoading
    val skeletonPhase = if ((isDeckALoadingWave || isDeckBLoadingWave) && !reduceMotion) {
        val skeletonTransition = rememberInfiniteTransition(label = "waveSkeleton")
        skeletonTransition.animateFloat(
            initialValue = -0.25f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveSkeletonPhase"
        ).value
    } else {
        0.5f
    }

    val isNoTransition = studioState.preset == TransitionPreset.NO_TRANSITION
    val windowMs = (studioState.transitionWindowMs.takeIf { it > 0L } ?: 1_000L).coerceAtLeast(100L)
    val minOffA = studioState.deckAMinOffsetMs.coerceAtMost(0L)
    val maxOffB = studioState.deckBMaxOffsetMs.coerceAtLeast(0L)
    val engineImpliedZoneA = windowMs + (-minOffA)
    val engineImpliedZoneB = windowMs + maxOffB
    val rawTrackDurAMs = studioState.deckATrack?.durationMs?.takeIf { it > 0L } ?: 0L
    val rawTrackDurBMs = studioState.deckBTrack?.durationMs?.takeIf { it > 0L } ?: 0L
    val rawDecodedCapA = studioState.deckADecodedDurationMs.takeIf { it > 0L } ?: MAX_STUDIO_DECODE_MS
    val rawDecodedCapB = studioState.deckBDecodedDurationMs.takeIf { it > 0L } ?: MAX_STUDIO_DECODE_MS
    val fallbackDurAMs = maxOf(
        studioState.deckADecodedDurationMs.takeIf { it > 0L } ?: 0L,
        engineImpliedZoneA,
        windowMs,
        10_000L
    )
    val fallbackDurBMs = maxOf(
        studioState.deckBDecodedDurationMs.takeIf { it > 0L } ?: 0L,
        engineImpliedZoneB,
        windowMs,
        10_000L
    )
    val durAMs = if (rawTrackDurAMs > 0L) maxOf(rawTrackDurAMs, engineImpliedZoneA) else fallbackDurAMs
    val durBMs = if (rawTrackDurBMs > 0L) maxOf(rawTrackDurBMs, engineImpliedZoneB) else fallbackDurBMs
    val maxScrollZoneAMs = studioState.maxScrollZoneAMs.takeIf { it > 0L }
        ?: TransitionCurveMath.computeEffectiveScrollZoneMs(durAMs, rawDecodedCapA)
    val maxScrollZoneBMs = studioState.maxScrollZoneBMs.takeIf { it > 0L }
        ?: TransitionCurveMath.computeEffectiveScrollZoneMs(durBMs, rawDecodedCapB)
    val targetScrollZoneAMs = studioState.targetMaxScrollZoneAMs.takeIf { it > 0L }
        ?: TransitionCurveMath.computeTargetMaxScrollZoneMs(durAMs)
    val targetScrollZoneBMs = studioState.targetMaxScrollZoneBMs.takeIf { it > 0L }
        ?: TransitionCurveMath.computeTargetMaxScrollZoneMs(durBMs)
    val maxZoneAMs = maxOf(maxScrollZoneAMs.toFloat(), windowMs.toFloat())
        .let { if (rawDecodedCapA > 0L) minOf(it, rawDecodedCapA.toFloat()) else it }
    val maxZoneBMs = maxOf(maxScrollZoneBMs.toFloat(), windowMs.toFloat())
        .let { if (rawDecodedCapB > 0L) minOf(it, rawDecodedCapB.toFloat()) else it }
    val decodedDurAMs = minOf(durAMs, rawDecodedCapA).coerceAtLeast(windowMs)
    val decodedDurBMs = minOf(durBMs, rawDecodedCapB).coerceAtLeast(windowMs)

    val windowFracA = (windowMs.toFloat() / durAMs.toFloat()).coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val windowFracB = (windowMs.toFloat() / durBMs.toFloat()).coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val maxZoneFracA = (maxZoneAMs / durAMs.toFloat()).coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val maxZoneFracB = (maxZoneBMs / durBMs.toFloat()).coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val deckABaseStart = (1f - windowFracA).coerceIn(1f - DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO, 1f - MIN_WINDOW_FRAC)
    val deckBBaseStart = 0f

    val boxHeight = if (focusedTab != null) 196.dp else 212.dp
    var dragDeckIsA by remember { mutableStateOf<Boolean?>(null) }
    var dragPreviewOffsetAMs by remember { mutableStateOf<Long?>(null) }
    var dragPreviewOffsetBMs by remember { mutableStateOf<Long?>(null) }
    var isWaveInteracting by remember { mutableStateOf(false) }
    var waveTouchNonce by remember { mutableIntStateOf(0) }
    var showWaveControls by remember { mutableStateOf(false) }

    val displayOffsetAMs = dragPreviewOffsetAMs ?: studioState.deckAOffsetMs
    val displayOffsetBMs = dragPreviewOffsetBMs ?: studioState.deckBOffsetMs
    val hasSlip = displayOffsetAMs != 0L || displayOffsetBMs != 0L

    // Smooth auto-snap animatables for external offset/bar changes + rubber-band overscroll springs
    val animOffsetAMs = remember { Animatable(studioState.deckAOffsetMs.toFloat()) }
    val animOffsetBMs = remember { Animatable(studioState.deckBOffsetMs.toFloat()) }
    val rubberBandA = remember { Animatable(0f) }
    val rubberBandB = remember { Animatable(0f) }
    var rubberJobA by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var rubberJobB by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val latestOffsetA by rememberUpdatedState(studioState.deckAOffsetMs)
    val latestOffsetB by rememberUpdatedState(studioState.deckBOffsetMs)
    val latestMinOffA by rememberUpdatedState(minOffA)
    val latestMaxOffB by rememberUpdatedState(maxOffB)
    val latestWindowMs by rememberUpdatedState(windowMs)
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val latestOnScrub by rememberUpdatedState(onScrubPlayhead)
    val latestOnBeginDrag by rememberUpdatedState(onBeginWaveformDrag)
    val latestOnCommitDrag by rememberUpdatedState(onCommitWaveformDrag)
    val latestIsDeckALoading by rememberUpdatedState(isDeckALoadingWave)
    val latestIsDeckBLoading by rememberUpdatedState(isDeckBLoadingWave)
    val stepAMs = oneBeatMs(studioState.deckABpmTenths)
    val stepBMs = oneBeatMs(studioState.deckBBpmTenths)

    LaunchedEffect(studioState.deckAOffsetMs, studioState.deckATrack?.id, dragDeckIsA, reduceMotion) {
        if (dragDeckIsA == true) return@LaunchedEffect
        val target = studioState.deckAOffsetMs.toFloat()
        if (reduceMotion) {
            animOffsetAMs.snapTo(target)
        } else if (abs(animOffsetAMs.value - target) > 0.5f) {
            animOffsetAMs.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)
            )
        }
    }

    LaunchedEffect(studioState.deckBOffsetMs, studioState.deckBTrack?.id, dragDeckIsA, reduceMotion) {
        if (dragDeckIsA == false) return@LaunchedEffect
        val target = studioState.deckBOffsetMs.toFloat()
        if (reduceMotion) {
            animOffsetBMs.snapTo(target)
        } else if (abs(animOffsetBMs.value - target) > 0.5f) {
            animOffsetBMs.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)
            )
        }
    }

    LaunchedEffect(waveTouchNonce, isWaveInteracting, focusedTab, isNoTransition) {
        if (focusedTab != null || isNoTransition) {
            showWaveControls = false
            return@LaunchedEffect
        }
        if (isWaveInteracting) {
            showWaveControls = true
        } else if (waveTouchNonce > 0) {
            showWaveControls = true
            delay(2_000L)
            showWaveControls = false
        }
    }

    val beatTickAlpha by animateFloatAsState(
        targetValue = if (focusedTab == null && showWaveControls && !isNoTransition) 1f else 0f,
        animationSpec = if (reduceMotion) tween(1) else tween(200),
        label = "beatTickAlpha"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = focusedTab == null && showWaveControls && !isNoTransition,
            enter = if (reduceMotion) fadeIn(tween(1)) else expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = if (reduceMotion) fadeOut(tween(1)) else shrinkVertically(tween(220)) + fadeOut(tween(180))
        ) {
            OverviewWaveformMinimap(
                samples = waveA,
                durMs = durAMs,
                decodedSpanMs = decodedDurAMs,
                offsetMs = displayOffsetAMs,
                minOffsetMs = minOffA,
                maxOffsetMs = 0L,
                baseStartFrac = deckABaseStart,
                windowFrac = windowFracA,
                maxZoneFrac = maxZoneFracA,
                isDeckA = true,
                isLoading = isDeckALoadingWave,
                onScrubDeltaMs = { delta ->
                    waveTouchNonce++
                    onSlipDeckOffset(true, delta)
                },
                onBeginDrag = {
                    dragDeckIsA = true
                    latestOnBeginDrag()
                },
                onPreviewOffsetMs = { preview ->
                    dragPreviewOffsetAMs = preview
                },
                onCommitOffsetMs = { targetMs, wasPlaying ->
                    scope.launch {
                        animOffsetAMs.snapTo(targetMs.toFloat())
                        dragPreviewOffsetAMs = null
                        dragDeckIsA = null
                    }
                    latestOnCommitDrag(true, targetMs, wasPlaying)
                },
                onCancelDrag = { wasPlaying, startOffsetMs ->
                    dragPreviewOffsetAMs = null
                    dragDeckIsA = null
                    if (wasPlaying) {
                        latestOnCommitDrag(true, startOffsetMs, true)
                    }
                },
                onInteractingChange = { interacting ->
                    isWaveInteracting = interacting
                    if (!interacting) waveTouchNonce++
                }
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(boxHeight)
                .clipToBounds()
                .pointerInput(isNoTransition) {
                    if (isNoTransition) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    val maxPullPx = 42.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        isWaveInteracting = true
                        waveTouchNonce++
                        val startPos = down.position
                        val isDeckA = startPos.y < (size.height / 2f)
                        val isLaneLoading = if (isDeckA) latestIsDeckALoading else latestIsDeckBLoading
                        if (isDeckA) rubberJobA?.cancel() else rubberJobB?.cancel()
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragged = false
                        var scrolledVertically = false
                        var cancelledBySystem = false
                        var wasPlayingBeforeDrag = false

                        val minOff = if (isDeckA) latestMinOffA else 0L
                        val maxOff = if (isDeckA) 0L else latestMaxOffB
                        val initialOffsetMs = if (isDeckA) latestOffsetA else latestOffsetB
                        var virtualOffsetMs = initialOffsetMs.toFloat()
                        var clampedTargetMs = initialOffsetMs
                        val targetRubber = if (isDeckA) rubberBandA else rubberBandB
                        val targetAnim = if (isDeckA) animOffsetAMs else animOffsetBMs
                        var lastDampedPx = targetRubber.value

                        var committedOnEnd = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val anyPressed = event.changes.any { it.pressed }
                                if (!anyPressed) {
                                    if (event.changes.any { it.isConsumed }) {
                                        cancelledBySystem = true
                                    }
                                    break
                                }
                                val activeChange = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                                if (activeChange.isConsumed) {
                                    cancelledBySystem = true
                                    break
                                }
                                val delta = activeChange.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                if (!dragged && !scrolledVertically) {
                                    if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy)) {
                                        if (isLaneLoading) {
                                            scrolledVertically = true
                                            break
                                        }
                                        dragged = true
                                        dragDeckIsA = isDeckA
                                        wasPlayingBeforeDrag = latestOnBeginDrag()
                                        if (isDeckA) dragPreviewOffsetAMs = clampedTargetMs else dragPreviewOffsetBMs = clampedTargetMs
                                    } else if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                                        scrolledVertically = true
                                        break
                                    }
                                }
                                if (dragged && delta.x != 0f) {
                                    activeChange.consume()
                                    val winWidthPx = (size.width * 0.70f).coerceAtLeast(1f)
                                    val curWindowMs = latestWindowMs.coerceAtLeast(100L).toFloat()
                                    val msPerPx = curWindowMs / winWidthPx
                                    val pxPerMs = winWidthPx / curWindowMs
                                    val deltaMsFloat = -(delta.x * msPerPx)
                                    virtualOffsetMs += deltaMsFloat
                                    val clampedFloat = virtualOffsetMs.coerceIn(minOff.toFloat(), maxOff.toFloat())
                                    clampedTargetMs = clampedFloat.toLong()
                                    if (isDeckA) {
                                        dragPreviewOffsetAMs = clampedTargetMs
                                    } else {
                                        dragPreviewOffsetBMs = clampedTargetMs
                                    }
                                    val overscrollMs = virtualOffsetMs - clampedFloat
                                    val rawOverPx = -overscrollMs * pxPerMs
                                    val dampedPx = if (abs(rawOverPx) > 0.01f) {
                                        maxPullPx * (rawOverPx / (abs(rawOverPx) + maxPullPx))
                                    } else {
                                        0f
                                    }
                                    lastDampedPx = dampedPx
                                    if (isDeckA) {
                                        rubberJobA?.cancel()
                                        rubberJobA = scope.launch { targetRubber.snapTo(dampedPx) }
                                    } else {
                                        rubberJobB?.cancel()
                                        rubberJobB = scope.launch { targetRubber.snapTo(dampedPx) }
                                    }
                                }
                            }

                            if (dragged && !cancelledBySystem) {
                                committedOnEnd = true
                                val finalTargetMs = clampedTargetMs
                                scope.launch {
                                    targetAnim.snapTo(finalTargetMs.toFloat())
                                    if (isDeckA) dragPreviewOffsetAMs = null else dragPreviewOffsetBMs = null
                                    dragDeckIsA = null
                                }
                                latestOnCommitDrag(isDeckA, finalTargetMs, wasPlayingBeforeDrag)
                            } else if (!dragged && !scrolledVertically && !cancelledBySystem) {
                                val winStart = size.width * 0.15f
                                val winEnd = size.width * 0.85f
                                val span = (winEnd - winStart).coerceAtLeast(1f)
                                latestOnScrub(((startPos.x - winStart) / span).coerceIn(0f, 1f))
                            }

                            if (abs(lastDampedPx) > 0.5f || abs(targetRubber.value) > 0.5f) {
                                if (isDeckA) rubberJobA?.cancel() else rubberJobB?.cancel()
                                val settleJob = scope.launch {
                                    if (latestReduceMotion || cancelledBySystem) {
                                        targetRubber.snapTo(0f)
                                    } else {
                                        targetRubber.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f)
                                        )
                                    }
                                }
                                if (isDeckA) rubberJobA = settleJob else rubberJobB = settleJob
                            }
                        } finally {
                            if (dragged && !committedOnEnd) {
                                if (isDeckA) {
                                    dragPreviewOffsetAMs = null
                                    rubberJobA?.cancel()
                                    rubberJobA = scope.launch { rubberBandA.snapTo(0f) }
                                } else {
                                    dragPreviewOffsetBMs = null
                                    rubberJobB?.cancel()
                                    rubberJobB = scope.launch { rubberBandB.snapTo(0f) }
                                }
                                dragDeckIsA = null
                                if (wasPlayingBeforeDrag) {
                                    latestOnCommitDrag(isDeckA, initialOffsetMs, true)
                                }
                            } else if (!dragged) {
                                dragDeckIsA = null
                                if (abs(lastDampedPx) > 0.5f || abs(targetRubber.value) > 0.5f) {
                                    val resetJob = scope.launch { targetRubber.snapTo(0f) }
                                    if (isDeckA) {
                                        rubberJobA?.cancel()
                                        rubberJobA = resetJob
                                    } else {
                                        rubberJobB?.cancel()
                                        rubberJobB = resetJob
                                    }
                                }
                            }
                            isWaveInteracting = false
                            waveTouchNonce++
                        }
                    }
                }
        ) {
            val badgeWinInset = maxWidth * 0.15f + 8.dp
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val winLeft = w * 0.15f
                val winRight = w * 0.85f
                val winWidth = (winRight - winLeft).coerceAtLeast(1f)
                val pxPerMs = winWidth / windowMs.toFloat()

                val effOffsetAMs = dragPreviewOffsetAMs?.toFloat() ?: animOffsetAMs.value
                val effOffsetBMs = dragPreviewOffsetBMs?.toFloat() ?: animOffsetBMs.value
                val rbA = rubberBandA.value
                val rbB = rubberBandB.value

                val xEndA = winRight - effOffsetAMs * pxPerMs + rbA
                val xZoneAStart = xEndA - maxZoneAMs * pxPerMs
                val xStartB = winLeft - effOffsetBMs * pxPerMs + rbB
                val xZoneBEnd = xStartB + maxZoneBMs * pxPerMs

                val isNoTransition = studioState.preset == TransitionPreset.NO_TRANSITION
                val isOverPullA = abs(rbA) > 1.5f
                val isOverPullB = abs(rbB) > 1.5f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))

                if (isNoTransition) {
                    // Collapsed hairline seam for "No transition"
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(w * 0.5f, 8.dp.toPx()),
                        end = Offset(w * 0.5f, h - 8.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                } else {
                    // Center Frosted Glass Overlap Container
                    drawRoundRect(
                        color = Color(0xFF202124).copy(alpha = 0.88f),
                        topLeft = Offset(winLeft, 0f),
                        size = Size(winWidth, h),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                    )

                    // Subtle active scroll zone tints inside Deck A & Deck B lanes
                    val zAL = xZoneAStart.coerceIn(0f, w)
                    val zAR = xEndA.coerceIn(0f, w)
                    if (zAR > zAL) {
                        drawRect(
                            color = (if (isOverPullA) BassCoral else VolumeBlue).copy(alpha = if (isOverPullA) 0.14f else 0.06f),
                            topLeft = Offset(zAL, 4.dp.toPx()),
                            size = Size(zAR - zAL, h * 0.44f)
                        )
                    }
                    val zBL = xStartB.coerceIn(0f, w)
                    val zBR = xZoneBEnd.coerceIn(0f, w)
                    if (zBR > zBL) {
                        drawRect(
                            color = (if (isOverPullB) BassCoral else Color(0xFFF4B6C2)).copy(alpha = if (isOverPullB) 0.14f else 0.06f),
                            topLeft = Offset(zBL, h * 0.52f),
                            size = Size(zBR - zBL, h * 0.44f)
                        )
                    }

                    // Active box outline
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.10f),
                        topLeft = Offset(winLeft, 0f),
                        size = Size(winWidth, h),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                        style = Stroke(width = 0.8.dp.toPx())
                    )

                    // Beatgrid Lines derived strictly from actual transitionWindowMs and active BPM
                    val gridBpmTenths = when {
                        studioState.deckABpmTenths != null &&
                            studioState.deckABpmTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS ->
                            studioState.deckABpmTenths
                        studioState.deckBBpmTenths != null &&
                            studioState.deckBBpmTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS ->
                            studioState.deckBBpmTenths
                        else -> null
                    }
                    val beatMs = gridBpmTenths?.let { 600_000f / it.toFloat() }
                    val actualBeats = if (beatMs != null && beatMs > 1f) {
                        (windowMs.toFloat() / beatMs).coerceIn(1f, 64f)
                    } else {
                        (studioState.transitionBars * 4).toFloat().coerceIn(2f, 64f)
                    }
                    val beatSpacingPx = winWidth / actualBeats
                    val minLineGapPx = 6.dp.toPx()
                    val drawEveryNBeats = when {
                        beatSpacingPx >= minLineGapPx -> 1
                        beatSpacingPx * 2f >= minLineGapPx -> 2
                        else -> 4
                    }
                    val totalBeatLines = floor(actualBeats.toDouble()).toInt()
                    var bIdx = drawEveryNBeats
                    while (bIdx <= totalBeatLines) {
                        val gx = winLeft + winWidth * (bIdx / actualBeats)
                        if (gx < winRight - 2f) {
                            val isBarBoundary = (bIdx % 4 == 0)
                            drawLine(
                                color = Color.White.copy(alpha = if (isBarBoundary) 0.20f else 0.08f),
                                start = Offset(gx, 8.dp.toPx()),
                                end = Offset(gx, h - 8.dp.toPx()),
                                strokeWidth = if (isBarBoundary) 1.15.dp.toPx() else 0.7.dp.toPx()
                            )
                        }
                        bIdx += drawEveryNBeats
                    }
                }

                // Draw Multi-Band RGB Stacked Waveforms (real PCM bins mapped 1:1 against decoded Studio buffer,
                // dimmed to alpha 0.22f outside the active transition window)
                val topCenterY = h * 0.24f
                val botCenterY = h * 0.76f
                val maxBarHalfH = h * 0.165f
                val barCount = 104
                val stepW = w / barCount.toFloat()
                val barW = (stepW * 0.72f).coerceAtLeast(2f)

                fun drawRgbWaveLane(
                    samples: List<RgbWaveformBin>,
                    decodedLaneMs: Long,
                    xTrackStart: Float,
                    centerY: Float,
                    isDeckA: Boolean,
                    isLoading: Boolean
                ) {
                    if (samples.isEmpty() || isLoading) {
                        if (isLoading) {
                            val shimmerX = skeletonPhase * w
                            val bandW = (w * 0.28f).coerceAtLeast(1f)
                            for (i in 0 until barCount) {
                                val x = i * stepW
                                val pseudoHeight = 0.26f + (((i * 7 + if (isDeckA) 3 else 11) % 9) / 9f) * 0.58f
                                val halfH = maxBarHalfH * pseudoHeight
                                val dist = abs((x + barW * 0.5f) - shimmerX)
                                val shimmer = (1f - (dist / bandW)).coerceIn(0f, 1f)
                                val alpha = 0.08f + shimmer * 0.16f
                                drawRoundRect(
                                    color = Color.White.copy(alpha = alpha),
                                    topLeft = Offset(x, centerY - halfH),
                                    size = Size(barW, halfH * 2f),
                                    cornerRadius = CornerRadius(barW * 0.4f, barW * 0.4f)
                                )
                            }
                        } else {
                            drawLine(
                                color = Color.White.copy(alpha = 0.16f),
                                start = Offset(0f, centerY),
                                end = Offset(w, centerY),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        return
                    }
                    val trackWidthPx = (decodedLaneMs.toFloat() * pxPerMs).coerceAtLeast(1f)
                    for (i in 0 until barCount) {
                        val x = i * stepW
                        val normPos = (x + barW * 0.5f - xTrackStart) / trackWidthPx
                        if (normPos < 0f || normPos > 1f) continue
                        val inWin = (x + barW * 0.5f) in winLeft..winRight
                        val barAlpha = if (inWin) 1f else 0.22f
                        val bin = sampleRgbWaveAt(samples, normPos)
                        val highAmp = maxOf(bin.high, bin.low * 0.9f).coerceIn(0.08f, 1f) * maxBarHalfH
                        val lowAmp = bin.low.coerceIn(0.08f, 1f) * maxBarHalfH * 0.84f
                        val midAmp = bin.mid.coerceIn(0.05f, 1f) * maxBarHalfH * 0.36f

                        // Outer Cobalt Blue Highs
                        drawRect(
                            color = WaveHighBlue.copy(alpha = barAlpha),
                            topLeft = Offset(x, centerY - highAmp),
                            size = Size(barW, highAmp * 2f)
                        )
                        // Mid Amber/Orange Bass Body
                        drawRect(
                            color = WaveLowOrange.copy(alpha = barAlpha),
                            topLeft = Offset(x, centerY - lowAmp),
                            size = Size(barW, lowAmp * 2f)
                        )
                        // Core Cream Spine
                        drawRect(
                            color = WaveMidCream.copy(alpha = barAlpha),
                            topLeft = Offset(x, centerY - midAmp),
                            size = Size(barW, midAmp * 2f)
                        )
                    }
                    // Highlight track end (Deck A) or track start (Deck B) hairline when visible
                    val edgeX = if (isDeckA) xTrackStart + trackWidthPx else xTrackStart
                    if (edgeX in 0f..w) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(edgeX, centerY - maxBarHalfH),
                            end = Offset(edgeX, centerY + maxBarHalfH),
                            strokeWidth = 1.4.dp.toPx()
                        )
                    }
                }

                val xStartA = xEndA - decodedDurAMs.toFloat() * pxPerMs
                drawRgbWaveLane(waveA, decodedDurAMs, xStartA, topCenterY, isDeckA = true, isLoading = isDeckALoadingWave)
                drawRgbWaveLane(waveB, decodedDurBMs, xStartB, botCenterY, isDeckA = false, isLoading = isDeckBLoadingWave)

                // Dashed scroll zone boundary indicator lines
                if (!isNoTransition) {
                    if (xZoneAStart in 0f..w) {
                        drawLine(
                            color = if (isOverPullA) BassCoral else VolumeBlue.copy(alpha = 0.88f),
                            start = Offset(xZoneAStart, 4.dp.toPx()),
                            end = Offset(xZoneAStart, h * 0.48f),
                            strokeWidth = (if (isOverPullA) 2.2f else 1.4f).dp.toPx(),
                            pathEffect = dashEffect
                        )
                    } else if (isOverPullA) {
                        drawLine(
                            color = BassCoral,
                            start = Offset(winLeft, 4.dp.toPx()),
                            end = Offset(winLeft, h * 0.48f),
                            strokeWidth = 2.4.dp.toPx()
                        )
                    }
                    if (xZoneBEnd in 0f..w) {
                        drawLine(
                            color = if (isOverPullB) BassCoral else Color(0xFFF4B6C2).copy(alpha = 0.88f),
                            start = Offset(xZoneBEnd, h * 0.52f),
                            end = Offset(xZoneBEnd, h - 4.dp.toPx()),
                            strokeWidth = (if (isOverPullB) 2.2f else 1.4f).dp.toPx(),
                            pathEffect = dashEffect
                        )
                    } else if (isOverPullB) {
                        drawLine(
                            color = BassCoral,
                            start = Offset(winRight, h * 0.52f),
                            end = Offset(winRight, h - 4.dp.toPx()),
                            strokeWidth = 2.4.dp.toPx()
                        )
                    }
                }

                // BPM-Accurate Dual-Row Beat Phase Tick Strip clipped cleanly inside [winLeft, winRight]
                if (!isNoTransition && beatTickAlpha > 0.01f) {
                    val seamY = h * 0.50f
                    val minTickGapPx = 7.dp.toPx()
                    val bpmA = studioState.deckABpmTenths?.takeIf {
                        !isDeckALoadingWave && it in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                    }
                    val bpmB = studioState.deckBBpmTenths?.takeIf {
                        !isDeckBLoadingWave && it in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                    }
                    clipRect(
                        left = winLeft,
                        top = seamY - 10.dp.toPx(),
                        right = winRight,
                        bottom = seamY + 10.dp.toPx()
                    ) {
                        if (bpmA != null) {
                            val tickSpacingA = (600_000f / bpmA.toFloat()) * pxPerMs
                            if (tickSpacingA >= 2f) {
                                val stepBeatsA = if (tickSpacingA < minTickGapPx) 2 else 1
                                val maxBeatA = ((xEndA - winLeft) / tickSpacingA).toInt().coerceAtLeast(0) + 1
                                val minBeatA = (((xEndA - winRight) / tickSpacingA).toInt() - 1).coerceAtLeast(0)
                                var bA = (minBeatA / stepBeatsA) * stepBeatsA
                                while (bA <= maxBeatA) {
                                    val txA = xEndA - bA * tickSpacingA
                                    if (txA in winLeft..winRight) {
                                        val isDownbeat = (bA % 4 == 0)
                                        drawLine(
                                            color = if (isDownbeat) {
                                                Color(0xFF1ED760).copy(alpha = beatTickAlpha)
                                            } else {
                                                Color.White.copy(alpha = 0.72f * beatTickAlpha)
                                            },
                                            start = Offset(txA, seamY - (if (isDownbeat) 7.5f else 5.5f).dp.toPx()),
                                            end = Offset(txA, seamY - 1.5.dp.toPx()),
                                            strokeWidth = (if (isDownbeat) 2.0f else 1.2f).dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                    bA += stepBeatsA
                                }
                            }
                        }
                        if (bpmB != null) {
                            val tickSpacingB = (600_000f / bpmB.toFloat()) * pxPerMs
                            if (tickSpacingB >= 2f) {
                                val stepBeatsB = if (tickSpacingB < minTickGapPx) 2 else 1
                                val minBeatB = (((winLeft - xStartB) / tickSpacingB).toInt() - 1).coerceAtLeast(0)
                                val maxBeatB = ((winRight - xStartB) / tickSpacingB).toInt().coerceAtLeast(0) + 1
                                var bB = (minBeatB / stepBeatsB) * stepBeatsB
                                while (bB <= maxBeatB) {
                                    val txB = xStartB + bB * tickSpacingB
                                    if (txB in winLeft..winRight) {
                                        val isDownbeat = (bB % 4 == 0)
                                        drawLine(
                                            color = if (isDownbeat) {
                                                Color(0xFF1ED760).copy(alpha = beatTickAlpha)
                                            } else {
                                                Color.White.copy(alpha = 0.72f * beatTickAlpha)
                                            },
                                            start = Offset(txB, seamY + 1.5.dp.toPx()),
                                            end = Offset(txB, seamY + (if (isDownbeat) 7.5f else 5.5f).dp.toPx()),
                                            strokeWidth = (if (isDownbeat) 2.0f else 1.2f).dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                    bB += stepBeatsB
                                }
                            }
                        }
                    }
                }

                // Looping Beat Block Overlay on target Deck (actual BPM loop duration inside clamped window)
                val targetLoopBpm = if (studioState.loopTarget == LoopTarget.OUTRO_A) {
                    studioState.deckABpmTenths
                } else {
                    studioState.deckBBpmTenths
                }
                val showLoopOverlay = !isNoTransition &&
                    studioState.loopingStyle != LoopingTransitionStyle.NONE &&
                    (focusedTab == null || focusedTab == TransitionParamTab.LOOPING)
                if (showLoopOverlay) {
                    val actualSlices = computeActualLoopRepeats(
                        item = studioState.loopingStyle,
                        windowMs = windowMs,
                        targetBpmTenths = targetLoopBpm,
                        fallbackBars = studioState.transitionBars
                    )
                    if (actualSlices > 0) {
                        val loopLenMs = if (targetLoopBpm != null &&
                            targetLoopBpm in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                        ) {
                            (studioState.loopingStyle.beats * (600_000f / targetLoopBpm.toFloat())).coerceAtLeast(100f)
                        } else {
                            windowMs.toFloat() / actualSlices.toFloat()
                        }
                        val sliceW = (loopLenMs * pxPerMs).coerceAtLeast(4f)
                        val pad = 2.dp.toPx()
                        val blockTop = if (studioState.loopTarget == LoopTarget.OUTRO_A) 10.dp.toPx() else h * 0.56f
                        val blockHeight = h * 0.38f
                        for (s in 0 until actualSlices) {
                            val sx = winLeft + s * sliceW + pad * 0.5f
                            if (sx >= winRight) break
                            val sw = (minOf(sx + sliceW - pad, winRight) - sx).coerceAtLeast(4f)
                            val isPrimaryLoop = s == 0
                            drawRoundRect(
                                color = LoopGold.copy(alpha = if (isPrimaryLoop) 0.24f else 0.14f),
                                topLeft = Offset(sx, blockTop),
                                size = Size(sw, blockHeight),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                            if (isPrimaryLoop) {
                                drawRoundRect(
                                    color = LoopGold,
                                    topLeft = Offset(sx, blockTop),
                                    size = Size(sw, blockHeight),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                    }
                }

                // Shared Curve Plotting Region
                val padY = 14.dp.toPx()
                val topMinY = padY
                val topMaxY = h * 0.44f
                val botMinY = h * 0.56f
                val botMaxY = h - padY
                val steps = 64

                fun drawSampledCurve(color: Color, strokeWidthDp: Float, yMapperA: (Float) -> Float, yMapperB: (Float) -> Float) {
                    val pathA = Path()
                    val pathB = Path()
                    for (step in 0..steps) {
                        val frac = step / steps.toFloat()
                        val x = winLeft + winWidth * frac
                        val ya = yMapperA(frac)
                        val yb = yMapperB(frac)
                        if (step == 0) {
                            pathA.moveTo(x, ya)
                            pathB.moveTo(x, yb)
                        } else {
                            pathA.lineTo(x, ya)
                            pathB.lineTo(x, yb)
                        }
                    }
                    val stroke = Stroke(
                        width = strokeWidthDp.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    drawPath(pathA, color, style = stroke)
                    drawPath(pathB, color, style = stroke)
                }

                val showVolume = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.VOLUME)
                val showBass = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.BASS) && studioState.bassStyle != BassSwapStyle.NONE
                val showEq = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.EQ) && studioState.eqStyle != EqTransitionStyle.NONE
                val showFilter = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.FILTER) && studioState.filterStyle != FilterTransitionStyle.NONE
                val showEffects = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.EFFECTS) && studioState.effectStyle != EffectTransitionStyle.NONE

                // EQ Yellow Curve (matches real DSP evalEq including bassStyle override and filter softening)
                if (showEq) {
                    val eqW = if (focusedTab == TransitionParamTab.EQ) 2.8f else 2.0f
                    if (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE ||
                        studioState.eqStyle == EqTransitionStyle.VOCAL_MID_DUCK
                    ) {
                        drawSampledCurve(
                            color = EqAmber.copy(alpha = 0.48f),
                            strokeWidthDp = 1.4f,
                            yMapperA = { f ->
                                val e = TransitionCurveMath.evalEq(
                                    style = studioState.eqStyle,
                                    pRaw = f,
                                    bars = studioState.transitionBars,
                                    swapBias = studioState.customEqSwapPos,
                                    bassStyle = studioState.bassStyle,
                                    filterStyle = studioState.filterStyle
                                )
                                topMaxY - (topMaxY - topMinY) * (0.22f + e.midHighOutA * 0.42f)
                            },
                            yMapperB = { f ->
                                val e = TransitionCurveMath.evalEq(
                                    style = studioState.eqStyle,
                                    pRaw = f,
                                    bars = studioState.transitionBars,
                                    swapBias = studioState.customEqSwapPos,
                                    bassStyle = studioState.bassStyle,
                                    filterStyle = studioState.filterStyle
                                )
                                botMaxY - (botMaxY - botMinY) * (0.22f + e.midHighInB * 0.42f)
                            }
                        )
                    }
                    if (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE) {
                        drawSampledCurve(
                            color = EqAmber.copy(alpha = 0.28f),
                            strokeWidthDp = 1.1f,
                            yMapperA = { f ->
                                val e = TransitionCurveMath.evalEq(
                                    style = studioState.eqStyle,
                                    pRaw = f,
                                    bars = studioState.transitionBars,
                                    swapBias = studioState.customEqSwapPos,
                                    bassStyle = studioState.bassStyle,
                                    filterStyle = studioState.filterStyle
                                )
                                topMaxY - (topMaxY - topMinY) * (0.38f + e.highOutA * 0.40f)
                            },
                            yMapperB = { f ->
                                val e = TransitionCurveMath.evalEq(
                                    style = studioState.eqStyle,
                                    pRaw = f,
                                    bars = studioState.transitionBars,
                                    swapBias = studioState.customEqSwapPos,
                                    bassStyle = studioState.bassStyle,
                                    filterStyle = studioState.filterStyle
                                )
                                botMaxY - (botMaxY - botMinY) * (0.38f + e.highInB * 0.40f)
                            }
                        )
                    }
                    drawSampledCurve(
                        color = EqAmber,
                        strokeWidthDp = eqW,
                        yMapperA = { f ->
                            val e = TransitionCurveMath.evalEq(
                                style = studioState.eqStyle,
                                pRaw = f,
                                bars = studioState.transitionBars,
                                swapBias = studioState.customEqSwapPos,
                                bassStyle = studioState.bassStyle,
                                filterStyle = studioState.filterStyle
                            )
                            topMaxY - (topMaxY - topMinY) * (0.12f + e.curveA * 0.42f)
                        },
                        yMapperB = { f ->
                            val e = TransitionCurveMath.evalEq(
                                style = studioState.eqStyle,
                                pRaw = f,
                                bars = studioState.transitionBars,
                                swapBias = studioState.customEqSwapPos,
                                bassStyle = studioState.bassStyle,
                                filterStyle = studioState.filterStyle
                            )
                            botMaxY - (botMaxY - botMinY) * (0.12f + e.curveB * 0.42f)
                        }
                    )
                }

                // Filter Magenta Curve
                if (showFilter) {
                    val fltW = if (focusedTab == TransitionParamTab.FILTER) 2.8f else 2.2f
                    drawSampledCurve(
                        color = FilterViolet,
                        strokeWidthDp = fltW,
                        yMapperA = { f ->
                            val flt = TransitionCurveMath.evalFilter(studioState.filterStyle, f, studioState.customFilterIntensity)
                            val yNorm = when (flt.modeA) {
                                FilterBandMode.HIGH_PASS -> 0.5f + flt.normA * 0.45f
                                FilterBandMode.LOW_PASS -> 0.5f - flt.normA * 0.42f
                                FilterBandMode.NONE -> 0.5f
                            } + (flt.noiseGain * 0.8f)
                            topMaxY - (topMaxY - topMinY) * yNorm.coerceIn(0.04f, 0.96f)
                        },
                        yMapperB = { f ->
                            val flt = TransitionCurveMath.evalFilter(studioState.filterStyle, f, studioState.customFilterIntensity)
                            val yNorm = when (flt.modeB) {
                                FilterBandMode.LOW_PASS -> 0.5f - flt.normB * 0.45f
                                FilterBandMode.HIGH_PASS -> 0.5f + flt.normB * 0.42f
                                FilterBandMode.NONE -> 0.5f
                            }
                            botMaxY - (botMaxY - botMinY) * yNorm.coerceIn(0.04f, 0.96f)
                        }
                    )
                }

                // Bass Swap Coral Curve (single active bass envelope)
                if (showBass) {
                    val bassColor = if (focusedTab == TransitionParamTab.BASS) BassCoral else BassCoral.copy(alpha = 0.72f)
                    val bassW = if (focusedTab == TransitionParamTab.BASS) 2.8f else 1.6f
                    drawSampledCurve(
                        color = bassColor,
                        strokeWidthDp = bassW,
                        yMapperA = { f ->
                            val (bA, _) = TransitionCurveMath.evalBassGains(
                                bassStyle = studioState.bassStyle,
                                pRaw = f,
                                transitionBars = studioState.transitionBars,
                                customSwapPos = studioState.customEqSwapPos
                            )
                            topMaxY - (topMaxY - topMinY) * (0.08f + bA * 0.62f)
                        },
                        yMapperB = { f ->
                            val (_, bB) = TransitionCurveMath.evalBassGains(
                                bassStyle = studioState.bassStyle,
                                pRaw = f,
                                transitionBars = studioState.transitionBars,
                                customSwapPos = studioState.customEqSwapPos
                            )
                            botMaxY - (botMaxY - botMinY) * (0.08f + bB * 0.62f)
                        }
                    )
                }

                // Effects Off-White Curve + Post-Window FX Tail Extension (Echo/Delay 1 bar, Reverb 2 bars)
                if (showEffects) {
                    val fx = studioState.effectStyle
                    val fxW = if (focusedTab == TransitionParamTab.EFFECTS) 2.8f else 2.2f
                    val pathFx = Path()
                    var endY = topMaxY
                    for (step in 0..steps) {
                        val frac = step / steps.toFloat()
                        val x = winLeft + winWidth * frac
                        val lvl = TransitionCurveMath.evalEffectCurveLevel(fx, frac)
                        val y = topMaxY - (topMaxY - topMinY) * (0.14f + lvl * 0.45f)
                        if (step == 0) pathFx.moveTo(x, y) else pathFx.lineTo(x, y)
                        if (step == steps) endY = y
                    }
                    val fxLineColor = if (colors.background.luminance() < 0.5f) EffectWhite else Color(0xFF475569)
                    drawPath(
                        path = pathFx,
                        color = fxLineColor,
                        style = Stroke(width = fxW.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    val hasFxTail = !fx.isCutEnd &&
                        fx != EffectTransitionStyle.FLANGER_SWEEP &&
                        fx != EffectTransitionStyle.GATE_STUTTER
                    if (hasFxTail) {
                        val tailBars = if (fx.isReverb) 2 else 1
                        val tailFrac = (tailBars.toFloat() / studioState.transitionBars.coerceAtLeast(2)).coerceIn(0.08f, 0.25f)
                        val tailEndX = (winRight + winWidth * tailFrac).coerceAtMost(w - 2.dp.toPx())
                        val tailPath = Path()
                        val fillPath = Path()
                        val tailSteps = 16
                        for (t in 0..tailSteps) {
                            val u = t / tailSteps.toFloat()
                            val tx = winRight + (tailEndX - winRight) * u
                            val decay = (1f - u) * (1f - u)
                            val ty = topMaxY - (topMaxY - endY) * decay
                            if (t == 0) {
                                tailPath.moveTo(tx, ty)
                                fillPath.moveTo(tx, topMaxY)
                                fillPath.lineTo(tx, ty)
                            } else {
                                tailPath.lineTo(tx, ty)
                                fillPath.lineTo(tx, ty)
                            }
                        }
                        fillPath.lineTo(tailEndX, topMaxY)
                        fillPath.close()
                        drawPath(
                            path = fillPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(fxLineColor.copy(alpha = 0.16f), Color.Transparent),
                                startX = winRight,
                                endX = tailEndX
                            )
                        )
                        drawPath(
                            path = tailPath,
                            color = fxLineColor.copy(alpha = 0.80f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = dashEffect
                            )
                        )
                    }
                }

                // Volume Blue Curve (matches real DSP evalVolumeGains including customVolumeFloorB)
                if (showVolume) {
                    val volW = if (focusedTab == TransitionParamTab.VOLUME) 2.8f else 2.2f
                    drawSampledCurve(
                        color = VolumeBlue,
                        strokeWidthDp = volW,
                        yMapperA = { f ->
                            val (gA, _) = TransitionCurveMath.evalVolumeGains(
                                style = studioState.volumeStyle,
                                pRaw = f,
                                bars = studioState.transitionBars,
                                midpointBias = studioState.customVolumeMidpoint,
                                customVolumeFloorB = studioState.customVolumeFloorB
                            )
                            topMaxY - (topMaxY - topMinY) * gA
                        },
                        yMapperB = { f ->
                            val (_, gB) = TransitionCurveMath.evalVolumeGains(
                                style = studioState.volumeStyle,
                                pRaw = f,
                                bars = studioState.transitionBars,
                                midpointBias = studioState.customVolumeMidpoint,
                                customVolumeFloorB = studioState.customVolumeFloorB
                            )
                            botMaxY - (botMaxY - botMinY) * gB
                        }
                    )
                }
            }

            // Loading indicators for individual decks before PCM waveform finishes decoding
            if (isDeckALoadingWave) {
                Text(
                    text = "Memuat waveform A...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB3141518))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            if (isDeckBLoadingWave) {
                Text(
                    text = "Memuat waveform B...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB3141518))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Compact scroll zone / buffer boundary badges
            if (!isNoTransition) {
                Text(
                    text = formatMaxZoneBadge(maxZoneAMs, targetScrollZoneAMs, rawDecodedCapA),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VolumeBlue.copy(alpha = 0.85f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = badgeWinInset, top = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xB3141518))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
                Text(
                    text = formatMaxZoneBadge(maxZoneBMs, targetScrollZoneBMs, rawDecodedCapB),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFF4B6C2).copy(alpha = 0.85f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = badgeWinInset, bottom = if (focusedTab != null) 50.dp else 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xB3141518))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )

                val fx = studioState.effectStyle
                val hasFxTail = fx != EffectTransitionStyle.NONE &&
                    !fx.isCutEnd &&
                    fx != EffectTransitionStyle.FLANGER_SWEEP &&
                    fx != EffectTransitionStyle.GATE_STUTTER &&
                    (focusedTab == null || focusedTab == TransitionParamTab.EFFECTS)
                if (hasFxTail) {
                    val tailBars = if (fx.isReverb) 2 else 1
                    Text(
                        text = "FX +${tailBars}b",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EffectWhite,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 6.dp, top = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xB3141518))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            // Isolated playhead overlay Canvas: ONLY this tiny 1-line overlay redraws at ~30Hz
            StudioPlayheadOverlay(
                playheadStateFlow = playheadStateFlow,
                fallbackFraction = studioState.playheadFraction,
                modifier = Modifier.fillMaxSize()
            )

            // Center Play/Stop Pill inside main overview; anchored bottom-center when Parameter Carousel is open
            val playAlignment = if (focusedTab != null) Alignment.BottomCenter else Alignment.Center
            Box(
                modifier = Modifier
                    .align(playAlignment)
                    .padding(bottom = if (focusedTab != null) 6.dp else 0.dp)
                    .size(width = 50.dp, height = 38.dp)
                    .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(12.dp))
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (studioState.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (studioState.isPlaying) "Stop preview transisi" else "Putar preview transisi",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Left / Right precision 1-beat cue nudge pills revealed only while interacting with waveform
            androidx.compose.animation.AnimatedVisibility(
                visible = focusedTab == null && showWaveControls && !isNoTransition,
                enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)),
                exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp, top = 37.dp)
            ) {
                WaveformNudgeButton(
                    isLeft = true,
                    contentDescription = "Geser Deck A ke kiri 1 beat",
                    reduceMotion = reduceMotion,
                    enabled = !isDeckALoadingWave && displayOffsetAMs > minOffA,
                    onClick = {
                        waveTouchNonce++
                        onSlipDeckOffset(true, -stepAMs)
                    }
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = focusedTab == null && showWaveControls && !isNoTransition,
                enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)),
                exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 4.dp, top = 37.dp)
            ) {
                WaveformNudgeButton(
                    isLeft = false,
                    contentDescription = "Geser Deck A ke kanan 1 beat",
                    reduceMotion = reduceMotion,
                    enabled = !isDeckALoadingWave && displayOffsetAMs < 0L,
                    onClick = {
                        waveTouchNonce++
                        onSlipDeckOffset(true, stepAMs)
                    }
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = focusedTab == null && showWaveControls && !isNoTransition,
                enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)),
                exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 37.dp)
            ) {
                WaveformNudgeButton(
                    isLeft = true,
                    contentDescription = "Geser Deck B ke kiri 1 beat",
                    reduceMotion = reduceMotion,
                    enabled = !isDeckBLoadingWave && displayOffsetBMs > 0L,
                    onClick = {
                        waveTouchNonce++
                        onSlipDeckOffset(false, -stepBMs)
                    }
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = focusedTab == null && showWaveControls && !isNoTransition,
                enter = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(180)),
                exit = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 37.dp)
            ) {
                WaveformNudgeButton(
                    isLeft = false,
                    contentDescription = "Geser Deck B ke kanan 1 beat",
                    reduceMotion = reduceMotion,
                    enabled = !isDeckBLoadingWave && displayOffsetBMs < maxOffB,
                    onClick = {
                        waveTouchNonce++
                        onSlipDeckOffset(false, stepBMs)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = focusedTab == null && showWaveControls && !isNoTransition,
            enter = if (reduceMotion) fadeIn(tween(1)) else expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = if (reduceMotion) fadeOut(tween(1)) else shrinkVertically(tween(220)) + fadeOut(tween(180))
        ) {
            OverviewWaveformMinimap(
                samples = waveB,
                durMs = durBMs,
                decodedSpanMs = decodedDurBMs,
                offsetMs = displayOffsetBMs,
                minOffsetMs = 0L,
                maxOffsetMs = maxOffB,
                baseStartFrac = deckBBaseStart,
                windowFrac = windowFracB,
                maxZoneFrac = maxZoneFracB,
                isDeckA = false,
                isLoading = isDeckBLoadingWave,
                onScrubDeltaMs = { delta ->
                    waveTouchNonce++
                    onSlipDeckOffset(false, delta)
                },
                onBeginDrag = {
                    dragDeckIsA = false
                    latestOnBeginDrag()
                },
                onPreviewOffsetMs = { preview ->
                    dragPreviewOffsetBMs = preview
                },
                onCommitOffsetMs = { targetMs, wasPlaying ->
                    scope.launch {
                        animOffsetBMs.snapTo(targetMs.toFloat())
                        dragPreviewOffsetBMs = null
                        dragDeckIsA = null
                    }
                    latestOnCommitDrag(false, targetMs, wasPlaying)
                },
                onCancelDrag = { wasPlaying, startOffsetMs ->
                    dragPreviewOffsetBMs = null
                    dragDeckIsA = null
                    if (wasPlaying) {
                        latestOnCommitDrag(false, startOffsetMs, true)
                    }
                },
                onInteractingChange = { interacting ->
                    isWaveInteracting = interacting
                    if (!interacting) waveTouchNonce++
                }
            )
        }

        if (focusedTab == null) {

            // Bottom-Center "8 bars v" pill + "Loop" toggle pill + slip alignment readout in Overview mode
            val loopEnabled = studioState.previewLoopEnabled
            val loopBg by animateColorAsState(
                targetValue = if (loopEnabled) colors.accentPrimary else Color.Transparent,
                animationSpec = if (reduceMotion) tween(1) else tween(180),
                label = "loopToggleBg"
            )
            val loopFg by animateColorAsState(
                targetValue = if (loopEnabled) colors.onAccent else colors.textPrimary,
                animationSpec = if (reduceMotion) tween(1) else tween(180),
                label = "loopToggleFg"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .alpha(if (isNoTransition) 0.42f else 1f)
                        .liquidGlassContainer(colors = colors, shape = CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = !isNoTransition, onClick = onOpenBarsSheet)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${studioState.transitionBars} bars",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Ubah panjang bar transisi",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .alpha(if (isNoTransition) 0.42f else 1f)
                        .then(
                            if (loopEnabled && !isNoTransition) {
                                Modifier
                                    .clip(CircleShape)
                                    .background(loopBg)
                            } else {
                                Modifier.liquidGlassContainer(colors = colors, shape = CircleShape)
                            }
                        )
                        .tactileClickable(reduceMotion = reduceMotion, enabled = !isNoTransition) {
                            onTogglePreviewLoop(!loopEnabled)
                        }
                        .semantics {
                            role = Role.Switch
                            contentDescription = if (loopEnabled) {
                                "Matikan loop preview transisi"
                            } else {
                                "Aktifkan loop preview transisi"
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = null,
                            tint = loopFg,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Loop",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = loopFg,
                            maxLines = 1
                        )
                    }
                }

                if (hasSlip) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .liquidGlassContainer(colors = colors, shape = CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onResetOffsets)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "A %+.1fs · B %+.1fs ✕".format(
                                displayOffsetAMs / 1000f,
                                displayOffsetBMs / 1000f
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.accentPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-track RGB overview minimap above Deck A and below Deck B showing the active scroll
 * zone boundary and transition bracket position, supporting direct tap and drag scrubbing.
 */
@Composable
private fun OverviewWaveformMinimap(
    samples: List<RgbWaveformBin>,
    durMs: Long,
    decodedSpanMs: Long = minOf(durMs, MAX_STUDIO_DECODE_MS),
    offsetMs: Long,
    minOffsetMs: Long,
    maxOffsetMs: Long,
    baseStartFrac: Float,
    windowFrac: Float,
    maxZoneFrac: Float = DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO,
    isDeckA: Boolean,
    isLoading: Boolean = false,
    onScrubDeltaMs: (Long) -> Unit,
    onBeginDrag: () -> Boolean = { false },
    onPreviewOffsetMs: (Long?) -> Unit = {},
    onCommitOffsetMs: (Long, Boolean) -> Unit = { _, _ -> },
    onCancelDrag: (Boolean, Long) -> Unit = { _, _ -> },
    onInteractingChange: (Boolean) -> Unit = {}
) {
    val safeDurMs = durMs.coerceAtLeast(1_000L).toFloat()
    val safeWinFrac = windowFrac.coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val safeMaxZoneFrac = maxZoneFrac.coerceIn(MIN_WINDOW_FRAC, DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO)
    val startFrac = (baseStartFrac + (offsetMs.toFloat() / safeDurMs)).coerceIn(0f, (1f - safeWinFrac).coerceAtLeast(0f))
    val endFrac = (startFrac + safeWinFrac).coerceIn(safeWinFrac, 1f)
    val zoneColor = if (isDeckA) VolumeBlue else Color(0xFFF4B6C2)
    val latestOffsetMs by rememberUpdatedState(offsetMs)
    val latestMinOffsetMs by rememberUpdatedState(minOffsetMs)
    val latestMaxOffsetMs by rememberUpdatedState(maxOffsetMs)
    val latestOnBeginDrag by rememberUpdatedState(onBeginDrag)
    val latestOnPreviewOffsetMs by rememberUpdatedState(onPreviewOffsetMs)
    val latestOnCommitOffsetMs by rememberUpdatedState(onCommitOffsetMs)
    val latestOnCancelDrag by rememberUpdatedState(onCancelDrag)
    val latestOnInteractingChange by rememberUpdatedState(onInteractingChange)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1B1E))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .pointerInput(isDeckA, baseStartFrac, safeWinFrac, offsetMs, safeDurMs, minOffsetMs, maxOffsetMs, isLoading) {
                if (isLoading) return@pointerInput
                detectTapGestures { offset ->
                    val targetCenter = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val targetStart = (targetCenter - safeWinFrac * 0.5f).coerceIn(0f, 1f - safeWinFrac)
                    val targetOffsetMs = ((targetStart - baseStartFrac) * safeDurMs).toLong().coerceIn(minOffsetMs, maxOffsetMs)
                    val delta = targetOffsetMs - offsetMs
                    if (delta != 0L) onScrubDeltaMs(delta)
                }
            }
            .pointerInput(isDeckA, safeDurMs, isLoading) {
                if (isLoading) return@pointerInput
                var didStartDrag = false
                var startOffsetMs = 0L
                var virtualOffsetMs = 0f
                var lastClampedMs = 0L
                var wasPlaying = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        didStartDrag = true
                        latestOnInteractingChange(true)
                        startOffsetMs = latestOffsetMs
                        virtualOffsetMs = startOffsetMs.toFloat()
                        lastClampedMs = startOffsetMs
                        wasPlaying = latestOnBeginDrag()
                        latestOnPreviewOffsetMs(lastClampedMs)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val deltaMsFloat = (dragAmount / size.width.toFloat().coerceAtLeast(1f)) * safeDurMs
                        virtualOffsetMs += deltaMsFloat
                        lastClampedMs = virtualOffsetMs.toLong().coerceIn(latestMinOffsetMs, latestMaxOffsetMs)
                        latestOnPreviewOffsetMs(lastClampedMs)
                    },
                    onDragEnd = {
                        if (didStartDrag) {
                            didStartDrag = false
                            latestOnCommitOffsetMs(lastClampedMs, wasPlaying)
                        }
                        latestOnInteractingChange(false)
                    },
                    onDragCancel = {
                        if (didStartDrag) {
                            didStartDrag = false
                            latestOnCancelDrag(wasPlaying, startOffsetMs)
                        }
                        latestOnInteractingChange(false)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val winLeft = w * startFrac
            val winRight = w * endFrac

            // Mixing zone highlight tint (clamped to decoded Studio buffer max)
            val zoneStartPx = if (isDeckA) w * (1f - safeMaxZoneFrac) else 0f
            val zoneWidthPx = w * safeMaxZoneFrac
            drawRect(
                color = zoneColor.copy(alpha = 0.14f),
                topLeft = Offset(zoneStartPx, 0f),
                size = Size(zoneWidthPx, h)
            )

            // Map decoded RGB waveform bins accurately onto the decoded portion of the track
            val waveSpanFrac = (decodedSpanMs.coerceAtLeast(1L).toFloat() / safeDurMs).coerceIn(0.05f, 1f)
            val waveStartPx = if (isDeckA) w * (1f - waveSpanFrac) else 0f
            val waveWidthPx = w * waveSpanFrac
            if (isLoading) {
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            } else if (samples.isNotEmpty()) {
                if (waveSpanFrac < 0.99f) {
                    val undStart = if (isDeckA) 0f else waveWidthPx
                    val undEnd = if (isDeckA) waveStartPx else w
                    drawLine(
                        color = Color.White.copy(alpha = 0.16f),
                        start = Offset(undStart, h * 0.5f),
                        end = Offset(undEnd, h * 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                val count = samples.size
                val barStep = waveWidthPx / count.toFloat()
                val barW = (barStep * 0.85f).coerceAtLeast(1.2f)
                for (i in 0 until count) {
                    val x = waveStartPx + i * barStep
                    val inWindow = (x + barW * 0.5f) in winLeft..winRight
                    val alpha = if (inWindow) 0.96f else 0.22f
                    val bin = samples[i]
                    val totalH = (maxOf(bin.high, bin.low * 0.95f) * h * 0.88f).coerceAtLeast(3f)
                    val lowH = (bin.low * h * 0.58f).coerceAtLeast(2f)
                    val midH = (bin.mid * h * 0.30f).coerceAtLeast(1f)

                    drawRect(
                        color = WaveHighBlue.copy(alpha = alpha),
                        topLeft = Offset(x, h - totalH),
                        size = Size(barW, totalH)
                    )
                    drawRect(
                        color = WaveLowOrange.copy(alpha = alpha),
                        topLeft = Offset(x, h - lowH),
                        size = Size(barW, lowH)
                    )
                    drawRect(
                        color = WaveMidCream.copy(alpha = alpha),
                        topLeft = Offset(x, h - midH),
                        size = Size(barW, midH)
                    )
                }
            }

            // Mixing zone boundary dashed line
            val boundaryX = if (isDeckA) zoneStartPx else zoneWidthPx
            drawLine(
                color = zoneColor.copy(alpha = 0.85f),
                start = Offset(boundaryX, 0f),
                end = Offset(boundaryX, h),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            )

            // Active transition window highlight backdrop + bracket bars (collapses cleanly to single line when narrow)
            val spanPx = winRight - winLeft
            val bracketW = 1.5.dp.toPx()
            drawRect(
                color = Color.White.copy(alpha = 0.12f),
                topLeft = Offset(winLeft, 0f),
                size = Size(spanPx.coerceAtLeast(bracketW), h)
            )
            if (spanPx <= bracketW * 2.2f) {
                drawRect(
                    color = Color.White,
                    topLeft = Offset((winLeft + spanPx * 0.5f - bracketW * 0.5f).coerceIn(0f, (w - bracketW).coerceAtLeast(0f)), 0f),
                    size = Size(bracketW, h)
                )
            } else {
                drawRect(
                    color = Color.White,
                    topLeft = Offset(winLeft, 0f),
                    size = Size(bracketW, h)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset((winRight - bracketW).coerceAtLeast(0f), 0f),
                    size = Size(bracketW, h)
                )
            }
        }
    }
}

@Composable
private fun WaveformNudgeButton(
    isLeft: Boolean,
    contentDescription: String,
    reduceMotion: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = 26.dp, height = 30.dp)
            .alpha(if (enabled) 1f else 0.34f)
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0x8A18191C))
            .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(13.dp))
            .tactileClickable(reduceMotion = reduceMotion, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isLeft) {
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft
            } else {
                Icons.AutoMirrored.Rounded.KeyboardArrowRight
            },
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun TransitionParameterRow(
    title: String,
    valueLabel: String,
    barColor: Color,
    reduceMotion: Boolean,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    expanded: Boolean = false,
    badgeText: String? = null,
    badgeColor: Color = BassCoral,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "ParamChevronRot"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .alpha(if (!enabled || dimmed) 0.45f else 1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (expanded) colors.surfaceMuted.copy(alpha = 0.55f) else Color.Transparent)
            .tactileClickable(reduceMotion = reduceMotion, enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (expanded) FontWeight.Bold else FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1
            )
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.40f))
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = if (expanded) colors.accentPrimary else colors.textSecondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Tutup $title" else "Ubah $title",
                tint = if (expanded) colors.textPrimary else colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRot }
            )
        }
    }
}

@Composable
private fun InlineParameterOptionPanel(
    tab: TransitionParamTab,
    studioState: StudioUiState,
    reduceMotion: Boolean,
    inModalSheet: Boolean = false,
    onSelectVolume: (VolumeTransitionStyle) -> Unit,
    onSelectBass: (BassSwapStyle) -> Unit,
    onSelectEq: (EqTransitionStyle) -> Unit,
    onSelectFilter: (FilterTransitionStyle) -> Unit,
    onSelectEffect: (EffectTransitionStyle) -> Unit,
    onSelectLooping: (LoopingTransitionStyle) -> Unit,
    onSelectLoopTarget: (LoopTarget) -> Unit,
    onCustomVolumeMidpoint: (Float) -> Unit,
    onCustomVolumeFloorBChange: (Float) -> Unit,
    onCustomEqSwapPos: (Float) -> Unit,
    onCustomFilterIntensity: (Float) -> Unit,
    onCustomEffectMix: (Float) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    var showCustomise by remember(tab) { mutableStateOf(false) }

    val isDarkCard = colors.background.luminance() < 0.5f
    val accentColor = when (tab) {
        TransitionParamTab.VOLUME -> VolumeBlue
        TransitionParamTab.BASS -> BassCoral
        TransitionParamTab.EQ -> EqAmber
        TransitionParamTab.FILTER -> FilterViolet
        TransitionParamTab.EFFECTS -> if (isDarkCard) EffectWhite else Color(0xFF475569)
        TransitionParamTab.LOOPING -> LoopGold
    }

    val panelBg = if (inModalSheet) {
        if (isDarkCard) Color(0xFF202125) else colors.surfaceMuted.copy(alpha = 0.65f)
    } else {
        if (isDarkCard) Color(0xFF1A1B1E) else colors.surface
    }

    Surface(
        color = panelBg,
        shape = RoundedCornerShape(if (inModalSheet) 18.dp else 14.dp),
        border = BorderStroke(0.6.dp, colors.divider),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (inModalSheet) Modifier.heightIn(min = 260.dp, max = 424.dp) else Modifier.padding(top = 4.dp, bottom = 8.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact panel header: Accent bar + Beta / Customise toggle / Collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(18.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = if (inModalSheet) tab.title else if (showCustomise) "Kustomisasi ${tab.title}" else "Pilih gaya ${tab.title}",
                        style = if (inModalSheet) {
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        },
                        color = if (inModalSheet) colors.textPrimary else colors.textSecondary
                    )
                    if (tab.isBeta) {
                        Surface(
                            color = Color(0xFF3E3F42),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "Beta",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (tab.hasCustomise) {
                        Text(
                            text = if (showCustomise) "Preset" else "Kustom",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.accentPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { showCustomise = !showCustomise }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    TextButton(
                        onClick = onClose,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Selesai",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            // Contextual status badges / toggles per tab
            when (tab) {
                TransitionParamTab.BASS -> {
                    if (studioState.bassStyle != BassSwapStyle.NONE &&
                        (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE ||
                            studioState.eqStyle == EqTransitionStyle.VOCAL_MID_DUCK)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BassCoral.copy(alpha = 0.14f))
                                .border(0.6.dp, BassCoral.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = BassCoral.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = "Override Low EQ",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BassCoral,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "Low pada ${studioState.eqStyle.label} mengikuti Bass",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                TransitionParamTab.FILTER -> {
                    val warning = studioState.filterEqConflictWarning
                    if (!warning.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(WarningAmber.copy(alpha = 0.14f))
                                .border(0.6.dp, WarningAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDarkCard) Color(0xFFFDE68A) else Color(0xFF92400E),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                TransitionParamTab.EFFECTS -> {
                    val fx = studioState.effectStyle
                    if (fx != EffectTransitionStyle.NONE &&
                        !fx.isCutEnd &&
                        fx != EffectTransitionStyle.FLANGER_SWEEP &&
                        fx != EffectTransitionStyle.GATE_STUTTER
                    ) {
                        val tailBars = if (fx.isReverb) 2 else 1
                        Text(
                            text = "FX tail berlanjut $tailBars bar melewati ujung Deck A (garis putus-putus).",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                }
                TransitionParamTab.LOOPING -> {
                    val loopEntries = LoopTarget.entries
                    val loopLabels = remember { loopEntries.map { it.label } }
                    val selectedLoopIdx = loopEntries.indexOf(studioState.loopTarget).coerceAtLeast(0)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        LiquidGlidingPillRow(
                            labels = loopLabels,
                            selectedIndex = selectedLoopIdx,
                            reduceMotion = reduceMotion,
                            pillHeight = 34.dp,
                            horizontalSpacing = 8.dp,
                            onSelect = { idx -> onSelectLoopTarget(loopEntries[idx]) }
                        )
                    }
                }
                TransitionParamTab.VOLUME, TransitionParamTab.EQ -> Unit
            }

            AnimatedVisibility(
                visible = showCustomise && tab.hasCustomise,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when (tab) {
                        TransitionParamTab.VOLUME -> {
                            Text(
                                text = "Titik Crossfade / Overlap (${(studioState.customVolumeMidpoint * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customVolumeMidpoint,
                                onValueChange = onCustomVolumeMidpoint,
                                valueRange = 0.2f..0.8f,
                                colors = SliderDefaults.colors(
                                    thumbColor = VolumeBlue,
                                    activeTrackColor = VolumeBlue
                                )
                            )
                            Text(
                                text = "Floor Deck B (${(studioState.customVolumeFloorB * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customVolumeFloorB,
                                onValueChange = onCustomVolumeFloorBChange,
                                valueRange = 0f..0.35f,
                                colors = SliderDefaults.colors(
                                    thumbColor = VolumeBlue,
                                    activeTrackColor = VolumeBlue
                                )
                            )
                        }
                        TransitionParamTab.BASS -> {
                            Text(
                                text = "Posisi Bass Swap (${(studioState.customEqSwapPos * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customEqSwapPos,
                                onValueChange = onCustomEqSwapPos,
                                valueRange = 0.25f..0.75f,
                                colors = SliderDefaults.colors(
                                    thumbColor = BassCoral,
                                    activeTrackColor = BassCoral
                                )
                            )
                            Text(
                                text = "Snap ke downbeat terdekat (${studioState.transitionBars} bar).",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        TransitionParamTab.EQ -> {
                            Text(
                                text = "Posisi EQ / Swap (${(studioState.customEqSwapPos * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customEqSwapPos,
                                onValueChange = onCustomEqSwapPos,
                                valueRange = 0.25f..0.75f,
                                colors = SliderDefaults.colors(
                                    thumbColor = EqAmber,
                                    activeTrackColor = EqAmber
                                )
                            )
                        }
                        TransitionParamTab.FILTER -> {
                            Text(
                                text = "Kedalaman Sweep Filter (${(studioState.customFilterIntensity * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customFilterIntensity,
                                onValueChange = onCustomFilterIntensity,
                                valueRange = 0.2f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = FilterViolet,
                                    activeTrackColor = FilterViolet
                                )
                            )
                        }
                        TransitionParamTab.EFFECTS -> {
                            Text(
                                text = "Level Echo / Reverb Wet (${(studioState.customEffectMix * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = studioState.customEffectMix,
                                onValueChange = onCustomEffectMix,
                                valueRange = 0.15f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = colors.accentPrimary,
                                    activeTrackColor = colors.accentPrimary
                                )
                            )
                        }
                        TransitionParamTab.LOOPING -> Unit
                    }
                }
            }

            // Option list (scrollable with bottom clearance guard inside elevated modal sheet)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (inModalSheet) {
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 16.dp)
                        } else {
                            Modifier.padding(bottom = 4.dp)
                        }
                    )
            ) {
                when (tab) {
                    TransitionParamTab.VOLUME -> {
                        VolumeTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.volumeStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectVolume(item) }
                            )
                        }
                    }
                    TransitionParamTab.BASS -> {
                        BassSwapStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.bassStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectBass(item) }
                            )
                        }
                    }
                    TransitionParamTab.EQ -> {
                        EqTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.eqStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectEq(item) }
                            )
                        }
                    }
                    TransitionParamTab.FILTER -> {
                        FilterTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.filterStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectFilter(item) }
                            )
                        }
                    }
                    TransitionParamTab.EFFECTS -> {
                        EffectTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.effectStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectEffect(item) }
                            )
                        }
                    }
                    TransitionParamTab.LOOPING -> {
                        val noBpmAtAll = studioState.deckABpmTenths == null && studioState.deckBBpmTenths == null
                        val targetBpm = if (studioState.loopTarget == LoopTarget.OUTRO_A) {
                            studioState.deckABpmTenths
                        } else {
                            studioState.deckBBpmTenths
                        }
                        val beatgridAvailable = !noBpmAtAll &&
                            targetBpm != null &&
                            targetBpm in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                        val activeWindowMs = studioState.transitionWindowMs.coerceAtLeast(0L)
                        LoopingTransitionStyle.entries.forEach { item ->
                            val repeats = computeActualLoopRepeats(
                                item = item,
                                windowMs = activeWindowMs,
                                targetBpmTenths = targetBpm,
                                fallbackBars = studioState.transitionBars
                            )
                            val itemLabel = if (item != LoopingTransitionStyle.NONE && repeats > 0) {
                                "${item.label} · ×$repeats"
                            } else {
                                item.label
                            }
                            val lockReason = when {
                                item == LoopingTransitionStyle.NONE -> null
                                !beatgridAvailable -> "Beatgrid belum tersedia"
                                repeats <= 0 -> "Melebihi jendela aktif"
                                else -> null
                            }
                            ParameterCheckRow(
                                label = itemLabel,
                                selected = studioState.loopingStyle == item,
                                reduceMotion = reduceMotion,
                                enabled = lockReason == null,
                                disabledReason = lockReason,
                                onClick = { onSelectLooping(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParameterCheckRow(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    enabled: Boolean = true,
    disabledReason: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val rowBg by animateColorAsState(
        targetValue = if (selected && enabled) colors.accentPrimary.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = if (reduceMotion) tween(1) else tween(160),
        label = "paramRowBg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.42f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!enabled && disabledReason != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = disabledReason,
                    tint = colors.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = disabledReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary.copy(alpha = 0.55f),
                    maxLines = 1
                )
            }
        } else if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Aktif",
                tint = colors.accentPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StudioPlayheadOverlay(
    playheadStateFlow: StateFlow<StudioPlayheadState>?,
    fallbackFraction: Float,
    modifier: Modifier = Modifier
) {
    val liveState = playheadStateFlow?.collectAsState()
    Canvas(modifier = modifier) {
        val frac = (liveState?.value?.playheadFraction ?: fallbackFraction).coerceIn(0f, 1f)
        val winLeft = size.width * 0.15f
        val winWidth = size.width * 0.70f
        val playX = winLeft + winWidth * frac
        drawLine(
            color = Color(0xFF1ED760),
            start = Offset(playX, 0f),
            end = Offset(playX, size.height),
            strokeWidth = 2.6.dp.toPx()
        )
    }
}
