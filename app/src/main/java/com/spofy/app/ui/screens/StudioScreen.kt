package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spofy.app.audio.studio.EffectTransitionStyle
import com.spofy.app.audio.studio.EqTransitionStyle
import com.spofy.app.audio.studio.FilterBandMode
import com.spofy.app.audio.studio.FilterTransitionStyle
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
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.tactileClickable
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private val VolumeBlue = Color(0xFF42A8E8)
private val EqAmber = Color(0xFFE9BA2B)
private val FilterViolet = Color(0xFFD57AE8)
private val EffectWhite = Color(0xFFECECEE)
private val LoopGold = Color(0xFFE3A220)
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
    onSelectEqStyle: (EqTransitionStyle) -> Unit,
    onSelectFilterStyle: (FilterTransitionStyle) -> Unit,
    onSelectEffectStyle: (EffectTransitionStyle) -> Unit,
    onSelectLoopingStyle: (LoopingTransitionStyle) -> Unit,
    onToggleBeatmatching: (Boolean) -> Unit,
    onCustomVolumeMidpoint: (Float) -> Unit,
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
    onExportMix: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    val scope = rememberCoroutineScope()

    var focusedParamTab by remember { mutableStateOf<TransitionParamTab?>(null) }
    var showBarLengthSheet by remember { mutableStateOf(false) }
    var showOverflowDeckSheet by remember { mutableStateOf(false) }
    var pickerForDeckA by remember { mutableStateOf<Boolean?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var exportTitle by remember { mutableStateOf("") }

    BackHandler(enabled = showSaveDialog) {
        showSaveDialog = false
    }
    BackHandler(enabled = !showSaveDialog && showBarLengthSheet) {
        showBarLengthSheet = false
    }
    BackHandler(enabled = !showSaveDialog && !showBarLengthSheet && showOverflowDeckSheet) {
        showOverflowDeckSheet = false
    }
    BackHandler(enabled = !showSaveDialog && !showBarLengthSheet && !showOverflowDeckSheet && pickerForDeckA != null) {
        pickerForDeckA = null
    }
    BackHandler(
        enabled = !showSaveDialog &&
            !showBarLengthSheet &&
            !showOverflowDeckSheet &&
            pickerForDeckA == null &&
            focusedParamTab != null
    ) {
        focusedParamTab = null
    }

    val pagerState = rememberPagerState(
        initialPage = focusedParamTab?.ordinal ?: 0,
        pageCount = { TransitionParamTab.entries.size }
    )

    LaunchedEffect(focusedParamTab) {
        val target = focusedParamTab ?: return@LaunchedEffect
        if (pagerState.currentPage != target.ordinal) {
            if (reduceMotion) pagerState.scrollToPage(target.ordinal)
            else pagerState.animateScrollToPage(target.ordinal)
        }
    }

    LaunchedEffect(pagerState.currentPage, focusedParamTab != null) {
        if (focusedParamTab != null) {
            val active = TransitionParamTab.entries.getOrNull(pagerState.currentPage)
            if (active != null && active != focusedParamTab) {
                focusedParamTab = active
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 2.dp,
                bottom = bottomReserve
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Chrome Bar matching Spotify Mix: [X / Reset] | [↺ | ↻] | [⋮] [Save]
            item(key = "spotify-mix-topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (focusedParamTab != null) {
                        Surface(
                            color = colors.surfaceMuted,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(40.dp)
                                .tactileClickable(reduceMotion = reduceMotion) { focusedParamTab = null }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali ke Preset",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Kembali",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onResetTransition,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Reset transisi",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    // Floating Liquid Glass Undo/Redo Pill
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
                            targetValue = if (canSave) Color(0xFF1ED760) else Color(0xFF164A2B),
                            animationSpec = tween(220),
                            label = "savePillColor"
                        )
                        Surface(
                            color = saveBg,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(40.dp)
                                .tactileClickable(reduceMotion = reduceMotion, enabled = canSave) {
                                    showSaveDialog = true
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            ) {
                                Text(
                                    text = "Save",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (canSave) Color.Black else Color.White.copy(alpha = 0.65f)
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

            // Spotify Dual-Waveform RGB + Curves Beatgrid Window (geser wave atas/bawah untuk atur posisi mix)
            item(key = "rgb-waveform-editor") {
                SpotifyDualWaveformWindow(
                    studioState = studioState,
                    focusedTab = focusedParamTab,
                    reduceMotion = reduceMotion,
                    onTogglePlay = onTogglePlay,
                    onOpenBarsSheet = { showBarLengthSheet = true },
                    onScrubPlayhead = onScrubPlayhead,
                    onSlipDeckOffset = onSlipDeckOffset,
                    onResetOffsets = onResetOffsets
                )
            }

            if (focusedParamTab == null) {
                item(key = "presets-label") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                        Text(
                            text = "Presets",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )
                    }
                }

                // 12 Spotify Presets Horizontal Strip
                item(key = "presets-carousel") {
                    val presets = TransitionPreset.entries
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(presets.size, key = { presets[it].name }) { idx ->
                            val preset = presets[idx]
                            val isSelected = studioState.preset == preset
                            val cardBg by animateColorAsState(
                                targetValue = if (isSelected) Color.White else Color(0xFF212226),
                                animationSpec = tween(220),
                                label = "presetCardBg"
                            )
                            val cardTextColor by animateColorAsState(
                                targetValue = if (isSelected) Color.Black else Color.White,
                                animationSpec = tween(220),
                                label = "presetCardFg"
                            )
                            Surface(
                                color = cardBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .tactileClickable(reduceMotion = reduceMotion) { onSelectPreset(preset) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (preset == TransitionPreset.AUTO) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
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

                // Stacked 5 Color-Coded Rows matching WA0038..WA0057
                item(key = "param-rows-stack") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TransitionParameterRow(
                            title = "Volume",
                            valueLabel = studioState.volumeStyle.label,
                            barColor = VolumeBlue,
                            reduceMotion = reduceMotion,
                            onClick = { focusedParamTab = TransitionParamTab.VOLUME }
                        )
                        TransitionParameterRow(
                            title = "EQ",
                            valueLabel = studioState.eqStyle.label,
                            barColor = EqAmber,
                            reduceMotion = reduceMotion,
                            onClick = { focusedParamTab = TransitionParamTab.EQ }
                        )
                        TransitionParameterRow(
                            title = "Filter",
                            valueLabel = studioState.filterStyle.label,
                            barColor = FilterViolet,
                            reduceMotion = reduceMotion,
                            onClick = { focusedParamTab = TransitionParamTab.FILTER }
                        )
                        TransitionParameterRow(
                            title = "Effects",
                            valueLabel = studioState.effectStyle.label,
                            barColor = EffectWhite,
                            reduceMotion = reduceMotion,
                            onClick = { focusedParamTab = TransitionParamTab.EFFECTS }
                        )
                        TransitionParameterRow(
                            title = "Looping",
                            valueLabel = studioState.loopingStyle.label,
                            barColor = LoopGold,
                            reduceMotion = reduceMotion,
                            onClick = { focusedParamTab = TransitionParamTab.LOOPING }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Beatmatching",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Switch(
                                checked = studioState.beatmatchingEnabled,
                                onCheckedChange = onToggleBeatmatching,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = Color(0xFF1ED760),
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surfaceMuted
                                )
                            )
                        }
                    }
                }
            }
        }

        // Swipeable 5-Page Parameter Card Carousel overlapping lower portion (WA0008..WA0060)
        AnimatedVisibility(
            visible = focusedParamTab != null,
            enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(
                targetOffsetY = { it / 2 },
                animationSpec = tween(180)
            ) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = bottomReserve + 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIdx ->
                    val tab = TransitionParamTab.entries[pageIdx]
                    ParameterOptionCarouselCard(
                        tab = tab,
                        studioState = studioState,
                        reduceMotion = reduceMotion,
                        onSelectVolume = onSelectVolumeStyle,
                        onSelectEq = onSelectEqStyle,
                        onSelectFilter = onSelectFilterStyle,
                        onSelectEffect = onSelectEffectStyle,
                        onSelectLooping = onSelectLoopingStyle,
                        onCustomVolumeMidpoint = onCustomVolumeMidpoint,
                        onCustomEqSwapPos = onCustomEqSwapPos,
                        onCustomFilterIntensity = onCustomFilterIntensity,
                        onCustomEffectMix = onCustomEffectMix,
                        onClose = { focusedParamTab = null }
                    )
                }

                // 5 Page Indicator Dots (WA0008..WA0060)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    TransitionParamTab.entries.forEachIndexed { idx, tab ->
                        val active = pagerState.currentPage == idx
                        val dotSize by animateDpAsState(
                            targetValue = if (active) 9.dp else 6.dp,
                            animationSpec = spring(dampingRatio = 0.72f),
                            label = "pagerDot"
                        )
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else colors.textSecondary.copy(alpha = 0.45f)
                                )
                                .clickable {
                                    focusedParamTab = tab
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                }
                        )
                    }
                }
            }
        }
    }

    // "8 bars v" Length Selector Sheet matching WA0035
    if (showBarLengthSheet) {
        val barSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBarLengthSheet = false },
            sheetState = barSheetState,
            containerColor = Color(0xFF1A1A1D),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(2, 4, 8, 16).forEach { barCount ->
                        val selected = studioState.transitionBars == barCount
                        Surface(
                            color = if (selected) Color.White else Color(0xFF2B2B2E),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .tactileClickable(reduceMotion = reduceMotion) {
                                    onSelectBars(barCount)
                                    showBarLengthSheet = false
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$barCount bars",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.Black else Color.White
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Choose how long your tracks should transition for.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFB3B3B8),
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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Edit transition options",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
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
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = colors.surface,
            title = { Text("Export Transition Mix (.WAV)", color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Simpan transisi ${studioState.transitionBars} bar (${studioState.preset.label}) ke folder Music/Spofy/.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedTextField(
                        value = exportTitle,
                        onValueChange = { exportTitle = it },
                        singleLine = true,
                        label = { Text("Nama file mix (tanpa .wav)") },
                        placeholder = { Text("Spofy_Transition_01") },
                        isError = mixRenderError != null,
                        supportingText = mixRenderError?.let { err -> { Text(err) } }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onExportMix(exportTitle)
                        if (exportTitle.isNotBlank()) {
                            showSaveDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Render WAV")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    pickerForDeckA?.let { isDeckA ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val distinctTracks = remember(availableTracks) { availableTracks.distinctBy { it.id } }
        ModalBottomSheet(
            onDismissRequest = { pickerForDeckA = null },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isDeckA) "Pilih Outgoing Track (Deck A)" else "Pilih Incoming Track (Deck B)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )
                if (distinctTracks.isEmpty()) {
                    EmptyStateCard(
                        title = "Belum ada track tersedia",
                        message = "Muat chart di Home, cari di Cari, atau pindai folder lokal dahulu."
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(360.dp)) {
                        items(distinctTracks, key = { it.id }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactileClickable(reduceMotion) {
                                        onLoadDeck(isDeckA, track)
                                        pickerForDeckA = null
                                    }
                                    .padding(vertical = 10.dp),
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
                                        AsyncImage(
                                            model = track.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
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
                                    Text(
                                        text = "${track.artist} · ${track.codec}",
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
                    AsyncImage(
                        model = track?.artworkUri,
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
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
                    if (track != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(keyBg)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = keyLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.Black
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
private fun SpotifyDualWaveformWindow(
    studioState: StudioUiState,
    focusedTab: TransitionParamTab?,
    reduceMotion: Boolean,
    onTogglePlay: () -> Unit,
    onOpenBarsSheet: () -> Unit,
    onScrubPlayhead: (Float) -> Unit,
    onSlipDeckOffset: (Boolean, Long) -> Unit,
    onResetOffsets: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val fallbackWave = remember {
        List(72) { idx ->
            val l = (0.35f + 0.35f * sin(idx * 0.45f)).coerceIn(0.15f, 0.9f)
            val m = (0.28f + 0.28f * sin(idx * 0.82f + 1.1f)).coerceIn(0.12f, 0.8f)
            val h = (0.32f + 0.40f * sin(idx * 1.15f + 2.0f)).coerceIn(0.15f, 0.95f)
            RgbWaveformBin(l, m, h)
        }
    }
    val waveA = studioState.deckAWaveform.ifEmpty { fallbackWave }
    val waveB = studioState.deckBWaveform.ifEmpty { waveA.reversed() }

    val hasSlip = studioState.deckAOffsetMs != 0L || studioState.deckBOffsetMs != 0L
    val canvasHeight = if (focusedTab != null) 216.dp else if (hasSlip) 292.dp else 274.dp
    val boxHeight = if (focusedTab != null) 202.dp else 244.dp
    var dragDeckIsA by remember { mutableStateOf<Boolean?>(null) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(canvasHeight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(boxHeight)
                .align(Alignment.TopCenter)
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val winStart = size.width * 0.15f
                        val winEnd = size.width * 0.85f
                        val span = (winEnd - winStart).coerceAtLeast(1f)
                        onScrubPlayhead(((offset.x - winStart) / span).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            // Upper half slides Deck A waveform cue; lower half slides Deck B waveform cue
                            dragDeckIsA = startOffset.y < (size.height / 2f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val isDeckA = dragDeckIsA ?: true
                            val deltaMs = -(dragAmount * 22f).toLong()
                            if (deltaMs != 0L) {
                                onSlipDeckOffset(isDeckA, deltaMs)
                            }
                        },
                        onDragEnd = { dragDeckIsA = null },
                        onDragCancel = { dragDeckIsA = null }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val winLeft = w * 0.15f
                val winRight = w * 0.85f
                val winWidth = winRight - winLeft

                // Center Frosted Glass Overlap Container
                drawRoundRect(
                    color = Color(0xFF202124).copy(alpha = 0.88f),
                    topLeft = Offset(winLeft, 0f),
                    size = Size(winWidth, h),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(winLeft, 0f),
                    size = Size(winWidth, h),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Dense Vertical Beatgrid Lines inside window
                val gridCount = (studioState.transitionBars * 4).coerceIn(8, 32)
                for (g in 1 until gridCount) {
                    val gx = winLeft + (winWidth * g / gridCount.toFloat())
                    val isBarBoundary = (g % 4 == 0)
                    drawLine(
                        color = Color.White.copy(alpha = if (isBarBoundary) 0.18f else 0.07f),
                        start = Offset(gx, 8.dp.toPx()),
                        end = Offset(gx, h - 8.dp.toPx()),
                        strokeWidth = if (isBarBoundary) 1.1.dp.toPx() else 0.7.dp.toPx()
                    )
                }

                // Draw Multi-Band RGB Stacked Waveforms (Deck A top, Deck B bottom)
                val topCenterY = h * 0.25f
                val botCenterY = h * 0.75f
                val maxBarHalfH = h * 0.175f

                fun drawRgbWave(samples: List<RgbWaveformBin>, centerY: Float, isDeckA: Boolean) {
                    val total = samples.size
                    val stepW = w / total.toFloat()
                    val barW = (stepW * 0.74f).coerceAtLeast(2f)
                    val offsetMs = if (isDeckA) studioState.deckAOffsetMs else studioState.deckBOffsetMs
                    val shiftPx = -(offsetMs / 1000f) * (stepW * 4.5f)
                    for (i in 0 until total) {
                        val x = i * stepW + shiftPx
                        if (x + barW < 0f || x > w) continue
                        val inWin = x in winLeft..winRight
                        val tailAlpha = when {
                            inWin -> 1f
                            isDeckA && x > winRight -> 0.18f
                            !isDeckA && x < winLeft -> 0.18f
                            else -> 0.52f
                        }
                        val bin = samples[i]
                        val highAmp = maxOf(bin.high, bin.low * 0.9f).coerceIn(0.08f, 1f) * maxBarHalfH
                        val lowAmp = bin.low.coerceIn(0.08f, 1f) * maxBarHalfH * 0.84f
                        val midAmp = bin.mid.coerceIn(0.05f, 1f) * maxBarHalfH * 0.36f

                        // Outer Cobalt Blue Highs
                        drawRect(
                            color = WaveHighBlue.copy(alpha = tailAlpha),
                            topLeft = Offset(x, centerY - highAmp),
                            size = Size(barW, highAmp * 2f)
                        )
                        // Mid Amber/Orange Bass Body
                        drawRect(
                            color = WaveLowOrange.copy(alpha = tailAlpha),
                            topLeft = Offset(x, centerY - lowAmp),
                            size = Size(barW, lowAmp * 2f)
                        )
                        // Core Cream Spine
                        drawRect(
                            color = WaveMidCream.copy(alpha = tailAlpha),
                            topLeft = Offset(x, centerY - midAmp),
                            size = Size(barW, midAmp * 2f)
                        )
                    }
                }

                drawRgbWave(waveA, topCenterY, isDeckA = true)
                drawRgbWave(waveB, botCenterY, isDeckA = false)

                // Looping Beat Block Overlay on Deck A (matching WA0013/WA0023/WA0033/WA0048)
                val showLoopOverlay = studioState.loopingStyle != LoopingTransitionStyle.NONE &&
                    (focusedTab == null || focusedTab == TransitionParamTab.LOOPING)
                if (showLoopOverlay) {
                    val beatsTotal = (studioState.transitionBars * 4).coerceAtLeast(4)
                    val slices = (beatsTotal / studioState.loopingStyle.beats.coerceAtLeast(1)).coerceIn(2, 16)
                    val sliceW = winWidth / slices.toFloat()
                    val pad = 2.dp.toPx()
                    val blockTop = 10.dp.toPx()
                    val blockHeight = h * 0.38f
                    for (s in 0 until slices) {
                        val sx = winLeft + s * sliceW + pad * 0.5f
                        val sw = (sliceW - pad).coerceAtLeast(4f)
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

                // Shared Curve Plotting Region
                val padY = 14.dp.toPx()
                val topMinY = padY
                val topMaxY = h * 0.44f
                val botMinY = h * 0.56f
                val botMaxY = h - padY
                val steps = 48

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

                val showVolume = (focusedTab == null || focusedTab == TransitionParamTab.VOLUME)
                val showEq = (focusedTab == null || focusedTab == TransitionParamTab.EQ) && studioState.eqStyle != EqTransitionStyle.NONE
                val showFilter = (focusedTab == null || focusedTab == TransitionParamTab.FILTER) && studioState.filterStyle != FilterTransitionStyle.NONE
                val showEffects = (focusedTab == null || focusedTab == TransitionParamTab.EFFECTS) && studioState.effectStyle != EffectTransitionStyle.NONE

                // EQ Yellow Curve (plus secondary band ribbons for 3-band fade like WA0040/WA0042)
                if (showEq) {
                    val eqW = if (focusedTab == TransitionParamTab.EQ) 2.8f else 2.2f
                    if (studioState.eqStyle == EqTransitionStyle.THREE_BAND_FADE) {
                        drawSampledCurve(
                            color = EqAmber.copy(alpha = 0.45f),
                            strokeWidthDp = 1.4f,
                            yMapperA = { f ->
                                val e = TransitionCurveMath.evalEq(studioState.eqStyle, f, studioState.transitionBars, studioState.customEqSwapPos)
                                topMaxY - (topMaxY - topMinY) * (0.25f + e.midHighOutA * 0.35f)
                            },
                            yMapperB = { f ->
                                val e = TransitionCurveMath.evalEq(studioState.eqStyle, f, studioState.transitionBars, studioState.customEqSwapPos)
                                botMaxY - (botMaxY - botMinY) * (0.25f + e.midHighInB * 0.35f)
                            }
                        )
                    }
                    drawSampledCurve(
                        color = EqAmber,
                        strokeWidthDp = eqW,
                        yMapperA = { f ->
                            val e = TransitionCurveMath.evalEq(studioState.eqStyle, f, studioState.transitionBars, studioState.customEqSwapPos)
                            topMaxY - (topMaxY - topMinY) * (0.12f + e.curveA * 0.42f)
                        },
                        yMapperB = { f ->
                            val e = TransitionCurveMath.evalEq(studioState.eqStyle, f, studioState.transitionBars, studioState.customEqSwapPos)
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

                // Effects Off-White Curve
                if (showEffects) {
                    val fxW = if (focusedTab == TransitionParamTab.EFFECTS) 2.8f else 2.2f
                    val pathFx = Path()
                    for (step in 0..steps) {
                        val frac = step / steps.toFloat()
                        val x = winLeft + winWidth * frac
                        val lvl = TransitionCurveMath.evalEffectCurveLevel(studioState.effectStyle, frac)
                        val y = topMaxY - (topMaxY - topMinY) * (0.14f + lvl * 0.45f)
                        if (step == 0) pathFx.moveTo(x, y) else pathFx.lineTo(x, y)
                    }
                    drawPath(
                        path = pathFx,
                        color = EffectWhite,
                        style = Stroke(width = fxW.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Volume Blue Curve (always crisp primary)
                if (showVolume) {
                    val volW = if (focusedTab == TransitionParamTab.VOLUME) 2.8f else 2.2f
                    drawSampledCurve(
                        color = VolumeBlue,
                        strokeWidthDp = volW,
                        yMapperA = { f ->
                            val (gA, _) = TransitionCurveMath.evalVolumeGains(
                                studioState.volumeStyle,
                                f,
                                studioState.transitionBars,
                                studioState.customVolumeMidpoint
                            )
                            topMaxY - (topMaxY - topMinY) * gA
                        },
                        yMapperB = { f ->
                            val (_, gB) = TransitionCurveMath.evalVolumeGains(
                                studioState.volumeStyle,
                                f,
                                studioState.transitionBars,
                                studioState.customVolumeMidpoint
                            )
                            botMaxY - (botMaxY - botMinY) * gB
                        }
                    )
                }

                // Vertical Emerald Playhead spanning left edge or active fraction
                val playX = winLeft + winWidth * studioState.playheadFraction.coerceIn(0f, 1f)
                drawLine(
                    color = Color(0xFF1ED760),
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 2.6.dp.toPx()
                )
            }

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
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Bottom-Center "8 bars v" pill + slip alignment readout in Overview mode
        if (focusedTab == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .liquidGlassContainer(colors = colors, shape = CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenBarsSheet)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${studioState.transitionBars} bars",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Ubah panjang bar transisi",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (hasSlip) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .liquidGlassContainer(colors = colors, shape = CircleShape)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onResetOffsets)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "A %+.1fs · B %+.1fs ✕".format(
                                studioState.deckAOffsetMs / 1000f,
                                studioState.deckBOffsetMs / 1000f
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1ED760)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitionParameterRow(
    title: String,
    valueLabel: String,
    barColor: Color,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 4.dp),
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
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 12.dp)
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Ubah $title",
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ParameterOptionCarouselCard(
    tab: TransitionParamTab,
    studioState: StudioUiState,
    reduceMotion: Boolean,
    onSelectVolume: (VolumeTransitionStyle) -> Unit,
    onSelectEq: (EqTransitionStyle) -> Unit,
    onSelectFilter: (FilterTransitionStyle) -> Unit,
    onSelectEffect: (EffectTransitionStyle) -> Unit,
    onSelectLooping: (LoopingTransitionStyle) -> Unit,
    onCustomVolumeMidpoint: (Float) -> Unit,
    onCustomEqSwapPos: (Float) -> Unit,
    onCustomFilterIntensity: (Float) -> Unit,
    onCustomEffectMix: (Float) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    var showCustomise by remember { mutableStateOf(false) }

    val accentColor = when (tab) {
        TransitionParamTab.VOLUME -> VolumeBlue
        TransitionParamTab.EQ -> EqAmber
        TransitionParamTab.FILTER -> FilterViolet
        TransitionParamTab.EFFECTS -> EffectWhite
        TransitionParamTab.LOOPING -> LoopGold
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top handle bar (tap to collapse back to Presets/Overview)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClose)
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.45f))
                )
            }

            // Card Header: | Title (• Beta) ........ Customise
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(20.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    if (tab.isBeta) {
                        Text(
                            text = "•",
                            color = colors.textSecondary
                        )
                        Surface(
                            color = Color(0xFF3E3F42),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = "Beta",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (tab.hasCustomise) {
                        Text(
                            text = if (showCustomise) "Presets" else "Customise",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1ED760),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { showCustomise = !showCustomise }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Tutup parameter",
                            tint = colors.textPrimary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            AnimatedVisibility(
                visible = showCustomise && tab.hasCustomise,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        }
                        TransitionParamTab.EQ -> {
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
                                    thumbColor = Color(0xFF1ED760),
                                    activeTrackColor = Color(0xFF1ED760)
                                )
                            )
                        }
                        TransitionParamTab.LOOPING -> Unit
                    }
                }
            }

            // Scrollable Option Items List matching all 5 screenshots
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                when (tab) {
                    TransitionParamTab.VOLUME -> {
                        val opts = VolumeTransitionStyle.entries
                        items(opts.size, key = { opts[it].name }) { idx ->
                            val item = opts[idx]
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.volumeStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectVolume(item) }
                            )
                        }
                    }
                    TransitionParamTab.EQ -> {
                        val opts = EqTransitionStyle.entries
                        items(opts.size, key = { opts[it].name }) { idx ->
                            val item = opts[idx]
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.eqStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectEq(item) }
                            )
                        }
                    }
                    TransitionParamTab.FILTER -> {
                        val opts = FilterTransitionStyle.entries
                        items(opts.size, key = { opts[it].name }) { idx ->
                            val item = opts[idx]
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.filterStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectFilter(item) }
                            )
                        }
                    }
                    TransitionParamTab.EFFECTS -> {
                        val opts = EffectTransitionStyle.entries
                        items(opts.size, key = { opts[it].name }) { idx ->
                            val item = opts[idx]
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.effectStyle == item,
                                reduceMotion = reduceMotion,
                                onClick = { onSelectEffect(item) }
                            )
                        }
                    }
                    TransitionParamTab.LOOPING -> {
                        val opts = LoopingTransitionStyle.entries
                        items(opts.size, key = { opts[it].name }) { idx ->
                            val item = opts[idx]
                            ParameterCheckRow(
                                label = item.label,
                                selected = studioState.loopingStyle == item,
                                reduceMotion = reduceMotion,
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
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Aktif",
                tint = Color(0xFF1ED760),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
