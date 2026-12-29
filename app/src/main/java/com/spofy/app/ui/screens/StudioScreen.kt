package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spofy.app.audio.studio.BassSwapStyle
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.EffectTransitionStyle
import com.spofy.app.audio.studio.EqTransitionStyle
import com.spofy.app.audio.studio.FilterBandMode
import com.spofy.app.audio.studio.FilterTransitionStyle
import com.spofy.app.audio.studio.LoopTarget
import com.spofy.app.audio.studio.LoopingTransitionStyle
import com.spofy.app.audio.studio.RgbWaveformBin
import com.spofy.app.audio.studio.StudioPlayheadState
import com.spofy.app.audio.studio.StudioUiState
import com.spofy.app.audio.studio.TransitionCurveMath
import com.spofy.app.audio.studio.TransitionParamTab
import com.spofy.app.audio.studio.TransitionPreset
import com.spofy.app.audio.studio.VolumeTransitionStyle
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.PlaylistTransitionEditContext
import com.spofy.app.ui.components.CamelotKeyBadge
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.SpofyConfirmDialog
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.tactileClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round

private const val MAX_STUDIO_DECODE_MS = 55_000L
private const val MIN_WINDOW_FRAC = 0.005f

// Spotify Mix 1:1 OLED Palette (exact reference-sampled tones)
private val MixBgOled = Color(0xFF121212)
private val MixTransitionBox = Color(0xFF252525)
private val MixInactiveCard = Color(0xFF262626)
private val MixOverflowBg = Color(0xFF2A2A2A)
private val MixSheetBg = Color(0xFF1B1B1B)
private val MixSheetCardBg = Color(0xFF242424)
private val MixTextPrimary = Color.White
private val MixTextSecondary = Color(0xFFB3B3B3)
private val MixDivider = Color.White.copy(alpha = 0.06f)

private val MixSaveCleanBg = Color(0xFF1E5734)
private val MixSaveCleanFg = Color(0xFFB6C8BC)
private val MixSaveDirtyBg = Color(0xFF1ED760)
private val MixTickGreen = Color(0xFF47C86A)

// Curve & Parameter Indicator Colors (sampled from reference crop)
private val VolumeBlue = Color(0xFF49ABD8)
private val EqAmber = Color(0xFFFACE43)
private val FilterViolet = Color(0xFFD57AE8)
private val EffectWhite = Color(0xFFECECEE)
private val LoopGold = Color(0xFFE3A220)
private val WarningAmber = Color(0xFFF59E0B)
private val ErrorSurface = Color(0xFF3E1919)
private val ErrorText = Color(0xFFFFB4AB)
private val SuccessSurface = Color(0xFF143521)
private val SuccessText = Color(0xFF9BF0B4)

// Dual-Deck Continuous RGB Waveform Colors (exact Spotify Mix reference sample)
private val WaveHighBlue = Color(0xFF1C37A1)
private val WaveLowOrange = Color(0xFF985F27)
private val WaveMidCream = Color(0xFFC9C1B2)

private val SpotifyParamTabs = listOf(
    TransitionParamTab.VOLUME,
    TransitionParamTab.EQ,
    TransitionParamTab.FILTER,
    TransitionParamTab.EFFECTS,
    TransitionParamTab.LOOPING
)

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

