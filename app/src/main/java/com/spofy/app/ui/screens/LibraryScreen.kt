package com.spofy.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.MixTransitionKeys
import com.spofy.app.core.design.LocalIsPlaybackPlaying
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.FollowedArtist
import com.spofy.app.data.preferences.SavedAlbum
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.ui.LibraryCollectionLogic
import com.spofy.app.ui.PlaylistAddPolicy
import com.spofy.app.ui.components.CamelotKeyBadge
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.MixedPlayFab
import com.spofy.app.ui.components.PlaylistCollageArtwork
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.SpofyConfirmDialog
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatBytesHuman
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.tactileClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    playlists: List<PlaylistEntity>,
    selectedPlaylistId: String?,
    selectedPlaylistTracks: List<PlaylistTrackRow>,
    playlistTracksMap: Map<String, List<PlaylistTrackRow>> = emptyMap(),
    favoriteTracks: List<TrackEntity> = emptyList(),
    savedAlbums: List<SavedAlbum> = emptyList(),
    followedArtists: List<FollowedArtist> = emptyList(),
    offlineAssets: List<OfflineAssetRow>,
    offlineTrackOrder: List<String> = emptyList(),
    localTracks: List<TrackEntity>,
    mixExports: List<TrackEntity>,
    cacheQuotaBytes: Long,
    localScanRunning: Boolean,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    profileName: String = "Spofy",
    profileAvatarAccent: Int = 0,
    profileAvatarPath: String? = null,
    onOpenDrawer: () -> Unit = {},
    onOpenCreatePlaylistOverlay: (Boolean) -> Unit = { _ -> },
    onOpenAddArtistOverlay: () -> Unit = {},
    onUnfollowArtist: (String) -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit = {},
    onRemoveSavedAlbum: (SavedAlbum) -> Unit = {},
    onCreatePlaylist: (String, Boolean) -> Unit,
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onSelectPlaylist: (String?) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMovePlaylistTrack: (List<PlaylistTrackRow>, Int, Int) -> Unit,
    onRemovePlaylistTrack: (String) -> Unit,
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit = {},
    onDeleteOfflineAsset: (String) -> Unit,
    onToggleOfflinePin: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onMoveOfflineOrder: (List<String>) -> Unit = {},
    onPlayOfflineTrack: (String, List<String>) -> Unit = { _, _ -> },
    onClearUnpinnedCache: () -> Unit,
    onScanMediaStore: () -> Unit,
    onScanSafTree: (Uri) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onAddTrackToPlaylist: (String, TrackEntity) -> Unit = { _, _ -> },
    availableAddTracks: List<TrackEntity> = emptyList(),
    initialSubTab: Int = 0,
    createDialogSignal: Int = 0,
    onConsumeCreateDialogSignal: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    isTabActive: Boolean = true
) {
    val colors = LocalSpofyColors.current
    val context = LocalContext.current

    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) } // 0 = Playlists, 1 = Offline, 2 = Lokal & Mix, 3 = Artis, 4 = Album
    var onlyMixedFilter by remember { mutableStateOf(false) }
    var sortAlpha by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }
    var showInlineSearch by remember { mutableStateOf(false) }
    var libraryFilterQuery by remember { mutableStateOf("") }
    var showImportSheet by remember { mutableStateOf(false) }

    LaunchedEffect(createDialogSignal) {
        if (createDialogSignal > 0) {
            onOpenCreatePlaylistOverlay(onlyMixedFilter)
            onConsumeCreateDialogSignal()
        }
    }

    var playlistPendingDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var permissionDeniedHint by remember { mutableStateOf(false) }

    BackHandler(enabled = isTabActive && (showImportSheet || playlistPendingDelete != null || showClearCacheConfirm)) {
        showImportSheet = false
        playlistPendingDelete = null
        showClearCacheConfirm = false
    }
    BackHandler(enabled = isTabActive && subTab != 0 && !showImportSheet && playlistPendingDelete == null && !showClearCacheConfirm) {
        subTab = 0
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedHint = false
            onScanMediaStore()
        } else {
            permissionDeniedHint = true
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onScanSafTree(uri)
        }
    }

    val libraryListState = rememberLazyListState()
    val libraryHaptic = LocalHapticFeedback.current
    val libraryDensity = LocalDensity.current
    val libraryScrolled by remember {
        derivedStateOf {
            libraryListState.firstVisibleItemIndex > 0 || libraryListState.firstVisibleItemScrollOffset > 40
        }
    }

    // Reorderable offline queue state (matches QueueTabContent drag mechanics + swipe-left delete)
    val orderedOfflineRows = remember(offlineAssets, offlineTrackOrder) {
        val unique = offlineAssets.distinctBy { it.asset.trackId }
        val orderIdx = offlineTrackOrder.withIndex().associate { it.value to it.index }
        unique.sortedWith(compareBy { orderIdx[it.asset.trackId] ?: Int.MAX_VALUE })
    }
    var draggedOfflineId by remember { mutableStateOf<String?>(null) }
    var offDragInitialTopPx by remember { mutableFloatStateOf(0f) }
    var offDragDeltaY by remember { mutableFloatStateOf(0f) }
    var offDragItemHeightPx by remember { mutableFloatStateOf(with(libraryDensity) { 64.dp.toPx() }) }
    var offDragStartIdx by remember { mutableIntStateOf(-1) }
    var localOfflineRows by remember { mutableStateOf(orderedOfflineRows) }
    var pendingOfflineDropIds by remember { mutableStateOf<List<String>?>(null) }
    var lastOfflineSwapWallMs by remember { mutableLongStateOf(0L) }
    val latestOfflineOrdered by rememberUpdatedState(orderedOfflineRows)
    val latestLocalOffline by rememberUpdatedState(localOfflineRows)
    val latestOnMoveOfflineOrder by rememberUpdatedState(onMoveOfflineOrder)
    val latestOnPlayOfflineTrack by rememberUpdatedState(onPlayOfflineTrack)
    val latestOnDeleteOfflineAsset by rememberUpdatedState(onDeleteOfflineAsset)
    LaunchedEffect(orderedOfflineRows, draggedOfflineId) {
        if (draggedOfflineId != null && orderedOfflineRows.none { it.asset.trackId == draggedOfflineId }) {
            draggedOfflineId = null
            offDragStartIdx = -1
            offDragDeltaY = 0f
        }
        if (draggedOfflineId == null) {
            val expected = pendingOfflineDropIds
            if (expected == null || orderedOfflineRows.map { it.asset.trackId } == expected) {
                pendingOfflineDropIds = null
                localOfflineRows = orderedOfflineRows
            } else {
                delay(350L)
                if (draggedOfflineId == null) {
                    pendingOfflineDropIds = null
                    localOfflineRows = orderedOfflineRows
                }
            }
        }
    }
    val offAutoScrollEdgePx = remember(libraryDensity) { with(libraryDensity) { 26.dp.toPx() } }
    val offAutoMinPxPerSec = remember(libraryDensity) { with(libraryDensity) { 28.dp.toPx() } }
    val offAutoMaxPxPerSec = remember(libraryDensity) { with(libraryDensity) { 120.dp.toPx() } }
    LaunchedEffect(draggedOfflineId) {
        val activeDragId = draggedOfflineId ?: return@LaunchedEffect
        val key = "off_$activeDragId"
        var lastNanos = 0L
        while (draggedOfflineId == activeDragId) {
            val frameNanos = withFrameNanos { it }
            val dtSec = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.004f, 0.032f)
            lastNanos = frameNanos
            val layout = libraryListState.layoutInfo
            val viewportH = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val info = layout.visibleItemsInfo.firstOrNull { it.key == key }
            val itemH = info?.size?.toFloat() ?: offDragItemHeightPx
            if (info != null) offDragItemHeightPx = itemH
            if (kotlin.math.abs(offDragDeltaY) < itemH * 0.45f) continue
            val edgeZone = offAutoScrollEdgePx.coerceAtMost(viewportH * 0.14f)
            val maxTop = (layout.viewportEndOffset - itemH).coerceAtLeast(layout.viewportStartOffset.toFloat())
            val desiredTop = (offDragInitialTopPx + offDragDeltaY).coerceIn(layout.viewportStartOffset.toFloat(), maxTop)
            val topDist = (desiredTop - layout.viewportStartOffset).coerceAtLeast(0f)
            val bottomDist = (layout.viewportEndOffset - (desiredTop + itemH)).coerceAtLeast(0f)
            val speedPxPerSec = when {
                topDist < edgeZone && offDragDeltaY < 0f && libraryListState.canScrollBackward -> {
                    val t = (1f - topDist / edgeZone).coerceIn(0f, 1f)
                    -(offAutoMinPxPerSec + (offAutoMaxPxPerSec - offAutoMinPxPerSec) * t * t)
                }
                bottomDist < edgeZone && offDragDeltaY > 0f && libraryListState.canScrollForward -> {
                    val t = (1f - bottomDist / edgeZone).coerceIn(0f, 1f)
                    offAutoMinPxPerSec + (offAutoMaxPxPerSec - offAutoMinPxPerSec) * t * t
                }
                else -> 0f
            }
            if (speedPxPerSec != 0f) {
                libraryListState.scrollBy(speedPxPerSec * dtSec)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Spotify Your Library header (static height eliminates mid-scroll LazyColumn viewport relayout jitter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ProfileAvatarButton(
                onClick = onOpenDrawer,
                profileName = profileName,
                accentIndex = profileAvatarAccent,
                avatarPath = profileAvatarPath
            )
            Text(
                text = "Koleksi Kamu",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            IconButton(
                onClick = {
                    subTab = if (subTab == 1) 0 else 1
                    onlyMixedFilter = false
                },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowCircleDown,
                    contentDescription = "Lagu offline",
                    tint = if (subTab == 1) colors.accentPrimary else colors.textPrimary
                )
            }
            IconButton(
                onClick = {
                    showInlineSearch = !showInlineSearch
                    if (!showInlineSearch) libraryFilterQuery = ""
                },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(Icons.Rounded.Search, "Filter koleksi", tint = colors.textPrimary)
            }
            IconButton(
                onClick = { onOpenCreatePlaylistOverlay(onlyMixedFilter) },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(Icons.Rounded.Add, "Buat playlist", tint = colors.textPrimary)
            }
        }

        if (showInlineSearch) {
            SpofyInputField(
                value = libraryFilterQuery,
                onValueChange = { libraryFilterQuery = it },
                placeholder = "Cari di koleksi...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val chipLabels = remember { listOf("Playlist", "Album", "Artis", "Mixed", "Offline", "Lokal") }
            val selectedChipIdx = when {
                subTab == 0 && !onlyMixedFilter -> 0
                subTab == 4 -> 1
                subTab == 3 -> 2
                subTab == 0 && onlyMixedFilter -> 3
                subTab == 1 -> 4
                else -> 5
            }
            LiquidGlidingPillRow(
                labels = chipLabels,
                selectedIndex = selectedChipIdx,
                reduceMotion = reduceMotion,
                onSelect = { idx ->
                    when (idx) {
                        0 -> { subTab = 0; onlyMixedFilter = false }
                        1 -> { subTab = 4; onlyMixedFilter = false }
                        2 -> { subTab = 3; onlyMixedFilter = false }
                        3 -> { subTab = 0; onlyMixedFilter = true }
                        4 -> { subTab = 1; onlyMixedFilter = false }
                        5 -> { subTab = 2; onlyMixedFilter = false }
                    }
                },
                pillHeight = 36.dp,
                horizontalSpacing = 8.dp
            )
        }

        val currentSubTab = subTab
        val displayedAlbums = remember(savedAlbums, sortAlpha, libraryFilterQuery) {
            LibraryCollectionLogic.filterAndSortSavedAlbums(savedAlbums, libraryFilterQuery, sortAlpha)
        }
        val displayedPlaylists = remember(playlists, onlyMixedFilter, sortAlpha, libraryFilterQuery) {
            playlists.distinctBy { it.id }
                .filter { !onlyMixedFilter || it.automixEnabled }
                .filter {
                    val q = libraryFilterQuery.trim()
                    q.isBlank() || it.name.contains(q, ignoreCase = true)
                }
                .let { list ->
                    if (sortAlpha) list.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
                    else list.sortedByDescending { it.updatedAtMs }
                }
        }
        val displayedArtists = remember(followedArtists, sortAlpha, libraryFilterQuery) {
            followedArtists
                .filter {
                    val q = libraryFilterQuery.trim()
                    q.isBlank() || it.name.contains(q, ignoreCase = true)
                }
                .let { list ->
                    if (sortAlpha) list.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
                    else list
                }
        }
        val gridPairs = remember(displayedPlaylists) { displayedPlaylists.chunked(2) }
        val totalOfflineUsedBytes = remember(offlineAssets) { offlineAssets.sumOf { it.asset.fileSizeBytes } }
        val combinedLocal = remember(mixExports, localTracks) { (mixExports + localTracks).distinctBy { it.id } }
        val displayedOfflineRows = remember(localOfflineRows, libraryFilterQuery, sortAlpha) {
            LibraryCollectionLogic.filterAndSortOfflineRows(localOfflineRows, libraryFilterQuery, sortAlpha)
        }
        val canReorderOffline = LibraryCollectionLogic.canDragReorderOffline(libraryFilterQuery, sortAlpha)
        val displayedLocalTracks = remember(combinedLocal, libraryFilterQuery, sortAlpha) {
            LibraryCollectionLogic.filterAndSortLocalTracks(combinedLocal, libraryFilterQuery, sortAlpha)
        }
        LaunchedEffect(canReorderOffline) {
            if (!canReorderOffline && draggedOfflineId != null) {
                draggedOfflineId = null
                offDragStartIdx = -1
                offDragDeltaY = 0f
                localOfflineRows = latestOfflineOrdered
            }
        }

        LazyColumn(
            state = libraryListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = bottomReserve
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (currentSubTab) {
                0 -> {
                    // Sort & Grid/List sub-bar (matches 13_library_top.png)
                    item(key = "lib-sort-bar", contentType = "sort_bar") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { sortAlpha = !sortAlpha }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.SwapVert, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (sortAlpha) "A-Z" else "Terakhir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                            IconButton(onClick = { isGridView = !isGridView }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                    contentDescription = "Ubah tampilan",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (displayedPlaylists.isEmpty() && onlyMixedFilter) {
                        item(key = "mixed-empty") {
                            EmptyStateCard(
                                title = "Belum ada Mixed playlist",
                                message = "Tekan '+' untuk membuat Mixed playlist, atau buka playlist biasa lalu aktifkan tombol Mix."
                            )
                        }
                    } else if (isGridView) {
                        itemsIndexed(
                            items = gridPairs,
                            key = { _, pair -> "plgrid_${pair.joinToString("_") { it.id }}" },
                            contentType = { _, _ -> "playlist_grid_row" }
                        ) { _, pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { pl ->
                                    val plTracks = playlistTracksMap[pl.id].orEmpty()
                                    val arts = remember(plTracks) { plTracks.asSequence().mapNotNull { it.track.artworkUri }.filter { it.isNotBlank() }.distinct().take(4).toList() }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .combinedClickable(
                                                onClick = { onSelectPlaylist(pl.id) },
                                                onLongClick = { playlistPendingDelete = pl }
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PlaylistCollageArtwork(
                                            artworkUris = arts,
                                            size = 160.dp,
                                            cornerRadius = 6.dp,
                                            isMixed = pl.automixEnabled,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                                        )
                                        Text(
                                            pl.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (pl.automixEnabled) {
                                                Icon(Icons.Rounded.Tune, null, tint = colors.accentPrimary, modifier = Modifier.size(13.dp))
                                            }
                                            Text(
                                                text = if (pl.automixEnabled) "Mixed playlist • $profileName" else "Playlist • $profileName",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (pl.automixEnabled) colors.accentPrimary else colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(displayedPlaylists, key = { it.id }, contentType = { "playlist_row" }) { pl ->
                            val plTracks = playlistTracksMap[pl.id].orEmpty()
                            val arts = remember(plTracks) { plTracks.mapNotNull { it.track.artworkUri } }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = { onSelectPlaylist(pl.id) },
                                        onLongClick = { playlistPendingDelete = pl }
                                    )
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PlaylistCollageArtwork(
                                    artworkUris = arts,
                                    size = 56.dp,
                                    cornerRadius = 4.dp,
                                    isMixed = pl.automixEnabled
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (pl.automixEnabled) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Mixed playlist",
                                                tint = colors.accentPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Mixed playlist • $profileName",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.accentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Text(
                                                text = "Playlist • $profileName",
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
                    }

                    if (!onlyMixedFilter) {
                        item(key = "liked-offline-row", contentType = "liked_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenFavorites() }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LikedGradientSquareBadge(size = 56.dp, cornerRadius = 4.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Lagu yang Disukai",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Playlist • $profileName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (displayedAlbums.isNotEmpty()) {
                            items(
                                items = displayedAlbums,
                                key = { "lib_alb_${LibraryCollectionLogic.canonicalAlbumKey(it.id, it.url, it.title, it.artist)}" },
                                contentType = { "saved_album_row" }
                            ) { album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenAlbum(LibraryCollectionLogic.toAlbumSummary(album)) }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Album,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        if (!album.artworkUri.isNullOrBlank()) {
                                            SpofyArtworkImage(
                                                uri = album.artworkUri,
                                                contentDescription = album.title,
                                                sizeDp = 56.dp,
                                                crossfade = false,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = LibraryCollectionLogic.formatSavedAlbumSubtitle(album),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (displayedArtists.isNotEmpty()) {
                            items(
                                items = displayedArtists,
                                key = { "lib_ar_${it.name.lowercase(java.util.Locale.ROOT)}" },
                                contentType = { "followed_artist_row" }
                            ) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenArtist(artist.name) }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        if (!artist.artworkUri.isNullOrBlank()) {
                                            SpofyArtworkImage(
                                                uri = artist.artworkUri,
                                                contentDescription = artist.name,
                                                sizeDp = 56.dp,
                                                crossfade = false,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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

                        // Spotify Koleksi Kamu bottom rows (podcast & events rows intentionally omitted)
                        item(key = "add-artist-row") {
                            LibraryUtilityActionRow(
                                icon = Icons.Rounded.Add,
                                title = "Tambahkan artis",
                                isCircularIcon = true,
                                reduceMotion = reduceMotion,
                                onClick = onOpenAddArtistOverlay
                            )
                        }

                        item(key = "import-music-row") {
                            LibraryUtilityActionRow(
                                icon = Icons.Rounded.Add,
                                title = if (localScanRunning) "Memindai musik lokal..." else "Impor musikmu",
                                isCircularIcon = false,
                                reduceMotion = reduceMotion,
                                onClick = { showImportSheet = true }
                            )
                        }
                    }
                }

                4 -> {
                    item(key = "alb-sort-bar", contentType = "sort_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { sortAlpha = !sortAlpha }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.SwapVert, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (sortAlpha) "A-Z" else "Terakhir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    if (displayedAlbums.isEmpty()) {
                        item(key = "albums-empty") {
                            val filtering = savedAlbums.isNotEmpty() && libraryFilterQuery.isNotBlank()
                            EmptyStateCard(
                                title = if (filtering) "Tidak ditemukan" else "Belum ada album tersimpan",
                                message = if (filtering) {
                                    "Tidak ada album tersimpan yang cocok dengan \"$libraryFilterQuery\"."
                                } else {
                                    "Buka halaman artis atau album, lalu ketuk ikon + untuk menyimpan album ke Koleksi."
                                },
                                icon = Icons.Rounded.Album
                            )
                        }
                    } else {
                        items(
                            items = displayedAlbums,
                            key = { "tab_alb_${LibraryCollectionLogic.canonicalAlbumKey(it.id, it.url, it.title, it.artist)}" },
                            contentType = { "saved_album_row" }
                        ) { album ->
                            val subtitle = LibraryCollectionLogic.formatSavedAlbumSubtitle(album)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenAlbum(LibraryCollectionLogic.toAlbumSummary(album)) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    if (!album.artworkUri.isNullOrBlank()) {
                                        SpofyArtworkImage(
                                            uri = album.artworkUri,
                                            contentDescription = album.title,
                                            sizeDp = 56.dp,
                                            crossfade = false,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveSavedAlbum(album) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus album ${album.title} dari Koleksi",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item(key = "ar-sort-bar", contentType = "sort_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { sortAlpha = !sortAlpha }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.SwapVert, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (sortAlpha) "A-Z" else "Terakhir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    if (displayedArtists.isEmpty()) {
                        item(key = "artists-empty") {
                            EmptyStateCard(
                                title = "Belum ada artis ditambahkan",
                                message = "Ketuk \"Tambahkan artis\" untuk menyimpan artis favorit ke Koleksi Kamu.",
                                icon = Icons.Rounded.Person,
                                actionLabel = "Tambahkan artis",
                                onAction = onOpenAddArtistOverlay
                            )
                        }
                    } else {
                        items(
                            items = displayedArtists,
                            key = { "tab_ar_${it.name.lowercase(java.util.Locale.ROOT)}" },
                            contentType = { "followed_artist_row" }
                        ) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenArtist(artist.name) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    if (!artist.artworkUri.isNullOrBlank()) {
                                        SpofyArtworkImage(
                                            uri = artist.artworkUri,
                                            contentDescription = artist.name,
                                            sizeDp = 56.dp,
                                            crossfade = false,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                IconButton(
                                    onClick = { onUnfollowArtist(artist.name) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus ${artist.name} dari Koleksi",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        item(key = "add-artist-row-tab") {
                            LibraryUtilityActionRow(
                                icon = Icons.Rounded.Add,
                                title = "Tambahkan artis",
                                isCircularIcon = true,
                                reduceMotion = reduceMotion,
                                onClick = onOpenAddArtistOverlay
                            )
                        }
                    }
                }

                    1 -> {
                        item(key = "off-sort-bar", contentType = "sort_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { sortAlpha = !sortAlpha }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.SwapVert, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (sortAlpha) "A-Z" else "Terakhir",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                        val totalUsed = totalOfflineUsedBytes
                        val quotaSafe = cacheQuotaBytes.coerceAtLeast(1L)
                        val usageFraction = (totalUsed.toFloat() / quotaSafe.toFloat()).coerceIn(0f, 1f)
                        item(key = "cache-summary") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${localOfflineRows.size} lagu tersimpan",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${formatBytesHuman(totalUsed)} dari ${formatBytesHuman(cacheQuotaBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    if (localOfflineRows.isNotEmpty()) {
                                        TextButton(
                                            onClick = { showClearCacheConfirm = true },
                                            modifier = Modifier.height(44.dp)
                                        ) {
                                            Text(
                                                text = "Bersihkan",
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceMuted)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(usageFraction)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentPrimary)
                                    )
                                }
                                if (localOfflineRows.isNotEmpty()) {
                                    Text(
                                        text = if (canReorderOffline) {
                                            "Pin agar tidak ikut terhapus saat bersihkan · Geser kiri hapus"
                                        } else {
                                            "Pin agar tidak ikut terhapus · Urutkan manual aktif saat filter kosong & urutan Terakhir"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }

                        if (localOfflineRows.isEmpty()) {
                            item(key = "offline-empty") {
                                EmptyStateCard(
                                    title = "Belum ada lagu offline",
                                    message = "Pilih 'Simpan Offline' pada menu lagu untuk memutar tanpa koneksi.",
                                    icon = Icons.Rounded.DownloadDone
                                )
                            }
                        } else if (displayedOfflineRows.isEmpty()) {
                            item(key = "offline-filter-empty") {
                                EmptyStateCard(
                                    title = "Tidak ditemukan",
                                    message = "Tidak ada lagu offline yang cocok dengan \"$libraryFilterQuery\".",
                                    icon = Icons.Rounded.DownloadDone
                                )
                            }
                        } else {
                            // Anchor keeps scroll stable when dragging into index 0
                            item(key = "offline-top-anchor", contentType = "anchor") {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            itemsIndexed(
                                items = displayedOfflineRows,
                                key = { _, r -> "off_${r.asset.trackId}" },
                                contentType = { _, _ -> "offline_row" }
                            ) { _, row ->
                                val trackId = row.asset.trackId
                                val itemKey = "off_$trackId"
                                val isDragged = draggedOfflineId == trackId
                                val isCurrentPlaying = trackId == activeTrackId
                                val latestDraggedId by rememberUpdatedState(draggedOfflineId)
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { valState ->
                                        if (latestDraggedId == null && valState == SwipeToDismissBoxValue.EndToStart) {
                                            latestOnDeleteOfflineAsset(trackId)
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                )
                                val showDeleteBg by remember(dismissState) {
                                    derivedStateOf {
                                        draggedOfflineId == null &&
                                            dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart &&
                                            dismissState.progress > 0.01f
                                    }
                                }
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    enableDismissFromEndToStart = draggedOfflineId == null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragged) 10f else 0f)
                                        .let { base ->
                                            if (isDragged) {
                                                base.graphicsLayer {
                                                    val layout = libraryListState.layoutInfo
                                                    val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                                    if (info != null) {
                                                        val maxTop = (layout.viewportEndOffset - info.size)
                                                            .coerceAtLeast(layout.viewportStartOffset)
                                                        val clampedDesiredTop = (offDragInitialTopPx + offDragDeltaY)
                                                            .coerceIn(layout.viewportStartOffset.toFloat(), maxTop.toFloat())
                                                        translationY = clampedDesiredTop - info.offset.toFloat()
                                                    } else {
                                                        translationY = offDragDeltaY
                                                    }
                                                    scaleX = 1.012f
                                                    scaleY = 1.012f
                                                    shadowElevation = 8.dp.toPx()
                                                }
                                            } else {
                                                base.animateItem(
                                                    fadeInSpec = null,
                                                    fadeOutSpec = null,
                                                    placementSpec = spring(
                                                        dampingRatio = 0.92f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        },
                                    backgroundContent = {
                                        if (showDeleteBg) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF4A1D22))
                                                    .padding(end = 20.dp),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Hapus lagu offline",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isDragged) colors.surface else colors.background)
                                            .clickable(enabled = draggedOfflineId == null) {
                                                val ids = displayedOfflineRows.map { it.asset.trackId }
                                                latestOnPlayOfflineTrack(trackId, ids)
                                            }
                                            .padding(start = 0.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.surfaceMuted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!row.artworkUri.isNullOrBlank()) {
                                                SpofyArtworkImage(
                                                    uri = row.artworkUri,
                                                    contentDescription = row.title,
                                                    sizeDp = 56.dp,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(20.dp)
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
                                                if (isCurrentPlaying) {
                                                    MiniEqualizerBars(color = colors.accentPrimary, isAnimating = LocalIsPlaybackPlaying.current)
                                                }
                                                Text(
                                                    text = row.title,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = 15.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    color = if (isCurrentPlaying) colors.accentPrimary else colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val statusText = when (row.asset.status) {
                                                OfflineStatus.CACHED_VERIFIED -> "${row.artist} · ${row.codec} · ${formatBytesHuman(row.asset.fileSizeBytes)}"
                                                OfflineStatus.DOWNLOADING -> "${row.artist} · Mengunduh..."
                                                OfflineStatus.FAILED -> "${row.artist} · Unduhan gagal"
                                                OfflineStatus.REMOTE_ONLY,
                                                OfflineStatus.QUEUED,
                                                OfflineStatus.EVICTED -> "${row.artist} · ${row.asset.status.name.lowercase()}"
                                            }
                                            val statusColor = if (row.asset.status == OfflineStatus.FAILED) {
                                                colors.errorPrimary
                                            } else {
                                                colors.textSecondary
                                            }
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                                color = statusColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onToggleOfflinePin(trackId, row.asset.isPinned, row.title) },
                                                enabled = draggedOfflineId == null,
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PushPin,
                                                    contentDescription = if (row.asset.isPinned) {
                                                        "Lepas pin ${row.title}"
                                                    } else {
                                                        "Pin ${row.title}"
                                                    },
                                                    tint = if (row.asset.isPinned) {
                                                        colors.accentPrimary
                                                    } else {
                                                        colors.textSecondary.copy(alpha = 0.42f)
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            if (canReorderOffline) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .pointerInput(trackId) {
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            val startInfo = libraryListState.layoutInfo.visibleItemsInfo
                                                                .firstOrNull { it.key == itemKey }
                                                            draggedOfflineId = trackId
                                                            offDragStartIdx = latestLocalOffline.indexOfFirst { it.asset.trackId == trackId }
                                                            offDragInitialTopPx = startInfo?.offset?.toFloat() ?: 0f
                                                            if (startInfo != null) offDragItemHeightPx = startInfo.size.toFloat()
                                                            offDragDeltaY = 0f
                                                        },
                                                        onDragEnd = {
                                                            val startIdx = offDragStartIdx
                                                            val layout = libraryListState.layoutInfo
                                                            val endInfo = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                                            val endItemH = endInfo?.size?.toFloat() ?: offDragItemHeightPx
                                                            val endMaxTop = (layout.viewportEndOffset - endItemH)
                                                                .coerceAtLeast(layout.viewportStartOffset.toFloat())
                                                            val endClampedTop = (offDragInitialTopPx + offDragDeltaY)
                                                                .coerceIn(layout.viewportStartOffset.toFloat(), endMaxTop)
                                                            val baseList = latestLocalOffline
                                                            val curEndIdx = baseList.indexOfFirst { it.asset.trackId == trackId }
                                                            val finalList = when {
                                                                curEndIdx == 1 && endClampedTop <= layout.viewportStartOffset + 6f -> {
                                                                    baseList.toMutableList().apply {
                                                                        val moved = removeAt(curEndIdx)
                                                                        add(0, moved)
                                                                    }.also { localOfflineRows = it }
                                                                }
                                                                curEndIdx == baseList.lastIndex - 1 && baseList.size > 1 && endClampedTop >= endMaxTop - 6f -> {
                                                                    baseList.toMutableList().apply {
                                                                        val moved = removeAt(curEndIdx)
                                                                        add(size, moved)
                                                                    }.also { localOfflineRows = it }
                                                                }
                                                                else -> baseList
                                                            }
                                                            val finalIdx = finalList.indexOfFirst { it.asset.trackId == trackId }
                                                            if (startIdx >= 0 && finalIdx >= 0 && startIdx != finalIdx) {
                                                                val ids = finalList.map { it.asset.trackId }
                                                                pendingOfflineDropIds = ids
                                                                latestOnMoveOfflineOrder(ids)
                                                            }
                                                            draggedOfflineId = null
                                                            offDragStartIdx = -1
                                                            offDragDeltaY = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggedOfflineId = null
                                                            offDragStartIdx = -1
                                                            offDragDeltaY = 0f
                                                            localOfflineRows = latestOfflineOrdered
                                                        },
                                                        onVerticalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            val layout = libraryListState.layoutInfo
                                                            val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                                            val itemH = info?.size?.toFloat() ?: offDragItemHeightPx
                                                            if (info != null) offDragItemHeightPx = itemH
                                                            val maxTop = (layout.viewportEndOffset - itemH)
                                                                .coerceAtLeast(layout.viewportStartOffset.toFloat())
                                                            val minDelta = layout.viewportStartOffset.toFloat() - offDragInitialTopPx
                                                            val maxDelta = maxTop - offDragInitialTopPx
                                                            offDragDeltaY = (offDragDeltaY + dragAmount).coerceIn(minDelta, maxDelta)
                                                            val clampedTop = (offDragInitialTopPx + offDragDeltaY)
                                                                .coerceIn(layout.viewportStartOffset.toFloat(), maxTop)
                                                            val clampedBottom = clampedTop + itemH
                                                            val curList = latestLocalOffline
                                                            val curIdx = curList.indexOfFirst { it.asset.trackId == trackId }
                                                            if (curIdx == -1) return@detectVerticalDragGestures

                                                            val prevRow = curList.getOrNull(curIdx - 1)
                                                            val prevInfo = prevRow?.let { pr ->
                                                                layout.visibleItemsInfo.firstOrNull { it.key == "off_${pr.asset.trackId}" }
                                                            }
                                                            val nextRow = curList.getOrNull(curIdx + 1)
                                                            val nextInfo = nextRow?.let { nr ->
                                                                layout.visibleItemsInfo.firstOrNull { it.key == "off_${nr.asset.trackId}" }
                                                            }

                                                            val nowMs = SystemClock.uptimeMillis()
                                                            val atTopEdge = prevInfo != null && clampedTop <= layout.viewportStartOffset + 4f
                                                            val atBottomEdge = nextInfo != null && clampedTop >= maxTop - 4f
                                                            val isEdgeSnap = atTopEdge || atBottomEdge
                                                            if (!isEdgeSnap && nowMs - lastOfflineSwapWallMs < 80L) return@detectVerticalDragGestures
                                                            val swapTargetIdx = when {
                                                                prevInfo != null && (atTopEdge || clampedTop < prevInfo.offset + prevInfo.size * 0.35f) -> curIdx - 1
                                                                nextInfo != null && (atBottomEdge || clampedBottom > nextInfo.offset + nextInfo.size * 0.65f) -> curIdx + 1
                                                                else -> -1
                                                            }
                                                            if (swapTargetIdx in curList.indices && swapTargetIdx != curIdx) {
                                                                val mutable = curList.toMutableList()
                                                                val moved = mutable.removeAt(curIdx)
                                                                mutable.add(swapTargetIdx, moved)
                                                                localOfflineRows = mutable
                                                                lastOfflineSwapWallMs = nowMs
                                                                libraryHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Reorder,
                                                contentDescription = "Geser urutan ${row.title}",
                                                tint = if (isDragged) colors.textPrimary else colors.textSecondary.copy(alpha = 0.72f),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        item(key = "loc-sort-bar", contentType = "sort_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { sortAlpha = !sortAlpha }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.SwapVert, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (sortAlpha) "A-Z" else "Terakhir",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                        item(key = "local-actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                                            PackageManager.PERMISSION_GRANTED
                                        if (granted) onScanMediaStore() else permLauncher.launch(audioPermission)
                                    },
                                    enabled = !localScanRunning,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentPrimary,
                                        contentColor = colors.onAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text(if (localScanRunning) "Memindai..." else "Pindai Audio HP")
                                }
                                OutlinedButton(
                                    onClick = { safLauncher.launch(null) },
                                    enabled = !localScanRunning,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                                    Text(" Folder SAF")
                                }
                            }
                        }

                        if (permissionDeniedHint) {
                            item(key = "perm-hint") {
                                EmptyStateCard(
                                    title = "Izin media tidak diberikan",
                                    message = "Anda tetap bisa mengimpor folder musik spesifik melalui tombol Folder SAF tanpa izin penyimpanan penuh.",
                                    actionLabel = "Pilih Folder SAF",
                                    onAction = { safLauncher.launch(null) }
                                )
                            }
                        }

                        if (combinedLocal.isEmpty()) {
                            item(key = "local-empty") {
                                EmptyStateCard(
                                    title = "Pustaka lokal masih kosong",
                                    message = "Pindai audio perangkat atau pilih folder musik (MP3, FLAC, WAV, M4A).",
                                    icon = Icons.Rounded.LibraryMusic
                                )
                            }
                        } else if (displayedLocalTracks.isEmpty()) {
                            item(key = "local-filter-empty") {
                                EmptyStateCard(
                                    title = "Tidak ditemukan",
                                    message = "Tidak ada lagu lokal yang cocok dengan \"$libraryFilterQuery\".",
                                    icon = Icons.Rounded.LibraryMusic
                                )
                            }
                        } else {
                            items(displayedLocalTracks, key = { it.id }, contentType = { "track_row" }) { track ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.surface)
                                ) {
                                    TrackRowItem(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        reduceMotion = reduceMotion,
                                        onPlay = { onPlayTrack(track, displayedLocalTracks) },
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

    if (showImportSheet) {
        val importSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showImportSheet = false },
            sheetState = importSheetState,
            containerColor = if (colors.background.luminance() < 0.5f) Color(0xFF1F1F1F) else colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Impor musikmu",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .tactileClickable(reduceMotion = reduceMotion) {
                            showImportSheet = false
                            val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) onScanMediaStore() else permLauncher.launch(audioPermission)
                        }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Rounded.Download, null, tint = colors.textPrimary, modifier = Modifier.size(24.dp))
                    Column {
                        Text(
                            text = "Pindai audio di perangkat",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Temukan file MP3, FLAC, WAV, atau M4A",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .tactileClickable(reduceMotion = reduceMotion) {
                            showImportSheet = false
                            safLauncher.launch(null)
                        }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = colors.textPrimary, modifier = Modifier.size(24.dp))
                    Column {
                        Text(
                            text = "Pilih folder musik",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Pilih folder spesifik tanpa izin penuh",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    playlistPendingDelete?.let { target ->
        SpofyConfirmDialog(
            title = "Hapus playlist?",
            confirmLabel = "Hapus",
            isDestructive = true,
            onDismiss = { playlistPendingDelete = null },
            onConfirm = {
                onDeletePlaylist(target.id)
                playlistPendingDelete = null
            }
        ) {
            Text(
                "Hapus playlist \"${target.name}\"? File audio asli di penyimpanan lokal tidak akan terhapus.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }

    if (showClearCacheConfirm) {
        val uniqueAssets = offlineAssets.distinctBy { it.asset.trackId }
        val pinnedCount = uniqueAssets.count { it.asset.isPinned }
        val unpinnedCount = uniqueAssets.count {
            !it.asset.isPinned &&
                it.asset.status != OfflineStatus.DOWNLOADING &&
                it.asset.status != OfflineStatus.QUEUED
        }
        val confirmBody = if (unpinnedCount == 0) {
            "Tidak ada cache otomatis (non-pinned) untuk dihapus. $pinnedCount lagu yang di-pin tetap tersimpan."
        } else {
            "$unpinnedCount lagu cache otomatis (non-pinned) akan dihapus. $pinnedCount lagu yang di-pin tetap tersimpan."
        }
        SpofyConfirmDialog(
            title = "Bersihkan cache?",
            confirmLabel = "Bersihkan",
            isDestructive = true,
            onDismiss = { showClearCacheConfirm = false },
            onConfirm = {
                onClearUnpinnedCache()
                showClearCacheConfirm = false
            }
        ) {
            Text(
                confirmBody,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FavoritesDetailOverlay(
    favoriteTracks: List<TrackEntity>,
    playlists: List<PlaylistEntity> = emptyList(),
    availableAddTracks: List<TrackEntity> = emptyList(),
    onlineAddResults: List<TrackEntity> = emptyList(),
    onlineAddLoading: Boolean = false,
    recommendedTracks: List<TrackEntity> = emptyList(),
    recommendedLoading: Boolean = false,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onClose: () -> Unit,
    onSearchOnlineForAdd: (String) -> Unit = {},
    onClearOnlineSearch: () -> Unit = {},
    onLoadRecommendations: (Boolean) -> Unit = {},
    onAddTrackToFavorites: (TrackEntity, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onCommitFavoriteEdits: (List<String>, List<String>) -> Unit = { _, _ -> },
    onAddTracksToPlaylist: (String, List<TrackEntity>) -> Unit = { _, _ -> },
    onAddToQueueBatch: (List<TrackEntity>) -> Unit = {},
    onRemoveFavoritesBatch: (List<TrackEntity>) -> Unit = {},
    onEditingOrSelectingChanged: (Boolean) -> Unit = {},
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val isPlaybackPlaying = LocalIsPlaybackPlaying.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val isDark = colors.background.luminance() < 0.5f

    DisposableEffect(view, isDark) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (prevLight != null) {
                controller.isAppearanceLightStatusBars = prevLight
            }
        }
    }

    var favSearchQuery by remember { mutableStateOf("") }
    var favSortMode by remember { mutableIntStateOf(0) } // 0=Terbaru/Urutan, 1=Judul, 2=Artis
    var isEditingFavorites by remember { mutableStateOf(false) }
    var editSessionNonce by remember { mutableIntStateOf(0) }
    var showAddFavoritesSheet by remember { mutableStateOf(false) }
    var addSearchQuery by remember { mutableStateOf("") }
    var addTabIndex by remember { mutableIntStateOf(0) }
    var isSelecting by remember { mutableStateOf(false) }
    val selectedTrackIds = remember { mutableStateListOf<String>() }
    var showPlaylistPickerSheet by remember { mutableStateOf(false) }

    LaunchedEffect(isEditingFavorites, isSelecting) {
        onEditingOrSelectingChanged(isEditingFavorites || isSelecting)
    }
    DisposableEffect(Unit) {
        onDispose { onEditingOrSelectingChanged(false) }
    }

    // Prune stale selections if favorite list updates while selecting
    LaunchedEffect(favoriteTracks) {
        if (selectedTrackIds.isNotEmpty()) {
            val validIds = favoriteTracks.mapTo(HashSet()) { it.id }
            selectedTrackIds.removeAll { it !in validIds }
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val stickyBarHeightPx = statusBarTopPx + with(density) { 56.dp.roundToPx() }
    val favBgStartPx = with(density) { 16.dp.toPx() }
    val favBgFadeRangePx = with(density) { 64.dp.toPx() }
    val favRevealRangePx = with(density) { 48.dp.toPx() }
    val favPlayHalfPx = with(density) { 26.dp.toPx() }
    val favChipsStripHeightPx = with(density) { 58.dp.roundToPx() } // 12.dp top + 36.dp pill + 10.dp bottom
    val favChipsBottomPadPx = with(density) { 12.dp.toPx() }
    val favPlayBelowCenterPx = with(density) { (12.dp + 58.dp + 12.dp + 26.dp).toPx() }
    val favChipsBgFadePx = with(density) { 28.dp.toPx() }
    val favBgProgress: () -> Float = remember(listState, favBgStartPx, favBgFadeRangePx) {
        {
            if (listState.firstVisibleItemIndex > 0) 1f
            else ((listState.firstVisibleItemScrollOffset - favBgStartPx) / favBgFadeRangePx).coerceIn(0f, 1f)
        }
    }
    val favChipsBgProgress: () -> Float = remember(listState, stickyBarHeightPx, favChipsStripHeightPx, favChipsBottomPadPx, favChipsBgFadePx) {
        {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fav-header" }
            if (info != null) {
                val naturalTop = info.offset + info.size - favChipsBottomPadPx - favChipsStripHeightPx
                ((stickyBarHeightPx + favChipsBgFadePx - naturalTop) / favChipsBgFadePx).coerceIn(0f, 1f)
            } else if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val favStickyProgress: () -> Float = remember(listState, stickyBarHeightPx, favChipsStripHeightPx, favChipsBottomPadPx, favRevealRangePx) {
        {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fav-header" }
            if (info != null) {
                val distToEdge = (info.offset + info.size - favChipsBottomPadPx - favChipsStripHeightPx) - stickyBarHeightPx
                ((favRevealRangePx - distToEdge) / favRevealRangePx).coerceIn(0f, 1f)
            } else if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val showStickyHeader by remember(stickyBarHeightPx, favChipsStripHeightPx, favChipsBottomPadPx) {
        derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fav-header" }
            if (info != null) {
                (info.offset + info.size - favChipsBottomPadPx - favChipsStripHeightPx) <= stickyBarHeightPx
            } else {
                listState.firstVisibleItemIndex > 0
            }
        }
    }

    BackHandler(enabled = showPlaylistPickerSheet || showAddFavoritesSheet) {
        showPlaylistPickerSheet = false
        showAddFavoritesSheet = false
        onClearOnlineSearch()
    }
    BackHandler(enabled = !showPlaylistPickerSheet && !showAddFavoritesSheet && isSelecting) {
        selectedTrackIds.clear()
        isSelecting = false
    }
    BackHandler(enabled = !showPlaylistPickerSheet && !showAddFavoritesSheet && !isSelecting && !isEditingFavorites, onBack = onClose)

    val sortPillLabel = when (favSortMode) {
        1 -> "Judul"
        2 -> "Artis"
        else -> "Urutkan"
    }
    val filteredFavs = remember(favoriteTracks, favSearchQuery, favSortMode) {
        val q = favSearchQuery.trim()
        val base = if (q.isBlank()) favoriteTracks else favoriteTracks.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
        when (favSortMode) {
            1 -> base.sortedBy { it.title.lowercase() }
            2 -> base.sortedBy { it.artist.lowercase() }
            else -> base
        }
    }
    val selectedTracks = remember(favoriteTracks, selectedTrackIds.toList()) {
        val idSet = selectedTrackIds.toSet()
        favoriteTracks.filter { it.id in idSet }
    }
    val draftFavoriteRows = remember(favoriteTracks) {
        favoriteTracks.mapIndexed { idx, track ->
            PlaylistTrackRow(
                entryId = track.id,
                playlistId = "favorites",
                sortOrder = idx,
                track = track
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(colors.background)
    ) {
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = if (isSelecting) 96.dp else bottomReserve)
        ) {
            item(key = "fav-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFF24337D),
                                    0.42f to Color(0xFF1B244A),
                                    0.82f to Color(0xFF121738),
                                    1.0f to colors.background
                                )
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp)
                        .padding(top = 6.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Spacer(modifier = Modifier.height(48.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpofyInputField(
                            value = favSearchQuery,
                            onValueChange = { favSearchQuery = it },
                            placeholder = "Cari di lagu yang disukai",
                            containerColor = Color.White.copy(alpha = 0.16f),
                            textColor = Color.White,
                            placeholderColor = Color.White.copy(alpha = 0.86f),
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.90f), modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = if (favSearchQuery.isNotEmpty()) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus filter",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { favSearchQuery = "" }
                                    )
                                }
                            } else null,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .tactileClickable(reduceMotion = reduceMotion) {
                                    isSelecting = false
                                    selectedTrackIds.clear()
                                    editSessionNonce++
                                    isEditingFavorites = true
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.graphicsLayer {
                            val off = if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            } else 420f
                            val p = (off / 280f).coerceIn(0f, 1f)
                            alpha = 1f - p * 0.85f
                            translationY = -off * 0.14f
                        }
                    ) {
                        Text(
                            text = "Lagu yang Disukai",
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White
                        )
                        Text(
                            text = "${filteredFavs.size} lagu",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onDownloadTracksOffline(filteredFavs) },
                            enabled = filteredFavs.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = "Unduh offline semua favorit",
                                tint = if (filteredFavs.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.4f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (filteredFavs.isNotEmpty()) {
                                        val sh = filteredFavs.shuffled()
                                        onPlayTrack(sh.first(), sh)
                                    }
                                },
                                enabled = filteredFavs.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = Color(0xFF1ED760), modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.size(52.dp))
                        }
                    }

                    // Reserved slot for pinned action pills strip (+ Tambahkan | Urutkan | Pilih)
                    Spacer(modifier = Modifier.height(58.dp))
                }
            }
            if (isSelecting && filteredFavs.isNotEmpty()) {
                item(key = "fav-select-bar") {
                    val allSelected = filteredFavs.all { it.id in selectedTrackIds }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedTrackIds.size} lagu dipilih",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = {
                                    if (allSelected) {
                                        selectedTrackIds.clear()
                                    } else {
                                        filteredFavs.forEach { if (it.id !in selectedTrackIds) selectedTrackIds.add(it.id) }
                                    }
                                }
                            ) {
                                Text(
                                    text = if (allSelected) "Batal semua" else "Pilih semua",
                                    color = colors.accentPrimary,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            TextButton(
                                onClick = {
                                    selectedTrackIds.clear()
                                    isSelecting = false
                                }
                            ) {
                                Text(
                                    text = "Selesai",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }
            if (filteredFavs.isEmpty()) {
                item(key = "fav-empty") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        EmptyStateCard(
                            title = if (favoriteTracks.isEmpty()) "Belum ada lagu favorit" else "Tidak ditemukan",
                            message = if (favoriteTracks.isEmpty()) {
                                "Ketuk '+ Tambahkan' di atas atau ikon '+' pada lagu untuk menyimpannya di sini."
                            } else {
                                "Tidak ada lagu favorit yang cocok dengan \"$favSearchQuery\"."
                            },
                            icon = Icons.Rounded.Favorite
                        )
                    }
                }
            } else {
                items(filteredFavs, key = { "fav_${it.id}" }) { track ->
                    val isChecked = track.id in selectedTrackIds
                    Box(
                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(
                            fadeInSpec = tween(180),
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            fadeOutSpec = tween(180)
                        )
                    ) {
                        if (isSelecting) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isChecked) colors.accentPrimary.copy(alpha = 0.10f) else Color.Transparent)
                                    .clickable {
                                        if (isChecked) selectedTrackIds.remove(track.id) else selectedTrackIds.add(track.id)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isChecked) "Batal pilih" else "Pilih",
                                    tint = if (isChecked) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SpofyArtworkImage(track.artworkUri, track.title, Modifier.fillMaxSize(), 48.dp, crossfade = false)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            TrackRowItem(
                                track = track,
                                isActive = track.id == activeTrackId,
                                reduceMotion = reduceMotion,
                                onPlay = { onPlayTrack(track, filteredFavs) },
                                onMore = { onOpenTrackActions(track) },
                                onArtistClick = onOpenArtist
                            )
                        }
                    }
                }
            }
        }
        }

        // Always-mounted scroll-linked solid sticky header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = favBgProgress() }
                    .background(Color(0xFF2C3C85))
                    .then(
                        if (showStickyHeader) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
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
                    onClick = {
                        if (isSelecting) {
                            selectedTrackIds.clear()
                            isSelecting = false
                        } else {
                            onClose()
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White)
                }
                Text(
                    text = if (isSelecting) "Pilih lagu" else "Lagu yang Disukai",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = if (isSelecting) 12.dp else 68.dp)
                        .graphicsLayer {
                            val p = if (isSelecting) 1f else favStickyProgress()
                            alpha = p
                            translationY = (1f - p) * 6.dp.toPx()
                        }
                )
            }
        }

        // Pinned action pills strip moving with scroll and sticking flush below sticky header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .offset {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fav-header" }
                    val naturalTop = when {
                        info != null -> info.offset + info.size - favChipsBottomPadPx - favChipsStripHeightPx
                        listState.firstVisibleItemIndex > 0 -> stickyBarHeightPx.toFloat()
                        else -> stickyBarHeightPx.toFloat()
                    }
                    androidx.compose.ui.unit.IntOffset(0, maxOf(naturalTop, stickyBarHeightPx.toFloat()).toInt())
                }
                .graphicsLayer {
                    val ready = listState.layoutInfo.visibleItemsInfo.any { it.key == "fav-header" } ||
                        listState.firstVisibleItemIndex > 0
                    alpha = if (ready) 1f else 0f
                }
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = favChipsBgProgress() }
                    .background(colors.background)
                    .then(
                        if (showStickyHeader) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
                        } else Modifier
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 80.dp, top = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistPillChip(Icons.Rounded.Add, "Tambahkan", false, reduceMotion) {
                    addSearchQuery = ""
                    addTabIndex = 0
                    showAddFavoritesSheet = true
                    onLoadRecommendations(false)
                }
                PlaylistPillChip(Icons.Rounded.SwapVert, sortPillLabel, favSortMode != 0, reduceMotion) {
                    favSortMode = (favSortMode + 1) % 3
                }
                PlaylistPillChip(Icons.Rounded.Checklist, "Pilih", isSelecting, reduceMotion) {
                    if (isSelecting) {
                        selectedTrackIds.clear()
                        isSelecting = false
                    } else if (filteredFavs.isNotEmpty()) {
                        selectedTrackIds.clear()
                        isSelecting = true
                    }
                }
            }
        }

        if (filteredFavs.isNotEmpty() && !isSelecting) {
            val isFavActive = filteredFavs.any { it.id == activeTrackId }
            val isFavPlayingNow = isFavActive && isPlaybackPlaying
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp)
                    .offset {
                        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fav-header" }
                        val centerY = when {
                            info != null -> info.offset + info.size - favPlayBelowCenterPx
                            listState.firstVisibleItemIndex > 0 -> stickyBarHeightPx.toFloat()
                            else -> stickyBarHeightPx.toFloat()
                        }
                        val pinnedTop = maxOf(centerY, stickyBarHeightPx.toFloat()) - favPlayHalfPx
                        androidx.compose.ui.unit.IntOffset(0, pinnedTop.toInt())
                    }
                    .graphicsLayer {
                        val ready = listState.layoutInfo.visibleItemsInfo.any { it.key == "fav-header" } ||
                            listState.firstVisibleItemIndex > 0
                        alpha = if (ready) 1f else 0f
                    }
                    .size(52.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFF1ED760))
                    .tactileClickable(reduceMotion = reduceMotion) {
                        if (isFavActive) onTogglePlayPause()
                        else onPlayTrack(filteredFavs.first(), filteredFavs)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavPlayingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isFavPlayingNow) "Jeda" else "Putar semua",
                    tint = Color.Black,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // Bottom multi-select action bar: Tambahkan Playlist | Tambahkan ke Antrean | Hapus
        AnimatedVisibility(
            visible = isSelecting,
            enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
            exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val hasSelection = selectedTracks.isNotEmpty()
            Surface(
                color = if (isDark) Color(0xFF1F1F1F) else colors.surface,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FavoriteSelectionActionButton(
                            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            label = "Tambahkan Playlist",
                            tint = if (hasSelection) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                            enabled = hasSelection,
                            modifier = Modifier.weight(1f),
                            onClick = { showPlaylistPickerSheet = true }
                        )
                        FavoriteSelectionActionButton(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            label = "Tambahkan ke Antrean",
                            tint = if (hasSelection) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                            enabled = hasSelection,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onAddToQueueBatch(selectedTracks)
                                selectedTrackIds.clear()
                                isSelecting = false
                            }
                        )
                        FavoriteSelectionActionButton(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Hapus",
                            tint = if (hasSelection) colors.errorPrimary else colors.textSecondary.copy(alpha = 0.5f),
                            enabled = hasSelection,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onRemoveFavoritesBatch(selectedTracks)
                                selectedTrackIds.clear()
                                isSelecting = false
                            }
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = isEditingFavorites,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(tween(240)) { it / 5 } + fadeIn(tween(200)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(tween(200)) { it / 5 } + fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize()
    ) {
        EditPlaylistOverlay(
            playlistId = "favorites#$editSessionNonce",
            initialRows = draftFavoriteRows,
            reduceMotion = reduceMotion,
            headerTitle = "Edit lagu yang disukai",
            emptyTitle = "Semua lagu dihapus",
            onPreviewTrack = { tr, previewQueue -> onPlayTrack(tr, previewQueue) },
            onCancel = { isEditingFavorites = false },
            onSave = { removedIds, orderedIds ->
                onCommitFavoriteEdits(removedIds, orderedIds)
                isEditingFavorites = false
            }
        )
    }

    if (showAddFavoritesSheet) {
        AddTracksModalSheet(
            sheetKey = "favorites",
            sheetTitle = "Tambahkan ke Lagu yang Disukai",
            emptyRecsMessage = "Semua rekomendasi sudah ada di Lagu yang Disukai. Tekan Shuffle Ulang untuk lagu lain.",
            existingTrackIds = remember(favoriteTracks) { favoriteTracks.map { it.id }.toSet() },
            availableAddTracks = availableAddTracks,
            recommendedTracks = recommendedTracks,
            recommendedLoading = recommendedLoading,
            onlineAddResults = onlineAddResults,
            onlineAddLoading = onlineAddLoading,
            addSearchQuery = addSearchQuery,
            onAddSearchQueryChange = { addSearchQuery = it },
            addTabIndex = addTabIndex,
            onAddTabIndexChange = { addTabIndex = it },
            reduceMotion = reduceMotion,
            scope = scope,
            onDismiss = {
                showAddFavoritesSheet = false
                onClearOnlineSearch()
            },
            onLoadRecommendations = onLoadRecommendations,
            onSearchOnlineForAdd = onSearchOnlineForAdd,
            onClearOnlineSearch = onClearOnlineSearch,
            onAddTrack = onAddTrackToFavorites
        )
    }

    if (showPlaylistPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlaylistPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (isDark) Color(0xFF1F1F1F) else colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Tambahkan ${selectedTracks.size} lagu ke playlist",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                if (playlists.isEmpty()) {
                    Text(
                        text = "Belum ada playlist. Buat playlist dulu di Koleksi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(playlists, key = { "fav_pick_pl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddTracksToPlaylist(pl.id, selectedTracks)
                                        showPlaylistPickerSheet = false
                                        selectedTrackIds.clear()
                                        isSelecting = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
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
private fun FavoriteSelectionActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailOverlay(
    playlistId: String,
    playlists: List<PlaylistEntity>,
    selectedPlaylistTracks: List<PlaylistTrackRow>,
    availableAddTracks: List<TrackEntity>,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    profileName: String = "Spofy",
    transitionsMap: Map<String, PlaylistTransitionEntity> = emptyMap(),
    isMixContextActive: Boolean = false,
    onlineAddResults: List<TrackEntity> = emptyList(),
    onlineAddLoading: Boolean = false,
    recommendedTracks: List<TrackEntity> = emptyList(),
    recommendedLoading: Boolean = false,
    onSearchOnlineForAdd: (String) -> Unit = {},
    onClearOnlineSearch: () -> Unit = {},
    onLoadRecommendations: (Boolean) -> Unit = {},
    onToggleMixMode: (String) -> Unit = {},
    onEnsurePlaylistMixActive: (String, List<TrackEntity>, Int) -> Unit = { _, _, _ -> },
    onSortByBpmKey: (String) -> Unit = {},
    onOpenTransitionEditor: (
        playlistId: String,
        playlistName: String,
        outgoingItemId: String,
        incomingItemId: String,
        fromTrack: TrackEntity,
        toTrack: TrackEntity
    ) -> Unit = { _, _, _, _, _, _ -> },
    onShowMessage: (String) -> Unit = {},
    onClose: () -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMovePlaylistTrack: (List<PlaylistTrackRow>, Int, Int) -> Unit,
    onCommitPlaylistEdits: (playlistName: String, removedEntryIds: List<String>, orderedEntryIds: List<String>) -> Unit = { _, _, _ -> },
    onEditingPlaylistChanged: (Boolean) -> Unit = {},
    onRemovePlaylistTrack: (entryId: String, trackTitle: String?, playlistName: String?) -> Unit,
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit,
    onAddTrackToPlaylist: (String, TrackEntity, ((Boolean, String) -> Unit)?) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, String?, Int, String?) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenPlaylistTrackActions: (PlaylistTrackRow, String) -> Unit = { row, _ -> onOpenTrackActions(row.track) },
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val isPlaybackPlaying = LocalIsPlaybackPlaying.current
    val scope = rememberCoroutineScope()
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var addSearchQuery by remember { mutableStateOf("") }
    var addTabIndex by remember { mutableIntStateOf(0) } // 0=Rekomendasi, 1=Tersimpan, 2=Cari Online
    var isEditingPlaylist by remember(playlistId) { mutableStateOf(false) }
    var showPlaylistSearch by remember(playlistId) { mutableStateOf(false) }
    var showPlaylistMenu by remember(playlistId) { mutableStateOf(false) }
    var playlistSearchQuery by remember(playlistId) { mutableStateOf("") }
    var playlistSortMode by remember(playlistId) { mutableIntStateOf(0) } // 0=Default, 1=Title, 2=Artist
    var playlistPendingDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var lastRemoveTapMs by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()
    val plDensity = LocalDensity.current
    val plStatusBarTopPx = WindowInsets.statusBars.getTop(plDensity)
    val plStickyHeightPx = plStatusBarTopPx + with(plDensity) { 56.dp.roundToPx() }
    val plChipsStripHeightPx = with(plDensity) { 58.dp.roundToPx() } // matches Lagu yang Disukai; Cari rests behind Play FAB
    val plChipsBottomPadPx = with(plDensity) { 10.dp.toPx() }
    val plChipsBgFadePx = with(plDensity) { 28.dp.toPx() }
    val plBgFadeStartPx = with(plDensity) { 16.dp.toPx() }
    val plBgFadeRangePx = with(plDensity) { 64.dp.toPx() }
    val plRevealRangePx = with(plDensity) { 48.dp.toPx() }
    val plEditFadeOffsetPx = with(plDensity) { 36.dp.toPx() }
    val plEditFadeRangePx = with(plDensity) { 36.dp.toPx() }
    val plBgProgress: () -> Float = remember(listState, plBgFadeStartPx, plBgFadeRangePx) {
        {
            if (listState.firstVisibleItemIndex > 0) 1f
            else ((listState.firstVisibleItemScrollOffset - plBgFadeStartPx) / plBgFadeRangePx).coerceIn(0f, 1f)
        }
    }
    val plChipsBgProgress: () -> Float = remember(listState, plStickyHeightPx, plChipsStripHeightPx, plChipsBottomPadPx, plChipsBgFadePx) {
        {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
            if (info != null) {
                val naturalTop = info.offset + info.size - plChipsBottomPadPx - plChipsStripHeightPx
                ((plStickyHeightPx + plChipsBgFadePx - naturalTop) / plChipsBgFadePx).coerceIn(0f, 1f)
            } else if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val plStickyProgress: () -> Float = remember(listState, plStickyHeightPx, plChipsStripHeightPx, plChipsBottomPadPx, plRevealRangePx) {
        {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
            if (info != null) {
                val distToEdge = (info.offset + info.size - plChipsBottomPadPx - plChipsStripHeightPx) - plStickyHeightPx
                ((plRevealRangePx - distToEdge) / plRevealRangePx).coerceIn(0f, 1f)
            } else if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                0f
            }
        }
    }
    val plEditFadeProgress: () -> Float = remember(listState, plStickyHeightPx, plChipsStripHeightPx, plChipsBottomPadPx, plEditFadeOffsetPx, plEditFadeRangePx) {
        {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
            if (info != null) {
                val distToEdge = (info.offset + info.size - plChipsBottomPadPx - plChipsStripHeightPx) - plStickyHeightPx
                ((distToEdge - plEditFadeOffsetPx) / plEditFadeRangePx).coerceIn(0f, 1f)
            } else if (listState.firstVisibleItemIndex > 0) {
                0f
            } else {
                1f
            }
        }
    }
    val showStickyHeader by remember(plStickyHeightPx, plChipsStripHeightPx, plChipsBottomPadPx) {
        derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
            if (info != null) {
                (info.offset + info.size - plChipsBottomPadPx - plChipsStripHeightPx) <= plStickyHeightPx
            } else {
                listState.firstVisibleItemIndex > 0
            }
        }
    }

    BackHandler(enabled = showRenameDialog || showAddToPlaylistSheet || playlistPendingDelete != null) {
        showRenameDialog = false
        showAddToPlaylistSheet = false
        playlistPendingDelete = null
    }
    BackHandler(enabled = !showRenameDialog && !showAddToPlaylistSheet && playlistPendingDelete == null && showPlaylistSearch) {
        playlistSearchQuery = ""
        showPlaylistSearch = false
    }
    BackHandler(enabled = !showRenameDialog && !showAddToPlaylistSheet && playlistPendingDelete == null && !showPlaylistSearch && !isEditingPlaylist, onBack = onClose)

    LaunchedEffect(isEditingPlaylist) {
        onEditingPlaylistChanged(isEditingPlaylist)
    }
    DisposableEffect(Unit) {
        onDispose { onEditingPlaylistChanged(false) }
    }

    val activePlaylist = playlists.firstOrNull { it.id == playlistId }
    val playlistName = activePlaylist?.name ?: "Playlist"
    val isMixedMode = activePlaylist?.automixEnabled == true
    val blendSec = activePlaylist?.blendDurationSec ?: 10
    val displayRows = remember(selectedPlaylistTracks, playlistSortMode, playlistSearchQuery) {
        val q = playlistSearchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) selectedPlaylistTracks
        else selectedPlaylistTracks.filter {
            it.track.title.lowercase().contains(q) || it.track.artist.lowercase().contains(q)
        }
        when (playlistSortMode) {
            1 -> filtered.sortedBy { it.track.title.lowercase() }
            2 -> filtered.sortedBy { it.track.artist.lowercase() }
            else -> filtered
        }
    }
    val tracksList = remember(displayRows) { displayRows.map { it.track } }
    val totalDurMs = remember(tracksList) { tracksList.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val totalMins = (totalDurMs / 60_000L).toInt()
    val durationLabel = when {
        tracksList.isEmpty() -> "0 lagu"
        totalMins >= 60 -> "${totalMins / 60} j ${totalMins % 60} mnt · ${tracksList.size} lagu"
        totalMins > 0 -> "$totalMins mnt · ${tracksList.size} lagu"
        else -> "${tracksList.size} lagu"
    }
    val collageArts = remember(tracksList) {
        tracksList.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
    }
    val sortPillLabel = when (playlistSortMode) {
        1 -> "Judul"
        2 -> "Artis"
        else -> "Urutkan"
    }

    val isDark = colors.background.luminance() < 0.5f
    val heroTopColor = when {
        isMixedMode -> Color(0xFF4A1016) // Rich dark crimson tint reminiscent of Spotify Mix hero
        isDark -> Color(0xFF3E3E3E)
        else -> Color(0xFFDFE4EC)
    }
    val onHeroPrimary = if (isMixedMode || isDark) Color.White else colors.textPrimary
    val onHeroSecondary = if (isMixedMode || isDark) Color.White.copy(alpha = 0.78f) else colors.textSecondary
    val heroPillBg = if (isMixedMode || isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view, isMixedMode) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLight = controller?.isAppearanceLightStatusBars
        if (isMixedMode) {
            controller?.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (isMixedMode && prevLight != null) {
                controller.isAppearanceLightStatusBars = prevLight
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(colors.background)
    ) {
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomReserve)
        ) {
            item(key = "pl-hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to heroTopColor,
                                    0.86f to colors.background,
                                    1.0f to colors.background
                                )
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp)
                        .padding(top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Spacer(modifier = Modifier.height(50.dp))

                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .align(Alignment.CenterHorizontally)
                            .graphicsLayer {
                                val p = if (listState.firstVisibleItemIndex == 0) {
                                    (listState.firstVisibleItemScrollOffset / 420f).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                                val s = 1f - p * 0.22f
                                scaleX = s
                                scaleY = s
                                alpha = 1f - p * 0.72f
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            collageArts.size >= 4 -> {
                                Column(Modifier.fillMaxSize()) {
                                    Row(Modifier.weight(1f).fillMaxWidth()) {
                                        SpofyArtworkImage(collageArts[0], null, Modifier.weight(1f).fillMaxSize(), 110.dp)
                                        SpofyArtworkImage(collageArts[1], null, Modifier.weight(1f).fillMaxSize(), 110.dp)
                                    }
                                    Row(Modifier.weight(1f).fillMaxWidth()) {
                                        SpofyArtworkImage(collageArts[2], null, Modifier.weight(1f).fillMaxSize(), 110.dp)
                                        SpofyArtworkImage(collageArts[3], null, Modifier.weight(1f).fillMaxSize(), 110.dp)
                                    }
                                }
                            }
                            collageArts.isNotEmpty() -> SpofyArtworkImage(
                                uri = collageArts.first(),
                                contentDescription = playlistName,
                                sizeDp = 220.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> Icon(
                                Icons.AutoMirrored.Rounded.PlaylistPlay,
                                null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = playlistName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = onHeroPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isMixedMode) "Mixed by $profileName" else "Playlist oleh $profileName",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = onHeroPrimary
                            )
                            Text(
                                text = "· $durationLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = onHeroSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 32.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                if (collageArts.isNotEmpty()) {
                                    SpofyArtworkImage(collageArts.first(), null, Modifier.fillMaxSize(), 40.dp)
                                } else {
                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(
                                onClick = { onDownloadTracksOffline(tracksList) },
                                enabled = tracksList.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, "Unduh offline", tint = onHeroPrimary, modifier = Modifier.size(26.dp))
                            }
                            if (activePlaylist != null) {
                                IconButton(
                                    onClick = { showPlaylistMenu = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "Opsi playlist", tint = onHeroSecondary)
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (tracksList.isNotEmpty()) {
                                        val sh = tracksList.shuffled()
                                        onPlayTrack(sh.first(), sh, if (isMixedMode) playlistId else null, blendSec, playlistId)
                                    }
                                },
                                enabled = tracksList.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = colors.accentPrimary, modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.size(if (isMixedMode) 56.dp else 52.dp))
                        }
                    }

                    // Reserved slot for pinned playlist action pills strip
                    Spacer(modifier = Modifier.height(58.dp))
                }
            }

            if (showPlaylistSearch) {
                item(key = "pl-search") {
                    SpofyInputField(
                        value = playlistSearchQuery,
                        onValueChange = { playlistSearchQuery = it },
                        placeholder = "Cari di playlist",
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = if (playlistSearchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { playlistSearchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, "Hapus pencarian", tint = colors.textSecondary)
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            if (displayRows.isEmpty()) {
                item(key = "pl-empty") {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            title = "Playlist kosong",
                            message = "Ketuk 'Tambahkan' di atas atau ikon '+' pada pemutar lagu."
                        )
                    }
                }
            } else {
                itemsIndexed(displayRows, key = { _, r -> r.entryId }) { idx, row ->
                    val itemAnimModifier = if (reduceMotion) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(180),
                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = tween(180)
                    )
                    if (isMixedMode) {
                        val (estBpmTenths, estKey) = remember(row.track.id, row.track.bpmTenths, row.track.camelotKey) {
                            DualDeckStudioEngine.estimateBpmAndCamelotKey(row.track)
                        }
                        val nextRow = displayRows.getOrNull(idx + 1)
                        val transition = nextRow?.let {
                            MixTransitionKeys.lookupTransition(
                                transitions = transitionsMap,
                                playlistId = playlistId,
                                outgoingItemId = row.entryId,
                                incomingItemId = it.entryId,
                                fromTrackId = row.track.id,
                                toTrackId = it.track.id
                            )
                        }
                        val isCurrent = row.track.id == activeTrackId

                        // Mixed Track Row with right-aligned BPM + color-coded Camelot Key pill + duration
                        Column(modifier = itemAnimModifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrack(row.track, tracksList, playlistId, blendSec, playlistId)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                                    SpofyArtworkImage(row.track.artworkUri, null, Modifier.fillMaxSize(), 50.dp)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (isCurrent) MiniEqualizerBars(color = colors.accentPrimary)
                                        Text(
                                            text = row.track.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = row.track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                // Right-aligned 2-line DJ telemetry block matching Spotify Mix screenshots 14/15/17
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${estBpmTenths / 10} bpm",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CamelotKeyBadge(camelotKey = estKey)
                                        Text(
                                            text = formatDurationClock(row.track.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onOpenPlaylistTrackActions(row, playlistName) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "Opsi lagu ${row.track.title}", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                }
                            }

                            // Between-track vertical timeline line + Auto / Custom Transition Connector Pill
                            if (playlistSearchQuery.isBlank() && nextRow != null && playlistSortMode == 0) {
                                val activeTransition = transition
                                val isCustom = activeTransition?.isCustom == true
                                val connectorLabel = if (activeTransition != null && isCustom) {
                                    val presetLabel = activeTransition.presetName.lowercase().replaceFirstChar { it.uppercase() }
                                    "Custom · $presetLabel · ${activeTransition.transitionBars}b"
                                } else {
                                    "Auto"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 40.dp, end = 16.dp)
                                ) {
                                    // Vertical timeline rail connecting Track i artwork center to Track i+1
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(44.dp)
                                            .background(Color(0xFF3A3E44))
                                            .align(Alignment.CenterStart)
                                    )
                                    Surface(
                                        color = Color(0xFF2A2A2A),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .padding(start = 18.dp)
                                            .align(Alignment.CenterStart)
                                            .clickable {
                                                onOpenTransitionEditor(
                                                    playlistId,
                                                    playlistName,
                                                    row.entryId,
                                                    nextRow.entryId,
                                                    row.track,
                                                    nextRow.track
                                                )
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (isCustom) {
                                                Icon(
                                                    imageVector = Icons.Rounded.GraphicEq,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF1ED760)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Tune,
                                                        contentDescription = null,
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = connectorLabel,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = "Edit transisi",
                                                tint = Color.White.copy(alpha = 0.78f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = itemAnimModifier) {
                            TrackRowItem(
                                track = row.track,
                                isActive = row.track.id == activeTrackId,
                                reduceMotion = reduceMotion,
                                onPlay = { onPlayTrack(row.track, tracksList, null, blendSec, playlistId) },
                                onMore = { onOpenPlaylistTrackActions(row, playlistName) },
                                onArtistClick = onOpenArtist
                            )
                        }
                    }
                }
            }
        }
        }

        // Scroll-linked solid collapsing playlist toolbar (zero jump, zero text bleed)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = plBgProgress() }
                    .background(heroTopColor)
                    .then(
                        if (showStickyHeader) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
                        } else Modifier
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(56.dp)
                    .padding(start = 6.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = if (isMixedMode || isDark) Color.White else colors.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp, end = 68.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = playlistName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isMixedMode || isDark) Color.White else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            val p = plStickyProgress()
                            alpha = p
                            translationY = (1f - p) * 6.dp.toPx()
                        }
                    )
                }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .graphicsLayer {
                            val p = plEditFadeProgress()
                            alpha = p
                            val s = 0.88f + 0.12f * p
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(heroPillBg)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = !showStickyHeader) {
                            isEditingPlaylist = true
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = onHeroPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = onHeroPrimary
                        )
                    }
                }
            }
        }

        // Pinned playlist action pills strip moving with scroll and sticking flush below sticky header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .offset {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
                    val naturalTop = when {
                        info != null -> info.offset + info.size - plChipsBottomPadPx - plChipsStripHeightPx
                        listState.firstVisibleItemIndex > 0 -> plStickyHeightPx.toFloat()
                        else -> plStickyHeightPx.toFloat()
                    }
                    androidx.compose.ui.unit.IntOffset(0, maxOf(naturalTop, plStickyHeightPx.toFloat()).toInt())
                }
                .graphicsLayer {
                    val ready = listState.layoutInfo.visibleItemsInfo.any { it.key == "pl-hero" } ||
                        listState.firstVisibleItemIndex > 0
                    alpha = if (ready) 1f else 0f
                }
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = plChipsBgProgress() }
                    .background(colors.background)
                    .then(
                        if (showStickyHeader) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
                        } else Modifier
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 80.dp, top = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistPillChip(Icons.Rounded.Add, "Tambahkan", false, reduceMotion) {
                    addSearchQuery = ""
                    addTabIndex = 0
                    showAddToPlaylistSheet = true
                    onLoadRecommendations(false)
                }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .then(
                            if (isMixedMode) {
                                Modifier
                                    .border(
                                        BorderStroke(
                                            1.5.dp,
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFFE0E4E8), Color(0xFF1ED760), Color(0xFFC8CDD2))
                                            )
                                        ),
                                        CircleShape
                                    )
                                    .background(Color(0xFF282C30))
                            } else {
                                Modifier.background(colors.surfaceMuted)
                            }
                        )
                        .tactileClickable(reduceMotion = reduceMotion) {
                            if (!isMixedMode && selectedPlaylistTracks.size < 2) {
                                onShowMessage("Tambahkan minimal 2 lagu untuk menggunakan mode Mix.")
                            } else if (!isMixedMode && selectedPlaylistTracks.size == 2) {
                                onToggleMixMode(playlistId)
                                val r0 = selectedPlaylistTracks[0]
                                val r1 = selectedPlaylistTracks[1]
                                onOpenTransitionEditor(
                                    playlistId,
                                    playlistName,
                                    r0.entryId,
                                    r1.entryId,
                                    r0.track,
                                    r1.track
                                )
                            } else {
                                onToggleMixMode(playlistId)
                            }
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Mode Mix",
                            tint = if (isMixedMode) Color.White else colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Mix",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isMixedMode) Color.White else colors.textPrimary
                        )
                    }
                }
                if (isMixedMode && selectedPlaylistTracks.size == 2) {
                    PlaylistPillChip(Icons.Rounded.GraphicEq, "Edit Mix", true, reduceMotion) {
                        val r0 = selectedPlaylistTracks[0]
                        val r1 = selectedPlaylistTracks[1]
                        onOpenTransitionEditor(
                            playlistId,
                            playlistName,
                            r0.entryId,
                            r1.entryId,
                            r0.track,
                            r1.track
                        )
                    }
                }
                PlaylistPillChip(Icons.Rounded.SwapVert, sortPillLabel, playlistSortMode != 0, reduceMotion) {
                    playlistSortMode = (playlistSortMode + 1) % 3
                }
                PlaylistPillChip(Icons.Rounded.Search, "Cari", showPlaylistSearch, reduceMotion) {
                    showPlaylistSearch = !showPlaylistSearch
                    if (!showPlaylistSearch) playlistSearchQuery = ""
                }
            }
        }

        // Single Spotify-style pinned Play button riding continuously up from hero
        // and clamping half-in / half-out of the solid sticky header bottom seam.
        run {
            val isPlaylistActive = tracksList.any { it.id == activeTrackId }
            val isPlaylistPlayingNow = isPlaylistActive && isPlaybackPlaying
            val plPlaySize = if (isMixedMode) 56.dp else 52.dp
            val plPlayHalfPx = with(plDensity) { (plPlaySize / 2f).toPx() }
            val plPlayBelowCenterPx = plChipsBottomPadPx + plChipsStripHeightPx + with(plDensity) { 12.dp.toPx() } + plPlayHalfPx
            val pinnedMod = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 16.dp)
                .offset {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "pl-hero" }
                    val centerY = when {
                        info != null -> info.offset + info.size - plPlayBelowCenterPx
                        listState.firstVisibleItemIndex > 0 -> plStickyHeightPx.toFloat()
                        else -> plStickyHeightPx.toFloat()
                    }
                    val pinnedTop = maxOf(centerY, plStickyHeightPx.toFloat()) - plPlayHalfPx
                    androidx.compose.ui.unit.IntOffset(0, pinnedTop.toInt())
                }
                .graphicsLayer {
                    val ready = listState.layoutInfo.visibleItemsInfo.any { it.key == "pl-hero" } ||
                        listState.firstVisibleItemIndex > 0
                    alpha = if (ready) 1f else 0f
                }
            if (isMixedMode) {
                Box(modifier = pinnedMod) {
                    MixedPlayFab(
                        isPlaying = isPlaylistPlayingNow,
                        size = 56.dp,
                        onClick = {
                            if (tracksList.isNotEmpty()) {
                                when (
                                    com.spofy.app.core.queue.PlaylistPlaybackHelper.resolveMixedFabAction(
                                        isPlaylistActive = isPlaylistActive,
                                        isMixModeEnabled = isMixedMode,
                                        isMixContextActive = isMixContextActive
                                    )
                                ) {
                                    com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.TOGGLE_PLAY_PAUSE ->
                                        onTogglePlayPause()
                                    com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.ATTACH_MIX_LIVE ->
                                        onEnsurePlaylistMixActive(playlistId, tracksList, blendSec)
                                    com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.PLAY_FROM_START ->
                                        onPlayTrack(tracksList.first(), tracksList, playlistId, blendSec, playlistId)
                                }
                            }
                        }
                    )
                }
            } else {
                Box(
                    modifier = pinnedMod
                        .size(52.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.accentPrimary)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = tracksList.isNotEmpty()) {
                            if (isPlaylistActive) onTogglePlayPause()
                            else onPlayTrack(tracksList.first(), tracksList, null, blendSec, playlistId)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaylistPlayingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaylistPlayingNow) "Jeda" else "Putar semua",
                        tint = colors.onAccent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }

    // Spotify 1:1 full-screen Edit playlist overlay (media_1797742959600_f48da2e6.jpg)
    var editSessionNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(isEditingPlaylist) {
        if (isEditingPlaylist) editSessionNonce++
    }
    AnimatedVisibility(
        visible = isEditingPlaylist,
        enter = if (reduceMotion) fadeIn(tween(1)) else slideInVertically(tween(240)) { it / 5 } + fadeIn(tween(200)),
        exit = if (reduceMotion) fadeOut(tween(1)) else slideOutVertically(tween(200)) { it / 5 } + fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize()
    ) {
        EditPlaylistOverlay(
            playlistId = "$playlistId#$editSessionNonce",
            initialRows = selectedPlaylistTracks,
            reduceMotion = reduceMotion,
            onPreviewTrack = { tr, previewQueue -> onPlayTrack(tr, previewQueue, null, blendSec, playlistId) },
            onCancel = { isEditingPlaylist = false },
            onSave = { removedIds, orderedIds ->
                onCommitPlaylistEdits(playlistName, removedIds, orderedIds)
                isEditingPlaylist = false
            }
        )
    }

    if (showPlaylistMenu && activePlaylist != null) {
        val menuSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPlaylistMenu = false },
            sheetState = menuSheetState,
            containerColor = if (isDark) Color(0xFF1F1F1F) else colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    PlaylistCollageArtwork(
                        artworkUris = collageArts,
                        size = 44.dp,
                        cornerRadius = 6.dp,
                        isMixed = isMixedMode
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlistName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider, modifier = Modifier.padding(vertical = 4.dp))
                PlaylistMenuSheetRow(Icons.Rounded.Edit, "Ubah nama playlist", colors.textPrimary) {
                    showPlaylistMenu = false
                    renameInput = playlistName
                    showRenameDialog = true
                }
                PlaylistMenuSheetRow(
                    Icons.Rounded.Search,
                    if (showPlaylistSearch) "Tutup pencarian" else "Cari di playlist",
                    colors.textPrimary
                ) {
                    showPlaylistMenu = false
                    showPlaylistSearch = !showPlaylistSearch
                    if (!showPlaylistSearch) playlistSearchQuery = ""
                }
                if (isMixedMode) {
                    PlaylistMenuSheetRow(Icons.Rounded.SwapVert, "Urutkan BPM & Key", colors.textPrimary) {
                        showPlaylistMenu = false
                        onSortByBpmKey(playlistId)
                    }
                }
                PlaylistMenuSheetRow(Icons.Rounded.DeleteOutline, "Hapus playlist", colors.errorPrimary) {
                    showPlaylistMenu = false
                    playlistPendingDelete = activePlaylist
                }
            }
        }
    }

    if (showRenameDialog) {
        SpofyConfirmDialog(
            title = "Ubah nama playlist",
            confirmLabel = "Simpan",
            onDismiss = { showRenameDialog = false },
            onConfirm = {
                val trimmed = renameInput.trim()
                if (trimmed.isNotEmpty()) {
                    onRenamePlaylist(playlistId, trimmed)
                    showRenameDialog = false
                }
            }
        ) {
            SpofyInputField(
                value = renameInput,
                onValueChange = { renameInput = it.take(80) },
                label = "Nama baru",
                placeholder = "Masukkan nama playlist",
                containerColor = if (isDark) Color(0xFF2A2A2A) else colors.surfaceMuted
            )
        }
    }

    playlistPendingDelete?.let { target ->
        SpofyConfirmDialog(
            title = "Hapus playlist?",
            confirmLabel = "Hapus",
            isDestructive = true,
            onDismiss = { playlistPendingDelete = null },
            onConfirm = {
                onDeletePlaylist(target.id)
                playlistPendingDelete = null
                onClose()
            }
        ) {
            Text(
                "Hapus playlist \"${target.name}\"? File audio asli di penyimpanan lokal tidak akan terhapus.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }

    if (showAddToPlaylistSheet) {
        AddTracksModalSheet(
            sheetKey = playlistId,
            sheetTitle = "Tambahkan ke Playlist",
            emptyRecsMessage = "Semua rekomendasi sudah masuk playlist. Tekan Shuffle Ulang untuk lagu lain.",
            existingTrackIds = remember(selectedPlaylistTracks) {
                selectedPlaylistTracks.map { it.track.id }.toSet()
            },
            availableAddTracks = availableAddTracks,
            recommendedTracks = recommendedTracks,
            recommendedLoading = recommendedLoading,
            onlineAddResults = onlineAddResults,
            onlineAddLoading = onlineAddLoading,
            addSearchQuery = addSearchQuery,
            onAddSearchQueryChange = { addSearchQuery = it },
            addTabIndex = addTabIndex,
            onAddTabIndexChange = { addTabIndex = it },
            reduceMotion = reduceMotion,
            scope = scope,
            onDismiss = {
                showAddToPlaylistSheet = false
                onClearOnlineSearch()
            },
            onLoadRecommendations = onLoadRecommendations,
            onSearchOnlineForAdd = onSearchOnlineForAdd,
            onClearOnlineSearch = onClearOnlineSearch,
            onAddTrack = { track, onResult -> onAddTrackToPlaylist(playlistId, track, onResult) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTracksModalSheet(
    sheetKey: String,
    sheetTitle: String,
    emptyRecsMessage: String,
    existingTrackIds: Set<String>,
    availableAddTracks: List<TrackEntity>,
    recommendedTracks: List<TrackEntity>,
    recommendedLoading: Boolean,
    onlineAddResults: List<TrackEntity>,
    onlineAddLoading: Boolean,
    addSearchQuery: String,
    onAddSearchQueryChange: (String) -> Unit,
    addTabIndex: Int,
    onAddTabIndexChange: (Int) -> Unit,
    reduceMotion: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    onDismiss: () -> Unit,
    onLoadRecommendations: (Boolean) -> Unit,
    onSearchOnlineForAdd: (String) -> Unit,
    onClearOnlineSearch: () -> Unit,
    onAddTrack: (TrackEntity, (Boolean, String) -> Unit) -> Unit
) {
    val colors = LocalSpofyColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingAddedIds by remember(sheetKey) { mutableStateOf<Set<String>>(emptySet()) }
    var lastAddTapMs by remember { mutableLongStateOf(0L) }
    var inSheetFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var feedbackSeq by remember { mutableIntStateOf(0) }

    LaunchedEffect(feedbackSeq) {
        if (feedbackSeq > 0 && inSheetFeedback != null) {
            delay(2_200L)
            inSheetFeedback = null
        }
    }

    val effectiveExcluded = remember(existingTrackIds, pendingAddedIds) {
        existingTrackIds - pendingAddedIds
    }
    val filteredLocal = remember(availableAddTracks, addSearchQuery, effectiveExcluded) {
        val pool = PlaylistAddPolicy.filterAvailableTracks(availableAddTracks, effectiveExcluded)
        val q = addSearchQuery.trim()
        if (q.isBlank()) pool else pool.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }
    val filteredRecs = remember(recommendedTracks, addSearchQuery, effectiveExcluded) {
        val pool = PlaylistAddPolicy.filterAvailableTracks(recommendedTracks, effectiveExcluded)
        val q = addSearchQuery.trim()
        if (q.isBlank()) pool else pool.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }
    val filteredOnline = remember(onlineAddResults, effectiveExcluded) {
        PlaylistAddPolicy.filterAvailableTracks(onlineAddResults, effectiveExcluded)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        sheetTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    if (addTabIndex == 0) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceMuted)
                                .tactileClickable(reduceMotion = reduceMotion) {
                                    onLoadRecommendations(true)
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Shuffle ulang rekomendasi",
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Shuffle Ulang",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LiquidGlidingPillRow(
                        labels = listOf("Rekomendasi", "Tersimpan", "Cari Online"),
                        selectedIndex = addTabIndex,
                        reduceMotion = reduceMotion,
                        pillHeight = 36.dp,
                        onSelect = { idx ->
                            onAddTabIndexChange(idx)
                            if (idx == 0 && recommendedTracks.isEmpty()) {
                                onLoadRecommendations(false)
                            } else if (idx == 2 && addSearchQuery.trim().length >= 2) {
                                onSearchOnlineForAdd(addSearchQuery)
                            }
                        }
                    )
                }

                SpofyInputField(
                    value = addSearchQuery,
                    onValueChange = {
                        onAddSearchQueryChange(it)
                        if (addTabIndex == 2) onSearchOnlineForAdd(it)
                    },
                    placeholder = when (addTabIndex) {
                        0 -> "Filter rekomendasi..."
                        1 -> "Filter lagu tersimpan..."
                        else -> "Ketik judul lagu online..."
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (addSearchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    onAddSearchQueryChange("")
                                    if (addTabIndex == 2) onClearOnlineSearch()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, "Hapus filter", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null
                )

                val activeList = when (addTabIndex) {
                    0 -> filteredRecs
                    1 -> filteredLocal
                    else -> filteredOnline
                }
                val isLoadingTab = (addTabIndex == 0 && recommendedLoading) || (addTabIndex == 2 && onlineAddLoading)
                if (isLoadingTab) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.accentPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (addTabIndex == 0) "Menyiapkan rekomendasi..." else "Mencari...",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (activeList.isEmpty() && !isLoadingTab) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = when (addTabIndex) {
                                    0 -> emptyRecsMessage
                                    1 -> "Tidak ada lagu tersimpan tersisa yang cocok."
                                    else -> if (addSearchQuery.trim().length < 2) {
                                        "Ketik minimal 2 huruf untuk mencari lagu online."
                                    } else {
                                        "Tidak ditemukan lagu baru untuk \"$addSearchQuery\"."
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(activeList, key = { "add_${sheetKey}_${addTabIndex}_${it.id}" }) { tr ->
                            val isConfirming = tr.id in pendingAddedIds
                            Column(
                                modifier = if (reduceMotion) Modifier else Modifier.animateItem(
                                    fadeInSpec = tween(160),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    fadeOutSpec = tween(220)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isConfirming) {
                                            val now = SystemClock.elapsedRealtime()
                                            if (!PlaylistAddPolicy.canTriggerAction(lastAddTapMs, now)) {
                                                return@clickable
                                            }
                                            lastAddTapMs = now
                                            onAddTrack(tr) { added, msg ->
                                                inSheetFeedback = msg to added
                                                feedbackSeq++
                                                if (added) {
                                                    pendingAddedIds = pendingAddedIds + tr.id
                                                    scope.launch {
                                                        delay(420L)
                                                        pendingAddedIds = pendingAddedIds - tr.id
                                                    }
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                        SpofyArtworkImage(tr.artworkUri, null, Modifier.fillMaxSize(), 44.dp)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            tr.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            tr.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier.size(40.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isConfirming) Icons.Rounded.Check else Icons.Rounded.Add,
                                            contentDescription = if (isConfirming) "Ditambahkan" else "Tambahkan",
                                            tint = colors.accentPrimary
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            }
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = inSheetFeedback != null,
                enter = fadeIn(tween(150)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                inSheetFeedback?.let { (msg, isOk) ->
                    Surface(
                        color = if (isOk) colors.successContainer else colors.errorContainer,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            0.5.dp,
                            if (isOk) colors.accentPrimary.copy(alpha = 0.45f) else colors.errorPrimary.copy(alpha = 0.45f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isOk) Icons.Rounded.Check else Icons.Rounded.Close,
                                contentDescription = null,
                                tint = if (isOk) colors.onSuccess else colors.onError,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isOk) colors.onSuccess else colors.onError,
                                maxLines = 2,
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
private fun EditPlaylistOverlay(
    playlistId: String,
    initialRows: List<PlaylistTrackRow>,
    reduceMotion: Boolean,
    headerTitle: String = "Edit playlist",
    emptyTitle: String = "Semua lagu dihapus",
    onPreviewTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onCancel: () -> Unit,
    onSave: (removedEntryIds: List<String>, orderedEntryIds: List<String>) -> Unit
) {
    val colors = LocalSpofyColors.current
    val density = LocalDensity.current
    val draftRows = remember(playlistId) { initialRows.toMutableStateList() }
    val initialOrder = remember(playlistId) { initialRows.map { it.entryId } }
    val removedIds = remember(playlistId) { mutableStateListOf<String>() }
    var isSelecting by remember(playlistId) { mutableStateOf(false) }
    val selectedIds = remember(playlistId) { mutableStateListOf<String>() }

    var draggedEntryId by remember(playlistId) { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember(playlistId) { mutableFloatStateOf(0f) }
    val rowHeightPx = remember(density) { with(density) { 68.dp.toPx() } }

    val hasChanges by remember(playlistId, initialOrder) {
        derivedStateOf {
            removedIds.isNotEmpty() || draftRows.map { it.entryId } != initialOrder
        }
    }

    BackHandler(enabled = isSelecting) {
        selectedIds.clear()
        isSelecting = false
    }
    BackHandler(enabled = !isSelecting, onBack = onCancel)

    val editListState = rememberLazyListState()
    val editScrolled by remember {
        derivedStateOf {
            editListState.firstVisibleItemIndex > 0 || editListState.firstVisibleItemScrollOffset > 12
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(colors.background)
    ) {
        // Spotify flat #1F1F1F top bar: back arrow, centered Edit playlist, right Simpan
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (colors.background.luminance() < 0.5f) Color(0xFF1F1F1F) else colors.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Batal", tint = colors.textPrimary)
            }
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center)
            )
            TextButton(
                onClick = {
                    if (hasChanges) {
                        onSave(removedIds.toList(), draftRows.map { it.entryId })
                    } else {
                        onCancel()
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            ) {
                Text(
                    text = "Simpan",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (hasChanges) colors.accentPrimary else colors.textSecondary
                )
            }
        }
        AnimatedVisibility(visible = editScrolled) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
        }

        if (draftRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = emptyTitle,
                    message = "Ketuk Simpan untuk menerapkan perubahan, atau kembali untuk membatalkan."
                )
            }
        } else {
            LazyColumn(
                state = editListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(draftRows, key = { _, r -> r.entryId }) { idx, row ->
                    val isDragging = draggedEntryId == row.entryId
                    val isChecked = row.entryId in selectedIds
                    val itemAnimModifier = if (reduceMotion || isDragging) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(160),
                        placementSpec = spring(dampingRatio = 0.88f, stiffness = 500f),
                        fadeOutSpec = tween(140)
                    )
                    Row(
                        modifier = itemAnimModifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetPx
                                    scaleX = 1.015f
                                    scaleY = 1.015f
                                }
                            }
                            .background(
                                when {
                                    isDragging -> if (colors.background.luminance() < 0.5f) Color(0xFF222428) else colors.surfaceMuted
                                    isChecked -> colors.accentPrimary.copy(alpha = 0.10f)
                                    else -> Color.Transparent
                                }
                            )
                            .let { mod ->
                                if (isSelecting) {
                                    mod.clickable {
                                        if (isChecked) selectedIds.remove(row.entryId) else selectedIds.add(row.entryId)
                                    }
                                } else mod
                            }
                            .padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isSelecting) {
                            IconButton(
                                onClick = {
                                    if (isChecked) selectedIds.remove(row.entryId) else selectedIds.add(row.entryId)
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isChecked) "Batal pilih" else "Pilih",
                                    tint = if (isChecked) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    removedIds.add(row.entryId)
                                    draftRows.remove(row)
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = "Hapus ${row.track.title}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceMuted)
                                .clickable { onPreviewTrack(row.track, draftRows.map { it.track }) },
                            contentAlignment = Alignment.Center
                        ) {
                            SpofyArtworkImage(row.track.artworkUri, row.track.title, Modifier.fillMaxSize(), 48.dp, crossfade = false)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.28f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Pratinjau ${row.track.title}",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = row.track.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = row.track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isSelecting) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(row.entryId) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                draggedEntryId = row.entryId
                                                dragOffsetPx = 0f
                                            },
                                            onDragEnd = {
                                                draggedEntryId = null
                                                dragOffsetPx = 0f
                                            },
                                            onDragCancel = {
                                                draggedEntryId = null
                                                dragOffsetPx = 0f
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetPx += dragAmount
                                                val currentIndex = draftRows.indexOfFirst { it.entryId == row.entryId }
                                                if (currentIndex == -1) return@detectVerticalDragGestures
                                                val threshold = rowHeightPx * 0.55f
                                                if (dragOffsetPx > threshold && currentIndex < draftRows.lastIndex) {
                                                    val moved = draftRows.removeAt(currentIndex)
                                                    draftRows.add(currentIndex + 1, moved)
                                                    dragOffsetPx -= rowHeightPx
                                                } else if (dragOffsetPx < -threshold && currentIndex > 0) {
                                                    val moved = draftRows.removeAt(currentIndex)
                                                    draftRows.add(currentIndex - 1, moved)
                                                    dragOffsetPx += rowHeightPx
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Reorder,
                                    contentDescription = "Geser urutan ${row.track.title}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Pilih / Hapus action bar matching Spotify Edit playlist (media_1797742959600_f48da2e6.jpg)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (isSelecting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(if (colors.background.luminance() < 0.5f) Color(0xFF282828) else colors.surfaceMuted)
                            .tactileClickable(reduceMotion = reduceMotion) {
                                selectedIds.clear()
                                isSelecting = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Batal", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(if (selectedIds.isNotEmpty()) colors.errorPrimary else colors.surfaceMuted)
                            .tactileClickable(reduceMotion = reduceMotion, enabled = selectedIds.isNotEmpty()) {
                                val toRemove = selectedIds.toList()
                                removedIds.addAll(toRemove)
                                draftRows.removeAll { it.entryId in toRemove }
                                selectedIds.clear()
                                isSelecting = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedIds.isEmpty()) "Hapus" else "Hapus (${selectedIds.size})",
                            color = if (selectedIds.isNotEmpty()) colors.onErrorPrimary else colors.textSecondary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(if (colors.background.luminance() < 0.5f) Color(0xFF282828) else colors.surfaceMuted)
                        .tactileClickable(reduceMotion = reduceMotion, enabled = draftRows.isNotEmpty()) {
                            selectedIds.clear()
                            isSelecting = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Pilih",
                        color = if (draftRows.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistMenuSheetRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = tint
        )
    }
}

@Composable
private fun PlaylistPillChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val bgColor by animateColorAsState(
        targetValue = if (active) colors.accentPrimary.copy(alpha = 0.22f) else colors.surfaceMuted,
        animationSpec = if (reduceMotion) tween(1) else tween(160),
        label = "PlaylistChipBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) colors.accentPrimary else colors.textPrimary,
        animationSpec = if (reduceMotion) tween(1) else tween(140),
        label = "PlaylistChipFg"
    )
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(bgColor)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fgColor
        )
    }
}

@Composable
private fun LibraryUtilityActionRow(
    icon: ImageVector,
    title: String,
    isCircularIcon: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(if (isCircularIcon) CircleShape else RoundedCornerShape(6.dp))
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary
        )
    }
}
