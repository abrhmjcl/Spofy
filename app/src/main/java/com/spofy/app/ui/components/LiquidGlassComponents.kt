package com.spofy.app.ui.components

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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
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

/**
 * Calm frosted Liquid Glass capsule container: subtle translucent tint with hairline
 * edge whisper and zero heavy shadow/glare overhead for smooth 120Hz rendering.
 */
fun Modifier.liquidGlassContainer(
    colors: SpofyPalette,
    shape: Shape,
    elevation: Dp = 0.dp
): Modifier {
    val baseFill = if (supportsNativeGlassBlur()) {
        colors.glassContainerTint
    } else {
        colors.glassContainerFallback
    }
    val topSheen = colors.glassTopSheen.copy(alpha = (colors.glassTopSheen.alpha * 0.65f).coerceIn(0.03f, 0.22f))
    val bottomTint = colors.glassBottomTint
    val specStart = colors.glassSpecularStart
    val specEnd = colors.glassSpecularEnd

    val base = if (elevation > 0.dp) {
        this.shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.14f),
            spotColor = Color.Black.copy(alpha = 0.14f)
        )
    } else {
        this
    }

    return base
        .clip(shape)
        .drawWithCache {
            val fillBrush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to topSheen,
                    0.28f to baseFill,
                    1.0f to bottomTint
                )
            )
            onDrawBehind {
                drawRect(brush = fillBrush)
            }
        }
        .border(
            width = 0.5.dp,
            brush = Brush.verticalGradient(listOf(specStart, specEnd)),
            shape = shape
        )
}

/**
 * Calm translucent soft droplet highlight used inside glass navigation & segmented bars.
 */
@Composable
fun SoftLiquidDroplet(
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .drawWithCache {
                val r = maxOf(size.width, size.height) * 0.72f
                val glowBrush = Brush.radialGradient(
                    colors = listOf(
                        accentStart.copy(alpha = 0.30f),
                        accentEnd.copy(alpha = 0.16f),
                        accentEnd.copy(alpha = 0.06f)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = r
                )
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                onDrawBehind {
                    drawRoundRect(brush = glowBrush, cornerRadius = radius)
                }
            }
    )
}

