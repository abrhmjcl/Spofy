package com.spofy.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyPalette
import com.spofy.app.core.design.SpofyTheme
import com.spofy.app.core.design.supportsNativeGlassBlur
import kotlin.math.roundToInt

class SpofyApplication : Application()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var darkTheme by remember { mutableStateOf(true) }
            SpofyTheme(darkTheme = darkTheme) {
                SpofyResponsiveShell(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme }
                )
            }
        }
    }
}

private enum class SpofyDestination(
    val label: String,
    val icon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home),
    SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    STUDIO("Studio", Icons.Rounded.Equalizer)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpofyResponsiveShell(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    val destinations = SpofyDestination.entries

    var selectedTab by remember { mutableIntStateOf(0) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableIntStateOf(0) }
    var eqBandsDb by remember { mutableStateOf(FloatArray(5) { 0f }) }
    var loudnessNormEnabled by remember { mutableStateOf(true) }
    var bluetoothOffsetMs by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val isCompact = maxWidth < 600.dp
        val isWide = maxWidth >= 840.dp

        if (isCompact) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                WorkspaceContentPane(
                    destination = destinations[selectedTab],
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onOpenDiagnostics = { showDiagnosticsSheet = true },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    selectedFilter = selectedFilter,
                    onSelectFilter = { selectedFilter = it },
                    reduceMotion = reduceMotion,
                    bottomReserve = 148.dp,
                    modifier = Modifier.fillMaxSize()
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FloatingGlassMiniPlayerDock(
                        colors = colors,
                        reduceMotion = reduceMotion,
                        onOpenDiagnostics = { showDiagnosticsSheet = true }
                    )
                    FloatingLiquidGlassBottomBar(
                        destinations = destinations,
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                        colors = colors,
                        reduceMotion = reduceMotion
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FloatingLiquidGlassRail(
                    destinations = destinations,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    colors = colors,
                    reduceMotion = reduceMotion
                )

                WorkspaceContentPane(
                    destination = destinations[selectedTab],
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onOpenDiagnostics = { showDiagnosticsSheet = true },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    selectedFilter = selectedFilter,
                    onSelectFilter = { selectedFilter = it },
                    reduceMotion = reduceMotion,
                    bottomReserve = 24.dp,
                    modifier = Modifier.weight(if (isWide) 1.08f else 1f)
                )

                if (isWide) {
                    WideNowPlayingAndLyricsPane(
                        colors = colors,
                        bluetoothOffsetMs = bluetoothOffsetMs.roundToInt(),
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        modifier = Modifier
                            .weight(0.92f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    if (showDiagnosticsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDiagnosticsSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            DiagnosticsAndEqSheetContent(
                colors = colors,
                eqBandsDb = eqBandsDb,
                onBandChange = { idx, value ->
                    val updated = eqBandsDb.copyOf()
                    updated[idx] = value
                    eqBandsDb = DspMathEngine.clampEqBands(updated)
                },
                loudnessNormEnabled = loudnessNormEnabled,
                onLoudnessToggle = { loudnessNormEnabled = it },
                bluetoothOffsetMs = bluetoothOffsetMs,
                onBluetoothOffsetChange = { bluetoothOffsetMs = it },
                onClose = { showDiagnosticsSheet = false }
            )
        }
    }
}

@Composable
private fun WorkspaceContentPane(
    destination: SpofyDestination,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedFilter: Int,
    onSelectFilter: (Int) -> Unit,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = destination.label,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "EQ and Signal Path",
                        tint = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (darkTheme) "Switch to Light Theme" else "Switch to OLED Dark Theme",
                        tint = colors.accentPrimary
                    )
                }
            }
        }

        AnimatedContent(
            targetState = destination,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.985f, animationSpec = tween(240))) togetherWith
                        fadeOut(tween(160))
                }
            },
            label = "tabContent"
        ) { activeTab ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomReserve
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (activeTab) {
                    SpofyDestination.HOME -> {
                        item(key = "home-filter") {
                            val filters = listOf("Songs Only", "Albums", "Include Videos")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                filters.forEachIndexed { idx, label ->
                                    FilterChip(
                                        selected = selectedFilter == idx,
                                        onClick = { onSelectFilter(idx) },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.accentTint,
                                            selectedLabelColor = colors.onAccentTint
                                        )
                                    )
                                }
                            }
                        }
                        item(key = "home-card") {
                            SectionSurfaceCard(
                                title = "YouTube Music Catalog (Phase 2)",
                                subtitle = "InnerTube / NewPipeExtractor client will populate official Songs, Albums, and Charts here.",
                                badgeText = "Phase 1 Shell",
                                colors = colors
                            )
                        }
                    }

                    SpofyDestination.SEARCH -> {
                        item(key = "search-input") {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                label = { Text("Search artists, songs, or local tracks") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        item(key = "search-state") {
                            val stateMessage = if (searchQuery.isBlank()) {
                                "Enter an artist or song title. Local Room search escapes SQL wildcards automatically."
                            } else {
                                "Query prepared for \"$searchQuery\" (YouTube Music + Local Room connectors arrive in Phase 2)."
                            }
                            SectionSurfaceCard(
                                title = "Unified Search",
                                subtitle = stateMessage,
                                badgeText = "320 ms Debounce",
                                colors = colors
                            )
                        }
                    }

                    SpofyDestination.LIBRARY -> {
                        item(key = "library-card") {
                            SectionSurfaceCard(
                                title = "Local SAF & 2-Level Hex Cache",
                                subtitle = "MediaStore/SAF scanner and pinned offline downloads store verified tracks without altering original files.",
                                badgeText = "Non-Destructive",
                                colors = colors
                            )
                        }
                    }

                    SpofyDestination.STUDIO -> {
                        item(key = "studio-card") {
                            SectionSurfaceCard(
                                title = "Dual-Deck Mixer & Vocal Reducer (Phase 3)",
                                subtitle = "Non-DRM Opus/AAC and local tracks route to Deck A + Deck B with Equal-Power / EQ Bass-Swap and -0.3 dBFS soft limiter.",
                                badgeText = "Coming in Phase 3",
                                colors = colors
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionSurfaceCard(
    title: String,
    subtitle: String,
    badgeText: String,
    colors: SpofyPalette
) {
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accentTint)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onAccentTint
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun FloatingGlassMiniPlayerDock(
    colors: SpofyPalette,
    reduceMotion: Boolean,
    onOpenDiagnostics: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(22.dp))
            .tactileClickable(reduceMotion = reduceMotion, onClick = onOpenDiagnostics)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accentTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = colors.onAccentTint
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "No track playing",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Tap to inspect EQ & Bluetooth sync",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = "Audio settings",
            tint = colors.accentPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun FloatingLiquidGlassBottomBar(
    destinations: List<SpofyDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    colors: SpofyPalette,
    reduceMotion: Boolean
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassContainer(colors = colors, shape = CircleShape)
            .padding(6.dp)
    ) {
        val tabWidth = maxWidth / destinations.size
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = if (reduceMotion) {
                tween(120)
            } else {
                spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "pillOffset"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .height(48.dp)
                .clip(CircleShape)
                .background(colors.accentTint)
                .border(0.75.dp, colors.accentPrimary.copy(alpha = 0.45f), CircleShape)
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            destinations.forEachIndexed { idx, dest ->
                val isSelected = selectedIndex == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .tactileClickable(reduceMotion = reduceMotion, onClick = { onSelect(idx) }),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = if (isSelected) colors.onAccentTint else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (isSelected) {
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onAccentTint,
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
private fun FloatingLiquidGlassRail(
    destinations: List<SpofyDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    colors: SpofyPalette,
    reduceMotion: Boolean
) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(28.dp))
            .padding(vertical = 14.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        destinations.forEachIndexed { idx, dest ->
            val isSelected = selectedIndex == idx
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) colors.accentTint else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                0.75.dp,
                                colors.accentPrimary.copy(alpha = 0.45f),
                                RoundedCornerShape(18.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    }
                    .tactileClickable(reduceMotion = reduceMotion, onClick = { onSelect(idx) }),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = dest.icon,
                    contentDescription = dest.label,
                    tint = if (isSelected) colors.onAccentTint else colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = dest.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) colors.onAccentTint else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WideNowPlayingAndLyricsPane(
    colors: SpofyPalette,
    bluetoothOffsetMs: Int,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surface)
    ) {
        val backdropModifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.accentTint.copy(alpha = 0.65f), colors.surface)
                )
            )
            .let { if (supportsNativeGlassBlur()) it.blur(28.dp) else it }

        Box(modifier = backdropModifier)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.glassTextScrim.copy(alpha = 0.35f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Now Playing & Karaoke",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Synced GPU lyrics and Media3 session controls appear here when a track is selected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(22.dp))
                    .tactileClickable(reduceMotion = LocalReduceMotion.current, onClick = onOpenDiagnostics)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = colors.accentPrimary
                    )
                    Text(
                        text = "BT Offset: ${bluetoothOffsetMs} ms",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                }
                Text(
                    text = "Calibrate",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsAndEqSheetContent(
    colors: SpofyPalette,
    eqBandsDb: FloatArray,
    onBandChange: (Int, Float) -> Unit,
    loudnessNormEnabled: Boolean,
    onLoudnessToggle: (Boolean) -> Unit,
    bluetoothOffsetMs: Float,
    onBluetoothOffsetChange: (Float) -> Unit,
    onClose: () -> Unit
) {
    val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
                    text = "Signal Path",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = "Idle -> Float32 AudioProcessor Ready -> Device Output",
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
                Text(
                    text = "ReplayGain (-14.0 LUFS)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Clamped to -1.0 dBTP headroom",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = loudnessNormEnabled,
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
                    text = "Bluetooth Audio Offset",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "${bluetoothOffsetMs.roundToInt()} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentPrimary
                )
            }
            Slider(
                value = bluetoothOffsetMs,
                onValueChange = onBluetoothOffsetChange,
                valueRange = 0f..600f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accentPrimary,
                    activeTrackColor = colors.accentPrimary
                )
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        bandLabels.forEachIndexed { idx, freq ->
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
                    value = eqBandsDb[idx],
                    onValueChange = { onBandChange(idx, it) },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentPrimary,
                        activeTrackColor = colors.accentPrimary
                    )
                )
                Text(
                    text = "${eqBandsDb[idx].roundToInt()} dB",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.width(46.dp)
                )
            }
        }
    }
}

private fun Modifier.liquidGlassContainer(
    colors: SpofyPalette,
    shape: Shape
): Modifier {
    val fill = if (supportsNativeGlassBlur()) {
        colors.glassContainerTint
    } else {
        colors.glassContainerFallback
    }
    val specularBorder = BorderStroke(
        width = 0.75.dp,
        brush = Brush.linearGradient(
            listOf(colors.glassSpecularStart, colors.glassSpecularEnd)
        )
    )
    return this
        .shadow(elevation = 8.dp, shape = shape, clip = false)
        .clip(shape)
        .background(fill)
        .border(specularBorder, shape)
}

private fun Modifier.tactileClickable(
    reduceMotion: Boolean,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.97f else 1.0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.72f else 1.0f,
        animationSpec = tween(110),
        label = "pressAlpha"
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
            onClick = onClick
        )
}
