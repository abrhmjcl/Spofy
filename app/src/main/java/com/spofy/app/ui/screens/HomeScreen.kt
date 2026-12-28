package com.spofy.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spofy.app.R
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.ui.CategoryHubUiState
import com.spofy.app.ui.HomeFilterMode
import com.spofy.app.ui.HomeRecommendationItem
import com.spofy.app.ui.HomeTasteRotation
import com.spofy.app.ui.HomeUiState
import com.spofy.app.ui.MoreLikeArtistSection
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
import com.spofy.app.ui.components.tactileClickable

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
    profileAvatarPath: String? = null,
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
    onOpenLikedAlbum: (TrackEntity, List<TrackEntity>) -> Unit = onPlayTrack,
    onOpenPlaylist: (String) -> Unit = {},
    onOpenRecents: () -> Unit = {},
    onOpenOfflineLibrary: () -> Unit = {},
    onOpenFavorites: () -> Unit = onOpenOfflineLibrary,
    onOpenArtist: (String) -> Unit = {},
    onOpenTopChart: (title: String, query: String, accentHex: Long) -> Unit = { _, _, _ -> }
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
        val seenIds = HashSet<String>()
        val seenSigs = HashSet<String>()
        recentHistory
            .asSequence()
            .sortedByDescending { it.playedAtMs }
            .filter { row ->
                if (!seenIds.add(row.track.id)) return@filter false
                val sig = HomeTasteRotation.canonicalTrackKey(row.track.title, row.track.artist)
                sig.isBlank() || seenSigs.add(sig)
            }
            .take(12)
            .toList()
    }
    val savedTracks = remember(homeState.filterMode, favoriteTracks, localTracks, offlineAssets) {
        if (homeState.filterMode != HomeFilterMode.VIDEOS_REMIX) {
            emptyList()
        } else {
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
    }
    val likedAlbums = remember(favoriteTracks, uniqueRecents, homeState.personalTop, uniqueTracks) {
        val byId = uniqueTracks.associateBy { it.id }
        val topResolved = homeState.personalTop.mapNotNull { byId[it.trackId] }
        val sourcePool = (favoriteTracks + topResolved + uniqueRecents.map { it.track })
        val seen = HashSet<String>()
        buildList {
            for (tr in sourcePool) {
                if (size >= 10) break
                val cleanArtist = tr.artist.trim()
                if (cleanArtist.isBlank() || cleanArtist.equals("Unknown Artist", ignoreCase = true)) continue
                val cleanAlbum = tr.album.trim()
                    .takeIf { it.isNotBlank() && it != "&" && !it.equals("Single", ignoreCase = true) }
                    ?: tr.title.trim()
                if (cleanAlbum.isBlank()) continue
                val key = "${cleanAlbum.lowercase()}|${cleanArtist.lowercase()}"
                if (seen.add(key)) {
                    add(tr to cleanAlbum)
                }
            }
        }
    }
    val likedAlbumTracks = remember(likedAlbums) { likedAlbums.map { it.first } }
    val resolvedMoreLikeSections = remember(
        homeState.moreLikeSections,
        homeState.moreLikeArtistName,
        homeState.moreLikeArtistArtwork,
        homeState.moreLikeItems
    ) {
        if (homeState.moreLikeSections.isNotEmpty()) {
            homeState.moreLikeSections
        } else if (homeState.moreLikeArtistName.isNotBlank() && homeState.moreLikeItems.isNotEmpty()) {
            listOf(
                MoreLikeArtistSection(
                    artistName = homeState.moreLikeArtistName,
                    artistArtwork = homeState.moreLikeArtistArtwork,
                    items = homeState.moreLikeItems
                )
            )
        } else {
            emptyList()
        }
    }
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
            val addedTrackSigs = mutableSetOf<String>()
            for (row in uniqueRecents) {
                if (size >= 6) break
                val sig = HomeTasteRotation.canonicalTrackKey(row.track.title, row.track.artist)
                if (addedTrackIds.add(row.track.id) && (sig.isBlank() || addedTrackSigs.add(sig))) {
                    add(QuickPickEntry.Track(row.track))
                }
            }
            for (tr in uniqueTracks) {
                if (size >= 6) break
                val sig = HomeTasteRotation.canonicalTrackKey(tr.title, tr.artist)
                if (addedTrackIds.add(tr.id) && (sig.isBlank() || addedTrackSigs.add(sig))) {
                    add(QuickPickEntry.Track(tr))
                }
            }
        }
    }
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
    val remainderTracks = remember(homeState.playNowTracks, uniqueTracks) {
        val base = homeState.playNowTracks.ifEmpty { uniqueTracks.drop(5).ifEmpty { uniqueTracks } }
        val seenIds = HashSet<String>()
        val seenSigs = HashSet<String>()
        base.filter { tr ->
            if (!seenIds.add(tr.id)) return@filter false
            val sig = HomeTasteRotation.canonicalTrackKey(tr.title, tr.artist)
            sig.isBlank() || seenSigs.add(sig)
        }
    }

    val homeScrolled by remember(listState) {
        androidx.compose.runtime.derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
        }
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
                accentIndex = profileAvatarAccent,
                avatarPath = profileAvatarPath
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
        val dividerAlpha by animateFloatAsState(
            targetValue = if (homeScrolled) 1f else 0f,
            animationSpec = if (reduceMotion) tween(1) else tween(140),
            label = "HomeHeaderDividerAlpha"
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.divider,
            modifier = Modifier.graphicsLayer { alpha = dividerAlpha }
        )

        val showSkeleton = homeState.isLoading && homeState.tracks.isEmpty() && homeState.filterMode == HomeFilterMode.SONGS_ONLY
        val showError = homeState.errorMessage != null && homeState.tracks.isEmpty() && homeState.filterMode == HomeFilterMode.SONGS_ONLY
        var userPullRefreshing by remember { mutableStateOf(false) }
        LaunchedEffect(homeState.isLoading) {
            if (!homeState.isLoading) {
                userPullRefreshing = false
            }
        }

        // Only animate PullToRefresh spinner on manual pull so background startup refreshes never steal GPU frames over Haze
        PullToRefreshBox(
            isRefreshing = userPullRefreshing && homeState.isLoading,
            onRefresh = {
                userPullRefreshing = true
                onRefresh()
            },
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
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
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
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
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onPlayTopTrack(row) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = if (idx < 9) "0${idx + 1}" else "${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isCurrent) colors.accentPrimary else colors.textSecondary,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (row.artworkUri.isNullOrBlank()) {
                                                Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                            } else {
                                                SpofyArtworkImage(row.artworkUri, null, Modifier.fillMaxSize(), 48.dp)
                                            }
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
                            // 1. Spotify Quick-Pick Grid (2x3 portrait, 3x2 landscape)
                            item(key = "home-quick-grid", contentType = "quick_grid") {
                                val homeCfg = LocalConfiguration.current
                                val quickCols = if (
                                    homeCfg.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                                    homeCfg.screenWidthDp >= 560
                                ) 3 else 2
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    quickItems.chunked(quickCols).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { entry ->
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
                                            repeat((quickCols - rowItems.size).coerceAtLeast(0)) {
                                                Box(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            // 1.5. Spotify-parity "Sering kamu putar baru-baru ini" (3 compact vertical rows from real history)
                            if (frequentTracks.isNotEmpty()) {
                                item(key = "home-frequent-recents", contentType = "frequent_recents") {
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
                                                    if (tr.artworkUri.isNullOrBlank()) {
                                                        Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                                    } else {
                                                        SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 50.dp)
                                                    }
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

                            // 1.8. Spotify-parity "Album dari lagu yang kamu suka" directly beneath frequent recents
                            if (likedAlbums.isNotEmpty()) {
                                item(key = "home-liked-albums-hdr", contentType = "header") {
                                    Text(
                                        text = "Album dari lagu yang kamu suka",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
                                    )
                                }
                                item(key = "home-liked-albums-carousel", contentType = "carousel") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(
                                            items = likedAlbums,
                                            key = { "hla_${it.first.id}" },
                                            contentType = { "liked_album_card" }
                                        ) { (tr, displayAlbum) ->
                                            val isCurrent = tr.id == activeTrackId
                                            Column(
                                                modifier = Modifier
                                                    .width(158.dp)
                                                    .clickable { onOpenLikedAlbum(tr, likedAlbumTracks) },
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(158.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(colors.surfaceMuted),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (tr.artworkUri.isNullOrBlank()) {
                                                        Icon(Icons.Rounded.Album, null, tint = colors.textSecondary, modifier = Modifier.size(34.dp))
                                                    } else {
                                                        SpofyArtworkImage(tr.artworkUri, displayAlbum, Modifier.fillMaxSize(), 158.dp)
                                                    }
                                                }
                                                Text(
                                                    text = displayAlbum,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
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
                                                    if (tr.artworkUri.isNullOrBlank()) {
                                                        Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(26.dp))
                                                    } else {
                                                        SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 102.dp)
                                                    }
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

                            // 2.6. Taste-based rotating "Lainnya seperti <Artis>" (up to 3 distinct artists)
                            resolvedMoreLikeSections.forEach { section ->
                                val secKey = section.artistName.lowercase()
                                item(key = "home-more-like-hdr-$secKey", contentType = "header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 24.dp, bottom = 10.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenArtist(section.artistName) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (section.artistArtwork.isNullOrBlank()) {
                                                Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                            } else {
                                                SpofyArtworkImage(
                                                    section.artistArtwork,
                                                    section.artistName,
                                                    Modifier.fillMaxSize(),
                                                    42.dp
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = "Lainnya seperti",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = section.artistName,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                item(key = "home-more-like-carousel-$secKey", contentType = "carousel") {
                                    val moreTracks = remember(section.items) {
                                        section.items.mapNotNull { it.track }
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(
                                            items = section.items,
                                            key = { "hrec_ml_${secKey}_${it.id}" },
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

                            // 4. Spotify-parity Tangga Lagu (Top 50 Indonesia & Top 50 Global)
                            item(key = "home-editorial-header", contentType = "header") {
                                Text(
                                    text = "Tangga Lagu",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
                                )
                            }

                            item(key = "home-editorial-carousel", contentType = "carousel") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SpotifyTop50ChartCard(
                                        regionTitle = "INDONESIA",
                                        subtitle = "Pembaruan harian lagu yang paling sering diputar...",
                                        gradientColors = listOf(Color(0xFFF66575), Color(0xFFEB1E32)),
                                        onClick = {
                                            onOpenTopChart("Top 50 Indonesia", "ID", 0xFFEB1E32)
                                        }
                                    )
                                    SpotifyTop50ChartCard(
                                        regionTitle = "GLOBAL",
                                        subtitle = "Pembaruan harian lagu terpopuler di seluruh dunia",
                                        gradientColors = listOf(Color(0xFF2AD09E), Color(0xFF145075)),
                                        onClick = {
                                            onOpenTopChart("Top 50 Global", "GLOBAL", 0xFF1DB489)
                                        }
                                    )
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
                            item(key = "home-tracks-header", contentType = "header") {
                                Text(
                                    text = "Putar Sekarang",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(top = 24.dp, bottom = 6.dp)
                                )
                            }

                            itemsIndexed(
                                items = remainderTracks,
                                key = { _, item -> "hrow_${item.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { idx, track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    rankLabel = if (idx < 9) "0${idx + 1}" else "${idx + 1}",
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
                    if (artworkUri.isNullOrBlank()) {
                        Icon(
                            imageVector = if (isMixed) Icons.Rounded.Tune else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (isMixed) colors.accentPrimary else colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        SpofyArtworkImage(
                            uri = artworkUri,
                            contentDescription = null,
                            sizeDp = 50.dp,
                            crossfade = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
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
                        lineHeight = 16.sp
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
            if (item.artworkUri.isNullOrBlank()) {
                Icon(Icons.Rounded.Album, null, tint = colors.textSecondary, modifier = Modifier.size(28.dp))
            } else {
                SpofyArtworkImage(item.artworkUri, item.title, Modifier.fillMaxSize(), 130.dp)
            }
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
private fun SpotifyTop50ChartCard(
    regionTitle: String,
    subtitle: String,
    gradientColors: List<Color>,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Column(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(146.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(gradientColors))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Top 50",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.55f))
                )
                Text(
                    text = regionTitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    ),
                    color = Color.White.copy(alpha = 0.94f),
                    textAlign = TextAlign.Center
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Top50ChartOverlay(
    state: CategoryHubUiState,
    activeTrackId: String?,
    bottomReserve: Dp,
    onBack: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onShufflePlay: (List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onDownloadOffline: (List<TrackEntity>) -> Unit = {},
    onSaveChartAsPlaylist: (String, List<TrackEntity>) -> Unit = { _, _ -> }
) {
    val colors = LocalSpofyColors.current
    val isGlobal = state.query.equals("GLOBAL", ignoreCase = true)
    val regionLabel = if (isGlobal) "GLOBAL" else "INDONESIA"
    val sheetTitle = if (isGlobal) "50 Teratas - Global" else "50 Teratas - Indonesia"
    val description = if (isGlobal) {
        "Pembaruan lagu yang paling sering diputar saat ini - Global."
    } else {
        "Pembaruan lagu yang paling sering diputar saat ini - Indonesia."
    }
    val cardGradient = remember(isGlobal) {
        if (isGlobal) listOf(Color(0xFF2AD09E), Color(0xFF145075))
        else listOf(Color(0xFFF66575), Color(0xFFEB1E32))
    }
    val backdropTop = if (isGlobal) Color(0xFF176F6A) else Color(0xFFA61626)
    val backdropMid = if (isGlobal) Color(0xFF0E2C36) else Color(0xFF4F0B14)

    var filterQuery by remember(state.query) { mutableStateOf("") }
    var sortAlphabetical by remember(state.query) { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }

    val displayedTracks = remember(state.tracks, filterQuery, sortAlphabetical) {
        val q = filterQuery.trim()
        val filtered = if (q.isEmpty()) {
            state.tracks
        } else {
            state.tracks.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }
        }
        if (sortAlphabetical) filtered.sortedBy { it.title.lowercase() } else filtered
    }

    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val prevLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (prevLight != null) {
                controller.isAppearanceLightStatusBars = prevLight
            }
        }
    }

    val top50ListState = rememberLazyListState()
    val top50Density = LocalDensity.current
    val top50StickyBarHeightPx = WindowInsets.statusBars.getTop(top50Density) + with(top50Density) { 56.dp.roundToPx() }
    val top50BgStartPx = with(top50Density) { 16.dp.toPx() }
    val top50BgFadeRangePx = with(top50Density) { 64.dp.toPx() }
    val top50RevealRangePx = with(top50Density) { 48.dp.toPx() }
    val top50PlayHalfPx = with(top50Density) { 27.dp.toPx() }
    val top50PlayBottomOffsetPx = with(top50Density) { 37.dp.toPx() } // 10.dp bottom pad + 27.dp half
    val top50MenuFadeOffsetPx = with(top50Density) { 36.dp.toPx() }
    val top50MenuFadeRangePx = with(top50Density) { 36.dp.toPx() }
    val top50BgProgress: () -> Float = remember(top50ListState, top50BgStartPx, top50BgFadeRangePx) {
        {
            if (top50ListState.firstVisibleItemIndex > 0) 1f
            else ((top50ListState.firstVisibleItemScrollOffset - top50BgStartPx) / top50BgFadeRangePx).coerceIn(0f, 1f)
        }
    }
    val top50StickyProgress: () -> Float = remember(top50ListState, top50StickyBarHeightPx, top50RevealRangePx) {
        {
            val info = top50ListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "top50-header" }
            if (info != null) {
                val distToEdge = info.offset + info.size - top50StickyBarHeightPx
                ((top50RevealRangePx - distToEdge) / top50RevealRangePx).coerceIn(0f, 1f)
            } else if (top50ListState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val top50MenuFadeProgress: () -> Float = remember(top50ListState, top50StickyBarHeightPx, top50MenuFadeOffsetPx, top50MenuFadeRangePx) {
        {
            val info = top50ListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "top50-header" }
            if (info != null) {
                ((info.offset + info.size - top50StickyBarHeightPx - top50MenuFadeOffsetPx) / top50MenuFadeRangePx).coerceIn(0f, 1f)
            } else if (top50ListState.firstVisibleItemIndex > 0) {
                0f
            } else {
                1f
            }
        }
    }
    val showTop50Sticky by remember(top50StickyBarHeightPx) {
        derivedStateOf {
            val info = top50ListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "top50-header" }
            if (info != null) {
                info.offset + info.size <= top50StickyBarHeightPx
            } else {
                top50ListState.firstVisibleItemIndex > 0
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { }
            }
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to backdropTop,
                        0.34f to backdropMid,
                        0.60f to colors.background,
                        1.0f to colors.background
                    )
                )
            )
    ) {
        LazyColumn(
            state = top50ListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomReserve + 12.dp)
        ) {
            item(key = "top50-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(modifier = Modifier.height(48.dp))

                    // Inline translucent "Temukan di playlist" search bar matching Spotify chart sheet
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (filterQuery.isEmpty()) {
                                Text(
                                    text = "Temukan di playlist",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.84f)
                                )
                            }
                            BasicTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(colors.accentPrimary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (filterQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus filter",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { filterQuery = "" }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Centered Spotify-style Top 50 cover square
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .graphicsLayer {
                                    val off = if (top50ListState.firstVisibleItemIndex == 0) {
                                        top50ListState.firstVisibleItemScrollOffset.toFloat()
                                    } else 600f
                                    val p = (off / 460f).coerceIn(0f, 1f)
                                    val s = 1f - p * 0.20f
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - p * 0.65f
                                }
                                .shadow(18.dp, RoundedCornerShape(6.dp))
                                .clip(RoundedCornerShape(6.dp))
                                .background(Brush.verticalGradient(cardGradient))
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Top 50",
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 31.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.6).sp
                                    ),
                                    color = Color.White
                                )
                                Box(
                                    modifier = Modifier
                                        .width(54.dp)
                                        .height(1.dp)
                                        .background(Color.White.copy(alpha = 0.55f))
                                )
                                Text(
                                    text = regionLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 2.0.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.94f)
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                        Text(
                            text = "Spofy • ${state.tracks.size} lagu",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }

                    // Action bar: mini cover + sort pill + Shuffle + emerald circular Play button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                SpofyArtworkImage(
                                    uri = state.tracks.firstOrNull()?.artworkUri,
                                    contentDescription = null,
                                    sizeDp = 34.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (sortAlphabetical) colors.accentPrimary.copy(alpha = 0.2f) else colors.surfaceMuted)
                                    .clickable { sortAlphabetical = !sortAlphabetical }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    tint = if (sortAlphabetical) colors.accentPrimary else colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (sortAlphabetical) "A–Z" else "Urutkan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (sortAlphabetical) colors.accentPrimary else colors.textPrimary
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = { if (displayedTracks.isNotEmpty()) onShufflePlay(displayedTracks) },
                                enabled = displayedTracks.isNotEmpty(),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Putar shuffle",
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.size(54.dp))
                        }
                    }
                }
            }

            when {
                state.isLoading && displayedTracks.isEmpty() -> {
                    item(key = "top50-loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.accentPrimary)
                        }
                    }
                }
                state.errorMessage != null && displayedTracks.isEmpty() -> {
                    item(key = "top50-err") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            EmptyStateCard(
                                title = "Tangga lagu belum tersedia",
                                message = state.errorMessage
                            )
                        }
                    }
                }
                else -> {
                    itemsIndexed(
                        items = displayedTracks,
                        key = { _, tr -> "t50_${tr.id}" },
                        contentType = { _, _ -> "top50_row" }
                    ) { idx, tr ->
                        val isCurrent = tr.id == activeTrackId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(tr, displayedTracks) }
                                .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(24.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                if (tr.artworkUri.isNullOrBlank()) {
                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                } else {
                                    SpofyArtworkImage(tr.artworkUri, tr.title, Modifier.fillMaxSize(), 48.dp)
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
                                    if (isCurrent) {
                                        MiniEqualizerBars(color = colors.accentPrimary)
                                    }
                                    Text(
                                        text = tr.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = tr.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = top50BgProgress() }
                    .background(backdropTop)
                    .then(
                        if (showTop50Sticky) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
                        } else Modifier
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.24f * (1f - 0.9f * (if (showTop50Sticky) 1f else 0f))))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = sheetTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            val p = top50StickyProgress()
                            alpha = p
                            translationY = (1f - p) * 6.dp.toPx()
                        }
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .padding(end = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .graphicsLayer {
                                val p = top50MenuFadeProgress()
                                alpha = p
                                val s = 0.84f + 0.16f * p
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(enabled = !showTop50Sticky) { showMenuSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Opsi tangga lagu",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        if (displayedTracks.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp)
                    .offset {
                        val info = top50ListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "top50-header" }
                        val centerY = when {
                            info != null -> info.offset + info.size - top50PlayBottomOffsetPx
                            top50ListState.firstVisibleItemIndex > 0 -> top50StickyBarHeightPx.toFloat()
                            else -> top50StickyBarHeightPx.toFloat()
                        }
                        val pinnedTop = maxOf(centerY, top50StickyBarHeightPx.toFloat()) - top50PlayHalfPx
                        androidx.compose.ui.unit.IntOffset(0, pinnedTop.toInt())
                    }
                    .graphicsLayer {
                        val ready = top50ListState.layoutInfo.visibleItemsInfo.any { it.key == "top50-header" } ||
                            top50ListState.firstVisibleItemIndex > 0
                        alpha = if (ready) 1f else 0f
                    }
                    .size(54.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(colors.accentPrimary)
                    .tactileClickable(reduceMotion = false) {
                        displayedTracks.firstOrNull()?.let { onPlayTrack(it, displayedTracks) }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Putar Top 50",
                    tint = colors.onAccent,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        if (showMenuSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMenuSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF1F1F1F),
                contentColor = Color.White,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.verticalGradient(cardGradient)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Top 50",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = if (isGlobal) "GLB" else "ID",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = sheetTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "oleh Spofy • ${state.tracks.size} lagu",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC8C8C8)
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF333333))
                    Spacer(modifier = Modifier.height(6.dp))

                    Top50SheetActionRow(
                        icon = Icons.Rounded.AddCircleOutline,
                        label = "Tambahkan ke Koleksi Kamu",
                        onClick = {
                            showMenuSheet = false
                            if (state.tracks.isNotEmpty()) {
                                onSaveChartAsPlaylist(sheetTitle, state.tracks)
                            }
                        }
                    )
                    Top50SheetActionRow(
                        icon = Icons.Rounded.DownloadForOffline,
                        label = "Download",
                        onClick = {
                            showMenuSheet = false
                            if (displayedTracks.isNotEmpty()) {
                                onDownloadOffline(displayedTracks)
                            }
                        }
                    )
                    Top50SheetActionRow(
                        icon = Icons.Rounded.Shuffle,
                        label = "Putar shuffle",
                        onClick = {
                            showMenuSheet = false
                            if (displayedTracks.isNotEmpty()) {
                                onShufflePlay(displayedTracks)
                            }
                        }
                    )
                    Top50SheetActionRow(
                        icon = Icons.Rounded.SwapVert,
                        label = if (sortAlphabetical) "Urutkan: Peringkat" else "Urutkan: Judul A–Z",
                        onClick = {
                            showMenuSheet = false
                            sortAlphabetical = !sortAlphabetical
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Top50SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White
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