private fun unifiedEqRowLabel(
    isNoTransition: Boolean,
    eqStyle: EqTransitionStyle,
    bassStyle: BassSwapStyle
): String {
    if (isNoTransition) return "None"
    return when {
        eqStyle != EqTransitionStyle.NONE && bassStyle != BassSwapStyle.NONE ->
            "${eqStyle.label} · ${bassStyle.label}"
        eqStyle != EqTransitionStyle.NONE -> eqStyle.label
        bassStyle != BassSwapStyle.NONE -> "Bass: ${bassStyle.label}"
        else -> "None"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    studioState: StudioUiState,
    availableTracks: List<TrackEntity>,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    mixRenderStatus: String?,
    mixRenderError: String?,
    onLoadDeck: ((Boolean, TrackEntity) -> Unit)? = null,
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
    val scope = rememberCoroutineScope()
    val latestOnDisposePreview by rememberUpdatedState(onDisposePreview)
    val canChangeTracks = playlistTransitionContext == null && onLoadDeck != null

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

    LaunchedEffect(canChangeTracks) {
        if (!canChangeTracks) {
            pickerForDeckA = null
        }
    }

    val openDeckPicker: (Boolean) -> Unit = { isDeckA ->
        if (canChangeTracks) {
            pickerForDeckA = isDeckA
        }
    }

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
    BackHandler(
        enabled = !showDiscardDialog &&
            !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            canChangeTracks &&
            pickerForDeckA != null
    ) {
        pickerForDeckA = null
    }
    BackHandler(
        enabled = !showDiscardDialog &&
            !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            (!canChangeTracks || pickerForDeckA == null) &&
            focusedParamTab != null
    ) {
        focusedParamTab = null
    }
    BackHandler(
        enabled = !showDiscardDialog &&
            !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            (!canChangeTracks || pickerForDeckA == null) &&
            focusedParamTab == null &&
            playlistTransitionContext != null &&
            studioState.isDirty
    ) {
        showDiscardDialog = true
    }

    if (showDiscardDialog) {
        Dialog(onDismissRequest = { showDiscardDialog = false }) {
            Surface(
                color = MixSheetBg,
                shape = RoundedCornerShape(20.dp),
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
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MixTextPrimary
                    )
                    Text(
                        text = "Jika kamu kembali sekarang, perubahanmu akan hilang.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MixTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { showDiscardDialog = false },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixSaveDirtyBg,
                            contentColor = Color.Black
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Buang",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MixTextPrimary
                        )
                    }
                }
            }
        }
    }

    val hasBothDecks = studioState.deckATrack != null && studioState.deckBTrack != null
    val studioListState = rememberLazyListState()
    val studioScrolled by remember {
        derivedStateOf {
            studioListState.firstVisibleItemIndex > 0 || studioListState.firstVisibleItemScrollOffset > 80
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixBgOled)
            .imePadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
        LazyColumn(
            state = studioListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = if (playlistTransitionContext != null) 16.dp else bottomReserve + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Top Bar (>= 48.dp min touch targets): [X] | [↺ | ↻] | [⋮] [Simpan]
            item(key = "spotify-mix-topbar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (playlistTransitionContext != null) {
                                if (studioState.isDirty) showDiscardDialog = true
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
                            tint = MixTextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Contextual Undo/Redo pill (only visible once undo/redo history exists)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (studioState.canUndo || studioState.canRedo) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MixOverflowBg)
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onUndo,
                                    enabled = studioState.canUndo,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Undo perubahan",
                                        tint = if (studioState.canUndo) MixTextPrimary else MixTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onRedo,
                                    enabled = studioState.canRedo,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                                        contentDescription = "Redo perubahan",
                                        tint = if (studioState.canRedo) MixTextPrimary else MixTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        // Circular [⋮] with >= 48.dp touch target
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .tactileClickable(reduceMotion = reduceMotion) { showOverflowDeckSheet = true }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Menu lagu dan opsi transisi"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MixOverflowBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = null,
                                    tint = MixTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Simpan pill: clean -> #1E5734 muted text; dirty -> #1ED760 black bold text
                        val isDirty = studioState.isDirty
                        val saveBg by animateColorAsState(
                            targetValue = if (isDirty) MixSaveDirtyBg else MixSaveCleanBg,
                            animationSpec = tween(200),
                            label = "savePillColor"
                        )
                        val saveFg by animateColorAsState(
                            targetValue = if (isDirty) Color.Black else MixSaveCleanFg,
                            animationSpec = tween(200),
                            label = "savePillTextColor"
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .tactileClickable(reduceMotion = reduceMotion, enabled = hasBothDecks) {
                                    if (playlistTransitionContext != null) {
                                        onSavePlaylistTransition()
                                    } else {
                                        showSaveDialog = true
                                    }
                                }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Simpan transisi"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = saveBg,
                                shape = CircleShape,
                                modifier = Modifier.height(38.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                ) {
                                    Text(
                                        text = "Simpan",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isDirty) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (hasBothDecks) saveFg else MixSaveCleanFg.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (studioState.errorMessage != null) {
                item(key = "studio-err") {
                    Surface(
                        color = ErrorSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = studioState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (mixRenderError != null && !showSaveDialog) {
                item(key = "studio-render-error") {
                    Surface(
                        color = ErrorSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = mixRenderError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (mixRenderStatus != null) {
                item(key = "studio-render-status") {
                    Surface(
                        color = SuccessSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = mixRenderStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Deck A Header (above waveform)
            item(key = "deck-a-header") {
                SpotifyDeckHeaderRow(
                    deckLabel = "Deck A",
                    track = studioState.deckATrack,
                    bpmTenths = studioState.deckABpmTenths,
                    keyLabel = studioState.deckAKeyLabel,
                    fallbackDurationMs = studioState.deckADecodedDurationMs,
                    isLoading = studioState.deckALoading,
                    clickable = canChangeTracks,
                    reduceMotion = reduceMotion,
                    onClick = { openDeckPicker(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Full-bleed Dual-Deck Waveform Box (clip = false for overlapping bottom [ N bars ▾ ] pill)
            item(key = "rgb-waveform-editor") {
                val deckA = studioState.deckATrack
                val deckB = studioState.deckBTrack
                if (deckA == null || deckB == null) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        StudioEmptyWaveformCard(
                            hasDeckA = deckA != null,
                            hasDeckB = deckB != null,
                            canChangeTracks = canChangeTracks,
                            reduceMotion = reduceMotion,
                            onPickDeckA = { openDeckPicker(true) },
                            onPickDeckB = { openDeckPicker(false) }
                        )
                    }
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
                        onCommitWaveformDrag = onCommitWaveformDrag
                    )
                }
            }

            // Deck B Header (below waveform; paddingTop >= 24.dp for zero touch collision with [ N bars ▾ ] pill)
            item(key = "deck-b-header") {
                SpotifyDeckHeaderRow(
                    deckLabel = "Deck B",
                    track = studioState.deckBTrack,
                    bpmTenths = studioState.deckBBpmTenths,
                    keyLabel = studioState.deckBKeyLabel,
                    fallbackDurationMs = studioState.deckBDecodedDurationMs,
                    isLoading = studioState.deckBLoading,
                    clickable = canChangeTracks,
                    reduceMotion = reduceMotion,
                    onClick = { openDeckPicker(false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 6.dp)
                )
            }

            // Subtle section divider + Presets label
            item(key = "presets-label") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (hasBothDecks) 1f else 0.42f)
                        .padding(top = 2.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                    Text(
                        text = "Preset",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = MixTextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Horizontal Presets Strip: 8.dp rounded rect chips (#262626 inactive, #FFFFFF + #000000 bold active)
            item(key = "presets-carousel") {
                val presets = TransitionPreset.entries
                val selectedPresetIdx = presets.indexOf(studioState.preset).coerceAtLeast(0)
                val presetBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
                val targetBounds = presetBounds[selectedPresetIdx]
                val animX = remember { Animatable(0f) }
                val animW = remember { Animatable(0f) }
                var placedOnce by remember { mutableStateOf(false) }

                val presetScrollState = rememberScrollState()
                val densityPreset = LocalDensity.current

                LaunchedEffect(selectedPresetIdx, targetBounds, reduceMotion) {
                    val (tx, tw) = targetBounds ?: return@LaunchedEffect
                    if (!placedOnce || reduceMotion) {
                        animX.snapTo(tx)
                        animW.snapTo(tw)
                        placedOnce = true
                    } else {
                        val glideSpec = spring<Float>(dampingRatio = 0.88f, stiffness = 620f)
                        coroutineScope {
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
                        .padding(bottom = 4.dp)
                        .horizontalScroll(presetScrollState)
                        .padding(horizontal = 16.dp)
                        .drawBehind {
                            val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            val chipTop = 4.dp.toPx()
                            val chipH = (size.height - 8.dp.toPx()).coerceAtLeast(1f)
                            presetBounds.values.forEach { (px, pw) ->
                                if (pw > 1f) {
                                    drawRoundRect(
                                        color = MixInactiveCard,
                                        topLeft = Offset(px, chipTop),
                                        size = Size(pw, chipH),
                                        cornerRadius = corner
                                    )
                                }
                            }
                            val w = animW.value
                            if (placedOnce && w > 2f) {
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(animX.value, chipTop),
                                    size = Size(w, chipH),
                                    cornerRadius = corner
                                )
                            }
                        }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEachIndexed { idx, preset ->
                            val isSelected = idx == selectedPresetIdx
                            val cardTextColor by animateColorAsState(
                                targetValue = if (isSelected) Color.Black else MixTextPrimary,
                                animationSpec = if (reduceMotion) tween(1) else tween(140),
                                label = "presetCardFg"
                            )
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .onPlaced { coords ->
                                        val entry = coords.positionInParent().x to coords.size.width.toFloat()
                                        if (presetBounds[idx] != entry) {
                                            presetBounds[idx] = entry
                                        }
                                    }
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(
                                        enabled = hasBothDecks,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSelectPreset(preset) }
                                    .padding(horizontal = 16.dp),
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
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = cardTextColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5 Parameter Rows (>= 48.dp min height, 2.dp x 18.dp left bar matching curve color)
            item(key = "param-rows-stack") {
                val isNoTransition = studioState.preset == TransitionPreset.NO_TRANSITION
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
                val eqLabel = unifiedEqRowLabel(
                    isNoTransition = isNoTransition,
                    eqStyle = studioState.eqStyle,
                    bassStyle = studioState.bassStyle
                )

                val paramEntries = listOf(
                    Triple(TransitionParamTab.VOLUME, if (isNoTransition) "None" else studioState.volumeStyle.label, VolumeBlue),
                    Triple(TransitionParamTab.EQ, eqLabel, EqAmber),
                    Triple(TransitionParamTab.FILTER, if (isNoTransition) "None" else studioState.filterStyle.compactRowLabel(), FilterViolet),
                    Triple(TransitionParamTab.EFFECTS, if (isNoTransition) "None" else studioState.effectStyle.label, EffectWhite),
                    Triple(TransitionParamTab.LOOPING, loopOverviewLabel, LoopGold)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                    paramEntries.forEachIndexed { idx, (tab, valueLabel, barColor) ->
                        val isSelectedTab = focusedParamTab == tab
                        TransitionParameterRow(
                            title = tab.title,
                            valueLabel = valueLabel,
                            barColor = barColor,
                            reduceMotion = reduceMotion,
                            enabled = hasBothDecks,
                            dimmed = !hasBothDecks || isNoTransition,
                            expanded = isSelectedTab,
                            onClick = { focusedParamTab = tab }
                        )
                        if (idx < paramEntries.lastIndex) {
                            HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                        }
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = studioScrolled,
            enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { -it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MixDivider,
                modifier = Modifier.fillMaxWidth()
            )
        }
        }

        // Pinned bottom CTA cleared above Android gesture/3-button navigation bar
        if (playlistTransitionContext != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MixBgOled)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(CircleShape)
                            .background(if (hasBothDecks) MixSaveDirtyBg else MixInactiveCard)
                            .tactileClickable(reduceMotion = reduceMotion, enabled = hasBothDecks) {
                                onSaveAndPlayPlaylistTransition()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (hasBothDecks) Color.Black else MixTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Simpan & Putar",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (hasBothDecks) Color.Black else MixTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Elevated opaque modal bottom sheet for the 5 unified transition parameter pages
    val activeModalTab = focusedParamTab
    if (activeModalTab != null) {
        val normalizedTab = if (activeModalTab == TransitionParamTab.BASS) TransitionParamTab.EQ else activeModalTab
        val initialPageIdx = SpotifyParamTabs.indexOf(normalizedTab).coerceAtLeast(0)
        val paramSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val modalPagerState = rememberPagerState(
            initialPage = initialPageIdx,
            pageCount = { SpotifyParamTabs.size }
        )
        LaunchedEffect(modalPagerState.settledPage) {
            val active = SpotifyParamTabs.getOrNull(modalPagerState.settledPage)
            if (active != null && active != focusedParamTab) {
                focusedParamTab = active
            }
        }

        ModalBottomSheet(
            onDismissRequest = { focusedParamTab = null },
            sheetState = paramSheetState,
            containerColor = MixSheetBg,
            scrimColor = Color.Black.copy(alpha = 0.72f),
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
                            .background(MixTextSecondary.copy(alpha = 0.45f))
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
                    val tab = SpotifyParamTabs[pageIdx]
                    InlineParameterOptionPanel(
                        tab = tab,
                        studioState = studioState,
                        reduceMotion = reduceMotion,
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

                // 5 Page Indicator Dots matching the 5 parameter rows
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MixInactiveCard)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    SpotifyParamTabs.forEachIndexed { idx, tab ->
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
                                    if (active) MixTextPrimary else MixTextSecondary.copy(alpha = 0.40f)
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
            containerColor = MixSheetBg,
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
                            String.format(Locale.US, "%.1f dtk", previewMs / 1000f)
                        } else {
                            "$previewMs ms"
                        }
                        val pctA = TransitionCurveMath.computeTrackPercentOfDuration(previewMs, durAMs)
                        val pctB = TransitionCurveMath.computeTrackPercentOfDuration(previewMs, durBMs)
                        val showSplitPct = pctA != null && pctB != null && abs(pctA - pctB) >= 0.1f
                        val pctText = when {
                            showSplitPct -> String.format(Locale.US, "A %.1f%% · B %.1f%%", pctA, pctB)
                            pctA != null -> String.format(Locale.US, "%.1f%%", pctA)
                            pctB != null -> String.format(Locale.US, "%.1f%%", pctB)
                            else -> null
                        }
                        val cardBg = when {
                            selected && isAllowed -> Color.White
                            isAllowed -> MixInactiveCard
                            else -> MixInactiveCard.copy(alpha = 0.50f)
                        }
                        val fgPrimary = when {
                            selected && isAllowed -> Color.Black
                            isAllowed -> MixTextPrimary
                            else -> MixTextPrimary.copy(alpha = 0.36f)
                        }
                        val fgSecondary = when {
                            selected && isAllowed -> Color.Black.copy(alpha = 0.70f)
                            isAllowed -> MixTextSecondary
                            else -> MixTextSecondary.copy(alpha = 0.38f)
                        }
                        Surface(
                            color = cardBg,
                            shape = RoundedCornerShape(10.dp),
                            border = if (!isAllowed) BorderStroke(0.6.dp, MixDivider) else null,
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
                            text = studioState.barLockReason ?: "Durasi lagu membatasi panjang transisi",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFDE68A)
                        )
                    }
                }
                val beatmatchAdvisory = studioState.beatmatchAdvisory
                if (beatmatchAdvisory != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1F2A38))
                            .border(0.6.dp, Color(0xFF49ABD8).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = Color(0xFF49ABD8),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = beatmatchAdvisory,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFDCEEF8)
                        )
                    }
                }
                val activeWinText = if (studioState.transitionWindowMs < 1_000L) {
                    "${studioState.transitionWindowMs} ms"
                } else {
                    String.format(Locale.US, "%.1f dtk", studioState.transitionWindowMs / 1000f)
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
                    val decSec = String.format(Locale.US, "%.0f", minDecodedCapMs / 1000f)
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
                    val capSec = String.format(Locale.US, "%.0f", cappedScrollMs / 1000f)
                    " Ruang geser diselaraskan ke buffer $capSec dtk (target $maxScrollPct%)."
                } else {
                    ""
                }
                Text(
                    text = "Pilih panjang transisi (maks $maxWinCapSec dtk / $maxMixPct% lagu terpendek$decodedWinCapNote). Jendela aktif: $activeWinText.$bufferNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = MixTextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    // Overflow [⋮] Options Sheet: Beatmatching, Loop Preview, Reset, and track pickers (gated by canChangeTracks)
    if (showOverflowDeckSheet) {
        val optSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isNoTransition = studioState.preset == TransitionPreset.NO_TRANSITION
        ModalBottomSheet(
            onDismissRequest = { showOverflowDeckSheet = false },
            sheetState = optSheetState,
            containerColor = MixSheetBg,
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
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MixTextPrimary
                )
                HorizontalDivider(thickness = 0.75.dp, color = MixDivider)

                // Beatmatching switch moved from main screen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .alpha(if (hasBothDecks && !isNoTransition) 1f else 0.45f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Beatmatching",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = MixTextPrimary
                        )
                        Text(
                            text = if (isNoTransition) {
                                "Beatmatch tidak tersedia"
                            } else {
                                "Selaraskan tempo Deck A dan Deck B"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MixTextSecondary
                        )
                    }
                    Switch(
                        checked = !isNoTransition && studioState.beatmatchingEnabled,
                        enabled = hasBothDecks && !isNoTransition,
                        onCheckedChange = onToggleBeatmatching,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = MixSaveDirtyBg,
                            uncheckedThumbColor = MixTextSecondary,
                            uncheckedTrackColor = MixInactiveCard
                        )
                    )
                }

                // Loop Preview toggle moved from main screen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .alpha(if (hasBothDecks && !isNoTransition) 1f else 0.45f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Loop Preview",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = MixTextPrimary
                        )
                        Text(
                            text = "Ulangi jendela transisi saat preview diputar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MixTextSecondary
                        )
                    }
                    Switch(
                        checked = !isNoTransition && studioState.previewLoopEnabled,
                        enabled = hasBothDecks && !isNoTransition,
                        onCheckedChange = onTogglePreviewLoop,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = MixSaveDirtyBg,
                            uncheckedThumbColor = MixTextSecondary,
                            uncheckedTrackColor = MixInactiveCard
                        )
                    )
                }

                HorizontalDivider(thickness = 0.75.dp, color = MixDivider)

                if (playlistTransitionContext != null) {
                    Button(
                        onClick = {
                            showOverflowDeckSheet = false
                            onSaveAndPlayPlaylistTransition()
                        },
                        enabled = hasBothDecks,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixSaveDirtyBg,
                            contentColor = Color.Black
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

                if (canChangeTracks) {
                    Button(
                        onClick = {
                            showOverflowDeckSheet = false
                            openDeckPicker(true)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixInactiveCard,
                            contentColor = MixTextPrimary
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
                            openDeckPicker(false)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixInactiveCard,
                            contentColor = MixTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Pilih Incoming Track (Deck B)")
                    }
                }

                Button(
                    onClick = {
                        onResetTransition()
                        showOverflowDeckSheet = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorSurface,
                        contentColor = ErrorText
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
                Locale.US,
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
                    color = MixTextSecondary
                )
                SpofyInputField(
                    value = exportTitle,
                    onValueChange = {
                        exportTitle = it
                        if (mixRenderError != null) onClearMixError()
                    },
                    label = "Nama file mix (tanpa .wav)",
                    placeholder = "Spofy_Transition_01",
                    errorText = mixRenderError,
                    containerColor = MixOverflowBg,
                    textColor = MixTextPrimary,
                    placeholderColor = MixTextSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Durasi sebelum transisi (Lead-in)", style = MaterialTheme.typography.labelMedium, color = MixTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        leadOptions.forEach { sec ->
                            val selected = exportLeadSec == sec
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) MixSaveDirtyBg else MixOverflowBg,
                                animationSpec = if (reduceMotion) tween(1) else tween(180),
                                label = "LeadPillBg"
                            )
                            val pillFg by animateColorAsState(
                                targetValue = if (selected) Color.Black else MixTextPrimary,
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
                    Text("Durasi sesudah transisi (Tail-out)", style = MaterialTheme.typography.labelMedium, color = MixTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tailOptions.forEach { sec ->
                            val selected = exportTailSec == sec
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) MixSaveDirtyBg else MixOverflowBg,
                                animationSpec = if (reduceMotion) tween(1) else tween(180),
                                label = "TailPillBg"
                            )
                            val pillFg by animateColorAsState(
                                targetValue = if (selected) Color.Black else MixTextPrimary,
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

    if (canChangeTracks) {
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
                containerColor = MixSheetBg,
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
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MixTextPrimary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(MixInactiveCard)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MixTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (pickerQuery.isEmpty()) {
                                Text(
                                    text = "Cari lagu atau artis untuk Deck ${if (isDeckA) "A" else "B"}...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MixTextSecondary,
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
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MixTextPrimary),
                                cursorBrush = SolidColor(MixSaveDirtyBg),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (onlineSearchLoading) {
                            CircularProgressIndicator(
                                color = MixSaveDirtyBg,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (pickerQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    pickerQuery = ""
                                    onClearOnlineSearch()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Hapus pencarian",
                                    tint = MixTextSecondary,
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
                                            onLoadDeck?.invoke(isDeckA, track)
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
                                            .background(MixInactiveCard),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, tint = MixTextSecondary)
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
                                            color = MixTextPrimary,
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
                                            color = MixTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyDeckHeaderRow(
    deckLabel: String,
    track: TrackEntity?,
    bpmTenths: Int?,
    keyLabel: String,
    fallbackDurationMs: Long,
    isLoading: Boolean,
    clickable: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowBase = modifier
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(8.dp))
    val rowModifier = if (clickable) {
        rowBase.tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
    } else {
        rowBase
    }

    val effectiveDurationMs = track?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs.takeIf { it > 0L } ?: 0L
    val hasCachedMeta = track != null && (bpmTenths != null || !keyLabel.isNullOrBlank())

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MixInactiveCard),
            contentAlignment = Alignment.Center
        ) {
            if (!track?.artworkUri.isNullOrBlank()) {
                SpofyArtworkImage(
                    uri = track?.artworkUri,
                    contentDescription = track?.title,
                    sizeDp = 44.dp,
                    modifier = Modifier.fillMaxSize()
                )
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x66121212)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MixSaveDirtyBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else if (isLoading) {
                CircularProgressIndicator(
                    color = MixSaveDirtyBg,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MixTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = when {
                    isLoading && track == null -> "Memuat..."
                    track != null -> track.title
                    else -> deckLabel
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MixTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    isLoading && !hasCachedMeta -> "Menganalisis BPM & key..."
                    track != null -> track.artist
                    clickable -> "Ketuk untuk memilih lagu"
                    else -> "Menunggu lagu dari playlist"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MixTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (track != null && (!isLoading || hasCachedMeta)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = bpmTenths?.let { "${(it / 10f).toInt()} bpm" } ?: "-- bpm",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MixTextSecondary,
                    maxLines = 1
                )
                CamelotKeyBadge(camelotKey = keyLabel)
                Text(
                    text = if (effectiveDurationMs > 0L) formatDurationClock(effectiveDurationMs) else "--:--",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MixTextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StudioEmptyWaveformCard(
    hasDeckA: Boolean,
    hasDeckB: Boolean,
    canChangeTracks: Boolean,
    reduceMotion: Boolean,
    onPickDeckA: () -> Unit,
    onPickDeckB: () -> Unit
) {
    val subtitle = when {
        !canChangeTracks -> "Data audio lagu untuk transisi playlist ini sedang dimuat."
        !hasDeckA && !hasDeckB -> "Pilih lagu outro untuk Deck A dan lagu intro untuk Deck B agar waveform serta kontrol transisi aktif."
        hasDeckA && !hasDeckB -> "Deck A siap. Pilih lagu berikutnya untuk Deck B agar zona mix dapat ditampilkan."
        else -> "Deck B siap. Pilih lagu sebelumnya untuk Deck A agar zona mix dapat ditampilkan."
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 212.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MixTransitionBox)
            .border(0.75.dp, MixDivider, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MixSaveDirtyBg.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MixSaveDirtyBg,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = if (canChangeTracks) {
                    "Pilih minimal 2 lagu (Deck A & Deck B) untuk memulai Mix"
                } else {
                    "Menyiapkan waveform transisi..."
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MixTextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MixTextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (canChangeTracks) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    val deckAMissing = !hasDeckA
                    Surface(
                        color = if (deckAMissing) MixSaveDirtyBg else MixInactiveCard,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onPickDeckA)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (deckAMissing) "Pilih Deck A" else "Ganti Deck A",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (deckAMissing) Color.Black else MixTextPrimary
                            )
                        }
                    }
                    val deckBMissing = !hasDeckB
                    Surface(
                        color = if (deckBMissing) MixSaveDirtyBg else MixInactiveCard,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onPickDeckB)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (deckBMissing) "Pilih Deck B" else "Ganti Deck B",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (deckBMissing) Color.Black else MixTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildDetailedSpectralBarsPath(
    samples: List<RgbWaveformBin>,
    trackWidthPx: Float,
    centerY: Float,
    maxBarHalfH: Float,
    ampSelector: (RgbWaveformBin) -> Float
): Path {
    val path = Path()
    if (samples.isEmpty() || trackWidthPx <= 0f) return path
    val n = samples.size
    if (n == 1) {
        val halfH = ampSelector(samples[0]).coerceIn(0.03f, 1f) * maxBarHalfH
        path.moveTo(0f, centerY - halfH)
        path.lineTo(trackWidthPx, centerY - halfH)
        path.lineTo(trackWidthPx, centerY + halfH)
        path.lineTo(0f, centerY + halfH)
        path.close()
        return path
    }
    // Pure real-audio continuous mirrored polygon from 720-bin PCM DSP (zero synthetic zigzags, zero gaps).
    val stepX = trackWidthPx / (n - 1).toFloat()
    val halfHeights = FloatArray(n) { i ->
        ampSelector(samples[i]).coerceIn(0.02f, 1f) * maxBarHalfH
    }
    for (i in 0 until n) {
        val x = i * stepX
        val y = centerY - halfHeights[i]
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    for (i in n - 1 downTo 0) {
        val x = i * stepX
        path.lineTo(x, centerY + halfHeights[i])
    }
    path.close()
    return path
}

/**
 * Cached 3-Path real-audio continuous mirrored RGB waveform matching Spotify Mix reference geometry.
 * Dynamic drag/rubber-band offsets are read strictly inside onDrawBehind so
 * dragging translates GPU-cached paths with zero per-frame allocations or path rebuilds.
 */
@Composable
private fun CachedRgbWaveformLane(
    samples: List<RgbWaveformBin>,
    decodedLaneMs: Long,
    windowMs: Long,
    centerYFraction: Float,
    isDeckA: Boolean,
    isNoTransition: Boolean,
    offsetMsProvider: () -> Float,
    rubberBandProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val latestOffsetMsProvider by rememberUpdatedState(offsetMsProvider)
    val latestRubberBandProvider by rememberUpdatedState(rubberBandProvider)
    val buildCache = remember<CacheDrawScope.() -> DrawResult>(
        samples,
        decodedLaneMs,
        windowMs,
        centerYFraction,
        isDeckA,
        isNoTransition
    ) {
        {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) {
                onDrawBehind {}
            } else {
                val winLeft = if (isNoTransition) w * 0.5f else w * 0.15f
                val winRight = if (isNoTransition) w * 0.5f else w * 0.85f
                val winWidth = if (isNoTransition) (w * 0.70f).coerceAtLeast(1f) else (winRight - winLeft).coerceAtLeast(1f)
                val pxPerMs = winWidth / windowMs.coerceAtLeast(100L).toFloat()
                val trackWidthPx = (decodedLaneMs.coerceAtLeast(1L).toFloat() * pxPerMs).coerceAtLeast(1f)
                val centerY = h * centerYFraction
                val maxBarHalfH = h * 0.225f

                // Reference-matched dynamic contrast layering: pinched cream beads, rich orange valleys, sharp cobalt peaks.
                val highPath = buildDetailedSpectralBarsPath(samples, trackWidthPx, centerY, maxBarHalfH) { bin ->
                    maxOf(bin.high, bin.low * 1.06f).coerceIn(0.03f, 1f).pow(1.18f)
                }
                val lowPath = buildDetailedSpectralBarsPath(samples, trackWidthPx, centerY, maxBarHalfH * 0.86f) { bin ->
                    maxOf(bin.low, bin.mid * 0.78f).coerceIn(0.025f, 1f).pow(1.30f)
                }
                val midPath = buildDetailedSpectralBarsPath(samples, trackWidthPx, centerY, maxBarHalfH * 0.36f) { bin ->
                    bin.mid.coerceIn(0.02f, 1f).pow(1.65f)
                }

                val dimBlue = WaveHighBlue.copy(alpha = 0.26f)
                val dimOrange = WaveLowOrange.copy(alpha = 0.30f)
                val dimCream = WaveMidCream.copy(alpha = 0.26f)
                val edgeStrokeW = 1.6.dp.toPx()

                onDrawBehind {
                    if (samples.isEmpty()) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.16f),
                            start = Offset(0f, centerY),
                            end = Offset(w, centerY),
                            strokeWidth = 1.dp.toPx()
                        )
                        return@onDrawBehind
                    }
                    val effOffsetMs = latestOffsetMsProvider()
                    val rb = latestRubberBandProvider()
                    val xTrackStart = if (isDeckA) {
                        val xEndA = winRight - effOffsetMs * pxPerMs + rb
                        xEndA - trackWidthPx
                    } else {
                        winLeft - effOffsetMs * pxPerMs + rb
                    }

                    if (isNoTransition) {
                        val activeLeft = if (isDeckA) 0f else w * 0.5f
                        val activeRight = if (isDeckA) w * 0.5f else w
                        clipRect(left = activeLeft, top = 0f, right = activeRight, bottom = h) {
                            translate(left = xTrackStart) {
                                drawPath(highPath, WaveHighBlue.copy(alpha = 0.80f))
                                drawPath(lowPath, WaveLowOrange.copy(alpha = 0.80f))
                                drawPath(midPath, WaveMidCream.copy(alpha = 0.80f))
                            }
                        }
                    } else {
                        if (winLeft > 0f) {
                            clipRect(left = 0f, top = 0f, right = winLeft, bottom = h) {
                                translate(left = xTrackStart) {
                                    drawPath(highPath, dimBlue)
                                    drawPath(lowPath, dimOrange)
                                    drawPath(midPath, dimCream)
                                }
                            }
                        }
                        clipRect(left = winLeft, top = 0f, right = winRight, bottom = h) {
                            translate(left = xTrackStart) {
                                drawPath(highPath, WaveHighBlue)
                                drawPath(lowPath, WaveLowOrange)
                                drawPath(midPath, WaveMidCream)
                            }
                        }
                        if (winRight < w) {
                            clipRect(left = winRight, top = 0f, right = w, bottom = h) {
                                translate(left = xTrackStart) {
                                    drawPath(highPath, dimBlue)
                                    drawPath(lowPath, dimOrange)
                                    drawPath(midPath, dimCream)
                                }
                            }
                        }
                    }

                    val edgeX = if (isDeckA) xTrackStart + trackWidthPx else xTrackStart
                    if (edgeX in 0f..w) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(edgeX, centerY - maxBarHalfH),
                            end = Offset(edgeX, centerY + maxBarHalfH),
                            strokeWidth = edgeStrokeW
                        )
                    }
                }
            }
        }
    }
    Box(modifier = modifier.drawWithCache(buildCache))
}

@Composable
private fun WaveformLoadingSkeletonLane(
    centerYFraction: Float,
    isDeckA: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val shimmerPhase = if (!reduceMotion) {
        val t = rememberInfiniteTransition(label = "waveSkel_${if (isDeckA) "A" else "B"}")
        t.animateFloat(
            initialValue = -0.25f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
            label = "waveSkelPhase"
        ).value
    } else {
        0.5f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val centerY = h * centerYFraction
        val maxBarHalfH = h * 0.16f
        val barCount = 72
        val stepW = w / barCount.toFloat()
        val barW = (stepW * 0.68f).coerceAtLeast(2f)
        val shimmerX = shimmerPhase * w
        val bandW = (w * 0.28f).coerceAtLeast(1f)
        for (i in 0 until barCount) {
            val x = i * stepW
            val pseudoHeight = 0.24f + (((i * 7 + if (isDeckA) 3 else 11) % 9) / 9f) * 0.58f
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
    onCommitWaveformDrag: (Boolean, Long, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val waveA = studioState.deckAWaveform
    val waveB = studioState.deckBWaveform
    // Keep drag/nudge/minimap locked while PCM buffers decode, but show disk-cached waveforms immediately.
    val isDeckALoadingWave = studioState.deckALoading
    val isDeckBLoadingWave = studioState.deckBLoading
    val isDeckAWaveSkeleton = isDeckALoadingWave && waveA.isEmpty()
    val isDeckBWaveSkeleton = isDeckBLoadingWave && waveB.isEmpty()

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

    val boxHeight = if (focusedTab != null) 188.dp else 198.dp
    var dragDeckIsA by remember { mutableStateOf<Boolean?>(null) }
    var dragPreviewOffsetAMs by remember { mutableStateOf<Long?>(null) }
    var dragPreviewOffsetBMs by remember { mutableStateOf<Long?>(null) }
    var isWaveInteracting by remember { mutableStateOf(false) }
    var waveTouchNonce by remember { mutableIntStateOf(0) }
    var showWaveControls by remember { mutableStateOf(false) }

    val isDragging = dragDeckIsA != null
    val displayOffsetAMs = dragPreviewOffsetAMs ?: studioState.deckAOffsetMs
    val displayOffsetBMs = dragPreviewOffsetBMs ?: studioState.deckBOffsetMs
    val hasSlip = displayOffsetAMs != 0L || displayOffsetBMs != 0L

    val animOffsetAMs = remember { Animatable(studioState.deckAOffsetMs.toFloat()) }
    val animOffsetBMs = remember { Animatable(studioState.deckBOffsetMs.toFloat()) }
    val rubberBandA = remember { Animatable(0f) }
    val rubberBandB = remember { Animatable(0f) }
    var rubberJobA by remember { mutableStateOf<Job?>(null) }
    var rubberJobB by remember { mutableStateOf<Job?>(null) }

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
        targetValue = if (focusedTab == null && !isNoTransition) {
            if (showWaveControls) 1f else 0.72f
        } else 0f,
        animationSpec = if (reduceMotion) tween(1) else tween(200),
        label = "beatTickAlpha"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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

        // Outer Box (clip = false) hosts full-bleed waveform + sibling overlapping bottom [ N bars ▾ ] pill
        // so the pill straddles the Transition Box edge with unclipped visuals and full 48.dp touch area.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(boxHeight + 24.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(boxHeight)
                    .align(Alignment.TopCenter)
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
                // Layer 1: Transition Box backdrop (#242424, 14.dp radius) + beatgrid lines
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val winLeft = w * 0.15f
                    val winRight = w * 0.85f
                    val winWidth = (winRight - winLeft).coerceAtLeast(1f)

                    if (isNoTransition) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(w * 0.5f, 8.dp.toPx()),
                            end = Offset(w * 0.5f, h - 8.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    } else {
                        val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                        drawRoundRect(
                            color = MixTransitionBox,
                            topLeft = Offset(winLeft, 0f),
                            size = Size(winWidth, h),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.10f),
                            topLeft = Offset(winLeft, 0f),
                            size = Size(winWidth, h),
                            cornerRadius = corner,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                        // Crisp white vertical transition boundary trim lines matching Spotify Mix editor
                        drawLine(
                            color = Color.White.copy(alpha = 0.92f),
                            start = Offset(winLeft, 2.dp.toPx()),
                            end = Offset(winLeft, h - 2.dp.toPx()),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.92f),
                            start = Offset(winRight, 2.dp.toPx()),
                            end = Offset(winRight, h - 2.dp.toPx()),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Center lane divider line
                        drawLine(
                            color = MixDivider,
                            start = Offset(0f, h * 0.5f),
                            end = Offset(w, h * 0.5f),
                            strokeWidth = 1.dp.toPx()
                        )

                        // Beatgrid lines strictly derived from transitionWindowMs and active BPM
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
                                    color = Color.White.copy(alpha = if (isBarBoundary) 0.18f else 0.06f),
                                    start = Offset(gx, 8.dp.toPx()),
                                    end = Offset(gx, h - 8.dp.toPx()),
                                    strokeWidth = if (isBarBoundary) 1.1.dp.toPx() else 0.7.dp.toPx()
                                )
                            }
                            bIdx += drawEveryNBeats
                        }
                    }
                }

                // Layer 2: Cached 3-Path Continuous Mirrored Waveforms (Deck A & Deck B)
                if (isDeckAWaveSkeleton) {
                    WaveformLoadingSkeletonLane(
                        centerYFraction = 0.25f,
                        isDeckA = true,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CachedRgbWaveformLane(
                        samples = waveA,
                        decodedLaneMs = decodedDurAMs,
                        windowMs = windowMs,
                        centerYFraction = 0.25f,
                        isDeckA = true,
                        isNoTransition = isNoTransition,
                        offsetMsProvider = { dragPreviewOffsetAMs?.toFloat() ?: animOffsetAMs.value },
                        rubberBandProvider = { rubberBandA.value },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (isDeckBWaveSkeleton) {
                    WaveformLoadingSkeletonLane(
                        centerYFraction = 0.75f,
                        isDeckA = false,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CachedRgbWaveformLane(
                        samples = waveB,
                        decodedLaneMs = decodedDurBMs,
                        windowMs = windowMs,
                        centerYFraction = 0.75f,
                        isDeckA = false,
                        isNoTransition = isNoTransition,
                        offsetMsProvider = { dragPreviewOffsetBMs?.toFloat() ?: animOffsetBMs.value },
                        rubberBandProvider = { rubberBandB.value },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Layer 3: Scroll boundary indicators (only while interacting), BPM phase ticks, loop blocks & curves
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
                    val isOverPullA = abs(rbA) > 1.5f
                    val isOverPullB = abs(rbB) > 1.5f
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))

                    // Show scroll-zone boundary hairlines only during interaction / overscroll (clean idle box)
                    if (!isNoTransition && (beatTickAlpha > 0.01f || isOverPullA || isOverPullB)) {
                        val lineAlpha = maxOf(beatTickAlpha, if (isOverPullA || isOverPullB) 1f else 0f)
                        if (xZoneAStart in 0f..w) {
                            drawLine(
                                color = (if (isOverPullA) WarningAmber else VolumeBlue).copy(alpha = 0.85f * lineAlpha),
                                start = Offset(xZoneAStart, 4.dp.toPx()),
                                end = Offset(xZoneAStart, h * 0.48f),
                                strokeWidth = (if (isOverPullA) 2.2f else 1.4f).dp.toPx(),
                                pathEffect = dashEffect
                            )
                        } else if (isOverPullA) {
                            drawLine(
                                color = WarningAmber,
                                start = Offset(winLeft, 4.dp.toPx()),
                                end = Offset(winLeft, h * 0.48f),
                                strokeWidth = 2.4.dp.toPx()
                            )
                        }
                        if (xZoneBEnd in 0f..w) {
                            drawLine(
                                color = (if (isOverPullB) WarningAmber else Color(0xFFF4B6C2)).copy(alpha = 0.85f * lineAlpha),
                                start = Offset(xZoneBEnd, h * 0.52f),
                                end = Offset(xZoneBEnd, h - 4.dp.toPx()),
                                strokeWidth = (if (isOverPullB) 2.2f else 1.4f).dp.toPx(),
                                pathEffect = dashEffect
                            )
                        } else if (isOverPullB) {
                            drawLine(
                                color = WarningAmber,
                                start = Offset(winRight, h * 0.52f),
                                end = Offset(winRight, h - 4.dp.toPx()),
                                strokeWidth = 2.4.dp.toPx()
                            )
                        }
                    }

                    // Full-width dual-row sub-beat tick ruler matching Spotify Mix density (bright in box, dimmed outside)
                    if (!isNoTransition && beatTickAlpha > 0.01f) {
                        val seamY = h * 0.50f
                        val minTickGapPx = 5.dp.toPx()
                        val bpmA = studioState.deckABpmTenths?.takeIf {
                            !isDeckAWaveSkeleton && it in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                        }
                        val bpmB = studioState.deckBBpmTenths?.takeIf {
                            !isDeckBWaveSkeleton && it in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                        }
                        if (bpmA != null) {
                            val tickSpacingA = (300_000f / bpmA.toFloat()) * pxPerMs // half-beat subdivisions
                            if (tickSpacingA >= 2f) {
                                val stepTicksA = if (tickSpacingA < minTickGapPx) 2 else 1
                                val maxTickA = (xEndA / tickSpacingA).toInt().coerceAtLeast(0) + 1
                                val minTickA = (((xEndA - w) / tickSpacingA).toInt() - 1).coerceAtLeast(0)
                                var tA = (minTickA / stepTicksA) * stepTicksA
                                while (tA <= maxTickA) {
                                    val txA = xEndA - tA * tickSpacingA
                                    if (txA in 0f..w) {
                                        val inWindow = txA in winLeft..winRight
                                        val zoneMul = if (inWindow) 1f else 0.42f
                                        val isGreenTick = (tA % 4 == 0)
                                        drawLine(
                                            color = if (isGreenTick) {
                                                MixTickGreen.copy(alpha = beatTickAlpha * zoneMul)
                                            } else {
                                                Color.White.copy(alpha = 0.78f * beatTickAlpha * zoneMul)
                                            },
                                            start = Offset(txA, seamY - 7.dp.toPx()),
                                            end = Offset(txA, seamY - 1.dp.toPx()),
                                            strokeWidth = 1.25.dp.toPx(),
                                            cap = StrokeCap.Butt
                                        )
                                    }
                                    tA += stepTicksA
                                }
                            }
                        }
                        if (bpmB != null) {
                            val tickSpacingB = (300_000f / bpmB.toFloat()) * pxPerMs // half-beat subdivisions
                            if (tickSpacingB >= 2f) {
                                val stepTicksB = if (tickSpacingB < minTickGapPx) 2 else 1
                                val minTickB = ((-xStartB / tickSpacingB).toInt() - 1).coerceAtLeast(0)
                                val maxTickB = (((w - xStartB) / tickSpacingB).toInt() + 1).coerceAtLeast(0)
                                var tB = (minTickB / stepTicksB) * stepTicksB
                                while (tB <= maxTickB) {
                                    val txB = xStartB + tB * tickSpacingB
                                    if (txB in 0f..w) {
                                        val inWindow = txB in winLeft..winRight
                                        val zoneMul = if (inWindow) 1f else 0.42f
                                        val isGreenTick = (tB % 4 == 0)
                                        drawLine(
                                            color = if (isGreenTick) {
                                                MixTickGreen.copy(alpha = beatTickAlpha * zoneMul)
                                            } else {
                                                Color.White.copy(alpha = 0.78f * beatTickAlpha * zoneMul)
                                            },
                                            start = Offset(txB, seamY + 1.dp.toPx()),
                                            end = Offset(txB, seamY + 7.dp.toPx()),
                                            strokeWidth = 1.25.dp.toPx(),
                                            cap = StrokeCap.Butt
                                        )
                                    }
                                    tB += stepTicksB
                                }
                            }
                        }
                    }

                    // Looping Beat Block Overlay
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

                    // Curves: Volume (#42A8E8), EQ + unified Bass (#E8B931), Filter (#D57AE8), Effects (#ECECEE)
                    val padY = 16.dp.toPx()
                    val topMinY = padY
                    val topMaxY = h * 0.44f
                    val botMinY = h * 0.56f
                    val botMaxY = h - padY
                    val steps = 64

                    fun drawSampledCurve(
                        color: Color,
                        strokeWidthDp: Float,
                        yMapperA: (Float) -> Float,
                        yMapperB: (Float) -> Float,
                        pathEffect: PathEffect? = null
                    ) {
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
                            join = StrokeJoin.Round,
                            pathEffect = pathEffect
                        )
                        drawPath(pathA, color, style = stroke)
                        drawPath(pathB, color, style = stroke)
                    }

                    val showVolume = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.VOLUME)
                    val isEqTab = focusedTab == TransitionParamTab.EQ || focusedTab == TransitionParamTab.BASS
                    val showEq = !isNoTransition && (focusedTab == null || isEqTab) && studioState.eqStyle != EqTransitionStyle.NONE
                    val showBass = !isNoTransition && (focusedTab == null || isEqTab) && studioState.bassStyle != BassSwapStyle.NONE
                    val showFilter = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.FILTER) && studioState.filterStyle != FilterTransitionStyle.NONE
                    val showEffects = !isNoTransition && (focusedTab == null || focusedTab == TransitionParamTab.EFFECTS) && studioState.effectStyle != EffectTransitionStyle.NONE

                    if (showEq) {
                        val eqW = if (isEqTab) 2.8f else 2.2f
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

                    // Unified Bass Swap curve rendered in EQ Amber (dashed when EQ curve is also present)
                    if (showBass) {
                        val bassW = if (isEqTab) 2.4f else 1.8f
                        drawSampledCurve(
                            color = if (showEq) EqAmber.copy(alpha = 0.80f) else EqAmber,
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
                            },
                            pathEffect = if (showEq) dashEffect else null
                        )
                    }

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
                        drawPath(
                            path = pathFx,
                            color = EffectWhite,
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
                                    colors = listOf(EffectWhite.copy(alpha = 0.16f), Color.Transparent),
                                    startX = winRight,
                                    endX = tailEndX
                                )
                            )
                            drawPath(
                                path = tailPath,
                                color = EffectWhite.copy(alpha = 0.80f),
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = dashEffect
                                )
                            )
                        }
                    }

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

                // Isolated playhead overlay Canvas: ONLY this 1-line overlay redraws at ~30Hz
                StudioPlayheadOverlay(
                    playheadStateFlow = playheadStateFlow,
                    fallbackFraction = studioState.playheadFraction,
                    modifier = Modifier.fillMaxSize()
                )

                // Loading label only while waveform bins are not yet available
                if (isDeckAWaveSkeleton) {
                    Text(
                        text = "Memuat waveform A...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MixTextPrimary.copy(alpha = 0.86f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 42.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC121212))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (isDeckBWaveSkeleton) {
                    Text(
                        text = "Memuat waveform B...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MixTextPrimary.copy(alpha = 0.86f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 42.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC121212))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                // Center Play/Pause Button (>= 48.dp touch target) positioned squarely over the divider line
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MixOverflowBg.copy(alpha = 0.94f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlay)
                        .semantics {
                            role = Role.Button
                            contentDescription = if (studioState.isPlaying) "Stop preview transisi" else "Putar preview transisi"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (studioState.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MixTextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // 1-beat cue nudge pills shown only while interacting with waveform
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

            // Overlapping bottom [ N bars ▾ ] pill (>= 48.dp touch target, zero clipping, zero gesture leak)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .alpha(if (isNoTransition) 0.42f else 1f)
                        .clip(CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = !isNoTransition, onClick = onOpenBarsSheet)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Ubah panjang bar transisi"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(MixOverflowBg)
                            .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${studioState.transitionBars} bars",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MixTextPrimary,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MixTextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (hasSlip && !isDragging) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onResetOffsets)
                            .semantics {
                                role = Role.Button
                                contentDescription = "Reset offset waveform"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(MixOverflowBg)
                                .border(0.8.dp, MixSaveDirtyBg.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "A %+.1fs · B %+.1fs ✕",
                                    displayOffsetAMs / 1000f,
                                    displayOffsetBMs / 1000f
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MixSaveDirtyBg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Drag-only timestamp readout rendered OUTSIDE below the waveform box ONLY while isDragging == true
        AnimatedVisibility(
            visible = isDragging && !isNoTransition,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120))
        ) {
            val aEndMs = (durAMs + displayOffsetAMs).coerceIn(windowMs.coerceAtMost(durAMs), durAMs)
            val aStartMs = (aEndMs - windowMs).coerceAtLeast(0L)
            val bStartMs = displayOffsetBMs.coerceIn(0L, (durBMs - windowMs).coerceAtLeast(0L))
            val bEndMs = (bStartMs + windowMs).coerceAtMost(durBMs)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "A: ${formatDurationClock(aStartMs)}–${formatDurationClock(aEndMs)} · B: ${formatDurationClock(bStartMs)}–${formatDurationClock(bEndMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MixTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    }
}

/**
 * Full-track RGB overview minimap revealed during active scrubbing above Deck A and below Deck B.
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
            .padding(horizontal = 16.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1A1A))
            .border(0.6.dp, MixDivider, RoundedCornerShape(10.dp))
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

            val zoneStartPx = if (isDeckA) w * (1f - safeMaxZoneFrac) else 0f
            val zoneWidthPx = w * safeMaxZoneFrac
            drawRect(
                color = zoneColor.copy(alpha = 0.14f),
                topLeft = Offset(zoneStartPx, 0f),
                size = Size(zoneWidthPx, h)
            )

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
                val barCount = count.coerceIn(1, 360)
                val barStep = waveWidthPx / barCount.toFloat()
                val barW = (barStep + 0.5f).coerceAtLeast(1.0f)
                for (i in 0 until barCount) {
                    val srcIdx = ((i.toLong() * count) / barCount).toInt().coerceIn(0, count - 1)
                    val bin = samples[srcIdx]
                    val x = waveStartPx + i * barStep
                    val inWindow = (x + barW * 0.5f) in winLeft..winRight
                    val alpha = if (inWindow) 0.96f else 0.30f
                    val totalH = (maxOf(bin.high, bin.low * 1.04f) * h * 0.90f).coerceAtLeast(2.0f)
                    val lowH = (maxOf(bin.low, bin.mid * 0.80f) * h * 0.68f).coerceAtLeast(1.4f)
                    val midH = (bin.mid * h * 0.28f).coerceAtLeast(1f)

                    drawRect(WaveHighBlue.copy(alpha = alpha), Offset(x, h - totalH), Size(barW, totalH))
                    drawRect(WaveLowOrange.copy(alpha = alpha), Offset(x, h - lowH), Size(barW, lowH))
                    drawRect(WaveMidCream.copy(alpha = alpha), Offset(x, h - midH), Size(barW, midH))
                }
            }

            val boundaryX = if (isDeckA) zoneStartPx else zoneWidthPx
            drawLine(
                color = zoneColor.copy(alpha = 0.85f),
                start = Offset(boundaryX, 0f),
                end = Offset(boundaryX, h),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            )

            val spanPx = winRight - winLeft
            val bracketW = 1.8.dp.toPx()
            drawRect(
                color = Color(0xFF1D4ED8).copy(alpha = 0.26f),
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
                drawRect(Color.White, Offset(winLeft, 0f), Size(bracketW, h))
                drawRect(Color.White, Offset((winRight - bracketW).coerceAtLeast(0f), 0f), Size(bracketW, h))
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
            .size(width = 28.dp, height = 32.dp)
            .alpha(if (enabled) 1f else 0.34f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xAA18191C))
            .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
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
            tint = MixTextPrimary,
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
    onClick: () -> Unit
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "ParamChevronRot"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (!enabled || dimmed) 0.45f else 1f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (expanded) MixInactiveCard.copy(alpha = 0.55f) else Color.Transparent)
            .tactileClickable(reduceMotion = reduceMotion, enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (expanded) FontWeight.Bold else FontWeight.Medium
                ),
                color = MixTextPrimary,
                maxLines = 1
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = if (expanded) MixSaveDirtyBg else MixTextSecondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Tutup $title" else "Ubah $title",
                tint = if (expanded) MixTextPrimary else MixTextSecondary,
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
    var showCustomise by remember(tab) { mutableStateOf(false) }

    val accentColor = when (tab) {
        TransitionParamTab.VOLUME -> VolumeBlue
        TransitionParamTab.EQ, TransitionParamTab.BASS -> EqAmber
        TransitionParamTab.FILTER -> FilterViolet
        TransitionParamTab.EFFECTS -> EffectWhite
        TransitionParamTab.LOOPING -> LoopGold
    }

    Surface(
        color = MixSheetCardBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.75.dp, MixDivider),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 260.dp, max = 440.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(18.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MixTextPrimary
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
                            color = MixSaveDirtyBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { showCustomise = !showCustomise }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    TextButton(
                        onClick = onClose,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            text = "Selesai",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MixTextSecondary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MixDivider)

            when (tab) {
                TransitionParamTab.EQ -> {
                    if (studioState.bassStyle != BassSwapStyle.NONE &&
                        (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE ||
                            studioState.eqStyle == EqTransitionStyle.VOCAL_MID_DUCK)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EqAmber.copy(alpha = 0.14f))
                                .border(0.6.dp, EqAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = EqAmber.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = "Override Low EQ",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EqAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "Low pada ${studioState.eqStyle.label} mengikuti Bass swap",
                                style = MaterialTheme.typography.labelSmall,
                                color = MixTextPrimary,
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
                                color = Color(0xFFFDE68A),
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
                            color = MixTextSecondary,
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
                TransitionParamTab.VOLUME, TransitionParamTab.BASS -> Unit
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
                                color = MixTextSecondary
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
                                color = MixTextSecondary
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
                        TransitionParamTab.EQ, TransitionParamTab.BASS -> {
                            Text(
                                text = "Posisi EQ / Bass Swap (${(studioState.customEqSwapPos * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MixTextSecondary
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
                            Text(
                                text = "Snap ke downbeat terdekat (${studioState.transitionBars} bar).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MixTextSecondary
                            )
                        }
                        TransitionParamTab.FILTER -> {
                            Text(
                                text = "Kedalaman Sweep Filter (${(studioState.customFilterIntensity * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MixTextSecondary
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
                                color = MixTextSecondary
                            )
                            Slider(
                                value = studioState.customEffectMix,
                                onValueChange = onCustomEffectMix,
                                valueRange = 0.15f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MixSaveDirtyBg,
                                    activeTrackColor = MixSaveDirtyBg
                                )
                            )
                        }
                        TransitionParamTab.LOOPING -> Unit
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp)
            ) {
                when (tab) {
                    TransitionParamTab.VOLUME -> {
                        VolumeTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.volumeStyle == item,
                                onClick = { onSelectVolume(item) }
                            )
                        }
                    }
                    TransitionParamTab.EQ, TransitionParamTab.BASS -> {
                        Text(
                            text = "EQ Transition",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = EqAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                        EqTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.eqStyle == item,
                                onClick = { onSelectEq(item) }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = MixDivider)
                        Text(
                            text = "Bass Swap",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = EqAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                        BassSwapStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.bassStyle == item,
                                onClick = { onSelectBass(item) }
                            )
                        }
                    }
                    TransitionParamTab.FILTER -> {
                        FilterTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.filterStyle == item,
                                onClick = { onSelectFilter(item) }
                            )
                        }
                    }
                    TransitionParamTab.EFFECTS -> {
                        EffectTransitionStyle.entries.forEach { item ->
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.effectStyle == item,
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
    enabled: Boolean = true,
    disabledReason: String? = null,
    onClick: () -> Unit
) {
    val rowBg by animateColorAsState(
        targetValue = if (selected && enabled) MixSaveDirtyBg.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(160),
        label = "paramRowBg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (enabled) MixTextPrimary else MixTextSecondary.copy(alpha = 0.42f),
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
                    tint = MixTextSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = disabledReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MixTextSecondary.copy(alpha = 0.55f),
                    maxLines = 1
                )
            }
        } else if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Aktif",
                tint = MixSaveDirtyBg,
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
            color = MixSaveDirtyBg,
            start = Offset(playX, 0f),
            end = Offset(playX, size.height),
            strokeWidth = 2.6.dp.toPx()
        )
    }
}
