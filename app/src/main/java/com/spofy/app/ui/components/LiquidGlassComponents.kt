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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.Coil
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.spofy.app.R
import com.spofy.app.ui.lyrics.LrcParser
import com.spofy.app.core.design.LocalIsOverlayCoveringMainContent
import com.spofy.app.core.design.LocalIsPlaybackPlaying
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.core.design.SpofyPalette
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
    return if (secs < 10L) "$mins:0$secs" else "$mins:$secs"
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
 * Borderless frosted Liquid Glass style powered by Haze (API 31+ real cropped GPU blur).
 * High blurRadius + sheer tint lets artwork colors melt into lush abstract hues behind the dock.
 */
@Composable
fun rememberLiquidGlassHazeStyle(colors: SpofyPalette): HazeStyle {
    val isDark = colors.background.luminance() < 0.5f
    return remember(isDark, colors.background) {
        if (isDark) {
            HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(Color(0x5A0B0D10))),
                blurRadius = 22.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(Color(0xF2121418))
            )
        } else {
            HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(Color(0x7AF5F7FB))),
                blurRadius = 22.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(Color(0xF5F2F5FA))
            )
        }
    }
}

/**
 * Clean borderless frosted glass container fallback (zero outline stroke, lightweight draw path).
 */
fun Modifier.liquidGlassContainer(
    colors: SpofyPalette,
    shape: Shape,
    elevation: Dp = 0.dp
): Modifier {
    val isDark = colors.background.luminance() < 0.5f
    val fill = if (isDark) Color(0xF2121418) else Color(0xF5F2F5FA)
    val base = if (elevation > 0.dp) {
        this.shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
            spotColor = Color.Black.copy(alpha = if (isDark) 0.40f else 0.15f)
        )
    } else {
        this
    }
    return base
        .clip(shape)
        .background(fill, shape)
}

/**
 * Solid filled active selection capsule (zero transparency, zero outline, GPU-cheap for 120fps glides).
 */
@Composable
fun SoftLiquidDroplet(
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(color = accentEnd, shape = CircleShape)
    )
}

/**
 * Smooth tactile spring press-scale modifier for pills, FABs, and action buttons.
 * TrackRowItem uses plain clickable so 120Hz LazyColumn scrolling stays allocation-free.
 */
fun Modifier.tactileClickable(
    reduceMotion: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    if (reduceMotion) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed && enabled) 0.94f else 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 700f
            ),
            label = "TactilePressScale"
        )
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            )
    }
}

fun Modifier.liquidIconMotion(
    reduceMotion: Boolean,
    pressedScale: Float = 0.88f,
    onClick: () -> Unit
): Modifier = composed {
    if (reduceMotion) {
        Modifier.clickable(onClick = onClick)
    } else {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) pressedScale else 1f,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = 850f
            ),
            label = "LiquidIconScale"
        )
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
    }
}

