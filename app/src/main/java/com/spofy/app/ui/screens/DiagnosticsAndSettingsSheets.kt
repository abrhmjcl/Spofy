package com.spofy.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spofy.app.audio.service.OutputRouteInfo
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.ui.SignalPathUiState
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.formatBytesHuman
import com.spofy.app.ui.components.tactileClickable
import kotlin.math.roundToInt

private val EQ_PRESETS = listOf(
    "Flat" to listOf(0, 0, 0, 0, 0),
    "Bass Boost" to listOf(60, 40, 0, -10, 0),
    "Vokal" to listOf(-20, 10, 45, 35, 0),
    "Rock" to listOf(45, 20, -15, 25, 45),
    "Pop" to listOf(-10, 20, 40, 25, -10),
    "Akustik" to listOf(30, 15, 10, 25, 20)
)

@Composable
fun DiagnosticsAndEqSheetContent(
    prefs: UserPreferences,
    signalPath: SignalPathUiState,
    outputRoute: OutputRouteInfo,
    bluetoothOffsetMs: Int,
    onBandChange: (Int, Int) -> Unit,
    onApplyPreset: (List<Int>) -> Unit = { bands ->
        bands.forEachIndexed { idx, value -> onBandChange(idx, value) }
    },
    onResetEq: () -> Unit,
    onLoudnessToggle: (Boolean) -> Unit,
    onBypassToggle: (Boolean) -> Unit,
    onVocalReductionChange: (Int) -> Unit,
    onBluetoothOffsetChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val bandLabels = remember { listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz") }
    val currentBands = remember(prefs.eqBandsTenthsDb) {
        List(5) { idx -> prefs.eqBandsTenthsDb.getOrElse(idx) { 0 }.coerceIn(-120, 120) }
    }
    val eqEnabled = !prefs.dspBypass
    val isHeadset = outputRoute.displayName.contains("bluetooth", ignoreCase = true) ||
        outputRoute.displayName.contains("head", ignoreCase = true) ||
        outputRoute.displayName.contains("ear", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: clean title + Indonesian action
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Equalizer",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isHeadset) Icons.Rounded.Headphones else Icons.Rounded.Speaker,
                        contentDescription = null,
                        tint = if (eqEnabled) colors.accentPrimary else colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = outputRoute.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Selesai",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentPrimary
                )
            }
        }

        // Preset strip with smooth gliding pill animation + auto-scroll
        val eqPresetScroll = rememberScrollState()
        val reduceMotionEq = LocalReduceMotion.current
        val selectedPresetIdx = remember(currentBands, eqEnabled) {
            if (!eqEnabled) -1 else EQ_PRESETS.indexOfFirst { it.second == currentBands }
        }
        val presetLabels = remember { EQ_PRESETS.map { it.first } }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(eqPresetScroll)
        ) {
            LiquidGlidingPillRow(
                labels = presetLabels,
                selectedIndex = selectedPresetIdx,
                reduceMotion = reduceMotionEq,
                enabled = eqEnabled,
                autoScrollState = eqPresetScroll,
                pillHeight = 36.dp,
                horizontalSpacing = 8.dp,
                onSelect = { idx ->
                    onApplyPreset(EQ_PRESETS[idx].second)
                }
            )
        }

        // Spotify-inspired 5-band vertical EQ curve & interactive faders
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (eqEnabled) 1f else 0.42f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kurva 5-Band",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = eqEnabled && currentBands.any { it != 0 }, onClick = onResetEq)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (eqEnabled && currentBands.any { it != 0 }) colors.accentPrimary else colors.textSecondary
                    )
                }
            }

            VerticalEqFaderPanel(
                bandsTenthsDb = currentBands,
                labels = bandLabels,
                enabled = eqEnabled,
                accentColor = colors.accentPrimary,
                trackColor = colors.divider,
                labelColor = colors.textSecondary,
                valueColor = colors.textPrimary,
                onBandChange = onBandChange
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        // Clean flat audio controls (no slop cards, no technical jargon)
        val switchColors = SwitchDefaults.colors(
            checkedThumbColor = colors.onAccent,
            checkedTrackColor = colors.accentPrimary,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.surfaceMuted,
            uncheckedBorderColor = Color.Transparent
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Normalisasi Volume",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                Text(
                    text = "Menyeimbangkan keras lembut antar lagu",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = prefs.loudnessNormEnabled,
                enabled = eqEnabled,
                onCheckedChange = onLoudnessToggle,
                colors = switchColors
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Lewati Equalizer",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                Text(
                    text = "Putar suara asli tanpa pengaturan EQ",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = prefs.dspBypass,
                onCheckedChange = onBypassToggle,
                colors = switchColors
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        SleekAudioSliderRow(
            title = "Kurangi Vokal",
            subtitle = null,
            valueText = "${prefs.vocalReductionLevel}%",
            value = prefs.vocalReductionLevel.toFloat(),
            valueRange = 0f..100f,
            enabled = eqEnabled,
            accentColor = colors.accentPrimary,
            inactiveColor = colors.surfaceMuted,
            onValueChange = { onVocalReductionChange(it.roundToInt()) }
        )

        SleekAudioSliderRow(
            title = "Sinkronisasi Delay Audio",
            subtitle = outputRoute.displayName,
            valueText = "$bluetoothOffsetMs ms",
            value = bluetoothOffsetMs.toFloat(),
            valueRange = 0f..600f,
            enabled = true,
            accentColor = colors.accentPrimary,
            inactiveColor = colors.surfaceMuted,
            onValueChange = { onBluetoothOffsetChange(it.roundToInt()) }
        )
    }
}

