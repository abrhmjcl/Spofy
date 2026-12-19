package com.spofy.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.components.EmptyStateCard
import com.spofy.app.ui.components.LikedGradientSquareBadge
import com.spofy.app.ui.components.LiquidAnimatedPillButton
import com.spofy.app.ui.components.TrackRowItem
import com.spofy.app.ui.components.formatBytesHuman
import com.spofy.app.ui.components.tactileClickable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    playlists: List<PlaylistEntity>,
    selectedPlaylistId: String?,
    selectedPlaylistTracks: List<PlaylistTrackRow>,
    offlineAssets: List<OfflineAssetRow>,
    localTracks: List<TrackEntity>,
    mixExports: List<TrackEntity>,
    cacheQuotaBytes: Long,
    localScanRunning: Boolean,
    activeTrackId: String?,
    reduceMotion: Boolean,
    bottomReserve: Dp,
    onCreatePlaylist: (String) -> Unit,
    onSelectPlaylist: (String?) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMovePlaylistTrack: (List<PlaylistTrackRow>, Int, Int) -> Unit,
    onRemovePlaylistTrack: (String) -> Unit,
    onDeleteOfflineAsset: (String) -> Unit,
    onClearUnpinnedCache: () -> Unit,
    onScanMediaStore: () -> Unit,
    onScanSafTree: (Uri) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onOpenTrackActions: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    initialSubTab: Int = 0,
    createDialogSignal: Int = 0
) {
    val colors = LocalSpofyColors.current
    val context = LocalContext.current

    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) } // 0 = Playlists, 1 = Offline, 2 = Lokal & Mix
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(createDialogSignal) {
        if (createDialogSignal > 0) {
            newPlaylistName = ""
            createError = null
            showCreateDialog = true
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
    BackHandler(enabled = selectedPlaylistId != null && !showCreateDialog && playlistPendingDelete == null && !showClearCacheConfirm) {
        onSelectPlaylist(null)
    }
    BackHandler(enabled = selectedPlaylistId == null && subTab != 0 && !showCreateDialog && playlistPendingDelete == null && !showClearCacheConfirm) {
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Playlist (${playlists.size})",
                "Offline (${offlineAssets.size})",
                "Lokal & Mix (${localTracks.size + mixExports.size})"
            ).forEachIndexed { idx, label ->
                LiquidAnimatedPillButton(
                    label = label,
                    selected = subTab == idx,
                    reduceMotion = reduceMotion,
                    onClick = { subTab = idx }
                )
            }
        }

        AnimatedContent(
            targetState = subTab,
            transitionSpec = {
                if (reduceMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                else fadeIn(tween(180)) togetherWith fadeOut(tween(130))
            },
            label = "librarySubTabTransition",
            modifier = Modifier.weight(1f)
        ) { currentSubTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomReserve
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (currentSubTab) {
                    0 -> {
                        item(key = "liked-offline-row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactileClickable(reduceMotion) { subTab = 1 }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LikedGradientSquareBadge(size = 56.dp, cornerRadius = 6.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Lagu Offline & Favorit",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Cache • ${offlineAssets.size} lagu tersimpan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        if (playlists.isNotEmpty()) {
                            items(playlists.distinctBy { it.id }, key = { it.id }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tactileClickable(reduceMotion) { onSelectPlaylist(pl.id) }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.surfaceMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                            contentDescription = null,
                                            tint = colors.accentPrimary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Playlist • Tap untuk atur lagu",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { playlistPendingDelete = pl },
                                        modifier = Modifier.size(48.dp)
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
                                title = "Buat playlist baru",
                                isCircularIcon = true,
                                reduceMotion = reduceMotion,
                                onClick = {
                                    newPlaylistName = ""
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
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.surface,
            title = { Text("Buat Playlist", color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = {
                            newPlaylistName = it.take(80)
                            createError = null
                        },
                        singleLine = true,
                        label = { Text("Nama playlist (1-80 karakter)") },
                        isError = createError != null,
                        supportingText = createError?.let { err -> { Text(err) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newPlaylistName.trim()
                    if (trimmed.isEmpty()) {
                        createError = "Nama playlist wajib diisi."
                    } else {
                        onCreatePlaylist(trimmed)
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

    if (selectedPlaylistId != null) {
        val activePlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { onSelectPlaylist(null) },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = activePlaylist?.name ?: "Playlist",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )
                if (selectedPlaylistTracks.isEmpty()) {
                    EmptyStateCard(
                        title = "Playlist kosong",
                        message = "Tambahkan lagu dari menu opsi (titik tiga) di Home atau Search."
                    )
                } else {
                    val tracksList = selectedPlaylistTracks.map { it.track }
                    LazyColumn(modifier = Modifier.height(360.dp)) {
                        itemsIndexed(selectedPlaylistTracks, key = { _, r -> r.entryId }) { idx, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactileClickable(reduceMotion) { onPlayTrack(row.track, tracksList) }
                                    .padding(vertical = 8.dp),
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
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .tactileClickable(reduceMotion) { onOpenArtist(row.track.artist) }
                                    )
                                }
                                IconButton(
                                    onClick = { onMovePlaylistTrack(selectedPlaylistTracks, idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, "Naik", tint = colors.textSecondary)
                                }
                                IconButton(
                                    onClick = { onMovePlaylistTrack(selectedPlaylistTracks, idx, idx + 1) },
                                    enabled = idx < selectedPlaylistTracks.lastIndex,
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
                        }
                    }
                }
            }
        }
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
