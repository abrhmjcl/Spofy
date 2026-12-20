package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.data.remote.SearchFilterMode
import com.spofy.app.ui.CategoryHubUiState
import com.spofy.app.ui.RecentSearchEntry
import com.spofy.app.ui.SearchUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.LiquidAnimatedPillButton
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.LoadingSkeletonList
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.tactileClickable

private data class BrowseCategorySpec(
    val title: String,
    val query: String,
    val bgColor: Color,
    val icon: ImageVector
)

private data class VibeCardSpec(
    val tag: String,
    val subtitle: String,
    val query: String,
    val gradientColors: List<Color>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    recentSearches: List<RecentSearchEntry> = emptyList(),
    favoriteTrackIds: Set<String> = emptySet(),
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    profileName: String = "Spofy",
    profileAvatarAccent: Int = 0,
    categoryHubState: CategoryHubUiState? = null,
    onOpenDrawer: () -> Unit = {},
    onOpenCategoryHub: (title: String, query: String, accentHex: Long) -> Unit = { _, q, _ -> },
    onCloseCategoryHub: () -> Unit = {},
    onClearAllRecents: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilterMode) -> Unit,
    onToggleLosslessLocal: () -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenArtistByName: (String) -> Unit = {},
    onOpenRecentEntry: (RecentSearchEntry) -> Unit = {},
    onRemoveRecentEntry: (String) -> Unit = {},
    onCloseDetail: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onToggleFavoriteTrack: (TrackEntity) -> Unit = {},
    onToggleFavoriteRecent: (RecentSearchEntry) -> Unit = {},
    hostDetailSheetExternally: Boolean = true
) {
    val colors = LocalSpofyColors.current
    val verifiedBadgeColor = if (colors.background.luminance() < 0.5f) Color(0xFFC5F0C9) else Color(0xFF0F7B34)

    val browseCategories = remember {
        listOf(
            BrowseCategorySpec("Musik Indonesia", "Pop Indonesia Terbaru", SpofyBrandAccents.TileMagenta, Icons.Rounded.MusicNote),
            BrowseCategorySpec("Charts & Viral", "Top Hits Indonesia", SpofyBrandAccents.TileTeal, Icons.Rounded.GraphicEq),
            BrowseCategorySpec("K-Pop & Asia", "K-Pop Hits", SpofyBrandAccents.TileIndigo, Icons.Rounded.Album),
            BrowseCategorySpec("Indie & R&B", "Tulus Hindia Pamungkas", SpofyBrandAccents.TilePurple, Icons.Rounded.Headphones),
            BrowseCategorySpec("Global Pop", "Billboard Top Hits", SpofyBrandAccents.TileSlateBlue, Icons.Rounded.MusicNote),
            BrowseCategorySpec("Akustik & Santai", "Acoustic Chill Songs", SpofyBrandAccents.TileCharcoal, Icons.Rounded.Album),
            BrowseCategorySpec("Workout & Gym", "Phonk Gym Workout Mix", Color(0xFF9E2B25), Icons.Rounded.GraphicEq),
            BrowseCategorySpec("Electronic & DJ", "EDM Dance Mix 2025", Color(0xFF14728A), Icons.Rounded.Headphones),
            BrowseCategorySpec("Hip-Hop", "Hip Hop Hits", Color(0xFFBC5900), Icons.Rounded.MusicNote),
            BrowseCategorySpec("Klasik & Piano", "Classical Piano Focus", Color(0xFF3E4C59), Icons.Rounded.Album)
        )
    }

    val vibeCards = remember {
        listOf(
            VibeCardSpec("#nostalgia", "Pop 2000an & 2010an", "Lagu Indonesia 2000an", listOf(Color(0xFF4A3728), Color(0xFF1A1512))),
            VibeCardSpec("#jpop-klasik", "City Pop & Anime Hits", "Japanese City Pop Classics", listOf(Color(0xFF1D4D6B), Color(0xFF0E1D2B))),
            VibeCardSpec("#fokus-kerja", "Instrumental & Lo-Fi", "Lofi Chill Study Beats", listOf(Color(0xFF285038), Color(0xFF112118)))
        )
    }

    // Local TextFieldValue decoupled from debounced flow so Android IME composing never drops or scrambles letters
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length)))
    }
    var lastSentQuery by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query != lastSentQuery) {
            lastSentQuery = state.query
            fieldValue = TextFieldValue(state.query, TextRange(state.query.length))
        }
    }

    var isSearchFocused by remember { mutableStateOf(state.query.isNotBlank()) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearchFocused) {
        if (isSearchFocused && state.query.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val activeQuery = fieldValue.text

    BackHandler(enabled = categoryHubState != null) {
        onCloseCategoryHub()
    }
    BackHandler(enabled = categoryHubState == null && state.detailTitle != null) {
        onCloseDetail()
    }
    BackHandler(enabled = categoryHubState == null && state.detailTitle == null && (isSearchFocused || activeQuery.isNotBlank())) {
        if (activeQuery.isNotBlank()) {
            lastSentQuery = ""
            fieldValue = TextFieldValue("")
            onQueryChange("")
        }
        isSearchFocused = false
    }

    if (categoryHubState != null) {
        CategoryHubOverlay(
            hub = categoryHubState,
            activeTrackId = activeTrackId,
            reduceMotion = reduceMotion,
            bottomReserve = bottomReserve,
            onBack = onCloseCategoryHub,
            onOpenAlbum = { album ->
                onCloseCategoryHub()
                onOpenAlbum(album)
            },
            onPlayTrack = onPlayTrack,
            onOpenTrackActions = onOpenTrackActions,
            onArtistClick = onOpenArtistByName
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Spotify-style header (STRICTLY NO CAMERA ICON) + pinned white search pill
        if (!isSearchFocused && activeQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileAvatarButton(
                    onClick = onOpenDrawer,
                    profileName = profileName,
                    accentIndex = profileAvatarAccent
                )
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.textPrimary
                )
            }
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .height(50.dp)
                    .tactileClickable(reduceMotion = reduceMotion) { isSearchFocused = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Apa yang ingin kamu dengarkan?",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFF4A4A52),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Surface(
                color = colors.surfaceMuted,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .height(50.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            lastSentQuery = ""
                            fieldValue = TextFieldValue("")
                            onQueryChange("")
                            isSearchFocused = false
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (activeQuery.isEmpty()) {
                            Text(
                                text = "Apa yang ingin kamu dengarkan?",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { next ->
                                fieldValue = next
                                if (next.text != lastSentQuery) {
                                    lastSentQuery = next.text
                                    onQueryChange(next.text)
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(colors.accentPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (activeQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                lastSentQuery = ""
                                fieldValue = TextFieldValue("")
                                onQueryChange("")
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Hapus kata kunci",
                                tint = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = bottomReserve
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isSearchFocused && activeQuery.isBlank()) {
                item(key = "recent-header", contentType = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Baru Diputar",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        if (recentSearches.isNotEmpty()) {
                            TextButton(onClick = onClearAllRecents) {
                                Text("Hapus semua", color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (recentSearches.isEmpty()) {
                    item(key = "recent-empty") {
                        EmptyStateCard(
                            title = "Belum ada riwayat pencarian",
                            message = "Lagu dan artis yang kamu putar atau cari akan muncul di sini.",
                            icon = Icons.Rounded.Search
                        )
                    }
                } else {
                    itemsIndexed(recentSearches, key = { _, e -> e.key }) { _, entry ->
                        val isEntryActive = !entry.isArtist && entry.trackId != null && entry.trackId == activeTrackId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .tactileClickable(reduceMotion = reduceMotion) { onOpenRecentEntry(entry) }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(if (entry.isArtist) CircleShape else RoundedCornerShape(6.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (entry.isArtist) Icons.Rounded.Person else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                SpofyArtworkImage(
                                    uri = entry.artworkUri,
                                    contentDescription = null,
                                    sizeDp = 50.dp,
                                    crossfade = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isEntryActive) {
                                        MiniEqualizerBars(color = colors.accentPrimary)
                                    }
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = if (isEntryActive) colors.accentPrimary else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (entry.isArtist) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Terverifikasi",
                                            tint = verifiedBadgeColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!entry.isArtist && entry.trackId != null) {
                                val isFavEntry = entry.trackId in favoriteTrackIds
                                IconButton(
                                    onClick = { onToggleFavoriteRecent(entry) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFavEntry) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (isFavEntry) "Hapus dari Lagu yang Disukai" else "Simpan ke Lagu yang Disukai",
                                        tint = if (isFavEntry) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveRecentEntry(entry.key) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus dari riwayat",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else if (activeQuery.isBlank()) {
                item(key = "browse-header") {
                Text(
                    text = "Mulai jelajahi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }

            item(key = "browse-grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    browseCategories.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { cat ->
                                BrowseCategoryTile(
                                    spec = cat,
                                    reduceMotion = reduceMotion,
                                    onClick = { onOpenCategoryHub(cat.title, cat.query, cat.bgColor.toArgb().toLong() and 0xFFFFFFFFL) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "vibes-header") {
                Text(
                    text = "Temukan sesuatu yang lain",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            item(key = "vibes-carousel") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(vibeCards.size, key = { idx -> vibeCards[idx].tag }) { idx ->
                        val card = vibeCards[idx]
                        Box(
                            modifier = Modifier
                                .width(156.dp)
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.verticalGradient(card.gradientColors))
                                .clickable { onOpenCategoryHub(card.tag, card.query, card.gradientColors.first().toArgb().toLong() and 0xFFFFFFFFL) }
                                .padding(12.dp)
                        ) {
                            Text(
                                text = card.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE0E0E8),
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            Text(
                                text = card.tag,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.align(Alignment.BottomStart)
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "search-chips") {
                val modes = listOf(
                    SearchFilterMode.SONGS,
                    SearchFilterMode.ALBUMS,
                    SearchFilterMode.ARTISTS,
                    SearchFilterMode.VIDEOS_REMIX
                )
                val labels = listOf("Lagu", "Album", "Artis", "Remix")
                val selectedIdx = modes.indexOf(state.filterMode).coerceAtLeast(0)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlidingPillRow(
                        labels = labels,
                        selectedIndex = selectedIdx,
                        reduceMotion = reduceMotion,
                        onSelect = { idx -> onSelectFilter(modes[idx]) }
                    )
                    LiquidAnimatedPillButton(
                        label = "Lossless Lokal",
                        selected = state.losslessLocalOnly,
                        reduceMotion = reduceMotion,
                        onClick = onToggleLosslessLocal
                    )
                }
            }

            if (state.errorMessage != null) {
                item(key = "search-error") {
                    ErrorStateCard(
                        message = state.errorMessage,
                        onRetry = { onQueryChange(state.query) }
                    )
                }
            }

            if (state.localResults.isNotEmpty()) {
                item(key = "local-header", contentType = "header") {
                    Text(
                        text = "Tersimpan / Lokal (${state.localResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                itemsIndexed(
                    items = state.localResults,
                    key = { _, tr -> "sloc_${tr.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { _, track ->
                    TrackRowItem(
                        track = track,
                        isActive = track.id == activeTrackId,
                        reduceMotion = reduceMotion,
                        onPlay = { onPlayTrack(track, emptyList()) },
                        onMore = { onOpenTrackActions(track) },
                        onArtistClick = onOpenArtistByName,
                        trailingActionAfterMore = {
                            val isFav = track.id in favoriteTrackIds
                            IconButton(
                                onClick = { onToggleFavoriteTrack(track) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                    contentDescription = if (isFav) "Hapus dari Lagu yang Disukai" else "Simpan ke Lagu yang Disukai",
                                    tint = if (isFav) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    )
                }
            }

            if (state.isLoading && state.onlineTracks.isEmpty() && state.artists.isEmpty() && state.albums.isEmpty()) {
                item(key = "search-loading", contentType = "skeleton") {
                    LoadingSkeletonList(count = 5)
                }
            } else {
                when (state.filterMode) {
                    SearchFilterMode.ALBUMS -> {
                        if (state.albums.isEmpty() && state.localResults.isEmpty()) {
                            item(key = "albums-empty", contentType = "empty") {
                                EmptyStateCard(
                                    title = "Album tidak ditemukan",
                                    message = "Tidak ada album yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = state.albums.distinctBy { it.id },
                                key = { _, album -> "salb_${album.id}" },
                                contentType = { _, _ -> "album_row" }
                            ) { _, album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenAlbum(album) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Album, null, tint = colors.textSecondary)
                                        SpofyArtworkImage(album.artworkUri, null, Modifier.size(52.dp), 52.dp)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = album.artist,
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

                    SearchFilterMode.ARTISTS -> {
                        if (state.artists.isEmpty() && state.localResults.isEmpty()) {
                            item(key = "artists-empty", contentType = "empty") {
                                EmptyStateCard(
                                    title = "Artis tidak ditemukan",
                                    message = "Tidak ada artis yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = state.artists.distinctBy { it.id },
                                key = { _, artist -> "sart_${artist.id}" },
                                contentType = { _, _ -> "artist_row" }
                            ) { _, artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenArtist(artist) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Person, null, tint = colors.textSecondary)
                                        SpofyArtworkImage(artist.artworkUri, null, Modifier.size(52.dp), 52.dp)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Tap untuk lihat lagu artis",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SearchFilterMode.SONGS, SearchFilterMode.VIDEOS_REMIX -> {
                        if (state.suggestions.isNotEmpty()) {
                            item(key = "search-suggestions") {
                                Surface(
                                    color = Color.Transparent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.suggestions.take(4).forEach { suggestion ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .tactileClickable(reduceMotion = reduceMotion) {
                                                        lastSentQuery = suggestion
                                                        fieldValue = TextFieldValue(suggestion, TextRange(suggestion.length))
                                                        onQueryChange(suggestion)
                                                    }
                                                    .padding(vertical = 9.dp, horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                    text = suggestion,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.NorthWest,
                                                    contentDescription = "Gunakan saran",
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val matchedArtists = state.artists.take(2)
                        if (matchedArtists.isNotEmpty() && state.filterMode == SearchFilterMode.SONGS) {
                            item(key = "top-artist-match") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    matchedArtists.forEach { topArtist ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(16.dp))
                                                .tactileClickable(reduceMotion) { onOpenArtist(topArtist) }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.surfaceMuted),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Person, null, tint = colors.textSecondary)
                                                if (!topArtist.artworkUri.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = topArtist.artworkUri,
                                                        contentDescription = topArtist.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = topArtist.name,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = colors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = "Terverifikasi",
                                                        tint = colors.accentPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "Artis · Lihat halaman",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.onlineTracks.isEmpty() && state.localResults.isEmpty() && state.errorMessage == null) {
                            item(key = "tracks-empty") {
                                EmptyStateCard(
                                    title = "Lagu tidak ditemukan",
                                    message = "Tidak ada lagu yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else if (state.onlineTracks.isNotEmpty()) {
                            item(key = "online-header", contentType = "header") {
                                Text(
                                    text = "Lagu (${state.onlineTracks.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                            val uniqueOnline = state.onlineTracks.distinctBy { it.id }
                            itemsIndexed(
                                items = uniqueOnline,
                                key = { _, tr -> "sonl_${tr.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { _, track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    onPlay = { onPlayTrack(track, emptyList()) },
                                    onMore = { onOpenTrackActions(track) },
                                    onArtistClick = onOpenArtistByName,
                                    trailingActionAfterMore = {
                                        val isFav = track.id in favoriteTrackIds
                                        IconButton(
                                            onClick = { onToggleFavoriteTrack(track) },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                contentDescription = if (isFav) "Hapus dari Lagu yang Disukai" else "Simpan ke Lagu yang Disukai",
                                                tint = if (isFav) colors.accentPrimary else colors.textSecondary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (!hostDetailSheetExternally && state.detailTitle != null) {
        SearchDetailModalSheet(
            state = state,
            activeTrackId = activeTrackId,
            favoriteTrackIds = favoriteTrackIds,
            reduceMotion = reduceMotion,
            onCloseDetail = onCloseDetail,
            onPlayTrack = onPlayTrack,
            onOpenTrackActions = onOpenTrackActions,
            onToggleFavoriteTrack = onToggleFavoriteTrack,
            onOpenAlbum = onOpenAlbum
        )
    }
}

@Composable
fun SearchDetailModalSheet(
    state: SearchUiState,
    activeTrackId: String?,
    reduceMotion: Boolean,
    onCloseDetail: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit = {},
    favoriteTrackIds: Set<String> = emptySet(),
    onToggleFavoriteTrack: (TrackEntity) -> Unit = {}
) {
    val detailTitle = state.detailTitle ?: return
    val colors = LocalSpofyColors.current
    val verifiedBadgeColor = if (colors.background.luminance() < 0.5f) Color(0xFFC5F0C9) else Color(0xFF0F7B34)
    var expandAllTracks by remember(detailTitle) { mutableStateOf(false) }
    var expandAllReleases by remember(detailTitle) { mutableStateOf(false) }

    BackHandler(enabled = true) {
        onCloseDetail()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        if (state.detailIsArtist) {
            val uniqueTracks = remember(state.detailTracks) { state.detailTracks.distinctBy { it.id } }
            val visibleTracks = if (expandAllTracks) uniqueTracks else uniqueTracks.take(5)
            val visibleReleases = if (expandAllReleases) state.detailReleases else state.detailReleases.take(4)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(bottom = 36.dp)
            ) {
                // Full-bleed Spotify-style Hero Header
                item(key = "artist-hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(308.dp)
                            .background(colors.surfaceMuted)
                    ) {
                        if (!state.detailArtworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = state.detailArtworkUri,
                                contentDescription = detailTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Black.copy(alpha = 0.50f),
                                            0.48f to Color.Transparent,
                                            0.84f to colors.background.copy(alpha = 0.78f),
                                            1.0f to colors.background
                                        )
                                    )
                                )
                        )
                        IconButton(
                            onClick = onCloseDetail,
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(start = 6.dp, top = 6.dp)
                                .align(Alignment.TopStart)
                                .size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = detailTitle,
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = verifiedBadgeColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = state.detailSubtitle ?: "Artis Terverifikasi",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                // Spotify Action Bar: mini cover thumb + Shuffle + emerald Play button
                item(key = "artist-actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val miniArt = uniqueTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                            ?: state.detailReleases.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                            ?: state.detailArtworkUri
                        Box(
                            modifier = Modifier
                                .size(width = 34.dp, height = 42.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceMuted)
                        ) {
                            if (!miniArt.isNullOrBlank()) {
                                AsyncImage(
                                    model = miniArt,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (uniqueTracks.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val shuffled = uniqueTracks.shuffled()
                                        onPlayTrack(shuffled.first(), shuffled)
                                        onCloseDetail()
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Putar acak",
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentPrimary)
                                        .tactileClickable(reduceMotion) {
                                            onPlayTrack(uniqueTracks.first(), uniqueTracks)
                                            onCloseDetail()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Putar semua",
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Populer section
                item(key = "artist-popular-header") {
                    Text(
                        text = "Populer",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }

                if (state.detailLoading && uniqueTracks.isEmpty()) {
                    item(key = "artist-loading") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            LoadingSkeletonList(count = 5)
                        }
                    }
                } else if (uniqueTracks.isEmpty()) {
                    item(key = "artist-empty") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            EmptyStateCard(
                                title = "Tidak ada daftar lagu",
                                message = "Daftar lagu belum tersedia dari sumber ini."
                            )
                        }
                    }
                } else {
                    itemsIndexed(visibleTracks, key = { idx, track -> "art_tr_${idx}_${track.id}" }) { idx, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textSecondary,
                                modifier = Modifier.width(24.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    onPlay = {
                                        onPlayTrack(track, uniqueTracks)
                                        onCloseDetail()
                                    },
                                    onMore = { onOpenTrackActions(track) },
                                    trailingAction = if (track.id in favoriteTrackIds) {
                                        {
                                            IconButton(
                                                onClick = { onToggleFavoriteTrack(track) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Tersimpan di Lagu yang Disukai",
                                                    tint = colors.accentPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }

                    if (uniqueTracks.size > 5) {
                        item(key = "artist-more-tracks") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = Color.Transparent,
                                    shape = CircleShape,
                                    border = BorderStroke(0.75.dp, colors.divider),
                                    modifier = Modifier.tactileClickable(reduceMotion) { expandAllTracks = !expandAllTracks }
                                ) {
                                    Text(
                                        text = if (expandAllTracks) "Tampilkan lebih sedikit" else "Tampilkan lainnya",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Pilihan Artis (highlight top release)
                val highlightRelease = state.detailReleases.firstOrNull()
                if (highlightRelease != null) {
                    item(key = "artist-pick") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Pilihan Artis",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surface)
                                    .tactileClickable(reduceMotion) { onOpenAlbum(highlightRelease) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Album, null, tint = colors.textSecondary)
                                    if (!highlightRelease.artworkUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = highlightRelease.artworkUri,
                                            contentDescription = highlightRelease.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Rilis terbaru",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accentPrimary
                                    )
                                    Text(
                                        text = highlightRelease.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = if (highlightRelease.trackCount > 1) {
                                        "Album · ${highlightRelease.trackCount} lagu"
                                    } else {
                                        "Single · ${highlightRelease.artist}"
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Rilis populer (Albums & Singles)
                if (state.detailReleases.isNotEmpty()) {
                    item(key = "artist-releases-header") {
                        Text(
                            text = "Rilis populer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(visibleReleases, key = { idx, rel -> "rel_${idx}_${rel.id}" }) { _, rel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tactileClickable(reduceMotion) { onOpenAlbum(rel) }
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Album, null, tint = colors.textSecondary)
                                if (!rel.artworkUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = rel.artworkUri,
                                        contentDescription = rel.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = rel.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val relType = if (rel.trackCount > 1) "Album · ${rel.trackCount} lagu" else "Single · ${rel.artist}"
                                Text(
                                    text = relType,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (state.detailReleases.size > 4) {
                        item(key = "artist-discography-btn") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = Color.Transparent,
                                    shape = CircleShape,
                                    border = BorderStroke(0.75.dp, colors.divider),
                                    modifier = Modifier.tactileClickable(reduceMotion) { expandAllReleases = !expandAllReleases }
                                ) {
                                    Text(
                                        text = if (expandAllReleases) "Sembunyikan diskografi" else "Lihat diskografi",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Menampilkan [Artis] (Featured Playlists / Radio)
                if (state.detailFeaturedPlaylists.isNotEmpty()) {
                    item(key = "artist-featured-section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Menampilkan $detailTitle",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.detailFeaturedPlaylists.size) { idx ->
                                    val pl = state.detailFeaturedPlaylists[idx]
                                    Column(
                                        modifier = Modifier
                                            .width(142.dp)
                                            .tactileClickable(reduceMotion) { onOpenAlbum(pl) },
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(142.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(32.dp))
                                            if (!pl.artworkUri.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = pl.artworkUri,
                                                    contentDescription = pl.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Text(
                                            text = pl.title,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Tentang card (bio + artwork, Klip section intentionally excluded)
                if (!state.detailArtworkUri.isNullOrBlank() || state.detailDescription.isNotBlank()) {
                    item(key = "artist-about") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Tentang",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    if (!state.detailArtworkUri.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(190.dp)
                                                .background(colors.surfaceMuted)
                                        ) {
                                            AsyncImage(
                                                model = state.detailArtworkUri,
                                                contentDescription = detailTitle,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(Color.Transparent, colors.surface)
                                                        )
                                                    )
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = detailTitle,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = verifiedBadgeColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = state.detailSubtitle ?: "Artis Terverifikasi",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        if (state.detailDescription.isNotBlank()) {
                                            Text(
                                                text = state.detailDescription,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textSecondary,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val uniqueDetailTracks = remember(state.detailTracks) { state.detailTracks.distinctBy { it.id } }
            val totalDurMs = remember(uniqueDetailTracks) { uniqueDetailTracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
            val totalMins = (totalDurMs / 60_000L).toInt()
            val albumListState = rememberLazyListState()
            val showAlbumSticky by remember {
                derivedStateOf {
                    albumListState.firstVisibleItemIndex > 0 || albumListState.firstVisibleItemScrollOffset > 300
                }
            }
            val isDark = colors.background.luminance() < 0.5f
            val stickyBg = if (isDark) Color(0xFF3E3E3E) else colors.surface
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = albumListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    contentPadding = PaddingValues(bottom = 110.dp)
                ) {
                item(key = "alb_hero", contentType = "hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        colors.accentPrimary.copy(alpha = 0.25f),
                                        colors.surfaceMuted.copy(alpha = 0.55f),
                                        colors.background
                                    )
                                )
                            )
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            IconButton(
                                onClick = onCloseDetail,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Album, null, tint = colors.textSecondary, modifier = Modifier.size(42.dp))
                                    SpofyArtworkImage(state.detailArtworkUri, detailTitle, Modifier.fillMaxSize(), 116.dp, crossfade = true)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = detailTitle,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!state.detailSubtitle.isNullOrBlank()) {
                                        Text(
                                            text = state.detailSubtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (uniqueDetailTracks.isNotEmpty()) {
                                        Text(
                                            text = "${uniqueDetailTracks.size} lagu • ${formatDurationClock(totalDurMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                            if (uniqueDetailTracks.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            val shuffled = uniqueDetailTracks.shuffled()
                                            onPlayTrack(shuffled.first(), shuffled)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, "Acak", tint = colors.textPrimary)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentPrimary)
                                            .tactileClickable(reduceMotion = reduceMotion) { onPlayTrack(uniqueDetailTracks.first(), uniqueDetailTracks) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, "Putar", tint = colors.onAccent, modifier = Modifier.size(30.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.detailLoading) {
                    item(key = "alb_loading") { LoadingSkeletonList(count = 5) }
                } else if (uniqueDetailTracks.isEmpty()) {
                    item(key = "alb_empty") {
                        EmptyStateCard(
                            title = "Tidak ada daftar lagu",
                            message = "Daftar lagu belum tersedia dari sumber ini."
                        )
                    }
                } else {
                    itemsIndexed(
                        items = uniqueDetailTracks,
                        key = { _, track -> "det_${track.id}" },
                        contentType = { _, _ -> "track_row" }
                    ) { _, track ->
                        TrackRowItem(
                            track = track,
                            isActive = track.id == activeTrackId,
                            reduceMotion = reduceMotion,
                            onPlay = {
                                onPlayTrack(track, uniqueDetailTracks)
                                onCloseDetail()
                            },
                            onMore = { onOpenTrackActions(track) }
                        )
                    }
                    item(key = "alb_summary_footer") {
                        Text(
                            text = if (totalMins > 0) "${uniqueDetailTracks.size} lagu • $totalMins mnt" else "${uniqueDetailTracks.size} lagu",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
                        )
                    }
                }
            }
                AnimatedVisibility(
                    visible = showAlbumSticky,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(stickyBg)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(start = 6.dp, end = 80.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onCloseDetail,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                            }
                            Text(
                                text = detailTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uniqueDetailTracks.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 16.dp)
                                    .offset(y = 24.dp)
                                    .size(48.dp)
                                    .shadow(6.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(colors.accentPrimary)
                                    .tactileClickable(reduceMotion = reduceMotion) {
                                        onPlayTrack(uniqueDetailTracks.first(), uniqueDetailTracks)
                                        onCloseDetail()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, "Putar", tint = colors.onAccent, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryHubOverlay(
    hub: CategoryHubUiState,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onBack: () -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onArtistClick: (String) -> Unit
) {
    val colors = LocalSpofyColors.current
    val accent = remember(hub.accentHex) { Color(hub.accentHex.toInt()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(bottom = bottomReserve)
    ) {
        item(key = "hub_hero", contentType = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent,
                                accent.copy(alpha = 0.55f),
                                colors.background
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White
                    )
                }
                Text(
                    text = hub.title,
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                )
            }
        }

        if (hub.isLoading) {
            item(key = "hub_loading") {
                Box(modifier = Modifier.padding(16.dp)) {
                    LoadingSkeletonList(count = 5)
                }
            }
        } else if (hub.errorMessage != null && hub.tracks.isEmpty()) {
            item(key = "hub_err") {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(title = hub.title, message = hub.errorMessage)
                }
            }
        } else {
            if (hub.playlists.isNotEmpty()) {
                item(key = "hub_alb_hdr", contentType = "header") {
                    Text(
                        text = "Rilis & Album Pilihan",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                item(key = "hub_alb_row", contentType = "carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(hub.playlists.distinctBy { it.id }, key = { _, a -> "halb_${a.id}" }) { _, alb ->
                            Column(
                                modifier = Modifier
                                    .width(138.dp)
                                    .clickable { onOpenAlbum(alb) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(138.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Album, null, tint = colors.textSecondary, modifier = Modifier.size(32.dp))
                                    SpofyArtworkImage(alb.artworkUri, alb.title, Modifier.fillMaxSize(), 138.dp)
                                }
                                Text(
                                    text = alb.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = alb.artist,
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

            if (hub.tracks.isNotEmpty()) {
                item(key = "hub_tr_hdr", contentType = "header") {
                    Text(
                        text = "Lagu Terpopuler",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 6.dp)
                    )
                }
                val uniqueTracks = hub.tracks.distinctBy { it.id }
                itemsIndexed(
                    items = uniqueTracks,
                    key = { _, t -> "htr_${t.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { _, track ->
                    TrackRowItem(
                        track = track,
                        isActive = track.id == activeTrackId,
                        reduceMotion = reduceMotion,
                        onPlay = { onPlayTrack(track, uniqueTracks) },
                        onMore = { onOpenTrackActions(track) },
                        onArtistClick = onArtistClick
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseCategoryTile(
    spec: BrowseCategorySpec,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(94.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(spec.bgColor)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(12.dp)
    ) {
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .align(Alignment.TopStart)
        )

        Box(
            modifier = Modifier
                .size(56.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 12.dp)
                .graphicsLayer { rotationZ = 24f }
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x38000000)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