fun Modifier.liquidTabSelectionMotion(
    selected: Boolean,
    reduceMotion: Boolean
): Modifier = this.graphicsLayer {
    val s = if (selected && !reduceMotion) 1.08f else 1.0f
    scaleX = s
    scaleY = s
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
            dampingRatio = 0.90f,
            stiffness = 680f
        ),
        label = "LiquidPillSlideFill"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            selected && useMutedSelectedStyle -> colors.onSuccess
            selected -> colors.onAccent
            else -> colors.textPrimary
        },
        animationSpec = if (reduceMotion) tween(1) else tween(140),
        label = "LiquidPillLabelColor"
    )
    val activeFillColor = if (useMutedSelectedStyle) colors.successContainer else colors.accentPrimary

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted)
            .clickable(onClick = onClick)
            .semantics { role = Role.Tab },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val safe = fillFraction.coerceIn(0f, 1f)
                    alpha = safe
                    val s = if (reduceMotion) 1f else (0.90f + 0.10f * safe)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin.Center
                }
                .background(color = activeFillColor, shape = CircleShape)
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
    horizontalSpacing: Dp = 8.dp,
    horizontalPadding: Dp = 16.dp,
    enabled: Boolean = true,
    autoScrollState: ScrollState? = null
) {
    if (labels.isEmpty()) return
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val pillBounds = remember(labels.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val hasValidSelection = selectedIndex in labels.indices
    val targetBounds = if (hasValidSelection) pillBounds[selectedIndex] else null
    val animX = remember(labels.size) { Animatable(0f) }
    val animW = remember(labels.size) { Animatable(0f) }
    val animAlpha = remember(labels.size) { Animatable(if (hasValidSelection) 1f else 0f) }
    var placedOnce by remember(labels.size) { mutableStateOf(false) }

    LaunchedEffect(selectedIndex, targetBounds, reduceMotion, enabled) {
        if (!hasValidSelection) {
            if (reduceMotion) animAlpha.snapTo(0f) else animAlpha.animateTo(0f, tween(140))
            return@LaunchedEffect
        }
        val (tx, tw) = targetBounds ?: return@LaunchedEffect
        val targetScroll = if (autoScrollState != null && autoScrollState.maxValue > 0) {
            val maxScroll = autoScrollState.maxValue
            val padPx = with(density) { 24.dp.toPx() }
            val viewportEnd = autoScrollState.value + autoScrollState.viewportSize
            when {
                selectedIndex == 0 -> 0
                selectedIndex == labels.lastIndex -> maxScroll
                tx < autoScrollState.value + padPx * 0.5f -> (tx - padPx).coerceAtLeast(0f).toInt()
                tx + tw > viewportEnd - padPx * 0.5f -> (tx + tw + padPx - autoScrollState.viewportSize).toInt().coerceIn(0, maxScroll)
                else -> null
            }
        } else {
            null
        }
        if (!placedOnce || reduceMotion) {
            animX.snapTo(tx)
            animW.snapTo(tw)
            animAlpha.snapTo(1f)
            if (targetScroll != null) autoScrollState?.scrollTo(targetScroll)
            placedOnce = true
        } else {
            val glideSpec = spring<Float>(dampingRatio = 0.85f, stiffness = 560f)
            coroutineScope {
                launch { animX.animateTo(targetValue = tx, animationSpec = glideSpec) }
                launch { animW.animateTo(targetValue = tw, animationSpec = glideSpec) }
                if (animAlpha.value < 1f) launch { animAlpha.animateTo(1f, tween(120)) }
                if (targetScroll != null && autoScrollState != null) {
                    launch { autoScrollState.animateScrollTo(targetScroll, tween(200)) }
                }
            }
        }
    }

    val activeFillColor = if (useMutedSelectedStyle) colors.successContainer else colors.accentPrimary
    val idlePillColor = colors.surfaceMuted
    val pillAlpha = if (enabled) 1f else 0.45f

    Box(
        modifier = modifier
            .graphicsLayer { alpha = pillAlpha }
            .drawBehind {
                val r = size.height / 2f
                val corner = CornerRadius(r, r)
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
                val a = animAlpha.value
                if (placedOnce && w > 2f && a > 0.01f) {
                    val x = animX.value
                    drawRoundRect(
                        color = activeFillColor.copy(alpha = activeFillColor.alpha * a),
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
                        isSelected -> colors.onAccent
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
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(idx) }
                        .semantics { role = Role.Tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = horizontalPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun rememberArtworkDominantColor(
    artworkUri: String?,
    fallbackColor: Color
): Color {
    val context = LocalContext.current
    var extracted by remember(artworkUri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(artworkUri) {
        if (artworkUri.isNullOrBlank()) {
            extracted = null
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(24, 24)
                    .allowHardware(false)
                    .build()
                val res = Coil.imageLoader(context).execute(request)
                val drawable = (res as? SuccessResult)?.drawable ?: return@runCatching null
                val bmp = (drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val scaled = if (bmp.width > 24 || bmp.height > 24) {
                    Bitmap.createScaledBitmap(bmp, 24, 24, true)
                } else bmp
                var rSum = 0.0
                var gSum = 0.0
                var bSum = 0.0
                var wSum = 0.0
                val pixels = IntArray(scaled.width * scaled.height)
                scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
                val hsv = FloatArray(3)
                for (px in pixels) {
                    val alpha = (px ushr 24) and 0xFF
                    if (alpha < 180) continue
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    android.graphics.Color.RGBToHSV(r, g, b, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (value < 0.08f || value > 0.96f) continue
                    val weight = 0.35 + sat * 1.8
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    wSum += weight
                }
                if (wSum <= 0.0) return@runCatching null
                val avgR = (rSum / wSum).toFloat() / 255f
                val avgG = (gSum / wSum).toFloat() / 255f
                val avgB = (bSum / wSum).toFloat() / 255f
                android.graphics.Color.RGBToHSV(
                    (avgR * 255f).toInt().coerceIn(0, 255),
                    (avgG * 255f).toInt().coerceIn(0, 255),
                    (avgB * 255f).toInt().coerceIn(0, 255),
                    hsv
                )
                hsv[1] = hsv[1].coerceAtMost(0.68f)
                hsv[2] = hsv[2].coerceIn(0.24f, 0.44f)
                Color(android.graphics.Color.HSVToColor(hsv))
            }.getOrNull()
        }
        extracted = color
    }
    return extracted ?: fallbackColor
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
    val animatedIdxState = animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = if (reduceMotion) tween(1) else spring(
            dampingRatio = 0.90f,
            stiffness = 780f
        ),
        label = "LiquidSlidingPillIndex"
    )
    val count = labels.size

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .liquidGlassContainer(colors = colors, shape = CircleShape, elevation = 0.dp)
            .padding(3.dp)
    ) {
        SoftLiquidDroplet(
            accentStart = colors.accentTint,
            accentEnd = colors.accentPrimary,
            modifier = Modifier
                .fillMaxWidth(1f / count.toFloat())
                .fillMaxHeight()
                .graphicsLayer {
                    val idxVal = animatedIdxState.value
                    val dist = kotlin.math.abs(idxVal - safeIndex.toFloat()).coerceIn(0f, 1f)
                    translationX = size.width * idxVal
                    scaleX = if (reduceMotion) 1f else 1f + dist * 0.10f
                    scaleY = if (reduceMotion) 1f else 1f - dist * 0.04f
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable { onSelect(idx) }
                        .semantics { role = Role.Tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isSelected) colors.onAccent else colors.textSecondary,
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
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, positionMsFlow, isPlaying, trackOffsetMs, bluetoothOffsetMs) {
        val adjust = trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            positionMsFlow.collect { rawPos ->
                val target = (rawPos + adjust).coerceAtLeast(0L)
                // Avoid tiny backward jitter when collector delivers a slightly older poll sample while playing forward.
                val cur = smoothPosMs.longValue
                if (!isPlaying || target >= cur || (cur - target) > 650L) {
                    smoothPosMs.longValue = target
                }
            }
        }
    }

    LaunchedEffect(lifecycleOwner, positionMsFlow, isPlaying, trackOffsetMs, bluetoothOffsetMs, throttleMs) {
        if (!isPlaying) return@LaunchedEffect
        val adjust = trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        val safeStepMs = throttleMs.coerceIn(16L, 250L)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastAnchorRaw = positionMsFlow.value
            var lastAnchorNano = System.nanoTime()
            while (true) {
                delay(safeStepMs)
                val nowNano = System.nanoTime()
                val latestRaw = positionMsFlow.value
                val jumpedFar = kotlin.math.abs(latestRaw - lastAnchorRaw) > 650L
                if (latestRaw != lastAnchorRaw) {
                    lastAnchorRaw = latestRaw
                    lastAnchorNano = nowNano
                }
                val elapsedMs = ((nowNano - lastAnchorNano) / 1_000_000L).coerceIn(0L, 260L)
                val extrapolated = (lastAnchorRaw + elapsedMs + adjust).coerceAtLeast(0L)
                smoothPosMs.longValue = if (jumpedFar || extrapolated >= smoothPosMs.longValue) {
                    extrapolated
                } else {
                    smoothPosMs.longValue
                }
            }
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
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, playbackState.state, playbackState.positionMs, lyricsState.trackOffsetMs, bluetoothOffsetMs, throttleMs) {
        val adjust = lyricsState.trackOffsetMs.toLong() - bluetoothOffsetMs.toLong()
        smoothPosMs.longValue = (playbackState.positionMs + adjust).coerceAtLeast(0L)
        if (playbackState.state == PlaybackLifecycleState.PLAYING) {
            val safeStepMs = throttleMs.coerceIn(16L, 250L)
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val basePos = playbackState.positionMs
                val startNano = System.nanoTime()
                while (true) {
                    delay(safeStepMs)
                    val elapsedMs = ((System.nanoTime() - startNano) / 1_000_000L).coerceIn(0L, 1_500L)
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
    return LrcParser.findActiveLyricIndex(lines, effectivePosMs)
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

private val PROFILE_AVATAR_COLORS = listOf(
    Color(0xFF1ED760), // Emerald
    Color(0xFFE85D4A), // Coral
    Color(0xFF4F8BFF), // Blue
    Color(0xFFA864F5), // Violet
    Color(0xFFF5A623), // Amber
    Color(0xFF26B8A6)  // Teal
)

fun profileAvatarColor(accentIndex: Int): Color {
    return PROFILE_AVATAR_COLORS[accentIndex.coerceIn(0, PROFILE_AVATAR_COLORS.lastIndex)]
}

fun profileAvatarOnColor(bg: Color): Color {
    return if (bg.luminance() > 0.42f) Color(0xFF000000) else Color(0xFFFFFFFF)
}

fun profileAvatarGradient(accentIndex: Int): List<Color> {
    val flat = profileAvatarColor(accentIndex)
    return listOf(flat, flat)
}

fun profileInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "Sp"
        parts.size == 1 -> parts[0].take(2).replaceFirstChar { it.uppercase() }
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}

private val GOOGLE_IMG_WH_REGEX = Regex("""=w\d+-h\d+""")
private val GOOGLE_IMG_S_REGEX = Regex("""=s\d+-""")

private fun optimizeArtworkUrlForSize(uri: String, targetPx: Int): String {
    if (!uri.contains("googleusercontent.com") && !uri.contains("ggpht.com")) return uri
    val bucket = when {
        targetPx <= 180 -> 256
        targetPx <= 360 -> 384
        else -> return uri
    }
    return uri
        .replace(GOOGLE_IMG_WH_REGEX, "=w$bucket-h$bucket")
        .replace(GOOGLE_IMG_S_REGEX, "=s$bucket-")
}

@Composable
fun SpofyArtworkImage(
    uri: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 52.dp,
    crossfade: Boolean = false
) {
    if (uri.isNullOrBlank()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = remember(sizeDp, density) { with(density) { sizeDp.roundToPx().coerceAtLeast(32) } }
    val request = remember(uri, sizePx, crossfade, context) {
        ImageRequest.Builder(context)
            .data(optimizeArtworkUrlForSize(uri, sizePx))
            .size(sizePx, sizePx)
            .precision(Precision.INEXACT)
            .crossfade(crossfade)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
fun PlaylistCollageArtwork(
    artworkUris: List<String>,
    size: Dp = 56.dp,
    cornerRadius: Dp = 6.dp,
    isMixed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    val distinct = remember(artworkUris) { artworkUris.filter { it.isNotBlank() }.distinct().take(4) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.surfaceMuted),
        contentAlignment = Alignment.Center
    ) {
        when {
            distinct.size >= 4 -> {
                val half = size / 2
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        SpofyArtworkImage(distinct[0], null, Modifier.weight(1f).fillMaxHeight(), half)
                        SpofyArtworkImage(distinct[1], null, Modifier.weight(1f).fillMaxHeight(), half)
                    }
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        SpofyArtworkImage(distinct[2], null, Modifier.weight(1f).fillMaxHeight(), half)
                        SpofyArtworkImage(distinct[3], null, Modifier.weight(1f).fillMaxHeight(), half)
                    }
                }
            }
            distinct.isNotEmpty() -> {
                SpofyArtworkImage(distinct[0], null, Modifier.fillMaxSize(), size)
            }
            else -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = if (isMixed) colors.accentPrimary else colors.textSecondary,
                    modifier = Modifier.size(size * 0.45f)
                )
            }
        }
    }
}

/**
 * Spotify Mix style color-coded Camelot Key pill (1A–12B outer B major / inner A minor).
 */
@Composable
fun CamelotKeyBadge(
    camelotKey: String,
    modifier: Modifier = Modifier
) {
    val bgColor = remember(camelotKey) { camelotBadgeColor(camelotKey) }
    val fgColor = remember(bgColor) {
        if (bgColor.luminance() > 0.17f) Color.Black else Color.White
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = camelotKey.uppercase(),
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            color = fgColor,
            maxLines = 1
        )
    }
}

fun camelotBadgeColor(camelotKey: String): Color {
    val normalized = camelotKey.trim().uppercase()
    if (normalized.isEmpty()) return Color(0xFF455A64)
    val isMajor = normalized.endsWith("B")
    val numPart = if (normalized.endsWith("A") || normalized.endsWith("B")) {
        normalized.dropLast(1)
    } else {
        normalized
    }
    val num = numPart.toIntOrNull() ?: return Color(0xFF455A64)
    return when (num) {
        1 -> if (isMajor) Color(0xFF5EEAD4) else Color(0xFF26B8A6)   // Mint / Teal
        2 -> if (isMajor) Color(0xFF6EE77B) else Color(0xFF2ECC71)   // Green
        3 -> if (isMajor) Color(0xFFA3E635) else Color(0xFF76C442)   // Yellow-green
        4 -> if (isMajor) Color(0xFFFDE047) else Color(0xFFE5C035)   // Yellow / Amber
        5 -> if (isMajor) Color(0xFFFDBA74) else Color(0xFFF59238)   // Orange
        6 -> if (isMajor) Color(0xFFFCA5A5) else Color(0xFFEE7674)   // Coral / Peach
        7 -> if (isMajor) Color(0xFFF9A8D4) else Color(0xFFF264A0)   // Pink / Magenta
        8 -> if (isMajor) Color(0xFFF0ABFC) else Color(0xFFC665DC)   // Rose-pink / Lavender
        9 -> if (isMajor) Color(0xFFC4B5FD) else Color(0xFF8E7AF5)   // Purple / Violet
        10 -> if (isMajor) Color(0xFF93C5FD) else Color(0xFF5390F5)  // Periwinkle / Blue
        11 -> if (isMajor) Color(0xFF7DD3FC) else Color(0xFF38BDF8)  // Sky-blue
        12 -> if (isMajor) Color(0xFF67E8F9) else Color(0xFF22B8CF)  // Cyan / Aqua
        else -> Color(0xFF455A64)
    }
}

/**
 * Brushed-metal CDJ platter Play FAB encircled by a glowing Spotify neon-green ring halo,
 * matching Spotify's Mixed Playlist hero & sticky Play button.
 */
@Composable
fun MixedPlayFab(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    val neonGreen = Color(0xFF1ED760)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .drawWithCache {
                val outerR = (this.size.minDimension / 2f).coerceAtLeast(1f)
                val haloBrush = Brush.radialGradient(
                    colors = listOf(neonGreen.copy(alpha = 0.90f), neonGreen.copy(alpha = 0.35f), Color.Transparent),
                    radius = outerR
                )
                val discBrush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF3A3F42),
                        Color(0xFF8F969B),
                        Color(0xFF202326),
                        Color(0xFF6F767B),
                        Color(0xFF1A1C1E),
                        Color(0xFF3A3F42)
                    )
                )
                val ringStroke = Stroke(width = 2.6.dp.toPx())
                onDrawBehind {
                    drawCircle(brush = haloBrush, radius = outerR)
                    drawCircle(brush = discBrush, radius = outerR * 0.80f)
                    drawCircle(color = neonGreen, radius = outerR * 0.86f, style = ringStroke)
                    drawCircle(color = Color.White.copy(alpha = 0.25f), radius = outerR * 0.78f, style = Stroke(1.dp.toPx()))
                }
            }
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (isPlaying) "Jeda Mixed playlist" else "Putar Mixed playlist"
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

@Composable
fun ProfileAvatarImageOrLogo(
    avatarPath: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedFile = remember(avatarPath, context) {
        avatarPath?.takeIf { it.isNotBlank() }?.let { raw ->
            val f = java.io.File(raw)
            if (f.isFile && f.length() > 0L && com.spofy.app.core.security.SecurityGuard.isWithinDirectory(context.filesDir, f)) f else null
        }
    }
    if (resolvedFile != null) {
        val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
        AsyncImage(
            model = remember(resolvedFile, sizePx) {
                ImageRequest.Builder(context)
                    .data(resolvedFile)
                    .size(sizePx, sizePx)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.spofy_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    }
}

@Composable
fun ProfileAvatarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    profileName: String = "Spofy",
    accentIndex: Int = 0,
    avatarPath: String? = null
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "Buka menu profil"
            },
        contentAlignment = Alignment.Center
    ) {
        ProfileAvatarImageOrLogo(
            avatarPath = avatarPath,
            size = 34.dp
        )
    }
}

/**
 * Draw-phase only equalizer bars (0 recompositions & 0 relayouts per frame at 120Hz).
 */
@Composable
fun MiniEqualizerBars(
    color: Color,
    isAnimating: Boolean = LocalIsPlaybackPlaying.current,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val coveredByOverlay = LocalIsOverlayCoveringMainContent.current
    val activeAnim = isAnimating && !reduceMotion && !coveredByOverlay
    val infinite = if (activeAnim) rememberInfiniteTransition(label = "MiniEqBars") else null
    val b1State = infinite?.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val b2State = infinite?.animateFloat(
        initialValue = 0.90f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val b3State = infinite?.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )

    Canvas(modifier = modifier.size(13.dp)) {
        val barW = 2.8.dp.toPx()
        val gap = (size.width - barW * 3f) / 2f
        val r = CornerRadius(barW / 2f, barW / 2f)
        val f1 = (b1State?.value ?: 0.22f).coerceIn(0.20f, 1f)
        val f2 = (b2State?.value ?: 0.22f).coerceIn(0.20f, 1f)
        val f3 = (b3State?.value ?: 0.22f).coerceIn(0.20f, 1f)

        val h1 = size.height * f1
        val h2 = size.height * f2
        val h3 = size.height * f3
        drawRoundRect(color, Offset(0f, size.height - h1), Size(barW, h1), r)
        drawRoundRect(color, Offset(barW + gap, size.height - h2), Size(barW, h2), r)
        drawRoundRect(color, Offset((barW + gap) * 2f, size.height - h3), Size(barW, h3), r)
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
    horizontalPadding: Dp = 12.dp,
    onArtistClick: ((String) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    trailingActionAfterMore: (@Composable () -> Unit)? = null
) {
    val colors = LocalSpofyColors.current
    val titleColor = if (isActive) colors.accentPrimary else colors.textPrimary
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPlay)
                .padding(horizontal = horizontalPadding, vertical = 10.dp),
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
                if (track.artworkUri.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    SpofyArtworkImage(
                        uri = track.artworkUri,
                        contentDescription = null,
                        sizeDp = 52.dp,
                        crossfade = false,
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
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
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

            if (trailingAction != null) {
                trailingAction()
            }

            IconButton(
                onClick = onMore,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Opsi lagu ${track.title}",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (trailingActionAfterMore != null) {
                trailingActionAfterMore()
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
    val isDark = colors.background.luminance() < 0.5f
    Surface(
        color = if (isDark) Color(0xFF1F1F1F) else colors.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(44.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold)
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
fun SpofyConfirmDialog(
    title: String,
    confirmLabel: String,
    dismissLabel: String = "Batal",
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    val isDark = colors.background.luminance() < 0.5f
    val containerBg = if (isDark) Color(0xFF1F1F1F) else colors.surface
    val dismissBg = if (isDark) Color(0xFF282828) else colors.surfaceMuted
    val confirmBg = if (isDestructive) colors.errorPrimary else colors.accentPrimary
    val confirmFg = if (isDestructive) colors.onErrorPrimary else colors.onAccent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = containerBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                content()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(dismissBg)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dismissLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(confirmBg)
                            .tactileClickable(reduceMotion = reduceMotion, onClick = onConfirm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = confirmFg
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingSkeletonList(count: Int = 5) {
    val colors = LocalSpofyColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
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
