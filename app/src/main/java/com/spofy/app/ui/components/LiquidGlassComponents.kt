package com.spofy.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.core.design.SpofyPalette
import com.spofy.app.core.design.supportsNativeGlassBlur
import com.spofy.app.core.state.PlaybackLifecycleState
import com.spofy.app.core.state.PlaybackSessionModel
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.LyricsUiState

fun formatDurationClock(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

fun formatBytesHuman(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        "%.2f GB".format(mb / 1024.0)
    } else {
        "%.1f MB".format(mb)
    }
}

fun Modifier.liquidGlassContainer(
    colors: SpofyPalette,
    shape: Shape
): Modifier {
    val baseFill = if (supportsNativeGlassBlur()) {
        colors.glassContainerTint
    } else {
        colors.glassContainerFallback
    }
    val glassBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to colors.glassTopSheen.copy(alpha = (colors.glassTopSheen.alpha * 0.45f).coerceIn(0.08f, 0.85f)),
            0.28f to baseFill,
            1.0f to colors.glassBottomTint
        )
    )
    val specularBorder = BorderStroke(
        width = 0.9.dp,
        brush = Brush.linearGradient(
            listOf(colors.glassSpecularStart, colors.glassSpecularEnd)
        )
    )
    return this
        .shadow(elevation = 10.dp, shape = shape, clip = false)
        .clip(shape)
        .background(baseFill)
        .drawBehind {
            drawRect(brush = glassBrush)
        }
        .border(specularBorder, shape)
}

fun Modifier.tactileClickable(
    reduceMotion: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.955f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidPressScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.78f else 1.0f,
        animationSpec = tween(100),
        label = "liquidPressAlpha"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

fun Modifier.liquidIconMotion(
    reduceMotion: Boolean,
    pressedScale: Float = 0.88f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1.0f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMediumLow),
        label = "liquidIconScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

fun Modifier.liquidTabSelectionMotion(
    selected: Boolean,
    reduceMotion: Boolean
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (selected && !reduceMotion) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "liquidTabScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Separate Spotify-style capsule pill button with smooth internal Liquid slide fill &
 * tactile spring press animation (no harsh color pop, no jarring full-screen swipe).
 */
@Composable
fun LiquidAnimatedPillButton(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useMutedSelectedStyle: Boolean = false
) {
    val colors = LocalSpofyColors.current
    val fillFraction by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduceMotion) tween(1) else spring(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "LiquidPillSlideFill"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            selected && useMutedSelectedStyle -> colors.accentPrimary
            selected -> colors.onAccentTint
            else -> colors.textPrimary
        },
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "LiquidPillLabelColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.34f) else colors.divider.copy(alpha = 0.55f),
        animationSpec = tween(180),
        label = "LiquidPillBorder"
    )

    val surfaceColor = colors.surface
    val accentStart = colors.accentTint
    val accentEnd = colors.accentPrimary

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted)
            .drawBehind {
                if (fillFraction > 0.005f) {
                    val fillW = (size.width * fillFraction).coerceIn(0f, size.width)
                    val radius = size.height / 2f
                    val fillBrush = if (useMutedSelectedStyle) {
                        Brush.horizontalGradient(
                            listOf(surfaceColor, surfaceColor.copy(alpha = 0.92f))
                        )
                    } else {
                        Brush.horizontalGradient(
                            listOf(accentStart, accentEnd)
                        )
                    }
                    drawRoundRect(
                        brush = fillBrush,
                        topLeft = Offset.Zero,
                        size = Size(fillW, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
            .border(0.75.dp, borderColor, CircleShape)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .semantics { role = Role.Tab },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

/**
 * Horizontal Apple Liquid Glass segmented tab bar whose emerald/crystal active pill
 * physically slides between buttons with spring inertia instead of popping abruptly.
 */
@Composable
fun LiquidSlidingPillBar(
    labels: List<String>,
    selectedIndex: Int,
    reduceMotion: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (labels.isEmpty()) return
    val colors = LocalSpofyColors.current
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .liquidGlassContainer(colors = colors, shape = CircleShape)
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / labels.size
        val pillOffset by animateDpAsState(
            targetValue = segmentWidth * safeIndex,
            animationSpec = if (reduceMotion) tween(1) else spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "LiquidSlidingPillOffset"
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.accentTint,
                            colors.accentPrimary
                        )
                    )
                )
                .border(
                    width = 0.7.dp,
                    color = Color.White.copy(alpha = 0.35f),
                    shape = CircleShape
                )
        )

        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) colors.onAccentTint else colors.textPrimary,
                    animationSpec = if (reduceMotion) tween(1) else tween(180),
                    label = "LiquidPillText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion) { onSelect(idx) }
                        .semantics { role = Role.Tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun rememberEffectivePlaybackMs(
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int
): State<Long> {
    val smoothPosMs = remember { mutableLongStateOf(playbackState.positionMs) }

    LaunchedEffect(playbackState.state, playbackState.positionMs, lyricsState.trackOffsetMs, bluetoothOffsetMs) {
        val adjust = lyricsState.trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        smoothPosMs.longValue = (playbackState.positionMs + adjust).coerceAtLeast(0L)
        if (playbackState.state == PlaybackLifecycleState.PLAYING) {
            val basePos = playbackState.positionMs
            val startNano = System.nanoTime()
            while (true) {
                withFrameNanos { frameNano ->
                    val elapsedMs = (frameNano - startNano) / 1_000_000L
                    smoothPosMs.longValue = (basePos + elapsedMs + adjust).coerceAtLeast(0L)
                }
            }
        }
    }
    return smoothPosMs
}

fun resolveActiveLyricIndex(lyricsState: LyricsUiState, effectivePosMs: Long): Int {
    val lines = lyricsState.parsed.lines
    if (lyricsState.parsed.tier == SyncTier.PLAIN || lines.isEmpty()) return -1
    return lines.indexOfLast { effectivePosMs >= it.startMs }
}

@Composable
fun LikedGradientSquareBadge(
    size: Dp = 52.dp,
    cornerRadius: Dp = 6.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(SpofyBrandAccents.LikedGradientColors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.44f)
        )
    }
}