fun Modifier.tactileClickable(
    reduceMotion: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.925f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquidPressScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.80f else 1.0f,
        animationSpec = tween(110),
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
            selected && useMutedSelectedStyle -> colors.onSuccess
            selected -> colors.onAccentTint
            else -> colors.textPrimary
        },
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "LiquidPillLabelColor"
    )
    val accentStart = colors.accentTint
    val accentEnd = colors.accentPrimary
    val mutedBg = colors.successContainer

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted.copy(alpha = 0.72f))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .semantics { role = Role.Tab },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val safe = fillFraction.coerceIn(0f, 1f)
                    alpha = safe
                    val s = if (reduceMotion) 1f else (0.86f + 0.14f * safe)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin.Center
                }
                .background(
                    brush = if (useMutedSelectedStyle) {
                        Brush.horizontalGradient(listOf(mutedBg, mutedBg))
                    } else {
                        Brush.horizontalGradient(listOf(accentStart, accentEnd))
                    },
                    shape = CircleShape
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

/**
 * Row of separate pill capsules where idle pills + the single gliding Liquid Glass
 * indicator are batched in one GPU draw pass with zero per-frame relayout or recomposition.
 */
@Composable
fun LiquidGlidingPillRow(
    labels: List<String>,
    selectedIndex: Int,
    reduceMotion: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    useMutedSelectedStyle: Boolean = false,
    pillHeight: Dp = 38.dp,
    horizontalSpacing: Dp = 8.dp
) {
    if (labels.isEmpty()) return
    val colors = LocalSpofyColors.current
    val pillBounds = remember(labels.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val targetBounds = if (selectedIndex in labels.indices) pillBounds[selectedIndex] else null
    val animX = remember { Animatable(0f) }
    val animW = remember { Animatable(0f) }
    var placedOnce by remember { mutableStateOf(false) }

    LaunchedEffect(targetBounds, reduceMotion) {
        val (tx, tw) = targetBounds ?: return@LaunchedEffect
        if (!placedOnce || reduceMotion) {
            animX.snapTo(tx)
            animW.snapTo(tw)
            placedOnce = true
        } else {
            coroutineScope {
                launch {
                    animX.animateTo(
                        targetValue = tx,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                    )
                }
                launch {
                    animW.animateTo(
                        targetValue = tw,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                    )
                }
            }
        }
    }

    val accentStart = colors.accentTint
    val accentEnd = colors.accentPrimary
    val mutedBg = colors.successContainer
    val idlePillColor = colors.surfaceMuted.copy(alpha = 0.72f)

    Box(
        modifier = modifier.drawBehind {
            val r = size.height / 2f
            val corner = CornerRadius(r, r)
            // Draw all idle capsules in one single batched pass (zero per-pill background recomposition)
            pillBounds.values.forEach { (px, pw) ->
                if (pw > 1f) {
                    drawRoundRect(
                        color = idlePillColor,
                        topLeft = Offset(px, 0f),
                        size = Size(pw, size.height),
                        cornerRadius = corner
                    )
                }
            }
            val w = animW.value
            if (placedOnce && selectedIndex in labels.indices && w > 2f) {
                val x = animX.value
                val fillBrush = if (useMutedSelectedStyle) {
                    Brush.horizontalGradient(listOf(mutedBg, mutedBg))
                } else {
                    Brush.horizontalGradient(listOf(accentStart, accentEnd))
                }
                drawRoundRect(
                    brush = fillBrush,
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height),
                    cornerRadius = corner
                )
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = when {
                        isSelected && useMutedSelectedStyle -> colors.onSuccess
                        isSelected -> colors.onAccentTint
                        else -> colors.textPrimary
                    },
                    animationSpec = if (reduceMotion) tween(1) else tween(140),
                    label = "GlidePillTextColor"
                )
                Box(
                    modifier = Modifier
                        .height(pillHeight)
                        .onPlaced { coords ->
                            val entry = coords.positionInParent().x to coords.size.width.toFloat()
                            if (pillBounds[idx] != entry) {
                                pillBounds[idx] = entry
                            }
                        }
                        .clip(CircleShape)
                        .tactileClickable(reduceMotion = reduceMotion) { onSelect(idx) }
                        .semantics { role = Role.Tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Horizontal soft frosted glass segmented tab bar whose glowing droplet pill
 * glides purely via GPU graphicsLayer translation (zero relayout jank).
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
            .height(44.dp)
            .liquidGlassContainer(colors = colors, shape = CircleShape, elevation = 0.dp)
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / labels.size
        val animatedIdx by animateFloatAsState(
            targetValue = safeIndex.toFloat(),
            animationSpec = if (reduceMotion) tween(1) else spring(
                dampingRatio = 0.86f,
                stiffness = 380f
            ),
            label = "LiquidSlidingPillIndex"
        )
        val distanceFromRest = kotlin.math.abs(animatedIdx - safeIndex.toFloat()).coerceIn(0f, 1f)
        val dropletStretchX = if (reduceMotion) 1f else 1f + distanceFromRest * 0.14f
        val dropletSquashY = if (reduceMotion) 1f else 1f - distanceFromRest * 0.05f

        SoftLiquidDroplet(
            accentStart = colors.accentTint,
            accentEnd = colors.accentPrimary,
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = size.width * animatedIdx
                    scaleX = dropletStretchX
                    scaleY = dropletSquashY
                    transformOrigin = TransformOrigin.Center
                }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) colors.textPrimary else colors.textSecondary,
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
                            fontWeight = FontWeight.SemiBold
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
fun rememberSmoothPositionMs(
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
    trackOffsetMs: Int,
    bluetoothOffsetMs: Int,
    throttleMs: Long = 33L
): State<Long> {
    val smoothPosMs = remember { mutableLongStateOf(positionMsFlow.value) }

    LaunchedEffect(positionMsFlow, isPlaying, trackOffsetMs, bluetoothOffsetMs) {
        val adjust = trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        positionMsFlow.collect { rawPos ->
            smoothPosMs.longValue = (rawPos + adjust).coerceAtLeast(0L)
        }
    }

    LaunchedEffect(isPlaying, trackOffsetMs, bluetoothOffsetMs, throttleMs) {
        if (!isPlaying) return@LaunchedEffect
        val adjust = trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        var lastAnchorRaw = positionMsFlow.value
        var lastAnchorNano = System.nanoTime()
        val safeStepMs = throttleMs.coerceIn(16L, 250L)
        while (true) {
            delay(safeStepMs)
            val nowNano = System.nanoTime()
            val latestRaw = positionMsFlow.value
            if (latestRaw != lastAnchorRaw) {
                lastAnchorRaw = latestRaw
                lastAnchorNano = nowNano
            }
            val elapsedMs = ((nowNano - lastAnchorNano) / 1_000_000L).coerceIn(0L, 450L)
            smoothPosMs.longValue = (lastAnchorRaw + elapsedMs + adjust).coerceAtLeast(0L)
        }
    }
    return smoothPosMs
}

@Composable
fun rememberEffectivePlaybackMs(
    playbackState: PlaybackSessionModel,
    lyricsState: LyricsUiState,
    bluetoothOffsetMs: Int,
    throttleMs: Long = 33L
): State<Long> {
    val smoothPosMs = remember { mutableLongStateOf(playbackState.positionMs) }

    LaunchedEffect(playbackState.state, playbackState.positionMs, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs) {
        val adjust = lyricsState.trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        smoothPosMs.longValue = (playbackState.positionMs + adjust).coerceAtLeast(0L)
        if (playbackState.state == PlaybackLifecycleState.PLAYING) {
            val basePos = playbackState.positionMs
            val startNano = System.nanoTime()
            val safeStepMs = throttleMs.coerceIn(16L, 250L)
            while (true) {
                delay(safeStepMs)
                val elapsedMs = (System.nanoTime() - startNano) / 1_000_000L
                smoothPosMs.longValue = (basePos + elapsedMs + adjust).coerceAtLeast(0L)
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
fun MiniEqualizerBars(
    color: Color,
    isAnimating: Boolean = true,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val activeAnim = isAnimating && !reduceMotion
    val infinite = rememberInfiniteTransition(label = "MiniEqBars")
    val b1 by if (activeAnim) {
        infinite.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
            label = "eq1"
        )
    } else remember { mutableStateOf(0.55f) }
    val b2 by if (activeAnim) {
        infinite.animateFloat(
            initialValue = 0.90f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
            label = "eq2"
        )
    } else remember { mutableStateOf(0.90f) }
    val b3 by if (activeAnim) {
        infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
            label = "eq3"
        )
    } else remember { mutableStateOf(0.45f) }

    Row(
        modifier = modifier.size(width = 13.dp, height = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.8.dp)
                    .fillMaxHeight(frac.coerceIn(0.2f, 1f))
                    .clip(CircleShape)
                    .background(color)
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
    val titleColor by animateColorAsState(
        targetValue = if (isActive) colors.accentPrimary else colors.textPrimary,
        animationSpec = tween(180),
        label = "trackTitleColor"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tactileClickable(reduceMotion = reduceMotion, onClick = onPlay)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isActive) {
                        MiniEqualizerBars(color = colors.accentPrimary)
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
fun SpofyInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    errorText: String? = null,
    containerColor: Color? = null,
    textColor: Color? = null,
    placeholderColor: Color? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true
) {
    val colors = LocalSpofyColors.current
    val bg = containerColor ?: colors.surfaceMuted
    val resolvedTextColor = textColor ?: colors.textPrimary
    val resolvedPlaceholderColor = placeholderColor ?: colors.textSecondary
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textSecondary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) leadingIcon()
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = resolvedPlaceholderColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = resolvedTextColor,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(colors.accentPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingIcon != null) trailingIcon()
        }
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.errorPrimary
            )
        }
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
