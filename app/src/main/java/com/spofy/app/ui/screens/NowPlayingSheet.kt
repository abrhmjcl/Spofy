package com.spofy.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.supportsNativeGlassBlur
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.LyricsUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.rememberEffectivePlaybackMs
import com.spofy.app.ui.components.resolveActiveLyricIndex
import com.spofy.app.ui.components.tactileClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onPinOffline: (TrackEntity) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
    onPlayQueueTrack: (TrackEntity) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    var innerTab by remember { mutableIntStateOf(0) } // 0 = Player, 1 = Lyrics, 2 = Queue

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        if (!track?.artworkUri.isNullOrBlank()) {
            val backdropMod = Modifier
                .fillMaxSize()
                .let { if (supportsNativeGlassBlur()) it.blur(32.dp) else it }
            AsyncImage(
                model = track?.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = backdropMod
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colors.glassTextScrim.copy(alpha = 0.78f),
                                colors.surface.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(colors.accentTint.copy(alpha = 0.45f), colors.surface)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (showDismissHandle) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Tutup Now Playing",
                            tint = colors.textPrimary
                        )
                    }
                } else {
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Player", "Lyrics", "Queue (${queue.size})").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = innerTab == idx,
                            onClick = { innerTab = idx },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceMuted,
                                labelColor = colors.textPrimary,
                                selectedContainerColor = colors.accentTint,
                                selectedLabelColor = colors.onAccentTint
                            )
                        )
                    }
                }

                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "EQ & Signal Path",
                        tint = colors.textPrimary
                    )
                }
            }

            if (track == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateCard(
                        title = "Belum ada lagu diputar",
                        message = "Pilih lagu dari Home, Search, atau pustaka lokal Anda.",
                        icon = Icons.Rounded.MusicNote
                    )
                }
            } else {
                when (innerTab) {
                    0 -> PlayerTabContent(
                        track = track,
                        playbackState = playbackState,
                        lyricsState = lyricsState,
                        bluetoothOffsetMs = bluetoothOffsetMs,
                        reduceMotion = reduceMotion,
                        onTogglePlayPause = onTogglePlayPause,
                        onSeek = onSeek,
                        onSkipNext = onSkipNext,
                        onSkipPrev = onSkipPrev,
                        onCycleMode = onCycleMode,
                        onPinOffline = { onPinOffline(track) },
                        onOpenLyrics = { innerTab = 1 }
                    )

                    1 -> KaraokeLyricsTab(
                        playbackState = playbackState,
                        lyricsState = lyricsState,
                        bluetoothOffsetMs = bluetoothOffsetMs,
                        reduceMotion = reduceMotion,
                        onSeek = onSeek,
                        onAdjustLyricOffset = onAdjustLyricOffset,
                        onOpenBluetoothCalibration = onOpenDiagnostics
                    )

                    2 -> QueueTabContent(
                        queue = queue,
                        activeTrackId = track.id,
                        reduceMotion = reduceMotion,
                        onPlay = onPlayQueueTrack,
                        onMove = onMoveQueueItem,
                        onRemove = onRemoveQueueItem
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTabContent(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onCycleMode: () -> Unit,
    onPinOffline: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    val colors = LocalSpofyColors.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val totalMs = playbackState.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val currentMs = if (isDragging) {
        (dragFraction * totalMs).toLong()
    } else {
        playbackState.positionMs.coerceIn(0L, totalMs)
    }

    val effectivePosMs by rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs)
    val liveLines = lyricsState.parsed.lines
    val liveLineIdx = remember(effectivePosMs, liveLines, lyricsState.parsed.tier) {
        resolveActiveLyricIndex(lyricsState, effectivePosMs)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(216.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(64.dp)
            )
            if (!track.artworkUri.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = "Artwork ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accentTint)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${track.codec} ${track.bitrateKbps} kbps",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onAccentTint
                    )
                }
            }

            if (playbackState.state == PlaybackLifecycleState.ERROR && playbackState.errorMessage != null) {
                ErrorStateCard(
                    message = playbackState.errorMessage,
                    onRetry = onTogglePlayPause
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = if (isDragging) dragFraction else (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = {
                    isDragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    onSeek((dragFraction * totalMs).toLong())
                    isDragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = colors.accentPrimary,
                    activeTrackColor = colors.accentPrimary,
                    inactiveTrackColor = colors.surfaceMuted
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationClock(currentMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Text(
                    text = formatDurationClock(totalMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // Layer 2 Liquid Glass Chrome: Floating Transport Control Capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(28.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onCycleMode,
                modifier = Modifier.size(48.dp)
            ) {
                val (modeIcon, desc) = when (playbackState.playbackMode) {
                    PlaybackMode.SEQUENTIAL -> Icons.Rounded.Repeat to "Sequential"
                    PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle to "Shuffle"
                    PlaybackMode.REPEAT_ALL -> Icons.Rounded.Repeat to "Repeat All"
                    PlaybackMode.REPEAT_ONE -> Icons.Rounded.RepeatOne to "Repeat One"
                }
                Icon(
                    imageVector = modeIcon,
                    contentDescription = desc,
                    tint = if (playbackState.playbackMode == PlaybackMode.SEQUENTIAL) colors.textSecondary else colors.accentPrimary
                )
            }

            IconButton(onClick = onSkipPrev, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.accentPrimary)
                    .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                when (playbackState.state) {
                    PlaybackLifecycleState.BUFFERING -> {
                        CircularProgressIndicator(
                            color = colors.onAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    PlaybackLifecycleState.PLAYING -> {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause",
                            tint = colors.onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = colors.onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Row {
                IconButton(onClick = onOpenLyrics, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Buka Lirik",
                        tint = if (liveLines.isNotEmpty()) colors.accentPrimary else colors.textSecondary
                    )
                }
                IconButton(onClick = onPinOffline, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = "Simpan Offline",
                        tint = colors.textSecondary
                    )
                }
            }
        }

        // Direct Live-Following Synced Lyrics Card right on Player screen
        Surface(
            color = colors.surface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(0.75.dp, colors.divider),
            modifier = Modifier
                .fillMaxWidth()
                .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenLyrics)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lirik Langsung",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.accentPrimary
                )
                Text(
                    text = when {
                        lyricsState.isLoading -> "Memuat..."
                        liveLines.isEmpty() -> "Ketuk untuk info"
                        lyricsState.parsed.tier == SyncTier.PLAIN -> "Teks Lirik"
                        else -> "Tersinkron · Perbesar"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            when {
                lyricsState.isLoading -> {
                    Text(
                        text = "Mengambil lirik tersinkronisasi...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                liveLines.isEmpty() -> {
                    Text(
                        text = lyricsState.errorMessage ?: "Lirik tidak ditemukan untuk lagu ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    val centerIdx = liveLineIdx.coerceAtLeast(0)
                    val prevLine = if (centerIdx > 0 && lyricsState.parsed.tier != SyncTier.PLAIN) {
                        liveLines.getOrNull(centerIdx - 1)
                    } else null
                    val currentLine = liveLines.getOrNull(centerIdx)
                    val nextLine = liveLines.getOrNull(centerIdx + 1)

                    if (prevLine != null) {
                        Text(
                            text = prevLine.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentLine != null) {
                        val isSynced = lyricsState.parsed.tier != SyncTier.PLAIN && liveLineIdx >= 0
                        val dur = (currentLine.endMs - currentLine.startMs).coerceAtLeast(1L)
                        val progress = if (isSynced) {
                            ((effectivePosMs - currentLine.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = currentLine.text,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary.copy(alpha = 0.35f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentLine.text,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isSynced) colors.accentPrimary else colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.drawWithContent {
                                    clipRect(right = size.width * progress) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            )
                        }
                    }
                    if (nextLine != null) {
                        Text(
                            text = nextLine.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun KaraokeLyricsTab(
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    reduceMotion: Boolean,
    onSeek: (Long) -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
    onOpenBluetoothCalibration: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val effectivePosMs by rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs)
    val lines = lyricsState.parsed.lines
    val activeLineIdx = remember(effectivePosMs, lines, lyricsState.parsed.tier) {
        resolveActiveLyricIndex(lyricsState, effectivePosMs)
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var manualPauseAutoScroll by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            manualPauseAutoScroll = true
        } else if (manualPauseAutoScroll) {
            delay(4_000L)
            manualPauseAutoScroll = false
        }
    }

    LaunchedEffect(activeLineIdx, manualPauseAutoScroll) {
        if (activeLineIdx >= 0 && !manualPauseAutoScroll && !reduceMotion) {
            listState.animateScrollToItem((activeLineIdx - 2).coerceAtLeast(0))
        } else if (activeLineIdx >= 0 && !manualPauseAutoScroll) {
            listState.scrollToItem((activeLineIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = { onAdjustLyricOffset(-100) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("-100 ms", color = colors.accentPrimary)
                }
                Text(
                    text = "Sync ${lyricsState.trackOffsetMs} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                TextButton(
                    onClick = { onAdjustLyricOffset(+100) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("+100 ms", color = colors.accentPrimary)
                }
            }
            TextButton(
                onClick = onOpenBluetoothCalibration,
                modifier = Modifier.height(48.dp)
            ) {
                Text("BT ${bluetoothOffsetMs} ms", color = colors.accentPrimary)
            }
        }

        if (lyricsState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accentPrimary)
            }
        } else if (lines.isEmpty()) {
            EmptyStateCard(
                title = "Lirik tidak tersedia",
                message = lyricsState.errorMessage ?: "Sumber YouTube Music dan LRCLIB belum memiliki lirik untuk lagu ini.",
                icon = Icons.Rounded.Lyrics
            )
        } else {
            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(lines) { idx, line ->
                        val isActive = idx == activeLineIdx
                        val lineDuration = (line.endMs - line.startMs).coerceAtLeast(1L)
                        val lineProgress = if (isActive && lyricsState.parsed.tier != SyncTier.PLAIN) {
                            ((effectivePosMs - line.startMs).toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
                        } else if (idx < activeLineIdx) {
                            1f
                        } else {
                            0f
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = lyricsState.parsed.tier != SyncTier.PLAIN) {
                                    onSeek(line.startMs)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = colors.textSecondary.copy(alpha = if (isActive) 0.35f else 0.75f)
                            )
                            if (isActive && lyricsState.parsed.tier != SyncTier.PLAIN) {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accentPrimary,
                                    modifier = Modifier.drawWithContent {
                                        clipRect(right = size.width * lineProgress) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (manualPauseAutoScroll && activeLineIdx >= 0) {
                    Surface(
                        color = colors.accentPrimary,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clickable {
                                manualPauseAutoScroll = false
                                coroutineScope.launch {
                                    listState.animateScrollToItem((activeLineIdx - 2).coerceAtLeast(0))
                                }
                            }
                    ) {
                        Text(
                            text = "Kembali ke lirik aktif",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<TrackEntity>,
    activeTrackId: String,
    reduceMotion: Boolean,
    onPlay: (TrackEntity) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    if (queue.isEmpty()) {
        EmptyStateCard(
            title = "Antrean kosong",
            message = "Tambahkan lagu dari Home atau Search."
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(queue, key = { _, t -> t.id }) { idx, item ->
                val isActive = item.id == activeTrackId
                Surface(
                    color = if (isActive) colors.accentPrimary.copy(alpha = 0.14f) else colors.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactileClickable(reduceMotion) { onPlay(item) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) colors.accentPrimary else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onMove(idx, idx - 1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, "Naikkan", tint = colors.textSecondary)
                        }
                        IconButton(
                            onClick = { onMove(idx, idx + 1) },
                            enabled = idx < queue.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, "Turunkan", tint = colors.textSecondary)
                        }
                        IconButton(
                            onClick = { onRemove(item.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, "Hapus dari antrean", tint = colors.errorPrimary)
                        }
                    }
                }
            }
        }
    }
}
