package com.spofy.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spofy.app.audio.studio.EffectTransitionStyle
import com.spofy.app.audio.studio.EqTransitionStyle
import com.spofy.app.audio.studio.StudioUiState
import com.spofy.app.audio.studio.TransitionPreset
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.tactileClickable

private val VolumeBlue = Color(0xFF6CA6FF)
private val EqAmber = Color(0xFFE5A93C)
private val EffectViolet = Color(0xFFC982F5)
private val IncomingKeyPink = Color(0xFFF4B6C2)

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
    onCycleBars: () -> Unit,
    onCycleVolumeStyle: () -> Unit,
    onCycleEqStyle: () -> Unit,
    onCycleEffectStyle: () -> Unit,
    onScrubPlayhead: (Float) -> Unit,
    onResetTransition: () -> Unit,
    onTogglePlay: () -> Unit,
    onExportMix: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    var pickerForDeckA by remember { mutableStateOf<Boolean?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var exportTitle by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 2.dp,
            bottom = bottomReserve
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: Cancel/Reset | Edit transition + Beta pill | Save/Export WAV
        item(key = "edit-transition-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onResetTransition,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Edit transition",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Surface(
                        color = colors.accentPrimary,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = "Beta",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp)
                        )
                    }
                }

                TextButton(
                    onClick = { showSaveDialog = true },
                    enabled = studioState.deckATrack != null && studioState.deckBTrack != null,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = "Save",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (studioState.deckATrack != null && studioState.deckBTrack != null) {
                            colors.accentPrimary
                        } else {
                            colors.textSecondary
                        }
                    )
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

        // Top Outgoing Track Row (Deck A)
        item(key = "track-a-row") {
            TransitionTrackHeaderRow(
                label = "Outgoing · Deck A",
                track = studioState.deckATrack,
                bpmTenths = studioState.deckABpmTenths,
                keyLabel = studioState.deckAKeyLabel,
                keyBgColor = colors.accentPrimary,
                isLoading = studioState.deckALoading,
                reduceMotion = reduceMotion,
                onClick = { pickerForDeckA = true }
            )
        }

        // Center Dual-Waveform Beatgrid & Automation Envelope Canvas
        item(key = "dual-waveform-canvas") {
            DualWaveformTransitionEditor(
                studioState = studioState,
                reduceMotion = reduceMotion,
                onTogglePlay = onTogglePlay,
                onCycleBars = onCycleBars,
                onScrubPlayhead = onScrubPlayhead
            )
        }

        // Bottom Incoming Track Row (Deck B)
        item(key = "track-b-row") {
            TransitionTrackHeaderRow(
                label = "Incoming · Deck B",
                track = studioState.deckBTrack,
                bpmTenths = studioState.deckBBpmTenths,
                keyLabel = studioState.deckBKeyLabel,
                keyBgColor = IncomingKeyPink,
                isLoading = studioState.deckBLoading,
                reduceMotion = reduceMotion,
                onClick = { pickerForDeckA = false }
            )
        }

        // 3-Column Parameter Card (Volume | EQ | Effects)
        item(key = "transition-params-card") {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.75.dp, colors.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ParameterDropdownColumn(
                        title = "Volume",
                        value = studioState.volumeStyle.label,
                        titleColor = VolumeBlue,
                        reduceMotion = reduceMotion,
                        onClick = onCycleVolumeStyle,
                        modifier = Modifier.weight(1f)
                    )
                    ParameterDropdownColumn(
                        title = "EQ",
                        value = studioState.eqStyle.label,
                        titleColor = EqAmber,
                        reduceMotion = reduceMotion,
                        onClick = onCycleEqStyle,
                        modifier = Modifier.weight(1f)
                    )
                    ParameterDropdownColumn(
                        title = "Effects",
                        value = studioState.effectStyle.label,
                        titleColor = EffectViolet,
                        reduceMotion = reduceMotion,
                        onClick = onCycleEffectStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Bottom Transition Preset Strip (Auto, Fade, Rise, Blend, Cut)
        item(key = "preset-strip") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val presets = TransitionPreset.entries
                items(presets.size) { i ->
                    val preset = presets[i]
                    val selected = studioState.preset == preset
                    Surface(
                        color = if (selected) colors.textPrimary else colors.surfaceMuted,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(96.dp)
                            .height(46.dp)
                            .tactileClickable(reduceMotion) { onSelectPreset(preset) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (preset == TransitionPreset.AUTO) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (selected) colors.background else colors.textPrimary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 2.dp)
                                )
                            }
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) colors.background else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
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
                if (availableTracks.isEmpty()) {
                    EmptyStateCard(
                        title = "Belum ada track tersedia",
                        message = "Muat chart di Home, cari di Cari, atau pindai folder lokal dahulu."
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(360.dp)) {
                        items(availableTracks.distinctBy { it.id }, key = { it.id }) { track ->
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
private fun TransitionTrackHeaderRow(
    label: String,
    track: TrackEntity?,
    bpmTenths: Int?,
    keyLabel: String,
    keyBgColor: Color,
    isLoading: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = colors.accentPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                if (!track?.artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = track?.artworkUri,
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    isLoading -> "Menganalisis beat & PCM..."
                    track != null -> track.title
                    else -> label
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track?.artist ?: "Ketuk untuk memilih lagu",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (track != null) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = bpmTenths?.let { "${(it / 10f).toInt()} bpm" } ?: "-- bpm",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = keyBgColor,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = keyLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = formatDurationClock(track.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DualWaveformTransitionEditor(
    studioState: StudioUiState,
    reduceMotion: Boolean,
    onTogglePlay: () -> Unit,
    onCycleBars: () -> Unit,
    onScrubPlayhead: (Float) -> Unit
) {
    val colors = LocalSpofyColors.current
    val waveA = studioState.deckAWaveform.ifEmpty {
        listOf(
            0.35f, 0.55f, 0.80f, 0.62f, 0.45f, 0.90f, 0.72f, 0.48f, 0.65f, 0.88f,
            0.70f, 0.42f, 0.78f, 0.58f, 0.40f, 0.84f, 0.62f, 0.45f, 0.75f, 0.50f,
            0.66f, 0.85f, 0.52f, 0.38f, 0.76f, 0.92f, 0.68f, 0.48f, 0.70f, 0.55f,
            0.64f, 0.82f, 0.45f, 0.34f, 0.62f, 0.78f, 0.52f, 0.44f, 0.60f, 0.38f
        )
    }
    val waveB = studioState.deckBWaveform.ifEmpty {
        waveA.reversed()
    }
    val hasRealDecks = studioState.deckATrack != null || studioState.deckBTrack != null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(222.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(202.dp)
                .align(Alignment.TopCenter)
                .pointerInput(hasRealDecks) {
                    detectTapGestures { offset ->
                        val winStart = size.width * 0.16f
                        val winEnd = size.width * 0.84f
                        val frac = ((offset.x - winStart) / (winEnd - winStart)).coerceIn(0f, 1f)
                        onScrubPlayhead(frac)
                    }
                }
                .pointerInput(hasRealDecks) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val winStart = size.width * 0.16f
                        val winEnd = size.width * 0.84f
                        val frac = ((change.position.x - winStart) / (winEnd - winStart)).coerceIn(0f, 1f)
                        onScrubPlayhead(frac)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val winLeft = w * 0.16f
                val winRight = w * 0.84f
                val winWidth = winRight - winLeft

                // Highlighted Liquid Glass Overlap Window
                drawRoundRect(
                    color = colors.surfaceMuted.copy(alpha = 0.78f),
                    topLeft = Offset(winLeft, 0f),
                    size = Size(winWidth, h),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
                drawRoundRect(
                    color = colors.glassSpecularStart.copy(alpha = 0.35f),
                    topLeft = Offset(winLeft, 0f),
                    size = Size(winWidth, h),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Beatgrid vertical bar lines inside window
                val gridLines = studioState.transitionBars.coerceIn(2, 16).coerceAtMost(8)
                for (g in 1 until gridLines) {
                    val gx = winLeft + (winWidth * g / gridLines.toFloat())
                    drawLine(
                        color = colors.divider,
                        start = Offset(gx, 8.dp.toPx()),
                        end = Offset(gx, h - 8.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Draw Top Waveform (Track A) + Bottom Waveform (Track B)
                val topCenterY = h * 0.27f
                val botCenterY = h * 0.73f
                val maxBarHalfH = h * 0.18f

                fun drawWaveHalf(samples: List<Float>, centerY: Float, isDeckA: Boolean) {
                    val totalBars = samples.size
                    val barStep = w / totalBars.toFloat()
                    val barW = (barStep * 0.56f).coerceAtLeast(2f)
                    for (i in 0 until totalBars) {
                        val x = i * barStep + barStep * 0.22f
                        val inWindow = x in winLeft..winRight
                        val barColor = if (inWindow) {
                            if (hasRealDecks) Color(0xFFD5D5DA) else Color(0xFF8C8C96)
                        } else {
                            Color(0xFF424248)
                        }
                        val amp = samples[i].coerceIn(0.10f, 1f) * maxBarHalfH
                        val fadeScale = if (!inWindow) {
                            if (isDeckA && x > winRight) 0.25f else if (!isDeckA && x < winLeft) 0.25f else 0.75f
                        } else 1f
                        val drawH = (amp * fadeScale).coerceAtLeast(3f)
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, centerY - drawH),
                            size = Size(barW, drawH * 2f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                drawWaveHalf(waveA, topCenterY, isDeckA = true)
                drawWaveHalf(waveB, botCenterY, isDeckA = false)

                // Automation Envelopes (Volume Blue, EQ Amber, Effects Violet)
                val padY = 14.dp.toPx()
                val topBoxTop = padY
                val topBoxBot = h * 0.47f
                val botBoxTop = h * 0.53f
                val botBoxBot = h - padY

                // Blue Volume Curve
                val volPathA = Path().apply {
                    moveTo(winLeft, topBoxTop)
                    lineTo(winLeft + winWidth * 0.35f, topBoxTop)
                    lineTo(winRight, topBoxBot)
                }
                val volPathB = Path().apply {
                    moveTo(winLeft, botBoxBot)
                    lineTo(winLeft + winWidth * 0.65f, botBoxTop)
                    lineTo(winRight, botBoxTop)
                }
                drawPath(volPathA, VolumeBlue.copy(alpha = 0.75f), style = Stroke(1.6.dp.toPx()))
                drawPath(volPathB, VolumeBlue.copy(alpha = 0.75f), style = Stroke(1.6.dp.toPx()))

                // Amber EQ Center Bass Swap Stepped Curve
                if (studioState.eqStyle != EqTransitionStyle.FLAT) {
                    val midSwapX = winLeft + winWidth * 0.50f
                    val eqPathA = Path().apply {
                        moveTo(winLeft, topBoxTop + 6.dp.toPx())
                        lineTo(midSwapX, topBoxTop + 6.dp.toPx())
                        lineTo(midSwapX, topBoxBot - 6.dp.toPx())
                        lineTo(winRight, topBoxBot - 6.dp.toPx())
                    }
                    val eqPathB = Path().apply {
                        moveTo(winLeft, botBoxBot - 6.dp.toPx())
                        lineTo(midSwapX, botBoxBot - 6.dp.toPx())
                        lineTo(midSwapX, botBoxTop + 6.dp.toPx())
                        lineTo(winRight, botBoxTop + 6.dp.toPx())
                    }
                    drawPath(eqPathA, EqAmber.copy(alpha = 0.8f), style = Stroke(1.6.dp.toPx()))
                    drawPath(eqPathB, EqAmber.copy(alpha = 0.8f), style = Stroke(1.6.dp.toPx()))
                }

                // Violet Effects Sweep Curve
                if (studioState.effectStyle != EffectTransitionStyle.NONE) {
                    val fxPath = Path().apply {
                        moveTo(winLeft, botBoxBot - 12.dp.toPx())
                        lineTo(winLeft + winWidth * 0.55f, botBoxTop + 14.dp.toPx())
                        lineTo(winRight, botBoxTop + 4.dp.toPx())
                    }
                    drawPath(fxPath, EffectViolet.copy(alpha = 0.75f), style = Stroke(1.6.dp.toPx()))
                }

                // Vertical Emerald Playhead Line across both waveforms
                val playheadX = winLeft + winWidth * studioState.playheadFraction.coerceIn(0f, 1f)
                drawLine(
                    color = colors.accentPrimary,
                    start = Offset(playheadX, 4.dp.toPx()),
                    end = Offset(playheadX, h - 4.dp.toPx()),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // Center Floating Play/Stop Pill over Playhead
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .liquidGlassContainer(colors = colors, shape = CircleShape)
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (studioState.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (studioState.isPlaying) "Stop preview transisi" else "Putar preview transisi",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Bottom-center floating "4 bars v" selector badge
        Surface(
            color = Color(0xFF343438),
            shape = CircleShape,
            border = BorderStroke(0.75.dp, colors.glassSpecularStart.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .tactileClickable(reduceMotion = reduceMotion, onClick = onCycleBars)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${studioState.transitionBars} bars",
                    style = MaterialTheme.typography.labelLarge,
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
    }
}

@Composable
private fun ParameterDropdownColumn(
    title: String,
    value: String,
    titleColor: Color,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = titleColor
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
