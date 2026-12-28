package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.core.design.SpofyBrandAccents
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.SavedAlbum
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.ui.CategoryHubUiState
import com.spofy.app.ui.LibraryCollectionLogic
import com.spofy.app.ui.RecentSearchEntry
import com.spofy.app.ui.SearchUiState
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.ErrorStateCard
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.LoadingSkeletonList
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.liquidGlassContainer
import com.spofy.app.ui.components.rememberArtworkDominantColor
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
    profileAvatarPath: String? = null,
    categoryHubState: CategoryHubUiState? = null,
    onOpenDrawer: () -> Unit = {},
    onOpenCategoryHub: (title: String, query: String, accentHex: Long) -> Unit = { _, q, _ -> },
    onCloseCategoryHub: () -> Unit = {},
    onClearAllRecents: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenArtistByName: (String) -> Unit = {},
    onOpenRecentEntry: (RecentSearchEntry) -> Unit = {},
    onRemoveRecentEntry: (String) -> Unit = {},
    onCloseDetail: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onToggleFavoriteTrack: (TrackEntity) -> Unit = {},
    onSetFavoriteTracks: (List<TrackEntity>, Boolean) -> Unit = { _, _ -> },
    savedAlbums: List<SavedAlbum> = emptyList(),
    onToggleSaveAlbum: (AlbumSummary) -> Unit = {},
    onToggleFavoriteRecent: (RecentSearchEntry) -> Unit = {},
    savedTrackIds: Set<String> = favoriteTrackIds,
    onOpenSaveToPlaylist: (TrackEntity) -> Unit = onToggleFavoriteTrack,
    onOpenSaveToPlaylistRecent: (RecentSearchEntry) -> Unit = onToggleFavoriteRecent,
    hostDetailSheetExternally: Boolean = true,
    browseArtworks: List<String> = emptyList(),
    isTabActive: Boolean = true
) {
    val colors = LocalSpofyColors.current
    val verifiedBadgeColor = if (colors.background.luminance() < 0.5f) Color(0xFFC5F0C9) else Color(0xFF0F7B34)

    val browseSections = remember {
        listOf(
            "Lainnya untukmu" to listOf(
                BrowseCategorySpec("Dibuat Untuk Kamu", "Mix Lagu Pop Indonesia Terbaru", Color(0xFF7D62A8), Icons.Rounded.GraphicEq),
                BrowseCategorySpec("Rilis Baru", "New Music Releases 2026", Color(0xFF5D7A1E), Icons.Rounded.Album),
                BrowseCategorySpec("Top Hits ID", "Top Hits Indonesia", SpofyBrandAccents.TileTeal, Icons.Rounded.MusicNote),
                BrowseCategorySpec("Tangga Lagu Global", "Billboard Global Top 50", Color(0xFF7552B0), Icons.Rounded.GraphicEq),
                BrowseCategorySpec("Pop Indonesia", "Pop Indonesia Terbaru", Color(0xFF283EA3), Icons.Rounded.Headphones)
            ),
            "Genre" to listOf(
                BrowseCategorySpec("Pop", "Pop Hits 2026", Color(0xFF477D95), Icons.Rounded.MusicNote),
                BrowseCategorySpec("Musik Indonesia", "Lagu Indonesia Populer", Color(0xFFC91834), Icons.Rounded.MusicNote),
                BrowseCategorySpec("Indie", "Indie Indonesia Tulus Hindia", Color(0xFF8C1932), Icons.Rounded.Headphones),
                BrowseCategorySpec("R&B", "RnB Soul Chill Hits", Color(0xFFBA5D07), Icons.Rounded.Album),
                BrowseCategorySpec("K-Pop & Asia", "K-Pop Hits", Color(0xFF283EA3), Icons.Rounded.Album),
                BrowseCategorySpec("Hip-Hop", "Hip Hop Rap Hits", Color(0xFFBC5900), Icons.Rounded.GraphicEq)
            ),
            "Mood & Aktivitas" to listOf(
                BrowseCategorySpec("Mood", "Mood Booster Playlist", Color(0xFFD62583), Icons.Rounded.MusicNote),
                BrowseCategorySpec("Akustik & Santai", "Acoustic Chill Songs", Color(0xFF965A2B), Icons.Rounded.Album),
                BrowseCategorySpec("Tidur", "Sleep Calm Piano Night", Color(0xFF1E3264), Icons.Rounded.Headphones),
                BrowseCategorySpec("Fokus", "Lofi Chill Study Beats", Color(0xFF285038), Icons.Rounded.Headphones),
                BrowseCategorySpec("Workout & Gym", "Phonk Gym Workout Mix", Color(0xFF9E2B25), Icons.Rounded.GraphicEq),
                BrowseCategorySpec("Pesta", "Party Dance Hits", Color(0xFF7B63A6), Icons.Rounded.GraphicEq)
            ),
            "Jelajahi" to listOf(
                BrowseCategorySpec("Electronic & DJ", "EDM Dance Mix", Color(0xFF14728A), Icons.Rounded.Headphones),
                BrowseCategorySpec("City Pop & Anime", "Japanese City Pop Classics", Color(0xFF1D4D6B), Icons.Rounded.Album),
                BrowseCategorySpec("Klasik & Piano", "Classical Piano Focus", Color(0xFF3E4C59), Icons.Rounded.Album),
                BrowseCategorySpec("Dekade 2000an", "Lagu Indonesia 2000an", Color(0xFF8E5B3A), Icons.Rounded.MusicNote)
            )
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
    // Explicit IME intent prevents Android focus restore from popping the keyboard after returning from player/artist/background
    var wantImeFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val searchFieldInteraction = remember { MutableInteractionSource() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isOverlayOpen = state.detailTitle != null || categoryHubState != null
    val searchListState = rememberLazyListState()
    val isDraggingSearchList by searchListState.interactionSource.collectIsDraggedAsState()

    val dismissImeAndFocus: () -> Unit = {
        wantImeFocus = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LaunchedEffect(searchFieldInteraction) {
        searchFieldInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                wantImeFocus = true
            }
        }
    }
    LaunchedEffect(wantImeFocus, isSearchFocused, isOverlayOpen, isTabActive) {
        if (!isTabActive || isOverlayOpen || !wantImeFocus || !isSearchFocused) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        } else {
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }
    LaunchedEffect(isDraggingSearchList) {
        if (isDraggingSearchList) {
            wantImeFocus = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        dismissImeAndFocus()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        dismissImeAndFocus()
    }
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val activeQuery = fieldValue.text

    LaunchedEffect(activeQuery) {
        searchListState.scrollToItem(0)
    }
    LaunchedEffect(state.suggestions.size, activeQuery) {
        if (activeQuery.isNotBlank() && state.suggestions.isNotEmpty() &&
            searchListState.firstVisibleItemIndex <= 1 &&
            !searchListState.isScrollInProgress
        ) {
            searchListState.scrollToItem(0)
        }
    }

    BackHandler(enabled = isTabActive && categoryHubState != null) {
        dismissImeAndFocus()
        onCloseCategoryHub()
    }
    BackHandler(enabled = isTabActive && categoryHubState == null && state.detailTitle != null) {
        dismissImeAndFocus()
        onCloseDetail()
    }
    BackHandler(enabled = isTabActive && categoryHubState == null && state.detailTitle == null && (isSearchFocused || activeQuery.isNotBlank())) {
        dismissImeAndFocus()
        if (activeQuery.isNotBlank()) {
            lastSentQuery = ""
            fieldValue = TextFieldValue("")
            onQueryChange("")
        }
        isSearchFocused = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Spotify-style static header (zero LazyColumn viewport relayout on scroll, strictly no camera icon)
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
                    accentIndex = profileAvatarAccent,
                    avatarPath = profileAvatarPath
                )
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.textPrimary
                )
            }
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .height(46.dp)
                    .tactileClickable(reduceMotion = reduceMotion) {
                        isSearchFocused = true
                        wantImeFocus = true
                    }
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
                            dismissImeAndFocus()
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
                                val cappedText = next.text.take(120)
                                val cappedVal = if (cappedText.length == next.text.length) {
                                    next
                                } else {
                                    next.copy(
                                        text = cappedText,
                                        selection = androidx.compose.ui.text.TextRange(
                                            next.selection.start.coerceAtMost(cappedText.length),
                                            next.selection.end.coerceAtMost(cappedText.length)
                                        )
                                    )
                                }
                                fieldValue = cappedVal
                                if (cappedVal.text != lastSentQuery) {
                                    lastSentQuery = cappedVal.text
                                    onQueryChange(cappedVal.text)
                                }
                            },
                            enabled = !isOverlayOpen,
                            singleLine = true,
                            interactionSource = searchFieldInteraction,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    dismissImeAndFocus()
                                }
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(colors.accentPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties { canFocus = wantImeFocus && !isOverlayOpen }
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

        val visibleRecentSearches = remember(recentSearches) {
            val seen = mutableSetOf<String>()
            recentSearches.filter { entry ->
                if (entry.isArtist && (entry.title.isBlank() || entry.title.equals("Unknown Artist", ignoreCase = true) || entry.title.equals("<unknown>", ignoreCase = true))) {
                    return@filter false
                }
                val sig = if (entry.isArtist) {
                    "ar:${entry.title.lowercase().trim()}"
                } else {
                    val artistPart = entry.subtitle.removePrefix("Lagu · ").removePrefix("Lagu").trim()
                    val cleanArtist = if (artistPart.equals("Unknown Artist", ignoreCase = true)) "" else artistPart.lowercase()
                    "tr:${entry.title.lowercase().trim()}|$cleanArtist"
                }
                seen.add(sig)
            }
        }
        val dedupLocalAll = remember(state.localResults) {
            state.localResults.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
        }
        val uniqueOnlineAll = remember(state.onlineTracks) {
            state.onlineTracks.distinctBy { it.id }
        }
        val extraLocalAll = remember(dedupLocalAll, uniqueOnlineAll) {
            val onlineKeys = uniqueOnlineAll.map { "${it.title.lowercase()}|${it.artist.lowercase()}" }.toSet()
            dedupLocalAll.filter { "${it.title.lowercase()}|${it.artist.lowercase()}" !in onlineKeys }.take(8)
        }

        LazyColumn(
            state = searchListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomReserve
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        if (visibleRecentSearches.isNotEmpty()) {
                            TextButton(onClick = onClearAllRecents) {
                                Text("Hapus semua", color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (visibleRecentSearches.isEmpty()) {
                    item(key = "recent-empty", contentType = "empty") {
                        EmptyStateCard(
                            title = "Belum ada riwayat pencarian",
                            message = "Lagu dan artis yang kamu putar atau cari akan muncul di sini.",
                            icon = Icons.Rounded.Search
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleRecentSearches,
                        key = { _, e -> e.key },
                        contentType = { _, _ -> "recent_row" }
                    ) { _, entry ->
                        val isEntryActive = !entry.isArtist && entry.trackId != null && entry.trackId == activeTrackId
                        val cleanSub = if (!entry.isArtist && entry.subtitle.contains("Unknown Artist", ignoreCase = true)) {
                            "Lagu"
                        } else {
                            entry.subtitle
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    dismissImeAndFocus()
                                    onOpenRecentEntry(entry)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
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
                                    sizeDp = 48.dp,
                                    crossfade = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isEntryActive) {
                                        MiniEqualizerBars(color = colors.accentPrimary)
                                    }
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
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
                                    text = cleanSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!entry.isArtist && entry.trackId != null) {
                                    val isSavedEntry = entry.trackId in savedTrackIds
                                    IconButton(
                                        onClick = {
                                            dismissImeAndFocus()
                                            onOpenSaveToPlaylistRecent(entry)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSavedEntry) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                            contentDescription = if (isSavedEntry) "Tersimpan di playlist atau disukai" else "Simpan ke playlist",
                                            tint = if (isSavedEntry) colors.accentPrimary else colors.textSecondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveRecentEntry(entry.key) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus dari riwayat",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (activeQuery.isBlank()) {
                browseSections.forEachIndexed { secIdx, (secTitle, secCats) ->
                    item(key = "browse-hdr-$secIdx", contentType = "browse_header") {
                        Text(
                            text = secTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(top = if (secIdx == 0) 2.dp else 14.dp, bottom = 0.dp)
                        )
                    }
                    secCats.chunked(2).forEachIndexed { rowIdx, pair ->
                        item(key = "browse-row-$secIdx-$rowIdx", contentType = "browse_row") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEachIndexed { colIdx, cat ->
                                    val artIdx = (secIdx * 6 + rowIdx * 2 + colIdx)
                                    val tileArtwork = browseArtworks.getOrNull(artIdx % browseArtworks.size.coerceAtLeast(1))
                                        ?.takeIf { browseArtworks.isNotEmpty() }
                                    BrowseCategoryTile(
                                        spec = cat,
                                        artworkUri = tileArtwork,
                                        reduceMotion = reduceMotion,
                                        onClick = { onOpenCategoryHub(cat.title, cat.query, cat.bgColor.toArgb().toLong() and 0xFFFFFFFFL) },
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
            } else {
            if (state.errorMessage != null) {
                item(key = "search-error") {
                    ErrorStateCard(
                        message = state.errorMessage,
                        onRetry = { onQueryChange(state.query) }
                    )
                }
            }

            item(key = "search-suggestions-global") {
                if (state.suggestions.isNotEmpty()) {
                    val qTrim = activeQuery.trim()
                    Column(modifier = Modifier.fillMaxWidth()) {
                        state.suggestions.take(5).forEach { suggestion ->
                            val matchIdx = if (qTrim.isNotEmpty()) suggestion.indexOf(qTrim, ignoreCase = true) else -1
                            val styledSuggestion = remember(suggestion, qTrim, matchIdx, colors.textPrimary, colors.textSecondary) {
                                buildAnnotatedString {
                                    if (matchIdx >= 0) {
                                        if (matchIdx > 0) {
                                            withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Normal)) {
                                                append(suggestion.substring(0, matchIdx))
                                            }
                                        }
                                        withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Bold)) {
                                            append(suggestion.substring(matchIdx, matchIdx + qTrim.length))
                                        }
                                        if (matchIdx + qTrim.length < suggestion.length) {
                                            withStyle(SpanStyle(color = colors.textSecondary, fontWeight = FontWeight.Normal)) {
                                                append(suggestion.substring(matchIdx + qTrim.length))
                                            }
                                        }
                                    } else {
                                        withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Medium)) {
                                            append(suggestion)
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        dismissImeAndFocus()
                                        lastSentQuery = suggestion
                                        fieldValue = TextFieldValue(suggestion, TextRange(suggestion.length))
                                        onQueryChange(suggestion)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = styledSuggestion,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Gunakan saran",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLoading && state.onlineTracks.isEmpty() && state.artists.isEmpty() && state.albums.isEmpty()) {
                item(key = "search-loading", contentType = "skeleton") {
                    LoadingSkeletonList(count = 5)
                }
            } else {
                val matchedArtists = state.artists.take(if (state.preferArtistFirst) 3 else 1)
                val showArtistBeforeSongs = state.preferArtistFirst && matchedArtists.isNotEmpty()

                if (showArtistBeforeSongs) {
                            item(key = "top-artist-match") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    matchedArtists.forEach { topArtist ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(colors.surface)
                                                .tactileClickable(reduceMotion) {
                                                    dismissImeAndFocus()
                                                    onOpenArtist(topArtist)
                                                }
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
                                                    SpofyArtworkImage(
                                                        uri = topArtist.artworkUri,
                                                        contentDescription = topArtist.name,
                                                        sizeDp = 56.dp,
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
                                                        tint = verifiedBadgeColor,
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
                            }
                        }

                        if (state.onlineTracks.isEmpty() && state.localResults.isEmpty() && state.errorMessage == null && !showArtistBeforeSongs) {
                            item(key = "tracks-empty") {
                                EmptyStateCard(
                                    title = "Lagu tidak ditemukan",
                                    message = "Tidak ada lagu yang cocok untuk \"${state.query}\"."
                                )
                            }
                        } else if (state.onlineTracks.isNotEmpty()) {
                            item(key = "online-header", contentType = "header") {
                                Text(
                                    text = if (showArtistBeforeSongs) "Lagu Populer (${state.onlineTracks.size})" else "Lagu (${state.onlineTracks.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                            val uniqueOnline = uniqueOnlineAll
                            itemsIndexed(
                                items = uniqueOnline,
                                key = { _, tr -> "sonl_${tr.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { _, track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    reduceMotion = reduceMotion,
                                    horizontalPadding = 0.dp,
                                    onPlay = {
                                        dismissImeAndFocus()
                                        onPlayTrack(track, emptyList())
                                    },
                                    onMore = {
                                        dismissImeAndFocus()
                                        onOpenTrackActions(track)
                                    },
                                    onArtistClick = { name ->
                                        dismissImeAndFocus()
                                        onOpenArtistByName(name)
                                    },
                                    trailingAction = {
                                        val isSaved = track.id in savedTrackIds
                                        IconButton(
                                            onClick = {
                                                dismissImeAndFocus()
                                                onOpenSaveToPlaylist(track)
                                            },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                contentDescription = if (isSaved) "Tersimpan di playlist atau disukai" else "Simpan ke playlist",
                                                tint = if (isSaved) colors.accentPrimary else colors.textSecondary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        // When searching by song title, show strongly matching artist cleanly below songs
                        if (!showArtistBeforeSongs && matchedArtists.isNotEmpty()) {
                            item(key = "secondary-artist-match") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Artis terkait",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    matchedArtists.forEach { topArtist ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(colors.surface)
                                                .tactileClickable(reduceMotion) {
                                                    dismissImeAndFocus()
                                                    onOpenArtist(topArtist)
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.surfaceMuted),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Person, null, tint = colors.textSecondary)
                                                if (!topArtist.artworkUri.isNullOrBlank()) {
                                                    SpofyArtworkImage(
                                                        uri = topArtist.artworkUri,
                                                        contentDescription = topArtist.name,
                                                        sizeDp = 48.dp,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = topArtist.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Artis",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
            }
            if (extraLocalAll.isNotEmpty()) {
                item(key = "local-secondary-header", contentType = "header") {
                    Text(
                        text = "Tersimpan / Lokal (${extraLocalAll.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
                itemsIndexed(
                    items = extraLocalAll,
                    key = { _, tr -> "sloc_${tr.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { _, track ->
                    TrackRowItem(
                        track = track,
                        isActive = track.id == activeTrackId,
                        reduceMotion = reduceMotion,
                        horizontalPadding = 0.dp,
                            onPlay = {
                                dismissImeAndFocus()
                                onPlayTrack(track, emptyList())
                            },
                            onMore = {
                                dismissImeAndFocus()
                                onOpenTrackActions(track)
                            },
                            onArtistClick = { name ->
                                dismissImeAndFocus()
                                onOpenArtistByName(name)
                            },
                            trailingAction = {
                                val isSaved = track.id in savedTrackIds
                                IconButton(
                                    onClick = {
                                        dismissImeAndFocus()
                                        onOpenSaveToPlaylist(track)
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (isSaved) "Tersimpan di playlist atau disukai" else "Simpan ke playlist",
                                        tint = if (isSaved) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        )
                }
            }
        }
        }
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
    }
    }

    if (!hostDetailSheetExternally && state.detailTitle != null) {
        SearchDetailModalSheet(
            state = state,
            activeTrackId = activeTrackId,
            favoriteTrackIds = favoriteTrackIds,
            savedTrackIds = savedTrackIds,
            reduceMotion = reduceMotion,
            bottomReserve = bottomReserve,
            onCloseDetail = onCloseDetail,
            onPlayTrack = onPlayTrack,
            onOpenTrackActions = onOpenTrackActions,
            onToggleFavoriteTrack = onToggleFavoriteTrack,
            onSetFavoriteTracks = onSetFavoriteTracks,
            savedAlbums = savedAlbums,
            onToggleSaveAlbum = onToggleSaveAlbum,
            onOpenSaveToPlaylist = onOpenSaveToPlaylist,
            onOpenAlbum = onOpenAlbum,
            onOpenArtistByName = onOpenArtistByName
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
    savedTrackIds: Set<String> = favoriteTrackIds,
    onToggleFavoriteTrack: (TrackEntity) -> Unit = {},
    onSetFavoriteTracks: (List<TrackEntity>, Boolean) -> Unit = { _, _ -> },
    savedAlbums: List<SavedAlbum> = emptyList(),
    onToggleSaveAlbum: (AlbumSummary) -> Unit = {},
    onOpenSaveToPlaylist: (TrackEntity) -> Unit = onToggleFavoriteTrack,
    onOpenArtistByName: (String) -> Unit = {},
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit = {},
    bottomReserve: Dp = 36.dp
) {
    val detailTitle = state.detailTitle ?: return
    val colors = LocalSpofyColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(detailTitle) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    val verifiedBadgeColor = if (colors.background.luminance() < 0.5f) Color(0xFFC5F0C9) else Color(0xFF0F7B34)
    var expandAllTracks by remember(detailTitle) { mutableStateOf(false) }
    var discographyArtistTitle by remember { mutableStateOf<String?>(null) }
    val showDiscography = state.detailIsArtist && discographyArtistTitle == detailTitle

    BackHandler(enabled = !showDiscography) {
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
            val detailDensity = LocalDensity.current
            val stickyBarHeightPx = WindowInsets.statusBars.getTop(detailDensity) + with(detailDensity) { 56.dp.roundToPx() }
            val artistBgStartPx = with(detailDensity) { 16.dp.toPx() }
            val artistBgFadeRangePx = with(detailDensity) { 64.dp.toPx() }
            val artistRevealRangePx = with(detailDensity) { 48.dp.toPx() }
            val artistPlayHalfPx = with(detailDensity) { 26.dp.toPx() }
            val artistPlayBottomOffsetPx = with(detailDensity) { 36.dp.toPx() } // 10.dp bottom pad + 26.dp half
            val uniqueTracks = remember(state.detailTracks) { state.detailTracks.distinctBy { it.id } }
            val visibleTracks = if (expandAllTracks) uniqueTracks else uniqueTracks.take(5)
            val visibleReleases = state.detailReleases.take(4)
            val artistListState = rememberLazyListState()
            val artistBgProgress: () -> Float = remember(artistListState, artistBgStartPx, artistBgFadeRangePx) {
                {
                    if (artistListState.firstVisibleItemIndex > 0) 1f
                    else ((artistListState.firstVisibleItemScrollOffset - artistBgStartPx) / artistBgFadeRangePx).coerceIn(0f, 1f)
                }
            }
            val artistStickyProgress: () -> Float = remember(artistListState, stickyBarHeightPx, artistRevealRangePx) {
                {
                    val info = artistListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "artist-actions" }
                    if (info != null) {
                        val distToEdge = info.offset + info.size - stickyBarHeightPx
                        ((artistRevealRangePx - distToEdge) / artistRevealRangePx).coerceIn(0f, 1f)
                    } else if (artistListState.firstVisibleItemIndex > 1) {
                        1f
                    } else {
                        0f
                    }
                }
            }
            val showArtistSticky by remember(stickyBarHeightPx) {
                derivedStateOf {
                    val info = artistListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "artist-actions" }
                    if (info != null) {
                        info.offset + info.size <= stickyBarHeightPx
                    } else {
                        artistListState.firstVisibleItemIndex > 1
                    }
                }
            }
            val isDarkArtist = colors.background.luminance() < 0.5f
            val artistStickyBg = if (isDarkArtist) Color(0xFF181818) else colors.surface

            Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = artistListState,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(bottom = bottomReserve)
            ) {
                // Full-bleed Spotify-style Hero Header
                item(key = "artist-hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(308.dp)
                            .clipToBounds()
                            .background(colors.surfaceMuted)
                    ) {
                        if (!state.detailArtworkUri.isNullOrBlank()) {
                            SpofyArtworkImage(
                                uri = state.detailArtworkUri,
                                contentDescription = detailTitle,
                                sizeDp = 308.dp,
                                crossfade = false,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val off = if (artistListState.firstVisibleItemIndex == 0) {
                                            artistListState.firstVisibleItemScrollOffset.toFloat()
                                        } else 900f
                                        val p = (off / 620f).coerceIn(0f, 1f)
                                        translationY = off * 0.35f
                                        scaleX = 1f + p * 0.06f
                                        scaleY = 1f + p * 0.06f
                                    }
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
                        Spacer(modifier = Modifier.height(1.dp))
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .graphicsLayer {
                                    val off = if (artistListState.firstVisibleItemIndex == 0) {
                                        artistListState.firstVisibleItemScrollOffset.toFloat()
                                    } else 600f
                                    val p = (off / 420f).coerceIn(0f, 1f)
                                    alpha = 1f - p * 0.85f
                                    translationY = -off * 0.14f
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = detailTitle,
                                style = MaterialTheme.typography.displayLarge,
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
                                SpofyArtworkImage(
                                    uri = miniArt,
                                    contentDescription = null,
                                    sizeDp = 42.dp,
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
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Putar shuffle",
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.size(52.dp))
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
                                    horizontalPadding = 0.dp,
                                    onPlay = {
                                        onPlayTrack(track, uniqueTracks)
                                    },
                                    onMore = { onOpenTrackActions(track) },
                                    trailingAction = {
                                        val isSaved = track.id in savedTrackIds
                                        IconButton(
                                            onClick = { onOpenSaveToPlaylist(track) },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                contentDescription = if (isSaved) "Tersimpan di playlist atau disukai" else "Simpan ke playlist",
                                                tint = if (isSaved) colors.accentPrimary else colors.textSecondary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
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
                                        SpofyArtworkImage(
                                            uri = highlightRelease.artworkUri,
                                            contentDescription = highlightRelease.title,
                                            sizeDp = 64.dp,
                                            crossfade = false,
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
                                    val meta = when {
                                        highlightRelease.trackCount > 1L -> "Album · ${highlightRelease.trackCount} lagu"
                                        highlightRelease.year > 0 -> when (highlightRelease.category) {
                                            "SINGLE" -> "Single · ${highlightRelease.year}"
                                            "COMPILATION" -> "Kompilasi · ${highlightRelease.year}"
                                            else -> "Album · ${highlightRelease.year}"
                                        }
                                        highlightRelease.artist.isNotBlank() -> highlightRelease.artist
                                        else -> "Rilis"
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
                                    SpofyArtworkImage(
                                        uri = rel.artworkUri,
                                        contentDescription = rel.title,
                                        sizeDp = 68.dp,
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
                                val relType = buildString {
                                    when {
                                        rel.trackCount > 1L -> append("Album · ${rel.trackCount} lagu")
                                        rel.year > 0 -> {
                                            when (rel.category) {
                                                "SINGLE" -> append("Single · ${rel.year}")
                                                "COMPILATION" -> append("Kompilasi · ${rel.year}")
                                                else -> append("Album · ${rel.year}")
                                            }
                                        }
                                        rel.artist.isNotBlank() -> append(rel.artist)
                                        else -> append("Rilis")
                                    }
                                }
                                Text(
                                    text = relType,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (state.detailReleases.isNotEmpty() || state.detailFeaturedPlaylists.isNotEmpty()) {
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
                                    modifier = Modifier.tactileClickable(reduceMotion) {
                                        discographyArtistTitle = detailTitle
                                    }
                                ) {
                                    Text(
                                        text = "Lihat diskografi",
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
                                items(
                                    count = state.detailFeaturedPlaylists.size,
                                    key = { idx -> "afpl_${state.detailFeaturedPlaylists[idx].id}" },
                                    contentType = { "featured_playlist_card" }
                                ) { idx ->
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
                                                SpofyArtworkImage(
                                                    uri = pl.artworkUri,
                                                    contentDescription = pl.title,
                                                    sizeDp = 142.dp,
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
                                            SpofyArtworkImage(
                                                uri = state.detailArtworkUri,
                                                contentDescription = detailTitle,
                                                sizeDp = 240.dp,
                                                crossfade = false,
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
                                            var bioExpanded by remember(state.detailDescription) { mutableStateOf(false) }
                                            val showToggle = state.detailDescription.length > 180
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = state.detailDescription,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textSecondary,
                                                    maxLines = if (bioExpanded || !showToggle) Int.MAX_VALUE else 5,
                                                    overflow = if (bioExpanded || !showToggle) TextOverflow.Clip else TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable(enabled = showToggle) { bioExpanded = !bioExpanded }
                                                )
                                                if (showToggle) {
                                                    Text(
                                                        text = if (bioExpanded) "Tampilkan lebih sedikit" else "Baca selengkapnya",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = colors.accentPrimary,
                                                        modifier = Modifier
                                                            .clickable { bioExpanded = !bioExpanded }
                                                            .padding(vertical = 2.dp)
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = artistBgProgress() }
                        .background(artistStickyBg)
                        .then(
                            if (showArtistSticky) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                            } else Modifier
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .height(56.dp)
                        .padding(start = 4.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onCloseDetail,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = if (showArtistSticky) colors.textPrimary else Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = detailTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 68.dp)
                            .graphicsLayer {
                                val p = artistStickyProgress()
                                alpha = p
                                translationY = (1f - p) * 6.dp.toPx()
                            }
                    )
                }
            }
            if (uniqueTracks.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 18.dp)
                        .offset {
                            val info = artistListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "artist-actions" }
                            val centerY = when {
                                info != null -> info.offset + info.size - artistPlayBottomOffsetPx
                                artistListState.firstVisibleItemIndex > 1 -> stickyBarHeightPx.toFloat()
                                else -> stickyBarHeightPx.toFloat()
                            }
                            val pinnedTop = maxOf(centerY, stickyBarHeightPx.toFloat()) - artistPlayHalfPx
                            androidx.compose.ui.unit.IntOffset(0, pinnedTop.toInt())
                        }
                        .graphicsLayer {
                            val ready = artistListState.layoutInfo.visibleItemsInfo.any { it.key == "artist-actions" } ||
                                artistListState.firstVisibleItemIndex > 1
                            alpha = if (ready) 1f else 0f
                        }
                        .size(52.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.accentPrimary)
                        .tactileClickable(reduceMotion = reduceMotion) {
                            onPlayTrack(uniqueTracks.first(), uniqueTracks)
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
        } else {
            val detailDensity = LocalDensity.current
            val stickyBarHeightPx = WindowInsets.statusBars.getTop(detailDensity) + with(detailDensity) { 56.dp.roundToPx() }
            val stickyBgFadeRangePx = with(detailDensity) { 64.dp.toPx() }
            val stickyBgStartPx = with(detailDensity) { 16.dp.toPx() }
            val stickyRevealRangePx = with(detailDensity) { 48.dp.toPx() }
            val albumPlayHalfPx = with(detailDensity) { 26.dp.toPx() }
            val albumPlayBottomOffsetPx = with(detailDensity) { 36.dp.toPx() } // 10.dp bottom pad + 26.dp half
            val uniqueDetailTracks = remember(state.detailTracks) { state.detailTracks.distinctBy { it.id } }
            val totalDurMs = remember(uniqueDetailTracks) { uniqueDetailTracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
            val totalMins = (totalDurMs / 60_000L).toInt()
            val albumListState = rememberLazyListState()
            val albumBgProgress: () -> Float = remember(albumListState, stickyBgStartPx, stickyBgFadeRangePx) {
                {
                    if (albumListState.firstVisibleItemIndex > 0) 1f
                    else ((albumListState.firstVisibleItemScrollOffset - stickyBgStartPx) / stickyBgFadeRangePx).coerceIn(0f, 1f)
                }
            }
            val albumStickyProgress: () -> Float = remember(albumListState, stickyBarHeightPx, stickyRevealRangePx) {
                {
                    val info = albumListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "alb_hero" }
                    if (info != null) {
                        val distToEdge = info.offset + info.size - stickyBarHeightPx
                        ((stickyRevealRangePx - distToEdge) / stickyRevealRangePx).coerceIn(0f, 1f)
                    } else if (albumListState.firstVisibleItemIndex > 0) {
                        1f
                    } else {
                        0f
                    }
                }
            }
            val showAlbumSticky by remember(stickyBarHeightPx) {
                derivedStateOf {
                    val info = albumListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "alb_hero" }
                    if (info != null) {
                        info.offset + info.size <= stickyBarHeightPx
                    } else {
                        albumListState.firstVisibleItemIndex > 0
                    }
                }
            }
            val isDark = colors.background.luminance() < 0.5f
            val defaultTint = if (isDark) Color(0xFF2B2E33) else colors.surfaceMuted
            val rawDominant = rememberArtworkDominantColor(state.detailArtworkUri, defaultTint)
            val heroTint by animateColorAsState(
                targetValue = rawDominant,
                animationSpec = tween(if (reduceMotion) 1 else 320),
                label = "albumHeroTint"
            )
            val albumArtistName = remember(uniqueDetailTracks, state.detailSubtitle) {
                val trackArt = uniqueDetailTracks.firstOrNull {
                    it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true)
                }?.artist
                if (!trackArt.isNullOrBlank()) trackArt
                else state.detailSubtitle.orEmpty()
                    .replace(Regex("""^(Album|Single|Kompilasi|Playlist)\s*[•·]\s*""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""^\d{4}$"""), "")
                    .trim()
            }
            val albumMetaText = remember(state.detailSubtitle, albumArtistName) {
                val raw = state.detailSubtitle.orEmpty().trim()
                when {
                    raw.isBlank() -> "Album"
                    raw.matches(Regex("""^\d{4}$""")) -> "Album • $raw"
                    raw.equals(albumArtistName, ignoreCase = true) -> "Album"
                    else -> raw
                        .replace(Regex("""\s*[•·]\s*YouTube\s+Music""", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("""YouTube\s+Music""", RegexOption.IGNORE_CASE), "")
                        .trim()
                        .ifBlank { "Album" }
                }
            }
            val detailAlbum = state.detailAlbum
            val isAlbumSaved = remember(savedAlbums, detailAlbum) {
                LibraryCollectionLogic.isAlbumSaved(savedAlbums, detailAlbum)
            }
            val stickyBg = if (isDark) heroTint else colors.surface
            val heroFg = if (heroTint.luminance() < 0.48f) Color.White else colors.textPrimary
            val stickyFg = if (isDark || stickyBg.luminance() < 0.45f) Color.White else colors.textPrimary

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = albumListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    contentPadding = PaddingValues(bottom = bottomReserve)
                ) {
                    // Spotify-matched Album Hero: dominant color gradient + centered large square cover
                    item(key = "alb_hero", contentType = "hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to heroTint,
                                            0.55f to heroTint.copy(alpha = 0.65f),
                                            0.90f to colors.background.copy(alpha = 0.96f),
                                            1.0f to colors.background
                                        )
                                    )
                                )
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(bottom = 10.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Spacer(modifier = Modifier.height(56.dp))

                                // Large centered square artwork (hero shadow per R-12)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clipToBounds()
                                        .padding(bottom = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(232.dp)
                                            .graphicsLayer {
                                                val off = if (albumListState.firstVisibleItemIndex == 0) {
                                                    albumListState.firstVisibleItemScrollOffset.toFloat()
                                                } else 700f
                                                val p = (off / 520f).coerceIn(0f, 1f)
                                                val s = 1f - p * 0.20f
                                                scaleX = s
                                                scaleY = s
                                                alpha = 1f - p * 0.65f
                                            }
                                            .shadow(16.dp, RoundedCornerShape(6.dp), clip = false)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Album,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(56.dp)
                                        )
                                        SpofyArtworkImage(
                                            uri = state.detailArtworkUri,
                                            contentDescription = detailTitle,
                                            modifier = Modifier.fillMaxSize(),
                                            sizeDp = 232.dp,
                                            crossfade = true
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = detailTitle,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (albumArtistName.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onOpenArtistByName(albumArtistName) }
                                                .padding(vertical = 2.dp, horizontal = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.surfaceMuted),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = albumArtistName,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = albumMetaText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Spotify action row: mini cover + save (+) + download + shuffle + emerald play
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 16.dp, top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 32.dp, height = 40.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.surfaceMuted)
                                        ) {
                                            SpofyArtworkImage(
                                                uri = state.detailArtworkUri,
                                                contentDescription = null,
                                                sizeDp = 40.dp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                detailAlbum?.let(onToggleSaveAlbum)
                                            },
                                            enabled = detailAlbum != null,
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isAlbumSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                contentDescription = if (isAlbumSaved) "Hapus album dari Koleksi" else "Simpan album ke Koleksi",
                                                tint = if (isAlbumSaved) colors.accentPrimary else colors.textSecondary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDownloadTracksOffline(uniqueDetailTracks) },
                                            enabled = uniqueDetailTracks.isNotEmpty(),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DownloadForOffline,
                                                contentDescription = "Unduh album untuk offline",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }

                                    if (uniqueDetailTracks.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    val shuffled = uniqueDetailTracks.shuffled()
                                                    onPlayTrack(shuffled.first(), shuffled)
                                                },
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Shuffle,
                                                    contentDescription = "Shuffle album",
                                                    tint = colors.accentPrimary,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.size(52.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.detailLoading) {
                        item(key = "alb_loading") { LoadingSkeletonList(count = 6) }
                    } else if (uniqueDetailTracks.isEmpty()) {
                        item(key = "alb_empty") {
                            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                                EmptyStateCard(
                                    title = "Tidak ada daftar lagu",
                                    message = "Daftar lagu belum tersedia dari sumber ini."
                                )
                            }
                        }
                    } else {
                        // Clean text-only Spotify album track rows (no duplicate cover thumbnails)
                        itemsIndexed(
                            items = uniqueDetailTracks,
                            key = { _, track -> "det_${track.id}" },
                            contentType = { _, _ -> "album_track_row" }
                        ) { _, track ->
                            val isActiveTrack = track.id == activeTrackId
                            val isTrackSaved = track.id in savedTrackIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrack(track, uniqueDetailTracks)
                                    }
                                    .padding(start = 18.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isActiveTrack) {
                                            MiniEqualizerBars(color = colors.accentPrimary)
                                        }
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = if (isActiveTrack) colors.accentPrimary else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = track.artist.ifBlank { albumArtistName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenSaveToPlaylist(track) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTrackSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (isTrackSaved) "Tersimpan di playlist atau disukai" else "Simpan ke playlist",
                                        tint = if (isTrackSaved) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenTrackActions(track) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Opsi untuk ${track.title}",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        item(key = "alb_summary_footer") {
                            Text(
                                text = if (totalMins > 0) "${uniqueDetailTracks.size} lagu • $totalMins mnt" else "${uniqueDetailTracks.size} lagu",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)
                            )
                        }
                    }
                }
                // Always-mounted scroll-linked solid sticky header (zero pop, zero clipping, zero text bleed)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = albumBgProgress() }
                            .background(stickyBg)
                            .then(
                                if (showAlbumSticky) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                                } else Modifier
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .height(56.dp)
                            .padding(start = 4.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onCloseDetail,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = if (showAlbumSticky) stickyFg else heroFg,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = detailTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = stickyFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 68.dp)
                                .graphicsLayer {
                                    val p = albumStickyProgress()
                                    alpha = p
                                    translationY = (1f - p) * 6.dp.toPx()
                                }
                        )
                    }
                }
                if (uniqueDetailTracks.isNotEmpty()) {
                    // Single Spotify-style pinned Play button riding continuously up from hero
                    // and clamping half-in / half-out of the solid sticky header bottom seam.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 16.dp)
                            .offset {
                                val info = albumListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "alb_hero" }
                                val centerY = when {
                                    info != null -> info.offset + info.size - albumPlayBottomOffsetPx
                                    albumListState.firstVisibleItemIndex > 0 -> stickyBarHeightPx.toFloat()
                                    else -> stickyBarHeightPx.toFloat()
                                }
                                val pinnedTop = maxOf(centerY, stickyBarHeightPx.toFloat()) - albumPlayHalfPx
                                androidx.compose.ui.unit.IntOffset(0, pinnedTop.toInt())
                            }
                            .graphicsLayer {
                                val ready = albumListState.layoutInfo.visibleItemsInfo.any { it.key == "alb_hero" } ||
                                    albumListState.firstVisibleItemIndex > 0
                                alpha = if (ready) 1f else 0f
                            }
                            .size(52.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.accentPrimary)
                            .tactileClickable(reduceMotion = reduceMotion) {
                                onPlayTrack(uniqueDetailTracks.first(), uniqueDetailTracks)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Putar album",
                            tint = colors.onAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        // Spotify-matched full-screen "Rilis" discography activity/overlay
        AnimatedVisibility(
            visible = showDiscography,
            enter = if (reduceMotion) fadeIn(tween(1)) else slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                initialOffsetX = { it }
            ) + fadeIn(tween(160)),
            exit = if (reduceMotion) fadeOut(tween(1)) else slideOutHorizontally(
                animationSpec = tween(180),
                targetOffsetX = { it }
            ) + fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            ArtistDiscographyOverlay(
                artistName = detailTitle,
                releases = state.detailReleases,
                featuredPlaylists = state.detailFeaturedPlaylists,
                reduceMotion = reduceMotion,
                bottomReserve = bottomReserve,
                onBack = { discographyArtistTitle = null },
                onOpenRelease = onOpenAlbum
            )
        }
    }
}

@Composable
private fun ArtistDiscographyOverlay(
    artistName: String,
    releases: List<AlbumSummary>,
    featuredPlaylists: List<AlbumSummary>,
    reduceMotion: Boolean,
    bottomReserve: Dp = 28.dp,
    onBack: () -> Unit,
    onOpenRelease: (AlbumSummary) -> Unit
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f

    BackHandler(enabled = true) { onBack() }

    val albumsList = remember(releases) {
        releases.filter { it.category == "ALBUM" }
            .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.title.lowercase() })
    }
    val singlesList = remember(releases) {
        releases.filter { it.category == "SINGLE" }
            .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.title.lowercase() })
    }
    val compilationsList = remember(releases) {
        releases.filter { it.category == "COMPILATION" }
            .sortedWith(compareByDescending<AlbumSummary> { it.year }.thenBy { it.title.lowercase() })
    }
    val featuredList = remember(featuredPlaylists) {
        featuredPlaylists.distinctBy { it.id }
    }

    val tabs = remember(albumsList.size, singlesList.size, compilationsList.size, featuredList.size) {
        listOf(
            "Album" to albumsList,
            "Single dan EP" to singlesList,
            "Kompilasi" to compilationsList,
            "Ditampilkan di" to featuredList
        )
    }

    val defaultTabIndex = remember(artistName, tabs) {
        tabs.indexOfFirst { it.second.isNotEmpty() }.coerceAtLeast(0)
    }
    var selectedTabIdx by remember(artistName) { mutableIntStateOf(defaultTabIndex) }
    val activeEntry = tabs.getOrElse(selectedTabIdx) { tabs.first() }
    val activeItems = activeEntry.second
    val discogListState = rememberLazyListState()
    val discogScrolled by remember {
        derivedStateOf {
            discogListState.firstVisibleItemIndex > 0 || discogListState.firstVisibleItemScrollOffset > 36
        }
    }
    LaunchedEffect(selectedTabIdx, artistName) {
        discogListState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Spotify Rilis top app bar with smooth scroll-linked collapse to compact sticky bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) Color(0xFF1A1A1A) else colors.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = colors.textPrimary
                )
            }
            Text(
                text = if (discogScrolled) artistName else "Rilis",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp)
            )
        }

        // Gliding filter chip strip matching Spotify (fixed height prevents mid-scroll LazyColumn relayout)
        val discogChipScroll = rememberScrollState()
        val discogLabels = remember(tabs) { tabs.map { it.first } }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .horizontalScroll(discogChipScroll)
        ) {
            LiquidGlidingPillRow(
                labels = discogLabels,
                selectedIndex = selectedTabIdx,
                reduceMotion = reduceMotion,
                autoScrollState = discogChipScroll,
                pillHeight = 36.dp,
                horizontalSpacing = 8.dp,
                horizontalPadding = 16.dp,
                onSelect = { idx -> selectedTabIdx = idx },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.divider,
            modifier = Modifier.graphicsLayer { alpha = if (discogScrolled) 1f else 0f }
        )

        // Full list of ALL releases sorted newest year first (no cap/truncation)
        LazyColumn(
            state = discogListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomReserve),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "discog_section_hdr") {
                Text(
                    text = activeEntry.first,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )
            }

            if (activeItems.isEmpty()) {
                item(key = "discog_empty") {
                    Text(
                        text = "Belum ada ${activeEntry.first.lowercase()} untuk $artistName.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = activeItems,
                    key = { idx, rel -> "disc_${selectedTabIdx}_${idx}_${rel.id}" },
                    contentType = { _, _ -> "discog_row" }
                ) { _, rel ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .tactileClickable(reduceMotion = reduceMotion) { onOpenRelease(rel) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            if (!rel.artworkUri.isNullOrBlank()) {
                                SpofyArtworkImage(
                                    uri = rel.artworkUri,
                                    contentDescription = rel.title,
                                    sizeDp = 76.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = rel.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val rawSub = when {
                                rel.year > 0 -> rel.year.toString()
                                rel.artist.isNotBlank() -> rel.artist
                                else -> activeEntry.first
                            }
                            val subtitle = remember(rawSub, activeEntry.first) {
                                rawSub
                                    .replace(DISCOG_YT_BULLET_REGEX, "")
                                    .replace(DISCOG_YT_REGEX, "")
                                    .trim()
                                    .ifBlank { activeEntry.first }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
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
    val hubListState = rememberLazyListState()
    val hubDensity = LocalDensity.current
    val hubStickyBarHeightPx = WindowInsets.statusBars.getTop(hubDensity) + with(hubDensity) { 56.dp.roundToPx() }
    val hubBgFadeRangePx = with(hubDensity) { 72.dp.toPx() }
    val hubRevealRangePx = with(hubDensity) { 48.dp.toPx() }
    val hubBgProgress: () -> Float = remember(hubListState, hubBgFadeRangePx) {
        {
            if (hubListState.firstVisibleItemIndex > 0) 1f
            else (hubListState.firstVisibleItemScrollOffset / hubBgFadeRangePx).coerceIn(0f, 1f)
        }
    }
    val hubStickyProgress: () -> Float = remember(hubListState, hubStickyBarHeightPx, hubRevealRangePx) {
        {
            val info = hubListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hub_hero" }
            if (info != null) {
                val distToEdge = info.offset + info.size - hubStickyBarHeightPx
                ((hubRevealRangePx - distToEdge) / hubRevealRangePx).coerceIn(0f, 1f)
            } else if (hubListState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val showHubSticky by remember(hubStickyBarHeightPx) {
        derivedStateOf {
            val info = hubListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hub_hero" }
            if (info != null) {
                info.offset + info.size <= hubStickyBarHeightPx + 12
            } else {
                hubListState.firstVisibleItemIndex > 0
            }
        }
    }

    val uniqueAlbums = remember(hub.playlists) { hub.playlists.distinctBy { it.id } }
    val uniqueTracks = remember(hub.tracks) { hub.tracks.distinctBy { it.id } }
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
    LazyColumn(
        state = hubListState,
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
                    .clipToBounds()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent,
                                accent.copy(alpha = 0.55f),
                                colors.background
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Spacer(modifier = Modifier.height(48.dp))
                Text(
                    text = hub.title,
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .graphicsLayer {
                            val off = if (hubListState.firstVisibleItemIndex == 0) {
                                hubListState.firstVisibleItemScrollOffset.toFloat()
                            } else 360f
                            val p = (off / 260f).coerceIn(0f, 1f)
                            alpha = 1f - p * 0.85f
                            translationY = -off * 0.18f
                        }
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
                        itemsIndexed(uniqueAlbums, key = { _, a -> "halb_${a.id}" }, contentType = { _, _ -> "album_card" }) { _, alb ->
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = hubBgProgress() }
                .background(accent)
                .then(
                    if (showHubSticky) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                    } else Modifier
                )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp)
                .padding(start = 4.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White)
            }
            Text(
                text = hub.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val p = hubStickyProgress()
                        alpha = p
                        translationY = (1f - p) * 6.dp.toPx()
                    }
            )
            if (hub.tracks.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            val p = hubStickyProgress()
                            alpha = p
                            val s = 0.80f + 0.20f * p
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(colors.accentPrimary)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = showHubSticky) {
                            onPlayTrack(hub.tracks.first(), hub.tracks)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, "Putar semua", tint = colors.onAccent, modifier = Modifier.size(25.dp))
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
    modifier: Modifier = Modifier,
    artworkUri: String? = null
) {
    Box(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(spec.bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth(0.70f)
                .align(Alignment.TopStart)
        )

        Box(
            modifier = Modifier
                .size(50.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 10.dp, y = 10.dp)
                .graphicsLayer { rotationZ = 22f }
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0x3D000000)),
            contentAlignment = Alignment.Center
        ) {
            if (artworkUri.isNullOrBlank()) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(22.dp)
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
}

private val DISCOG_YT_BULLET_REGEX = Regex("""\s*[•·]\s*YouTube\s+Music""", RegexOption.IGNORE_CASE)
private val DISCOG_YT_REGEX = Regex("""YouTube\s+Music""", RegexOption.IGNORE_CASE)