@Composable
private fun VerticalEqFaderPanel(
    bandsTenthsDb: List<Int>,
    labels: List<String>,
    enabled: Boolean,
    accentColor: Color,
    trackColor: Color,
    labelColor: Color,
    valueColor: Color,
    onBandChange: (Int, Int) -> Unit
) {
    val latestOnBandChange by rememberUpdatedState(onBandChange)
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val railColor = if (isDark) Color(0xFF333338) else colors.textSecondary.copy(alpha = 0.24f)
    val thumbOuterFill = if (isDark) Color.White else colors.surface
    val thumbBorderColor = if (isDark) accentColor.copy(alpha = 0.15f) else accentColor
    val panelHeight = 168.dp
    val thumbRadiusDp = 9.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(28.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("+12", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = labelColor)
                Text("0", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = labelColor)
                Text("-12", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = labelColor)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // Curve & zero reference line drawn cleanly behind the 5 interactive faders
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val vPad = 12.dp.toPx()
                    val usableH = (size.height - vPad * 2f).coerceAtLeast(1f)
                    val zeroY = vPad + usableH / 2f
                    val colW = size.width / 5f

                    drawLine(
                        color = trackColor,
                        start = Offset(0f, zeroY),
                        end = Offset(size.width, zeroY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val pts = bandsTenthsDb.mapIndexed { idx, tenths ->
                        val frac = ((tenths / 120f).coerceIn(-1f, 1f))
                        val cx = colW * idx + colW / 2f
                        val cy = zeroY - frac * (usableH / 2f)
                        Offset(cx, cy)
                    }

                    val curvePath = Path().apply {
                        if (pts.isNotEmpty()) {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 0 until pts.lastIndex) {
                                val p0 = pts[i]
                                val p1 = pts[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                        }
                    }

                    val fillPath = Path().apply {
                        if (pts.isNotEmpty()) {
                            addPath(curvePath)
                            lineTo(pts.last().x, zeroY)
                            lineTo(pts.first().x, zeroY)
                            close()
                        }
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.20f), accentColor.copy(alpha = 0.02f)),
                            startY = vPad,
                            endY = vPad + usableH
                        )
                    )
                    drawPath(
                        path = curvePath,
                        color = accentColor.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val railW = 3.dp.toPx()
                    val rRadius = CornerRadius(railW / 2f, railW / 2f)
                    val thumbR = thumbRadiusDp.toPx()

                    pts.forEach { pt ->
                        drawRoundRect(
                            color = railColor,
                            topLeft = Offset(pt.x - railW / 2f, vPad),
                            size = Size(railW, usableH),
                            cornerRadius = rRadius
                        )
                        val barTop = minOf(pt.y, zeroY)
                        val barH = kotlin.math.abs(pt.y - zeroY)
                        if (barH > 0.5f) {
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(pt.x - railW / 2f, barTop),
                                size = Size(railW, barH),
                                cornerRadius = rRadius
                            )
                        }
                        drawCircle(color = thumbOuterFill, radius = thumbR, center = pt)
                        drawCircle(
                            color = thumbBorderColor,
                            radius = thumbR,
                            center = pt,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(color = accentColor, radius = thumbR * 0.42f, center = pt)
                    }
                }

                // Touch-friendly 5-column hit overlays (each column >= 56dp wide)
                Row(modifier = Modifier.fillMaxSize()) {
                    bandsTenthsDb.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pointerInput(idx, enabled) {
                                    if (!enabled) return@pointerInput
                                    fun updateFromY(y: Float) {
                                        val vPad = 12.dp.toPx()
                                        val usableH = (size.height - vPad * 2f).coerceAtLeast(1f)
                                        val frac = (1f - ((y - vPad) / usableH)).coerceIn(0f, 1f)
                                        val tenths = (((frac * 2f) - 1f) * 120f).roundToInt()
                                            .coerceIn(-120, 120)
                                        val snapped = if (kotlin.math.abs(tenths) <= 4) 0 else tenths
                                        latestOnBandChange(idx, snapped)
                                    }
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val drag = verticalDrag(down.id) { change ->
                                            change.consume()
                                            updateFromY(change.position.y)
                                        }
                                        // Only snap on tap release if the pointer stayed essentially stationary (don't disturb sheet scroll/swipe)
                                        if (!drag && !down.isConsumed) {
                                            updateFromY(down.position.y)
                                        }
                                    }
                                }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp)
        ) {
            labels.forEachIndexed { idx, freq ->
                val tenths = bandsTenthsDb.getOrElse(idx) { 0 }
                val dbText = when {
                    tenths == 0 -> "0 dB"
                    tenths > 0 -> "+${String.format(java.util.Locale.ROOT, "%.1f", tenths / 10f)} dB"
                    else -> "${String.format(java.util.Locale.ROOT, "%.1f", tenths / 10f)} dB"
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = dbText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = if (tenths != 0) accentColor else valueColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = freq,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = labelColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SleekAudioSliderRow(
    title: String,
    subtitle: String?,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accentColor: Color,
    inactiveColor: Color,
    onValueChange: (Float) -> Unit
) {
    val colors = LocalSpofyColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor
            )
        }
        val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
        Slider(
            value = value,
            enabled = enabled,
            onValueChange = onValueChange,
            valueRange = valueRange,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary)
                )
            },
            track = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(inactiveColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
        )
    }
}

