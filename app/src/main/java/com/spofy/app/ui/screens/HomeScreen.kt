package com.spofy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.ui.HomeFilterMode
import com.spofy.app.ui.HomeRecommendationItem
import com.spofy.app.ui.HomeTasteRotation
import com.spofy.app.ui.HomeUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.LoadingSkeletonList
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.PlaylistCollageArtwork
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatDurationClock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    homeState: HomeUiState,
    chartRegion: String,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    profileName: String = "Spofy",
    profileAvatarAccent: Int = 0,
    playlists: List<PlaylistEntity> = emptyList(),
    playlistTracksMap: Map<String, List<PlaylistTrackRow>> = emptyMap(),
    recentHistory: List<RecentHistoryRow> = emptyList(),
    favoriteTracks: List<TrackEntity> = emptyList(),
    favoriteTrackIds: Set<String> = emptySet(),
    offlineAssets: List<OfflineAssetRow> = emptyList(),
    localTracks: List<TrackEntity> = emptyList(),
    listState: LazyListState = rememberLazyListState(),
    onOpenDrawer: () -> Unit = {},
    onOpenEq: () -> Unit = {},
    onSelectFilter: (HomeFilterMode) -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayTopTrack: (PersonalTopRow) -> Unit = {},
    onOpenTrackActions: (TrackEntity) -> Unit,
    onToggleFavoriteTrack: (TrackEntity) -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit = {},
    onOpenPlaylist: (String) -> Unit = {},
    onOpenRecents: () -> Unit = {},
    onOpenOfflineLibrary: () -> Unit = {},
    onOpenFavorites: () -> Unit = onOpenOfflineLibrary,
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current

    val filterModes = remember {
        listOf(
            HomeFilterMode.SONGS_ONLY,
            HomeFilterMode.PERSONAL_TOP,
            HomeFilterMode.VIDEOS_REMIX
        )
    }
    val filterLabels = remember { listOf("Semua", "Top Saya", "Tersimpan") }
    val regionCodes = remember { listOf("ID", "US", "GLOBAL") }
    val regionLabels = remember { listOf("ID", "US", "Global") }

    val uniqueTracks = remember(homeState.tracks) { homeState.tracks.distinctBy { it.id } }
    val popularArtists = remember(uniqueTracks) {
        uniqueTracks
            .filter { it.artist.isNotBlank() && it.artist != "Unknown Artist" && !it.artworkUri.isNullOrBlank() }
            .distinctBy { it.artist.lowercase() }
            .take(12)
    }
    val uniqueRecents = remember(recentHistory) {
        recentHistory
            .distinctBy { it.track.id }
            .take(12)
    }
    val savedTracks = remember(favoriteTracks, localTracks, offlineAssets, uniqueTracks) {
        val offlineIds = offlineAssets
            .filter { it.asset.status == com.spofy.app.data.db.OfflineStatus.CACHED_VERIFIED }
            .map { it.asset.trackId }
            .toSet()
        val offlineFromAssets = offlineAssets
            .filter { it.asset.trackId in offlineIds }
            .map { row ->
                TrackEntity(
                    id = row.asset.trackId,
                    sourceType = com.spofy.app.data.db.SourceType.YT_MUSIC,
                    externalId = row.asset.trackId.removePrefix("ytm:"),
                    title = row.title,
                    artist = row.artist,
                    album = row.album,
                    durationMs = row.durationMs,
                    codec = row.codec,
                    sampleRateHz = 48_000,
                    bitDepth = 16,
                    bitrateKbps = row.bitrateKbps,
                    isLossless = false,
                    streamOrUri = row.asset.localCachePath,
                    artworkUri = row.artworkUri,
                    updatedAtMs = row.asset.lastAccessedMs
                )
            }
        (favoriteTracks + localTracks + offlineFromAssets).distinctBy { it.id }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Spotify-parity 1-row inline sticky header: Avatar + Filter Pills + compact EQ trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProfileAvatarButton(
                onClick = onOpenDrawer,
                profileName = profileName,
                accentIndex = profileAvatarAccent
            )
            val chipScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(chipScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectedFilterIdx = filterModes.indexOf(homeState.filterMode).coerceAtLeast(0)
                LiquidGlidingPillRow(
                    labels = filterLabels,
                    selectedIndex = selectedFilterIdx,
                    reduceMotion = reduceMotion,
                    autoScrollState = chipScrollState,
                    onSelect = { idx -> onSelectFilter(filterModes[idx]) },
                    pillHeight = 36.dp,
                    horizontalSpacing = 7.dp
                )
            }
            IconButton(
                onClick = onOpenEq,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Equalizer,
                    contentDescription = "Equalizer",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        val showSkeleton = homeState.isLoading && homeState.tracks.isEmpty() && homeState.filterMode == HomeFilterMode.SONGS_ONLY
        val showError = homeState.errorMessage != null && homeState.tracks.isEmpty() && homeState.filterMode == HomeFilterMode.SONGS_ONLY

        PullToRefreshBox(
            isRefreshing = homeState.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f).fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomReserve
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (homeState.isOfflineFallback) {
                    item(key = "home-offline-banner", contentType = "banner") {
                        Surface(
                            color = colors.surfaceMuted,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Menampilkan katalog tersimpan (Mode Offline)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefresh) {
                                    Text("Muat Ulang", color = colors.accentPrimary)
                                }
                            }
                        }
                    }
                }

                when (homeState.filterMode) {
                    HomeFilterMode.PERSONAL_TOP -> {
                        if (homeState.personalTop.isEmpty()) {
                            item(key = "personal-empty", contentType = "empty") {
                                EmptyStateCard(
                                    title = "Belum ada Personal Top",
                                    message = "Putar lagu minimal 20-30 detik agar lagu favoritmu otomatis tercatat dan bisa langsung diputar dari sini.",
                                    icon = Icons.Rounded.Album
                                )
                            }
                        } else {
                            item(key = "personal-hdr", contentType = "header") {
                                Text(
                                    text = "Paling Sering Diputar (30 Hari)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                            itemsIndexed(
                                items = homeState.personalTop,
                                key = { _, row -> "pt_${row.trackId}" },
                                contentType = { _, _ -> "personal_top_row" }
                            ) { idx, row ->
                                val isCurrent = row.trackId == activeTrackId
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayTopTrack(row) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "%02d".format(idx + 1),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isCurrent) colors.accentPrimary else colors.textSecondary
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                            SpofyArtworkImage(row.artworkUri, null, Modifier.fillMaxSize(), 48.dp)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.title,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${row.artist} · ${row.playCount}× · ${formatDurationClock(row.totalListenMs)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isCurrent) {
                                            MiniEqualizerBars(color = colors.accentPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HomeFilterMode.VIDEOS_REMIX -> {
                        if (savedTracks.isEmpty() && offlineAssets.isEmpty()) {
                            item(key = "saved-empty", contentType = "empty") {
                                EmptyStateCard(
                                    title = "Belum ada lagu tersimpan",
                                    message = "Sukai lagu, unduh offline, atau pindai audio lokal agar muncul di filter Tersimpan.",
                                    actionLabel = "Buka Koleksi",
                                    onAction = onOpenOfflineLibrary
                                )
                            }
                        } else {
                            item(key = "saved-hdr", contentType = "header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Disukai & Audio Lokal (${savedTracks.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    TextButton(onClick = onOpenOfflineLibrary) {
                                        Text("Offline (${offlineAssets.size})", color = colors.accentPrimary)
                                    }
                                }
                            }
                            items(
                                items = savedTracks,
                                key = { "saved_${it.id}" },
                                contentType = { "track_row" }
                            ) { track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    horizontalPadding = 0.dp,
                                    onPlay = { onPlayTrack(track, savedTracks) },
                                    onMore = { onOpenTrackActions(track) },
                                    onArtistClick = onOpenArtist
                                )
                            }
                        }
                    }

                    HomeFilterMode.SONGS_ONLY -> {
                        if (showError) {
                            item(key = "home-error-region", contentType = "pills") {
                                HomeRegionSelectorRow(
                                    regionCodes = regionCodes,
                                    regionLabels = regionLabels,
                                    chartRegion = chartRegion,
                                    reduceMotion = reduceMotion,
                                    onSelectRegion = onSelectRegion
                                )
                            }
                            item(key = "home-error", contentType = "error") {
                                ErrorStateCard(message = homeState.errorMessage, onRetry = onRefresh)
                            }
                        } else if (showSkeleton) {
                            item(key = "home-loading", contentType = "skeleton") {
                                LoadingSkeletonList(count = 6)
                            }
                        } else if (uniqueTracks.isEmpty()) {
                            item(key = "home-empty-region", contentType = "pills") {
                                HomeRegionSelectorRow(
                                    regionCodes = regionCodes,
                                    regionLabels = regionLabels,
                                    chartRegion = chartRegion,
                                    reduceMotion = reduceMotion,
                                    onSelectRegion = onSelectRegion
                                )
                            }
                            item(key = "home-empty", contentType = "empty") {
                                EmptyStateCard(
                                    title = "Katalog belum dimuat",
                                    message = "Tarik layar ke bawah atau muat ulang chart.",
                                    actionLabel = "Muat Chart",
                                    onAction = onRefresh
                                )
                            }
                        } else {
                            // 1. Spotify 2x3 Quick-Pick Grid (Liked Songs + user playlists + recent tracks)
                            item(key = "home-quick-grid", contentType = "quick_grid") {
                                val quickItems = remember(playlists, playlistTracksMap, uniqueRecents, uniqueTracks) {
                                    buildList<QuickPickEntry> {
                                        add(QuickPickEntry.Liked)
                                        playlists.take(2).forEach { pl ->
                                            val plTracks = playlistTracksMap[pl.id].orEmpty()
                                            add(
                                                QuickPickEntry.Playlist(
                                                    id = pl.id,
                                                    title = pl.name,
                                                    isMixed = pl.automixEnabled,
                                                    artworks = plTracks.mapNotNull { it.track.artworkUri }
                                                )
                                            )
                                        }
                                        val addedTrackIds = mutableSetOf<String>()
                                        // Prioritize tracks the user actually clicked/played most recently
                                        for (row in uniqueRecents) {
                                            if (size >= 6) break
                                            if (addedTrackIds.add(row.track.id)) {
                                                add(QuickPickEntry.Track(row.track))
                                            }
                                        }
                                        // Backfill remaining slots from charts only when history has fewer items
                                        for (tr in uniqueTracks) {
                                            if (size >= 6) break
                                            if (addedTrackIds.add(tr.id)) {
                                                add(QuickPickEntry.Track(tr))
                                            }
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    quickItems.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { entry ->
                                                when (entry) {
                                                    QuickPickEntry.Liked -> QuickShortcutCard(
                                                        title = "Lagu yang Disukai",
                                                        artworkUri = null,
                                                        isLikedCard = true,
                                                        isActive = false,
                                                        isMixed = false,
                                                        onClick = onOpenFavorites,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    is QuickPickEntry.Playlist -> QuickShortcutCard(
                                                        title = entry.title,
                                                        artworkUri = entry.artworks.firstOrNull(),
                                                        isLikedCard = false,
                                                        isActive = false,
                                                        isMixed = entry.isMixed,
                                                        onClick = { onOpenPlaylist(entry.id) },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    is QuickPickEntry.Track -> QuickShortcutCard(
                                                        title = entry.track.title,
                                                        artworkUri = entry.track.artworkUri,
                                                        isLikedCard = false,
                                                        isActive = entry.track.id == activeTrackId,
                                                        isMixed = false,
                                                        onClick = { onPlayTrack(entry.track, emptyList()) },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            if (pair.size == 1) {
                                                Box(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            // 1.5. Spotify-parity "Sering kamu putar baru-baru ini" (3 compact vertical rows from real history)
                            item(key = "home-frequent-recents") {
                                val frequentTracks = remember(homeState.personalTop, uniqueRecents, favoriteTracks, localTracks, uniqueTracks) {
                                    val byId = (uniqueTracks + favoriteTracks + localTracks).associateBy { it.id }
                                    HomeTasteRotation.buildFrequentRecents(
                                        personalTop = homeState.personalTop,
                                        recentHistory = uniqueRecents,
                                        tracksById = byId,
                                        fallbackTracks = uniqueTracks,
                                        limit = 3
                                    )
                                }
                                if (frequentTracks.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier.padding(top = 22.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Sering kamu putar baru-baru ini",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = colors.textPrimary
                                        )
                                        frequentTracks.forEach { tr ->
                                            val isCurrent = tr.id == activeTrackId
                                            val isLiked = tr.id in favoriteTrackIds
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onPlayTrack(tr, frequentTracks) }
                                                    .padding(vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(50.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(colors.surfaceMuted),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                                    SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 50.dp)
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = tr.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = tr.artist,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (isLiked) {
                                                    IconButton(
                                                        onClick = { onToggleFavoriteTrack(tr) },
                                                        modifier = Modifier.size(40.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.CheckCircle,
                                                            contentDescription = "Tersimpan di playlist atau disukai",
                                                            tint = colors.accentPrimary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onOpenTrackActions(tr) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = "Opsi lagu",
                                                        tint = colors.textSecondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Compact 3.4-card Recents Carousel (matches Spotify Home Recents rhythm)
                            if (uniqueRecents.isNotEmpty()) {
                                item(key = "home-recents-hdr", contentType = "header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 22.dp, bottom = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Baru Diputar",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Tampilkan semua",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(onClick = onOpenRecents)
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                item(key = "home-recents-carousel", contentType = "carousel") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(
                                            items = uniqueRecents,
                                            key = { "hrec_${it.track.id}" },
                                            contentType = { "recent_card" }
                                        ) { row ->
                                            val tr = row.track
                                            val isCurrent = tr.id == activeTrackId
                                            Column(
                                                modifier = Modifier
                                                    .width(102.dp)
                                                    .clickable { onPlayTrack(tr, emptyList()) },
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(102.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(colors.surfaceMuted),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(26.dp))
                                                    SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 102.dp)
                                                }
                                                Text(
                                                    text = tr.title,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = tr.artist,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2.5. Taste-based rotating "Direkomendasikan untuk hari ini"
                            if (homeState.recommendedForToday.isNotEmpty()) {
                                item(key = "home-daily-recs-hdr", contentType = "header") {
                                    Text(
                                        text = "Direkomendasikan untuk hari ini",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
                                    )
                                }
                                item(key = "home-daily-recs-carousel", contentType = "carousel") {
                                    val recTracks = remember(homeState.recommendedForToday) {
                                        homeState.recommendedForToday.mapNotNull { it.track }
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(
                                            items = homeState.recommendedForToday,
                                            key = { "hrec_today_${it.id}" },
                                            contentType = { "rec_card" }
                                        ) { item ->
                                            HomeRecommendationSquareCard(
                                                item = item,
                                                isActive = activeTrackId != null && item.track?.id == activeTrackId,
                                                onClick = {
                                                    val alb = item.album
                                                    val tr = item.track
                                                    if (alb != null) {
                                                        onOpenAlbum(alb)
                                                    } else if (tr != null) {
                                                        onPlayTrack(tr, recTracks)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // 2.6. Taste-based rotating "Lainnya seperti <Artis>"
                            if (homeState.moreLikeArtistName.isNotBlank() && homeState.moreLikeItems.isNotEmpty()) {
                                item(key = "home-more-like-hdr", contentType = "header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 24.dp, bottom = 10.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenArtist(homeState.moreLikeArtistName) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                            SpofyArtworkImage(
                                                homeState.moreLikeArtistArtwork,
                                                homeState.moreLikeArtistName,
                                                Modifier.fillMaxSize(),
                                                44.dp
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "Lainnya seperti",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = homeState.moreLikeArtistName,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                item(key = "home-more-like-carousel", contentType = "carousel") {
                                    val moreTracks = remember(homeState.moreLikeItems) {
                                        homeState.moreLikeItems.mapNotNull { it.track }
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(
                                            items = homeState.moreLikeItems,
                                            key = { "hrec_ml_${it.id}" },
                                            contentType = { "rec_card" }
                                        ) { item ->
                                            HomeRecommendationSquareCard(
                                                item = item,
                                                isActive = activeTrackId != null && item.track?.id == activeTrackId,
                                                onClick = {
                                                    val alb = item.album
                                                    val tr = item.track
                                                    if (alb != null) {
                                                        onOpenAlbum(alb)
                                                    } else if (tr != null) {
                                                        onPlayTrack(tr, moreTracks)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Standard 2.2-card Your Playlists & Mixes Carousel
                            if (playlists.isNotEmpty()) {
                                item(key = "home-playlists-hdr", contentType = "header") {
                                    Text(
                                        text = "Playlist Kamu",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
                                    )
                                }
                                item(key = "home-playlists-carousel", contentType = "carousel") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(
                                            items = playlists,
                                            key = { "hpl_${it.id}" },
                                            contentType = { "playlist_card" }
                                        ) { pl ->
                                            val plTracks = playlistTracksMap[pl.id].orEmpty()
                                            val arts = remember(plTracks) { plTracks.mapNotNull { it.track.artworkUri } }
                                            Column(
                                                modifier = Modifier
                                                    .width(126.dp)
                                                    .clickable { onOpenPlaylist(pl.id) },
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                PlaylistCollageArtwork(
                                                    artworkUris = arts,
                                                    size = 126.dp,
                                                    cornerRadius = 6.dp,
                                                    isMixed = pl.automixEnabled
                                                )
                                                Text(
                                                    text = pl.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (pl.automixEnabled) {
                                                        Icon(Icons.Rounded.Tune, null, tint = colors.accentPrimary, modifier = Modifier.size(13.dp))
                                                    }
                                                    Text(
                                                        text = if (pl.automixEnabled) "Mixed • ${plTracks.size} lagu" else "${plTracks.size} lagu",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Standard Top Charts Carousel with clean unclipped region selector
                            item(key = "home-editorial-header", contentType = "header") {
                                Box(modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)) {
                                    HomeRegionSelectorRow(
                                        regionCodes = regionCodes,
                                        regionLabels = regionLabels,
                                        chartRegion = chartRegion,
                                        reduceMotion = reduceMotion,
                                        onSelectRegion = onSelectRegion
                                    )
                                }
                            }

                            item(key = "home-editorial-carousel", contentType = "carousel") {
                                val featured = remember(uniqueTracks) { uniqueTracks.take(10) }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    itemsIndexed(
                                        items = featured,
                                        key = { _, tr -> "feat_${tr.id}" },
                                        contentType = { _, _ -> "chart_card" }
                                    ) { idx, tr ->
                                        val isCurrent = tr.id == activeTrackId
                                        Column(
                                            modifier = Modifier
                                                .width(126.dp)
                                                .clickable { onPlayTrack(tr, emptyList()) },
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(126.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colors.surfaceMuted),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(28.dp))
                                                SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 126.dp)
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
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // 4.5. Spotify-parity Popular Artists circular carousel (real chart artists only)
                            if (popularArtists.isNotEmpty()) {
                                item(key = "home-popular-artists-header", contentType = "header") {
                                    Text(
                                        text = "Artis populer",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
                                    )
                                }
                                item(key = "home-popular-artists-carousel", contentType = "carousel") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        itemsIndexed(
                                            items = popularArtists,
                                            key = { _, tr -> "hart_${tr.artist.lowercase()}" },
                                            contentType = { _, _ -> "artist_avatar_card" }
                                        ) { _, tr ->
                                            Column(
                                                modifier = Modifier
                                                    .width(102.dp)
                                                    .clickable { onOpenArtist(tr.artist) },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(102.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.surfaceMuted),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    SpofyArtworkImage(tr.artworkUri, tr.artist, Modifier.fillMaxSize(), 102.dp)
                                                }
                                                Text(
                                                    text = tr.artist,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 5. Ranked Track List (starts after carousel to minimize duplication)
                            val remainder = uniqueTracks.drop(5).ifEmpty { uniqueTracks }
                            item(key = "home-tracks-header", contentType = "header") {
                                Text(
                                    text = "Putar Sekarang",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(top = 24.dp, bottom = 6.dp)
                                )
                            }

                            itemsIndexed(
                                items = remainder,
                                key = { _, item -> "hrow_${item.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { idx, track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    rankLabel = "%02d".format(idx + 1),
                                    horizontalPadding = 0.dp,
                                    onPlay = { onPlayTrack(track, emptyList()) },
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

private sealed class QuickPickEntry {
    data object Liked : QuickPickEntry()
    data class Playlist(val id: String, val title: String, val isMixed: Boolean, val artworks: List<String>) : QuickPickEntry()
    data class Track(val track: TrackEntity) : QuickPickEntry()
}

@Composable
private fun QuickShortcutCard(
    title: String,
    artworkUri: String?,
    isLikedCard: Boolean,
    isActive: Boolean,
    isMixed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current

    Surface(
        color = colors.surfaceMuted,
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
            .height(50.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLikedCard) {
                LikedGradientSquareBadge(size = 50.dp, cornerRadius = 4.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                        .background(colors.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMixed) Icons.Rounded.Tune else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (isMixed) colors.accentPrimary else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    SpofyArtworkImage(
                        uri = artworkUri,
                        contentDescription = null,
                        sizeDp = 50.dp,
                        crossfade = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            ) {
                if (isMixed && !isActive) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1ED760))
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)
                    ),
                    color = if (isActive) colors.accentPrimary else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isActive) {
                    MiniEqualizerBars(color = colors.accentPrimary)
                }
            }
        }
    }
}

@Composable
private fun HomeRecommendationSquareCard(
    item: HomeRecommendationItem,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Column(
        modifier = Modifier
            .width(130.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(130.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Album, null, tint = colors.textSecondary, modifier = Modifier.size(28.dp))
            SpofyArtworkImage(item.artworkUri, item.title, Modifier.fillMaxSize(), 130.dp)
        }
        Text(
            text = item.typeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isActive) colors.accentPrimary else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeRegionSelectorRow(
    regionCodes: List<String>,
    regionLabels: List<String>,
    chartRegion: String,
    reduceMotion: Boolean,
    onSelectRegion: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    val selectedRegionIdx = regionCodes.indexOf(chartRegion).coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Top Charts",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .padding(start = 10.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            LiquidGlidingPillRow(
                labels = regionLabels,
                selectedIndex = selectedRegionIdx,
                reduceMotion = reduceMotion,
                onSelect = { idx -> onSelectRegion(regionCodes[idx]) },
                useMutedSelectedStyle = true,
                pillHeight = 32.dp,
                horizontalSpacing = 6.dp
            )
        }
    }
}
