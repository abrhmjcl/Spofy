package com.spofy.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

@Composable
fun DiagnosticsAndEqSheetContent(
    prefs: UserPreferences,
    signalPath: SignalPathUiState,
    outputRoute: OutputRouteInfo,
    bluetoothOffsetMs: Int,
    onBandChange: (Int, Int) -> Unit,
    onResetEq: () -> Unit,
    onLoudnessToggle: (Boolean) -> Unit,
    onBypassToggle: (Boolean) -> Unit,
    onVocalReductionChange: (Int) -> Unit,
    onBluetoothOffsetChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EQ, Signal Path & Sync",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentPrimary
                )
            }
        }

        Surface(
            color = colors.surfaceMuted,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Truthful Signal Path",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary
                )
                val sourceStr = if (signalPath.sourceSampleRateHz > 0) {
                    "${signalPath.sourceCodec} ${signalPath.sourceBitrateKbps} kbps (${signalPath.sourceSampleRateHz} Hz)"
                } else {
                    "Idle"
                }
                Text(
                    text = "1. Source: $sourceStr\n2. DSP: ${signalPath.dspStage}\n3. Output: ${signalPath.outputHardware}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("DSP Bypass", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Lewati EQ, ReplayGain & Vocal Reducer", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Switch(checked = prefs.dspBypass, onCheckedChange = onBypassToggle)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("ReplayGain (-14.0 LUFS)", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Clamped ke headroom -1.0 dBTP", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Switch(
                checked = prefs.loudnessNormEnabled,
                enabled = !prefs.dspBypass,
                onCheckedChange = onLoudnessToggle
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Delay Audio (${outputRoute.displayName})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$bluetoothOffsetMs ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentPrimary
                )
            }
            Slider(
                value = bluetoothOffsetMs.toFloat(),
                onValueChange = { onBluetoothOffsetChange(it.roundToInt()) },
                valueRange = 0f..600f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accentPrimary,
                    activeTrackColor = colors.accentPrimary
                )
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Vocal Reducer (Mid-Side 250-4000 Hz)", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            Text("${prefs.vocalReductionLevel}%", style = MaterialTheme.typography.bodySmall, color = colors.accentPrimary)
        }
        Slider(
            value = prefs.vocalReductionLevel.toFloat(),
            enabled = !prefs.dspBypass,
            onValueChange = { onVocalReductionChange(it.roundToInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accentPrimary,
                activeTrackColor = colors.accentPrimary
            )
        )

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("5-Band Equalizer", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            TextButton(onClick = onResetEq) {
                Text("Reset 0 dB", color = colors.accentPrimary)
            }
        }

        bandLabels.forEachIndexed { idx, freq ->
            val tenths = prefs.eqBandsTenthsDb.getOrElse(idx) { 0 }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = freq,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.width(56.dp)
                )
                Slider(
                    value = tenths / 10f,
                    enabled = !prefs.dspBypass,
                    onValueChange = { onBandChange(idx, (it * 10f).roundToInt()) },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentPrimary,
                        activeTrackColor = colors.accentPrimary
                    )
                )
                Text(
                    text = "%.1f dB".format(tenths / 10f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.width(54.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsSheetContent(
    prefs: UserPreferences,
    onDarkThemeToggle: (Boolean) -> Unit,
    onScreenSecurityToggle: (Boolean) -> Unit = {},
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
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            TextButton(onClick = onClose, modifier = Modifier.height(48.dp)) {
                Text("Done", color = colors.accentPrimary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("OLED Obsidian Dark Mode", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Nonaktifkan untuk tema Cool Quartz Light", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Switch(checked = prefs.darkTheme, onCheckedChange = onDarkThemeToggle)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Proteksi Layar Anti-Screenshot", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("Aktifkan FLAG_SECURE & cegah perekaman layar aplikasi", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Switch(checked = prefs.screenSecurityEnabled, onCheckedChange = onScreenSecurityToggle)
        }

        Surface(
            color = colors.surfaceMuted,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Keamanan Aktif: TLS HTTPS-Only · Filter Host SSRF · AllowBackup Off · Sandbox Penyimpanan",
                style = MaterialTheme.typography.bodySmall,
                color = colors.accentPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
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
            text = "Spofy v2.0 Personal APK · Katalog Musik + Lokal + Lirik Sinkron",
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
    onLoadToDeckA: () -> Unit,
    onLoadToDeckB: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    removeFromPlaylistLabel: String? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    val colors = LocalSpofyColors.current
    var showPlaylistPick by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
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
                showPlaylistPick = true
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
            ActionSheetRow(Icons.Rounded.DownloadForOffline, "Simpan Offline") {
                onPinOffline()
                onClose()
            }
            ActionSheetRow(Icons.Rounded.Equalizer, "Muat ke Studio Deck A") {
                onLoadToDeckA()
                onClose()
            }
            ActionSheetRow(Icons.Rounded.Equalizer, "Muat ke Studio Deck B") {
                onLoadToDeckB()
                onClose()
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
        Icon(icon, contentDescription = null, tint = tint ?: colors.accentPrimary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tint ?: colors.textPrimary)
    }
}
