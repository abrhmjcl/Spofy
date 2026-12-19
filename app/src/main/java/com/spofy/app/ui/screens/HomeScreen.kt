package com.spofy.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.HomeFilterMode
import com.spofy.app.ui.HomeUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.LiquidAnimatedPillButton
import com.spofy.app.ui.components.LoadingSkeletonList
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.tactileClickable

@Composable
fun HomeScreen(
    homeState: HomeUiState,
    chartRegion: String,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onSelectFilter: (HomeFilterMode) -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenOfflineLibrary: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current

    val listStateHeaderMod = homeState.filterMode
    AnimatedContent(
        targetState = Triple(
            homeState.isLoading && homeState.tracks.isEmpty(),
            homeState.errorMessage != null && homeState.tracks.isEmpty(),
            listStateHeaderMod
        ),
        transitionSpec = {
            if (reduceMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
            else fadeIn(tween(180)) togetherWith fadeOut(tween(130))
        },
        label = "homeContentTransition",
        modifier = Modifier.fillMaxSize()
    ) { (showSkeleton, showError, mode) ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 6.dp,
                bottom = bottomReserve
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "home-filter-pills") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val filterChips = listOf(
                        Triple("Semua", homeState.filterMode == HomeFilterMode.SONGS_ONLY) {
                            onSelectFilter(HomeFilterMode.SONGS_ONLY)
                        },
                        Triple("Personal Top", homeState.filterMode == HomeFilterMode.PERSONAL_TOP) {
                            onSelectFilter(HomeFilterMode.PERSONAL_TOP)
                        },
                        Triple("Tersimpan", homeState.filterMode == HomeFilterMode.VIDEOS_REMIX) {
                            onSelectFilter(HomeFilterMode.VIDEOS_REMIX)
                        }
                    )
                    items(filterChips.size) { i ->
                        val (label, selected, onClick) = filterChips[i]
                        LiquidAnimatedPillButton(
                            label = label,
                            selected = selected,
                            reduceMotion = reduceMotion,
                            onClick = onClick
                        )
                    }

                    val regions = listOf("ID" to "Chart ID", "US" to "Chart US", "GLOBAL" to "Global")
                    items(regions.size) { i ->
                        val (reg, label) = regions[i]
                        val selected = chartRegion == reg && homeState.filterMode != HomeFilterMode.PERSONAL_TOP
                        LiquidAnimatedPillButton(
                            label = label,
                            selected = selected,
                            reduceMotion = reduceMotion,
                            useMutedSelectedStyle = true,
                            onClick = { onSelectRegion(reg) }
                        )
                    }
                }
            }

            if (homeState.isOfflineFallback) {
                item(key = "home-offline-banner") {
                    Surface(
                        color = colors.surfaceMuted,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Menampilkan katalog tersimpan (Mode Offline)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRefresh,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Muat Ulang", color = colors.accentPrimary)
                            }
                        }
                    }
                }
            }

            if (showError && homeState.errorMessage != null) {
                item(key = "home-error") {
                    ErrorStateCard(
                        message = homeState.errorMessage,
                        onRetry = onRefresh
                    )
                }
            } else if (showSkeleton) {
                item(key = "home-loading") {
                    LoadingSkeletonList(count = 6)
                }
            } else {
                when (mode) {
                    HomeFilterMode.PERSONAL_TOP -> {
                        if (homeState.personalTop.isEmpty()) {
                            item(key = "personal-empty") {
                                EmptyStateCard(
                                    title = "Belum ada Personal Top",
                                    message = "Putar lagu minimal 30 detik (atau 50% durasi) agar riwayat dengar lokal tercatat otomatis.",
                                    icon = Icons.Rounded.Album
                                )
                            }
                        } else {
                            item(key = "personal-list-container") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        homeState.personalTop.forEachIndexed { idx, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "%02d. %s".format(idx + 1, row.title),
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = colors.textPrimary
                                                    )
                                                    Text(
                                                        text = "${row.artist} · ${row.playCount}x diputar (${formatDurationClock(row.totalListenMs)})",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                            if (idx < homeState.personalTop.lastIndex) {
                                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HomeFilterMode.SONGS_ONLY, HomeFilterMode.VIDEOS_REMIX -> {
                        val list = homeState.tracks.distinctBy { it.id }
                        if (list.isEmpty()) {
                            item(key = "home-empty") {
                                EmptyStateCard(
                                    title = "Katalog belum dimuat",
                                    message = "Muat ulang chart atau cari artis favorit di tab Cari.",
                                    actionLabel = "Muat Chart",
                                    onAction = onRefresh
                                )
                            }
                        } else {
                            item(key = "home-quick-grid") {
                                val quickTracks = list.take(5)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        QuickShortcutCard(
                                            title = "Lagu Offline & Favorit",
                                            artworkUri = null,
                                            isLikedCard = true,
                                            isActive = false,
                                            reduceMotion = reduceMotion,
                                            onClick = onOpenOfflineLibrary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val first = quickTracks.getOrNull(0)
                                        if (first != null) {
                                            QuickShortcutCard(
                                                title = first.title,
                                                artworkUri = first.artworkUri,
                                                isLikedCard = false,
                                                isActive = first.id == activeTrackId,
                                                reduceMotion = reduceMotion,
                                                onClick = { onPlayTrack(first, list) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Box(modifier = Modifier.weight(1f))
                                        }
                                    }

                                    val pairs = quickTracks.drop(1).chunked(2)
                                    pairs.forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { tr ->
                                                QuickShortcutCard(
                                                    title = tr.title,
                                                    artworkUri = tr.artworkUri,
                                                    isLikedCard = false,
                                                    isActive = tr.id == activeTrackId,
                                                    reduceMotion = reduceMotion,
                                                    onClick = { onPlayTrack(tr, list) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) {
                                                Box(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "home-editorial-header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Inilah Top Charts ($chartRegion)!",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    TextButton(
                                        onClick = onRefresh,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(
                                            text = if (homeState.isLoading) "Memuat..." else "Refresh",
                                            color = colors.accentPrimary
                                        )
                                    }
                                }
                            }

                            item(key = "home-editorial-carousel") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    val featured = list.take(8)
                                    items(featured.size, key = { idx -> "feat_${idx}_${featured[idx].id}" }) { idx ->
                                        val tr = featured[idx]
                                        val isCurrent = tr.id == activeTrackId
                                        Column(
                                            modifier = Modifier
                                                .width(152.dp)
                                                .tactileClickable(reduceMotion) { onPlayTrack(tr, list) },
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(152.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.surfaceMuted),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                                if (!tr.artworkUri.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = tr.artworkUri,
                                                        contentDescription = tr.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(colors.glassTextScrim)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "#${idx + 1}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = if (isCurrent) colors.accentPrimary else colors.textPrimary
                                                    )
                                                }
                                            }
                                            Text(
                                                text = tr.title,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tr.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .tactileClickable(reduceMotion) { onOpenArtist(tr.artist) }
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "home-tracks-header") {
                                Text(
                                    text = "Daftar Hits & Putar Sekarang",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            itemsIndexed(
                                items = list,
                                key = { idx, item -> "row_${idx}_${item.id}" }
                            ) { idx, track ->
                                Surface(
                                    color = colors.surface,
                                    shape = when {
                                        list.size == 1 -> RoundedCornerShape(14.dp)
                                        idx == 0 -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                                        idx == list.lastIndex -> RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                                        else -> RoundedCornerShape(0.dp)
                                    }
                                ) {
                                    TrackRowItem(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        reduceMotion = reduceMotion,
                                        rankLabel = "%02d".format(idx + 1),
                                        onPlay = { onPlayTrack(track, list) },
                                        onMore = { onOpenTrackActions(track) },
                                        onArtistClick = onOpenArtist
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

@Composable
private fun QuickShortcutCard(
    title: String,
    artworkUri: String?,
    isLikedCard: Boolean,
    isActive: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current

    Surface(
        color = if (isActive) colors.accentPrimary.copy(alpha = 0.22f) else colors.surfaceMuted,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .height(54.dp)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLikedCard) {
                LikedGradientSquareBadge(size = 54.dp, cornerRadius = 6.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                        .background(colors.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    if (!artworkUri.isNullOrBlank()) {
                        AsyncImage(
                            model = artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (isActive) colors.accentPrimary else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}