@Composable
fun SettingsSheetContent(
    prefs: UserPreferences,
    onDarkThemeToggle: (Boolean) -> Unit,
    onCacheQuotaSelect: (Long) -> Unit,
    onResetBluetoothOffsets: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val quotaOptions = listOf(
        512L * 1024L * 1024L,
        1024L * 1024L * 1024L,
        2L * 1024L * 1024L * 1024L,
        5L * 1024L * 1024L * 1024L,
        10L * 1024L * 1024L * 1024L
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pengaturan", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            TextButton(onClick = onClose, modifier = Modifier.height(48.dp)) {
                Text("Selesai", color = colors.accentPrimary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Mode Gelap", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Nonaktifkan untuk beralih ke tema terang", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Switch(checked = prefs.darkTheme, onCheckedChange = onDarkThemeToggle)
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        Text("Kuota Cache Offline (LRU)", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        val quotaLabels = remember(quotaOptions) { quotaOptions.map { formatBytesHuman(it) } }
        val activeQuotaIdx = quotaOptions.indexOf(prefs.cacheQuotaBytes).coerceAtLeast(0)
        val reduceMotion = LocalReduceMotion.current
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            LiquidGlidingPillRow(
                labels = quotaLabels,
                selectedIndex = activeQuotaIdx,
                reduceMotion = reduceMotion,
                onSelect = { idx -> onCacheQuotaSelect(quotaOptions[idx]) }
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        OutlinedButton(
            onClick = onResetBluetoothOffsets,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Reset Semua Kalibrasi Delay Bluetooth")
        }

        Text(
            text = "Spofy · Versi ${com.spofy.app.BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun TrackActionsSheetContent(
    track: TrackEntity,
    playlists: List<PlaylistEntity>,
    onPlayNow: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onPinOffline: () -> Unit,
    onLoadToDeckA: (() -> Unit)? = null,
    onLoadToDeckB: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onOpenSaveToPlaylist: (() -> Unit)? = null,
    isOfflineCached: Boolean = false,
    onRemoveOffline: (() -> Unit)? = null,
    removeFromPlaylistLabel: String? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    var showPlaylistPick by remember(track.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.divider,
            modifier = Modifier.padding(vertical = 6.dp)
        )

        if (!showPlaylistPick) {
            ActionSheetRow(Icons.Rounded.PlayArrow, "Putar Sekarang") {
                onPlayNow()
                onClose()
            }
            ActionSheetRow(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (isFavorite) "Hapus dari Lagu yang Disukai" else "Tambahkan ke Lagu yang Disukai"
            ) {
                onToggleFavorite()
                onClose()
            }
            if (track.artist.isNotBlank() && track.artist != "Unknown Artist") {
                ActionSheetRow(Icons.Rounded.Person, "Lihat Artis · ${track.artist}") {
                    onOpenArtist()
                    onClose()
                }
            }
            ActionSheetRow(Icons.Rounded.AddToQueue, "Tambahkan ke Antrean") {
                onAddToQueue()
                onClose()
            }
            ActionSheetRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Tambahkan ke Playlist") {
                if (onOpenSaveToPlaylist != null) {
                    onOpenSaveToPlaylist()
                    onClose()
                } else {
                    showPlaylistPick = true
                }
            }
            if (!removeFromPlaylistLabel.isNullOrBlank() && onRemoveFromPlaylist != null) {
                ActionSheetRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = removeFromPlaylistLabel,
                    tint = colors.errorPrimary
                ) {
                    onRemoveFromPlaylist()
                    onClose()
                }
            }
            if (isOfflineCached && onRemoveOffline != null) {
                ActionSheetRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Hapus dari Offline",
                    tint = colors.errorPrimary
                ) {
                    onRemoveOffline()
                    onClose()
                }
            } else {
                ActionSheetRow(Icons.Rounded.DownloadForOffline, "Simpan Offline") {
                    onPinOffline()
                    onClose()
                }
            }
            if (onLoadToDeckA != null) {
                ActionSheetRow(Icons.Rounded.Equalizer, "Muat ke Studio Deck A") {
                    onLoadToDeckA()
                    onClose()
                }
            }
            if (onLoadToDeckB != null) {
                ActionSheetRow(Icons.Rounded.Equalizer, "Muat ke Studio Deck B") {
                    onLoadToDeckB()
                    onClose()
                }
            }
        } else {
            Text(
                text = "Pilih Playlist",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            if (playlists.isEmpty()) {
                Text(
                    text = "Belum ada playlist. Buat dulu di tab Library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddToPlaylist(pl.id)
                                    onClose()
                                }
                                .padding(vertical = 14.dp)
                        ) {
                            Text(pl.name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                }
            }
            TextButton(onClick = { showPlaylistPick = false }) {
                Text("Kembali")
            }
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint ?: colors.textPrimary.copy(alpha = 0.88f))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tint ?: colors.textPrimary)
    }
}
