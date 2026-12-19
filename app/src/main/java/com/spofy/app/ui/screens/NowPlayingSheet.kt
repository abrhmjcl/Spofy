package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.supportsNativeGlassBlur
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.SourceType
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
    onOpenArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    var innerTab by remember { mutableIntStateOf(0) } // 0 = Spotify Liquid Player, 1 = Full Lyrics, 2 = Queue
    var menuExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = showDismissHandle && innerTab != 0) {
        innerTab = 0
    }
    BackHandler(enabled = showDismissHandle && innerTab == 0) {
        onDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E11))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Apple Liquid Glass dynamic ambient artwork backdrop
        if (!track?.artworkUri.isNullOrBlank()) {
            val backdropMod = Modifier
                .fillMaxSize()
                .let { if (supportsNativeGlassBlur()) it.blur(42.dp) else it }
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
                            colorStops = arrayOf(
                                0.0f to Color(0xAA0C0D10),
                                0.48f to Color(0xCE101116),
                                1.0f to Color(0xF709090B)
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
                            listOf(
                                colors.accentPrimary.copy(alpha = 0.28f),
                                Color(0xFF101114),
                                Color(0xFF09090B)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .let {
                    if (showDismissHandle) {
                        it
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    } else {
                        it
                    }
                }
        ) {
            // 1:1 Spotify Now Playing Top Bar (clean chevron, centered context title, overflow options)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                        else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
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
                                    text = "Lirik Tersinkron",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB3B3BC)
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
                                    text = "${queue.size} lagu berikutnya",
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
                                Text(
                                    text = track?.album?.ifBlank { track.artist } ?: "Spofy",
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

                Box {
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
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Lirik Layar Penuh") },
                            leadingIcon = { Icon(Icons.Rounded.Lyrics, null) },
                            onClick = {
                                menuExpanded = false
                                innerTab = 1
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Antrean (${queue.size})") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                            onClick = {
                                menuExpanded = false
                                innerTab = 2
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Equalizer & Sinyal Audio") },
                            leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                            onClick = {
                                menuExpanded = false
                                onOpenDiagnostics()
                            }
                        )
                        if (track != null) {
                            DropdownMenuItem(
                                text = { Text("Simpan ke Cache Offline") },
                                leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null) },
                                onClick = {
                                    menuExpanded = false
                                    onPinOffline(track)
                                }
                            )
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
                            } else {
                                val dir = if (targetState >= initialState) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                                    initialOffsetX = { (it * 0.14f * dir).toInt() }
                                ) + fadeIn(tween(220)) + scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = tween(220)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(180),
                                    targetOffsetX = { -(it * 0.10f * dir).toInt() }
                                ) + fadeOut(tween(160)) + scaleOut(
                                    targetScale = 0.98f,
                                    animationSpec = tween(160)
                                ))
                            }
                        },
                        label = "NowPlayingBodyTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { modeIdx ->
                        when (modeIdx) {
                            1 -> Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                KaraokeLyricsTab(
                                    playbackState = playbackState,
                                    lyricsState = lyricsState,
                                    bluetoothOffsetMs = bluetoothOffsetMs,
                                    reduceMotion = reduceMotion,
                                    onSeek = onSeek,
                                    onAdjustLyricOffset = onAdjustLyricOffset,
                                    onOpenBluetoothCalibration = onOpenDiagnostics
                                )
                            }

                            else -> SpotifyLiquidPlayerContent(
                                track = track,
                                playbackState = playbackState,
                                lyricsState = lyricsState,
                                bluetoothOffsetMs = bluetoothOffsetMs,
                                queueSize = queue.size,
                                reduceMotion = reduceMotion,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeek = onSeek,
                                onSkipNext = onSkipNext,
                                onSkipPrev = onSkipPrev,
                                onCycleMode = onCycleMode,
                                onPinOffline = { onPinOffline(track) },
                                onOpenDiagnostics = onOpenDiagnostics,
                                onOpenLyrics = { innerTab = 1 },
                                onOpenQueue = { innerTab = 2 },
                                onOpenArtist = onOpenArtist
                            )
                        }
                    }

                    // Spotify-style Antrean slide-up Liquid Glass sheet over dimmed Album Artwork
                    androidx.compose.animation.AnimatedVisibility(
                        visible = innerTab == 2,
                        enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                        ) + fadeIn(tween(200)),
                        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(200)
                        ) + fadeOut(tween(150)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        QueueTabContent(
                            activeTrack = track,
                            playbackState = playbackState,
                            queue = queue,
                            reduceMotion = reduceMotion,
                            onDismissQueue = { innerTab = 0 },
                            onTogglePlayPause = onTogglePlayPause,
                            onPlay = {
                                onPlayQueueTrack(it)
                                innerTab = 0
                            },
                            onMove = onMoveQueueItem,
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
private fun SpotifyLiquidPlayerContent(
    track: TrackEntity,
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    queueSize: Int,
    reduceMotion: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onCycleMode: () -> Unit,
    onPinOffline: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var pinnedSaved by remember(track.id) { mutableStateOf(false) }

    val totalMs = playbackState.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val currentMs = if (isDragging) {
        (dragFraction * totalMs).toLong()
    } else {
        playbackState.positionMs.coerceIn(0L, totalMs)
    }
    val playFraction = if (isDragging) dragFraction else (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    val effectivePosMs by rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs)
    val liveLines = lyricsState.parsed.lines
    val liveLineIdx = remember(effectivePosMs, liveLines, lyricsState.parsed.tier) {
        resolveActiveLyricIndex(lyricsState, effectivePosMs)
    }

    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying || reduceMotion) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "ArtBreathingScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Large Square Album Art (Spotify Hero + subtle specular glass frame)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
                .shadow(22.dp, RoundedCornerShape(14.dp), clip = false)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1A1B20))
                .border(
                    width = 0.7.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.05f))
                    ),
                    shape = RoundedCornerShape(14.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0xFF8C8C98),
                modifier = Modifier.size(72.dp)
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

        Spacer(modifier = Modifier.height(14.dp))

        // Spotify Track Title + Artist + Add/Check Circle (ZERO OPUS/YouTube badges)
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
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = Color(0xFFB8B8C2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(track.artist) }
                        .padding(vertical = 2.dp)
                )
            }

            val pinBg by animateColorAsState(
                targetValue = if (pinnedSaved) Color(0xFF1ED760) else Color.Transparent,
                animationSpec = tween(200),
                label = "SaveOfflineCircle"
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .tactileClickable(reduceMotion = reduceMotion) {
                        pinnedSaved = true
                        onPinOffline()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(pinBg)
                        .border(
                            width = 1.6.dp,
                            color = if (pinnedSaved) Color(0xFF1ED760) else Color.White.copy(alpha = 0.8f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (pinnedSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = "Simpan Offline",
                        tint = if (pinnedSaved) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (playbackState.state == PlaybackLifecycleState.ERROR && playbackState.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            ErrorStateCard(
                message = playbackState.errorMessage,
                onRetry = onTogglePlayPause
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Sleek Thin Spotify Liquid Glass Scrubber + Timestamps
        val thumbSize by animateDpAsState(
            targetValue = if (isDragging) 15.dp else 11.dp,
            animationSpec = spring(dampingRatio = 0.72f),
            label = "ScrubberThumbSize"
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(totalMs) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeek((f * totalMs).toLong())
                    }
                }
                .pointerInput(totalMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeek((dragFraction * totalMs).toLong())
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false }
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

        Spacer(modifier = Modifier.height(6.dp))

        // Spotify Borderless Open Transport Controls with Apple Liquid Glass Crystal Halo Play Circle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val isShuffle = playbackState.playbackMode == PlaybackMode.SHUFFLE
            IconButton(onClick = onCycleMode, modifier = Modifier.size(48.dp)) {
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

            // Spotify Signature White Crystal Circle Play/Pause Button with Gloss Rim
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
            IconButton(onClick = onCycleMode, modifier = Modifier.size(48.dp)) {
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
                IconButton(onClick = onOpenLyrics, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Buka Lirik",
                        tint = if (liveLines.isNotEmpty()) Color(0xFF1ED760) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(21.dp)
                    )
                }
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

        // Scrollable Spotify-style Apple Liquid Glass Live Lyrics Card peeking below Controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(20.dp))
                .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenLyrics)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lirik Langsung",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Perbesar",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                when {
                    lyricsState.isLoading -> {
                        Text(
                            text = "Mengambil lirik tersinkronisasi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFC4C4CC)
                        )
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
                        val centerIdx = liveLineIdx.coerceAtLeast(0)
                        val prevLine = if (centerIdx > 0 && lyricsState.parsed.tier != SyncTier.PLAIN) {
                            liveLines.getOrNull(centerIdx - 1)
                        } else null
                        val currentLine = liveLines.getOrNull(centerIdx)
                        val nextLine = liveLines.getOrNull(centerIdx + 1)

                        if (prevLine != null) {
                            Text(
                                text = prevLine.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.50f),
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
                            AnimatedContent(
                                targetState = currentLine.text,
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
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = lineText,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White.copy(alpha = 0.42f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = lineText,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSynced) Color(0xFF1ED760) else Color.White,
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
                        }
                        if (nextLine != null) {
                            Text(
                                text = nextLine.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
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
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var manualPauseAutoScroll by remember { mutableStateOf(false) }

    val effectivePosMs by rememberEffectivePlaybackMs(playbackState, lyricsState, bluetoothOffsetMs)
    val lines = lyricsState.parsed.lines
    val activeLineIdx = remember(effectivePosMs, lines, lyricsState.parsed.tier) {
        resolveActiveLyricIndex(lyricsState, effectivePosMs)
    }

    LaunchedEffect(activeLineIdx, manualPauseAutoScroll) {
        if (!manualPauseAutoScroll && activeLineIdx >= 0 && activeLineIdx < lines.size) {
            listState.animateScrollToItem((activeLineIdx - 2).coerceAtLeast(0))
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            manualPauseAutoScroll = true
        } else if (manualPauseAutoScroll) {
            delay(4_000L)
            manualPauseAutoScroll = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                message = lyricsState.errorMessage ?: "Lirik tersinkronisasi belum tersedia untuk lagu ini.",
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
                            .tactileClickable(reduceMotion = reduceMotion) {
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
    activeTrack: TrackEntity,
    playbackState: PlaybackSessionModel,
    queue: List<TrackEntity>,
    reduceMotion: Boolean,
    onDismissQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlay: (TrackEntity) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    val uniqueQueue = remember(queue) { queue.distinctBy { it.id } }
    val isPlaying = playbackState.state == PlaybackLifecycleState.PLAYING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
    ) {
        // Exposed dimmed artwork preview strip at top; tapping dismisses Antrean back to Player
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clickable(onClick = onDismissQueue)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A1B20))
                    .graphicsLayer { alpha = 0.62f },
                contentAlignment = Alignment.Center
            ) {
                if (!activeTrack.artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = activeTrack.artworkUri,
                        contentDescription = activeTrack.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.6f))
                }
            }
        }

        // Apple Liquid Glass Antrean Card matching Spotify reference layout
        Surface(
            color = Color(0xFA141518),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismissQueue)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.38f))
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Antrean",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "Memutar ${activeTrack.album.ifBlank { activeTrack.artist }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB3B3BC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Active Song Row + right white circular Play/Pause button matching Spotify
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF28282D)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!activeTrack.artworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = activeTrack.artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF1ED760))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeTrack.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF1ED760),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeTrack.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB8B8C2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(activeTrack.artist) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

                Text(
                    text = if (playbackState.playbackMode == PlaybackMode.SHUFFLE) {
                        "Shuffling dari: ${activeTrack.artist}"
                    } else {
                        "Berikutnya (${uniqueQueue.size})"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFB8B8C2)
                )

                if (uniqueQueue.isEmpty()) {
                    EmptyStateCard(
                        title = "Antrean kosong",
                        message = "Tambahkan lagu dari Home atau Cari."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(uniqueQueue, key = { idx, t -> "q_${idx}_${t.id}" }) { idx, item ->
                            val isActive = item.id == activeTrack.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isActive) Color(0xFF1ED760).copy(alpha = 0.12f) else Color.Transparent)
                                    .tactileClickable(reduceMotion) { onPlay(item) }
                                    .padding(horizontal = 4.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF28282D)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!item.artworkUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF9898A2), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (isActive) Color(0xFF1ED760) else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFB3B3BC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .tactileClickable(reduceMotion = reduceMotion) { onOpenArtist(item.artist) }
                                    )
                                }
                                IconButton(
                                    onClick = { onMove(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        "Naikkan",
                                        tint = if (idx > 0) Color(0xFFB8B8C2) else Color.White.copy(alpha = 0.2f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onMove(idx, idx + 1) },
                                    enabled = idx < queue.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        "Turunkan",
                                        tint = if (idx < queue.lastIndex) Color(0xFFB8B8C2) else Color.White.copy(alpha = 0.2f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRemove(item.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        "Hapus dari antrean",
                                        tint = Color(0xFFE06D78),
                                        modifier = Modifier.size(18.dp)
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
