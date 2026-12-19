package com.spofy.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.components.CamelotKeyBadge
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.MiniEqualizerBars
import com.spofy.app.ui.components.MixedPlayFab
import com.spofy.app.ui.components.PlaylistCollageArtwork
import com.spofy.app.ui.components.ProfileAvatarButton
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatBytesHuman
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.tactileClickable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    playlists: List<PlaylistEntity>,
    selectedPlaylistId: String?,
    selectedPlaylistTracks: List<PlaylistTrackRow>,
    playlistTracksMap: Map<String, List<PlaylistTrackRow>> = emptyMap(),
    favoriteTracks: List<TrackEntity> = emptyList(),
    offlineAssets: List<OfflineAssetRow>,
    localTracks: List<TrackEntity>,
    mixExports: List<TrackEntity>,
    cacheQuotaBytes: Long,
    localScanRunning: Boolean,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    profileName: String = "Spofy",
    profileAvatarAccent: Int = 0,
    onOpenDrawer: () -> Unit = {},
    onCreatePlaylist: (String, Boolean) -> Unit,
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onSelectPlaylist: (String?) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMovePlaylistTrack: (List<PlaylistTrackRow>, Int, Int) -> Unit,
    onRemovePlaylistTrack: (String) -> Unit,
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit = {},
    onDeleteOfflineAsset: (String) -> Unit,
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
    onOpenFavorites: () -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val context = LocalContext.current

    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) } // 0 = Playlists, 1 = Offline, 2 = Lokal & Mix
    var onlyMixedFilter by remember { mutableStateOf(false) }
    var sortAlpha by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }
    var showInlineSearch by remember { mutableStateOf(false) }
    var libraryFilterQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistIsMixed by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(createDialogSignal) {
        if (createDialogSignal > 0) {
            newPlaylistName = ""
            newPlaylistIsMixed = false
            createError = null
            showCreateDialog = true
            onConsumeCreateDialogSignal()
        }
    }

    var playlistPendingDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var permissionDeniedHint by remember { mutableStateOf(false) }

    BackHandler(enabled = showCreateDialog || playlistPendingDelete != null || showClearCacheConfirm) {
        showCreateDialog = false
        playlistPendingDelete = null
        showClearCacheConfirm = false
    }
    BackHandler(enabled = subTab != 0 && !showCreateDialog && playlistPendingDelete == null && !showClearCacheConfirm) {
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

    Column(modifier = Modifier.fillMaxSize()) {
        // Spotify Your Library header (Avatar + Koleksi Kamu + Search + '+')
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProfileAvatarButton(
                onClick = onOpenDrawer,
                profileName = profileName,
                accentIndex = profileAvatarAccent
            )
            Text(
                text = "Koleksi Kamu",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showInlineSearch = !showInlineSearch; if (!showInlineSearch) libraryFilterQuery = "" }) {
                Icon(Icons.Rounded.Search, "Filter koleksi", tint = colors.textPrimary)
            }
            IconButton(onClick = {
                newPlaylistName = ""
                newPlaylistIsMixed = false
                createError = null
                showCreateDialog = true
            }) {
                Icon(Icons.Rounded.Add, "Buat playlist", tint = colors.textPrimary)
            }
        }

        if (showInlineSearch) {
            SpofyInputField(
                value = libraryFilterQuery,
                onValueChange = { libraryFilterQuery = it },
                placeholder = "Cari nama playlist...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val mixedCount = remember(playlists) { playlists.count { it.automixEnabled } }
            val chipLabels = listOf(
                "Playlist" to (subTab == 0 && !onlyMixedFilter),
                "Mixed ($mixedCount)" to (subTab == 0 && onlyMixedFilter),
                "Offline (${offlineAssets.size})" to (subTab == 1),
                "Lokal (${localTracks.size + mixExports.size})" to (subTab == 2)
            )
            chipLabels.forEachIndexed { idx, (label, selected) ->
                Surface(
                    shape = CircleShape,
                    color = if (selected) colors.accentPrimary else colors.surfaceMuted,
                    modifier = Modifier.clickable {
                        when (idx) {
                            0 -> { subTab = 0; onlyMixedFilter = false }
                            1 -> { subTab = 0; onlyMixedFilter = true }
                            2 -> { subTab = 1; onlyMixedFilter = false }
                            3 -> { subTab = 2; onlyMixedFilter = false }
                        }
                    }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onAccent else colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        val currentSubTab = subTab
        val displayedPlaylists = remember(playlists, onlyMixedFilter, sortAlpha, libraryFilterQuery) {
            playlists.distinctBy { it.id }
                .filter { !onlyMixedFilter || it.automixEnabled }
                .filter {
                    val q = libraryFilterQuery.trim()
                    q.isBlank() || it.name.contains(q, ignoreCase = true)
                }
                .let { list ->
                    if (sortAlpha) list.sortedBy { it.name.lowercase() }
                    else list.sortedByDescending { it.updatedAtMs }
                }
        }

        LazyColumn(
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
                                    text = if (sortAlpha) "A-Z" else "Terbaru",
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

                    if (!onlyMixedFilter) {
                        item(key = "liked-offline-row", contentType = "liked_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFavorites() }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LikedGradientSquareBadge(size = 56.dp, cornerRadius = 6.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Lagu yang Disukai",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.PushPin, null, tint = colors.accentPrimary, modifier = Modifier.size(13.dp))
                                        Text(
                                            text = "Playlist • ${favoriteTracks.size} lagu",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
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
                        item(key = "pl-grid-block", contentType = "grid") {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                displayedPlaylists.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        pair.forEach { pl ->
                                            val plTracks = playlistTracksMap[pl.id].orEmpty()
                                            val arts = remember(plTracks) { plTracks.mapNotNull { it.track.artworkUri } }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { onSelectPlaylist(pl.id) },
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                PlaylistCollageArtwork(
                                                    artworkUris = arts,
                                                    size = 160.dp,
                                                    cornerRadius = 8.dp,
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
                                                        text = if (pl.automixEnabled) "Mixed • ${plTracks.size}" else "Playlist • ${plTracks.size}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (pl.automixEnabled) colors.accentPrimary else colors.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) Box(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(displayedPlaylists, key = { it.id }, contentType = { "playlist_row" }) { pl ->
                            val plTracks = playlistTracksMap[pl.id].orEmpty()
                            val arts = remember(plTracks) { plTracks.mapNotNull { it.track.artworkUri } }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectPlaylist(pl.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PlaylistCollageArtwork(
                                    artworkUris = arts,
                                    size = 56.dp,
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
                                                text = "Mixed playlist • ${plTracks.size} lagu",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.accentPrimary
                                            )
                                        } else {
                                            Text(
                                                text = "Playlist • ${plTracks.size} lagu",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { playlistPendingDelete = pl },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Hapus playlist ${pl.name}",
                                        tint = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "create-pl-row") {
                        LibraryUtilityActionRow(
                            icon = Icons.Rounded.Add,
                            title = "Buat playlist atau Mix baru",
                            isCircularIcon = true,
                            reduceMotion = reduceMotion,
                            onClick = {
                                newPlaylistName = ""
                                newPlaylistIsMixed = onlyMixedFilter
                                createError = null
                                showCreateDialog = true
                            }
                        )
                    }

                    item(key = "import-saf-row") {
                        LibraryUtilityActionRow(
                            icon = Icons.Rounded.FolderOpen,
                            title = "Impor folder musik (SAF)",
                            isCircularIcon = false,
                            reduceMotion = reduceMotion,
                            onClick = { safLauncher.launch(null) }
                        )
                    }

                    item(key = "scan-device-row") {
                        LibraryUtilityActionRow(
                            icon = Icons.Rounded.Download,
                            title = if (localScanRunning) "Memindai audio lokal..." else "Pindai musik di perangkat",
                            isCircularIcon = false,
                            reduceMotion = reduceMotion,
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (granted) onScanMediaStore() else permLauncher.launch(audioPermission)
                            }
                        )
                    }
                }

                    1 -> {
                        val totalUsed = offlineAssets.sumOf { it.asset.fileSizeBytes }
                        item(key = "cache-summary") {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cache Terpakai",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${formatBytesHuman(totalUsed)} dari kuota ${formatBytesHuman(cacheQuotaBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showClearCacheConfirm = true },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Bersihkan")
                                    }
                                }
                            }
                        }

                        if (offlineAssets.isEmpty()) {
                            item(key = "offline-empty") {
                                EmptyStateCard(
                                    title = "Belum ada lagu offline",
                                    message = "Pilih 'Simpan Offline' pada menu lagu untuk mengunduh ke cache 2-level terverifikasi.",
                                    icon = Icons.Rounded.DownloadDone
                                )
                            }
                        } else {
                            items(offlineAssets.distinctBy { it.asset.trackId }, key = { it.asset.trackId }) { row ->
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = statusColor
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteOfflineAsset(row.asset.trackId) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, "Hapus cache", tint = colors.errorPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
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

                        val combinedLocal = (mixExports + localTracks).distinctBy { it.id }
                        if (combinedLocal.isEmpty()) {
                            item(key = "local-empty") {
                                EmptyStateCard(
                                    title = "Pustaka lokal masih kosong",
                                    message = "Pindai audio perangkat atau pilih folder musik (MP3, FLAC, WAV, M4A).",
                                    icon = Icons.Rounded.LibraryMusic
                                )
                            }
                        } else {
                            items(combinedLocal, key = { it.id }) { track ->
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    TrackRowItem(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        reduceMotion = reduceMotion,
                                        onPlay = { onPlayTrack(track, combinedLocal) },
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

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.surface,
            title = { Text("Buat Playlist", color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpofyInputField(
                        value = newPlaylistName,
                        onValueChange = {
                            newPlaylistName = it.take(80)
                            createError = null
                        },
                        label = "Nama playlist (1-80 karakter)",
                        placeholder = if (newPlaylistIsMixed) "Contoh: GYM Transitions" else "Contoh: Perjalanan Malam",
                        errorText = createError
                    )
                    Text("Kategori Playlist", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            modifier = Modifier.weight(1f).clickable { newPlaylistIsMixed = false },
                            shape = RoundedCornerShape(10.dp),
                            color = if (!newPlaylistIsMixed) colors.accentPrimary else colors.surfaceMuted
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "Normal",
                                    fontWeight = FontWeight.Bold,
                                    color = if (!newPlaylistIsMixed) colors.onAccent else colors.textPrimary
                                )
                                Text(
                                    "Daftar biasa",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!newPlaylistIsMixed) colors.onAccent.copy(alpha = 0.8f) else colors.textSecondary
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f).clickable { newPlaylistIsMixed = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (newPlaylistIsMixed) colors.accentPrimary else colors.surfaceMuted
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        Icons.Rounded.Tune,
                                        null,
                                        tint = if (newPlaylistIsMixed) colors.onAccent else colors.accentPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        "Mixed",
                                        fontWeight = FontWeight.Bold,
                                        color = if (newPlaylistIsMixed) colors.onAccent else colors.textPrimary
                                    )
                                }
                                Text(
                                    "BPM & Transisi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (newPlaylistIsMixed) colors.onAccent.copy(alpha = 0.8f) else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newPlaylistName.trim()
                    if (trimmed.isEmpty()) {
                        createError = "Nama playlist wajib diisi."
                    } else {
                        onCreatePlaylist(trimmed, newPlaylistIsMixed)
                        showCreateDialog = false
                    }
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    playlistPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            containerColor = colors.surface,
            title = { Text("Hapus Playlist?", color = colors.textPrimary) },
            text = {
                Text(
                    "Hapus playlist \"${target.name}\"? File audio asli di penyimpanan lokal tidak akan terhapus.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(target.id)
                        playlistPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.errorPrimary,
                        contentColor = colors.onErrorPrimary
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            containerColor = colors.surface,
            title = { Text("Bersihkan Cache?", color = colors.textPrimary) },
            text = {
                Text(
                    "Semua cache otomatis (non-pinned) akan dihapus. Lagu yang di-pin tetap tersimpan.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearUnpinnedCache()
                        showClearCacheConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.errorPrimary,
                        contentColor = colors.onErrorPrimary
                    )
                ) {
                    Text("Bersihkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun FavoritesDetailOverlay(
    favoriteTracks: List<TrackEntity>,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onClose: () -> Unit,
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    val view = LocalView.current
    val isDark = colors.background.luminance() < 0.5f

    DisposableEffect(view, isDark) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (prevLight != null) {
                controller.isAppearanceLightStatusBars = !isDark
            }
        }
    }

    var favSearchQuery by remember { mutableStateOf("") }
    var favSortMode by remember { mutableIntStateOf(0) } // 0=Terbaru, 1=Judul, 2=Artis

    BackHandler(onBack = onClose)

    val sortLabel = when (favSortMode) {
        1 -> "Judul"
        2 -> "Artis"
        else -> "Sortir"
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomReserve)
        ) {
            item(key = "fav-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFF283A92),
                                    0.42f to Color(0xFF1A2560),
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
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White)
                    }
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
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .tactileClickable(reduceMotion = reduceMotion) {
                                    favSortMode = (favSortMode + 1) % 3
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sortLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Lagu yang Disukai",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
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
                                Icon(Icons.Rounded.Shuffle, "Acak", tint = Color(0xFF1ED760), modifier = Modifier.size(26.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1ED760))
                                    .tactileClickable(reduceMotion, enabled = filteredFavs.isNotEmpty()) {
                                        onPlayTrack(filteredFavs.first(), filteredFavs)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, "Putar semua", tint = Color.Black, modifier = Modifier.size(30.dp))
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
                                "Ketuk ikon hati di pemutar atau menu lagu untuk menyimpan favoritmu di sini."
                            } else {
                                "Tidak ada lagu favorit yang cocok dengan \"$favSearchQuery\"."
                            },
                            icon = Icons.Rounded.Favorite
                        )
                    }
                }
            } else {
                items(filteredFavs, key = { "fav_${it.id}" }) { track ->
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

@OptIn(ExperimentalMaterial3Api::class)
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
    onlineAddResults: List<TrackEntity> = emptyList(),
    onlineAddLoading: Boolean = false,
    onSearchOnlineForAdd: (String) -> Unit = {},
    onToggleMixMode: (String) -> Unit = {},
    onSortByBpmKey: (String) -> Unit = {},
    onOpenTransitionEditor: (playlistId: String, playlistName: String, fromTrack: TrackEntity, toTrack: TrackEntity) -> Unit = { _, _, _, _ -> },
    onClose: () -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMovePlaylistTrack: (List<PlaylistTrackRow>, Int, Int) -> Unit,
    onRemovePlaylistTrack: (String) -> Unit,
    onDownloadTracksOffline: (List<TrackEntity>) -> Unit,
    onAddTrackToPlaylist: (String, TrackEntity) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, String?, Int) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {}
) {
    val colors = LocalSpofyColors.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var addSearchQuery by remember { mutableStateOf("") }
    var addOnlineTab by remember { mutableStateOf(false) }
    var isEditingPlaylist by remember(playlistId) { mutableStateOf(false) }
    var showPlaylistSearch by remember(playlistId) { mutableStateOf(false) }
    var playlistSearchQuery by remember(playlistId) { mutableStateOf("") }
    var playlistSortMode by remember(playlistId) { mutableIntStateOf(0) } // 0=Default, 1=Title, 2=Artist
    var playlistPendingDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    val listState = rememberLazyListState()
    val showStickyHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 360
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
    BackHandler(enabled = !showRenameDialog && !showAddToPlaylistSheet && playlistPendingDelete == null && !showPlaylistSearch, onBack = onClose)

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
        isDark -> Color(0xFF282C34)
        else -> Color(0xFFDFE4EC)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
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
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                    }

                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            collageArts.size >= 4 -> {
                                Column(Modifier.fillMaxSize()) {
                                    Row(Modifier.weight(1f).fillMaxWidth()) {
                                        AsyncImage(collageArts[0], null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                                        AsyncImage(collageArts[1], null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                                    }
                                    Row(Modifier.weight(1f).fillMaxWidth()) {
                                        AsyncImage(collageArts[2], null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                                        AsyncImage(collageArts[3], null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                                    }
                                }
                            }
                            collageArts.isNotEmpty() -> AsyncImage(
                                model = collageArts.first(),
                                contentDescription = playlistName,
                                contentScale = ContentScale.Crop,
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
                            color = colors.textPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isMixedMode) "Mixed by $profileName" else "Playlist oleh $profileName",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isMixedMode) Color.White else colors.textPrimary
                            )
                            Text(
                                text = "· $durationLabel",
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
                                    AsyncImage(collageArts.first(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(
                                onClick = { onDownloadTracksOffline(tracksList) },
                                enabled = tracksList.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, "Unduh offline", tint = colors.textPrimary, modifier = Modifier.size(26.dp))
                            }
                            if (activePlaylist != null) {
                                IconButton(
                                    onClick = { playlistPendingDelete = activePlaylist },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "Hapus playlist", tint = colors.textSecondary)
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
                                        onPlayTrack(sh.first(), sh, if (isMixedMode) playlistId else null, blendSec)
                                    }
                                },
                                enabled = tracksList.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Shuffle, "Acak", tint = colors.accentPrimary, modifier = Modifier.size(26.dp))
                            }
                            if (isMixedMode) {
                                MixedPlayFab(
                                    isPlaying = tracksList.any { it.id == activeTrackId },
                                    size = 56.dp,
                                    onClick = {
                                        if (tracksList.isNotEmpty()) {
                                            onPlayTrack(tracksList.first(), tracksList, playlistId, blendSec)
                                        }
                                    }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentPrimary)
                                        .clickable(enabled = tracksList.isNotEmpty()) {
                                            onPlayTrack(tracksList.first(), tracksList, null, blendSec)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, "Putar semua", tint = colors.onAccent, modifier = Modifier.size(30.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaylistPillChip(Icons.Rounded.Add, "Tambahkan", false, reduceMotion) {
                            addSearchQuery = ""
                            addOnlineTab = false
                            showAddToPlaylistSheet = true
                        }
                        // Signature Spotify Mix chrome-beveled toggle pill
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
                                .clickable { onToggleMixMode(playlistId) }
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
                        if (isMixedMode) {
                            PlaylistPillChip(Icons.Rounded.SwapVert, "Urutkan BPM", false, reduceMotion) {
                                onSortByBpmKey(playlistId)
                            }
                        }
                        PlaylistPillChip(Icons.Rounded.Edit, if (isEditingPlaylist) "Selesai" else "Edit", isEditingPlaylist, reduceMotion) {
                            isEditingPlaylist = !isEditingPlaylist
                        }
                        PlaylistPillChip(Icons.Rounded.SwapVert, sortPillLabel, playlistSortMode != 0, reduceMotion) {
                            playlistSortMode = (playlistSortMode + 1) % 3
                        }
                        PlaylistPillChip(Icons.Rounded.Search, "Cari", showPlaylistSearch, reduceMotion) {
                            showPlaylistSearch = !showPlaylistSearch
                            if (!showPlaylistSearch) playlistSearchQuery = ""
                        }
                        PlaylistPillChip(Icons.Rounded.Edit, "Nama", false, reduceMotion) {
                            renameInput = playlistName
                            showRenameDialog = true
                        }
                    }
                    AnimatedVisibility(visible = showPlaylistSearch) {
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
                                .padding(top = 4.dp)
                        )
                    }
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
                    if (isEditingPlaylist) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.track.title,
                                    style = MaterialTheme.typography.bodyMedium,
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
                            IconButton(
                                onClick = { onMovePlaylistTrack(selectedPlaylistTracks, idx, idx - 1) },
                                enabled = idx > 0 && playlistSortMode == 0,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, "Naik", tint = colors.textSecondary)
                            }
                            IconButton(
                                onClick = { onMovePlaylistTrack(selectedPlaylistTracks, idx, idx + 1) },
                                enabled = idx < selectedPlaylistTracks.lastIndex && playlistSortMode == 0,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, "Turun", tint = colors.textSecondary)
                            }
                            IconButton(
                                onClick = { onRemovePlaylistTrack(row.entryId) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, "Hapus", tint = colors.errorPrimary)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    } else if (isMixedMode) {
                        val (estBpmTenths, estKey) = remember(row.track.id, row.track.bpmTenths, row.track.camelotKey) {
                            DualDeckStudioEngine.estimateBpmAndCamelotKey(row.track)
                        }
                        val nextRow = displayRows.getOrNull(idx + 1)
                        val transition = nextRow?.let { transitionsMap["${row.track.id}->${it.track.id}"] }
                        val isCurrent = row.track.id == activeTrackId

                        // Mixed Track Row with right-aligned BPM + color-coded Camelot Key pill + duration
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrack(row.track, tracksList, playlistId, blendSec)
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
                                    onClick = { onOpenTrackActions(row.track) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "Opsi", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                }
                            }

                            // Between-track vertical timeline line + Auto / Custom Transition Connector Pill
                            if (playlistSearchQuery.isBlank() && nextRow != null && playlistSortMode == 0) {
                                val isCustom = transition?.isCustom == true
                                val connectorLabel = if (isCustom) {
                                    val presetLabel = transition!!.presetName.lowercase().replaceFirstChar { it.uppercase() }
                                    "Custom · $presetLabel · ${transition.transitionBars}b"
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
                                                onOpenTransitionEditor(playlistId, playlistName, row.track, nextRow.track)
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
                                                        imageVector = Icons.Rounded.AutoAwesome,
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
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        TrackRowItem(
                            track = row.track,
                            isActive = row.track.id == activeTrackId,
                            reduceMotion = reduceMotion,
                            onPlay = { onPlayTrack(row.track, tracksList, null, blendSec) },
                            onMore = { onOpenTrackActions(row.track) },
                            onArtistClick = onOpenArtist
                        )
                    }
                }
            }
        }

        // Collapsing sticky playlist toolbar matching Spotify Mix scrolled state (kf_1105)
        AnimatedVisibility(
            visible = showStickyHeader,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroTopColor.copy(alpha = 0.96f))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(44.dp)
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
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = playlistName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isMixedMode || isDark) Color.White else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isMixedMode) {
                    MixedPlayFab(
                        isPlaying = tracksList.any { it.id == activeTrackId },
                        size = 42.dp,
                        onClick = {
                            if (tracksList.isNotEmpty()) {
                                onPlayTrack(tracksList.first(), tracksList, playlistId, blendSec)
                            }
                        }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accentPrimary)
                            .clickable(enabled = tracksList.isNotEmpty()) {
                                onPlayTrack(tracksList.first(), tracksList, null, blendSec)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Putar semua",
                            tint = colors.onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colors.surface,
            title = { Text("Ubah Nama Playlist", color = colors.textPrimary) },
            text = {
                SpofyInputField(
                    value = renameInput,
                    onValueChange = { renameInput = it.take(80) },
                    label = "Nama baru",
                    placeholder = "Masukkan nama playlist..."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePlaylist(playlistId, renameInput)
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    playlistPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            containerColor = colors.surface,
            title = { Text("Hapus Playlist?", color = colors.textPrimary) },
            text = {
                Text(
                    "Hapus playlist \"${target.name}\"? File audio asli di penyimpanan lokal tidak akan terhapus.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(target.id)
                        playlistPendingDelete = null
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.errorPrimary,
                        contentColor = colors.onErrorPrimary
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showAddToPlaylistSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val filteredAdd = remember(availableAddTracks, addSearchQuery) {
            val q = addSearchQuery.trim()
            if (q.isBlank()) availableAddTracks else availableAddTracks.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showAddToPlaylistSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tambahkan ke Playlist", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = if (!addOnlineTab) colors.accentPrimary else colors.surfaceMuted,
                        modifier = Modifier.clickable { addOnlineTab = false }
                    ) {
                        Text(
                            "Tersimpan",
                            color = if (!addOnlineTab) colors.onAccent else colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (addOnlineTab) colors.accentPrimary else colors.surfaceMuted,
                        modifier = Modifier.clickable { addOnlineTab = true }
                    ) {
                        Text(
                            "Cari Online",
                            color = if (addOnlineTab) colors.onAccent else colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
                SpofyInputField(
                    value = addSearchQuery,
                    onValueChange = {
                        addSearchQuery = it
                        if (addOnlineTab) onSearchOnlineForAdd(it)
                    },
                    placeholder = if (addOnlineTab) "Ketik judul lagu online..." else "Filter lagu tersimpan...",
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
                )
                val activeList = if (addOnlineTab) onlineAddResults else filteredAdd
                if (addOnlineTab && onlineAddLoading) {
                    Text("Mencari...", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(activeList, key = { "add_${addOnlineTab}_${it.id}" }) { tr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddTrackToPlaylist(playlistId, tr) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                SpofyArtworkImage(tr.artworkUri, null, Modifier.fillMaxSize(), 42.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr.title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tr.artist, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.Add, "Tambahkan", tint = colors.accentPrimary)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                }
            }
        }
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
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (active) colors.accentPrimary.copy(alpha = 0.22f) else colors.surfaceMuted)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.accentPrimary else colors.textPrimary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) colors.accentPrimary else colors.textPrimary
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