@Composable
fun ProfileAvatarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "Buka menu profil"
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(colors.accentPrimary, Color(0xFF0E6832))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Sp",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.Black
            )
        }
    }
}

@Composable
fun TrackRowItem(
    track: TrackEntity,
    isActive: Boolean,
    reduceMotion: Boolean,
    onPlay: () -> Unit,
    onMore: () -> Unit,
    rankLabel: String? = null,
    onArtistClick: ((String) -> Unit)? = null
) {
    val colors = LocalSpofyColors.current
    val highlightBg by animateColorAsState(
        targetValue = if (isActive) colors.accentPrimary.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(220),
        label = "trackRowBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) colors.accentPrimary else colors.textPrimary,
        animationSpec = tween(200),
        label = "trackTitleColor"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tactileClickable(reduceMotion = reduceMotion, onClick = onPlay)
                .background(highlightBg)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (rankLabel != null) {
                Text(
                    text = rankLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) colors.accentPrimary else colors.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                if (!track.artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = track.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val suffix = when (track.sourceType) {
                    SourceType.YT_MUSIC -> if (track.durationMs > 0L) " · ${formatDurationClock(track.durationMs)}" else ""
                    SourceType.LOCAL_SAF -> if (track.durationMs > 0L) " · Lokal · ${formatDurationClock(track.durationMs)}" else " · Lokal"
                    SourceType.MIX_EXPORT -> if (track.durationMs > 0L) " · Mix · ${formatDurationClock(track.durationMs)}" else " · Mix"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (onArtistClick != null && track.artist.isNotBlank()) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (onArtistClick != null && track.artist.isNotBlank() && track.artist != "Unknown Artist") {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onArtistClick(track.artist) }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                        } else {
                            Modifier
                        }
                    )
                    if (suffix.isNotEmpty()) {
                        Text(
                            text = suffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = onMore,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options for ${track.title}",
                    tint = colors.textSecondary
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    message: String,
    actionLabel: String? = null,
    icon: ImageVector = Icons.AutoMirrored.Rounded.QueueMusic,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalSpofyColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.accentTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onAccentTint
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit,
    retryLabel: String = "Coba Lagi"
) {
    val colors = LocalSpofyColors.current
    Surface(
        color = colors.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onError
            )
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.errorPrimary,
                    contentColor = colors.onErrorPrimary
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = " $retryLabel",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun LoadingSkeletonList(count: Int = 5) {
    val colors = LocalSpofyColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            repeat(count) { idx ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceMuted)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceMuted)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceMuted)
                        )
                    }
                }
                if (idx < count - 1) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                }
            }
        }
    }
}
