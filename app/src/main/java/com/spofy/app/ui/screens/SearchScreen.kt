package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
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
import com.spofy.app.ui.SearchUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.LiquidAnimatedPillButton
import com.spofy.app.ui.components.LoadingSkeletonList
import com.spofy.app.ui.components.TrackRowItem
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
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilterMode) -> Unit,
    onToggleLosslessLocal: () -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenArtistByName: (String) -> Unit = {},
    onCloseDetail: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    hostDetailSheetExternally: Boolean = true
) {
    val colors = LocalSpofyColors.current

    val browseCategories = listOf(
        BrowseCategorySpec("Musik Indonesia", "Pop Indonesia Terbaru", SpofyBrandAccents.TileMagenta, Icons.Rounded.MusicNote),
        BrowseCategorySpec("Charts & Viral", "Top Hits Indonesia", SpofyBrandAccents.TileTeal, Icons.Rounded.GraphicEq),
        BrowseCategorySpec("K-Pop & Pop Asia", "K-Pop Hits", SpofyBrandAccents.TileIndigo, Icons.Rounded.Album),
        BrowseCategorySpec("Indie & R&B", "Tulus Hindia Pamungkas", SpofyBrandAccents.TilePurple, Icons.Rounded.Headphones),
        BrowseCategorySpec("Global Pop", "Billboard Top Hits", SpofyBrandAccents.TileSlateBlue, Icons.Rounded.MusicNote),
        BrowseCategorySpec("Akustik & Santai", "Acoustic Chill Songs", SpofyBrandAccents.TileCharcoal, Icons.Rounded.Album)
    )

    val vibeCards = listOf(
        VibeCardSpec("#nostalgia", "Pop 2000an & 2010an", "Lagu Indonesia 2000an", listOf(Color(0xFF4A3728), Color(0xFF1A1512))),
        VibeCardSpec("#jpop-klasik", "City Pop & Anime Hits", "Japanese City Pop Classics", listOf(Color(0xFF1D4D6B), Color(0xFF0E1D2B))),
        VibeCardSpec("#fokus-kerja", "Instrumental & Lo-Fi", "Lofi Chill Study Beats", listOf(Color(0xFF285038), Color(0xFF112118)))
    )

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

    val activeQuery = fieldValue.text

    BackHandler(enabled = state.detailTitle != null) {
        onCloseDetail()
    }
    BackHandler(enabled = state.detailTitle == null && activeQuery.isNotBlank()) {
        lastSentQuery = ""
        fieldValue = TextFieldValue("")
        onQueryChange("")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Pinned Search Bar outside LazyColumn to prevent IME focus loss / composing drops
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .height(50.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            lastSentQuery = ""
                            fieldValue = TextFieldValue("")
                            onQueryChange("")
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color(0xFF121212)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(22.dp)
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
                            color = Color(0xFF4A4A52),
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
                            color = Color(0xFF121212),
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(Color(0xFF121212)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (activeQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            lastSentQuery = ""
                            fieldValue = TextFieldValue("")
                            onQueryChange("")
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Hapus kata kunci",
                            tint = Color(0xFF121212)
                        )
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
            if (activeQuery.isBlank()) {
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
                                    onClick = { onQueryChange(cat.query) },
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
                    items(vibeCards.size) { idx ->
                        val card = vibeCards[idx]
                        Box(
                            modifier = Modifier
                                .width(156.dp)
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.verticalGradient(card.gradientColors))
                                .tactileClickable(reduceMotion) { onQueryChange(card.query) }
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
                    SearchFilterMode.SONGS to "Lagu",
                    SearchFilterMode.ALBUMS to "Album",
                    SearchFilterMode.ARTISTS to "Artis",
                    SearchFilterMode.VIDEOS_REMIX to "Remix"
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(modes, key = { _, pair -> pair.first.name }) { _, (mode, label) ->
                        LiquidAnimatedPillButton(
                            label = label,
                            selected = state.filterMode == mode,
                            reduceMotion = reduceMotion,
                            onClick = { onSelectFilter(mode) }
                        )
                    }
                    item(key = "lossless-local") {
                        LiquidAnimatedPillButton(
                            label = "Lossless Lokal",
                            selected = state.losslessLocalOnly,
                            reduceMotion = reduceMotion,
                            onClick = onToggleLosslessLocal
                        )
                    }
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
                item(key = "local-header") {
                    Text(
                        text = "Tersimpan / Lokal (${state.localResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                item(key = "local-container") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            state.localResults.forEach { track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    onPlay = { onPlayTrack(track, state.localResults) },
                                    onMore = { onOpenTrackActions(track) },
                                    onArtistClick = onOpenArtistByName
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "search-loading") {
                    LoadingSkeletonList(count = 5)
                }
            } else {
                when (state.filterMode) {
                    SearchFilterMode.ALBUMS -> {
                        if (state.albums.isEmpty() && state.localResults.isEmpty()) {
                            item(key = "albums-empty") {
                                EmptyStateCard(
                                    title = "Album tidak ditemukan",
                                    message = "Tidak ada album yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else if (state.albums.isNotEmpty()) {
                            item(key = "albums-container") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.albums.forEachIndexed { idx, album ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .tactileClickable(reduceMotion) { onOpenAlbum(album) }
                                                    .padding(12.dp),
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
                                                    if (!album.artworkUri.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = album.artworkUri,
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.size(52.dp)
                                                        )
                                                    }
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
                                            if (idx < state.albums.lastIndex) {
                                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SearchFilterMode.ARTISTS -> {
                        if (state.artists.isEmpty() && state.localResults.isEmpty()) {
                            item(key = "artists-empty") {
                                EmptyStateCard(
                                    title = "Artis tidak ditemukan",
                                    message = "Tidak ada artis yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else if (state.artists.isNotEmpty()) {
                            item(key = "artists-container") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.artists.forEachIndexed { idx, artist ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .tactileClickable(reduceMotion) { onOpenArtist(artist) }
                                                    .padding(12.dp),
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
                                                    if (!artist.artworkUri.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = artist.artworkUri,
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.size(52.dp)
                                                        )
                                                    }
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
                                            if (idx < state.artists.lastIndex) {
                                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                            }
                                        }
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

                        val topArtist = state.artists.firstOrNull()
                        if (topArtist != null && state.filterMode == SearchFilterMode.SONGS) {
                            item(key = "top-artist-match") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .liquidGlassContainer(colors = colors, shape = RoundedCornerShape(14.dp))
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
                                            text = "Artis",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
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
                            item(key = "online-header") {
                                Text(
                                    text = "Lagu (${state.onlineTracks.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                            item(key = "online-container") {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.onlineTracks.distinctBy { it.id }.forEach { track ->
                                            TrackRowItem(
                                                track = track,
                                                isActive = track.id == activeTrackId,
                                                reduceMotion = reduceMotion,
                                                onPlay = { onPlayTrack(track, state.onlineTracks) },
                                                onMore = { onOpenTrackActions(track) },
                                                onArtistClick = onOpenArtistByName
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
        }
    }

    if (!hostDetailSheetExternally && state.detailTitle != null) {
        SearchDetailModalSheet(
            state = state,
            activeTrackId = activeTrackId,
            reduceMotion = reduceMotion,
            onCloseDetail = onCloseDetail,
            onPlayTrack = onPlayTrack,
            onOpenTrackActions = onOpenTrackActions
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchDetailModalSheet(
    state: SearchUiState,
    activeTrackId: String?,
    reduceMotion: Boolean,
    onCloseDetail: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit
) {
    val detailTitle = state.detailTitle ?: return
    val colors = LocalSpofyColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var followingArtist by remember(detailTitle) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onCloseDetail,
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.detailIsArtist) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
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
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = detailTitle,
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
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
                                tint = Color(0xFF3897F0),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.detailSubtitle ?: "Artis Terverifikasi",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFE0E0E5)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = if (followingArtist) colors.accentPrimary.copy(alpha = 0.2f) else Color.Transparent,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (followingArtist) colors.accentPrimary else colors.textSecondary
                        ),
                        modifier = Modifier.tactileClickable(reduceMotion) { followingArtist = !followingArtist }
                    ) {
                        Text(
                            text = if (followingArtist) "Mengikuti" else "Ikuti",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (followingArtist) colors.accentPrimary else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }

                    if (state.detailTracks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.accentPrimary)
                                .tactileClickable(reduceMotion) {
                                    onPlayTrack(state.detailTracks.first(), state.detailTracks)
                                    onCloseDetail()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar semua",
                                tint = Color.Black,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = detailTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!state.detailSubtitle.isNullOrBlank()) {
                        Text(
                            text = state.detailSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.detailIsArtist) {
                    Text(
                        text = "Populer",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
                if (state.detailLoading) {
                    LoadingSkeletonList(count = 4)
                } else if (state.detailTracks.isEmpty()) {
                    EmptyStateCard(
                        title = "Tidak ada daftar lagu",
                        message = "Daftar lagu belum tersedia dari sumber ini."
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        val uniqueDetailTracks = state.detailTracks.distinctBy { it.id }
                        itemsIndexed(uniqueDetailTracks, key = { idx, track -> "det_${idx}_${track.id}" }) { idx, track ->
                            if (state.detailIsArtist) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                                onPlayTrack(track, uniqueDetailTracks)
                                                onCloseDetail()
                                            },
                                            onMore = { onOpenTrackActions(track) }
                                        )
                                    }
                                }
                            } else {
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
                        }
                    }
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
