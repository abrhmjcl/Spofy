package com.spofy.app.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spofy.app.core.design.LocalReduceMotion
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.db.ListeningStatsRow
import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.PlaylistEntity
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.TopArtistRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.UserPreferences
import com.spofy.app.ui.components.LiquidGlidingPillRow
import com.spofy.app.ui.components.PlaylistCollageArtwork
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.SpofyInputField
import com.spofy.app.ui.components.formatBytesHuman
import com.spofy.app.ui.components.formatDurationClock
import com.spofy.app.ui.components.profileAvatarColor
import com.spofy.app.ui.components.profileAvatarOnColor
import com.spofy.app.ui.components.profileInitials
import com.spofy.app.ui.components.tactileClickable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileOverlayScreen(
    prefs: UserPreferences,
    playlists: List<PlaylistEntity>,
    playlistTracksMap: Map<String, List<PlaylistTrackRow>>,
    topArtists: List<TopArtistRow>,
    favoriteCount: Int,
    onBack: () -> Unit,
    onSaveProfile: (name: String, bio: String, accentIndex: Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onManagePlaylists: () -> Unit,
    onArtistClick: (String) -> Unit,
    onOpenStats: () -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 110.dp
) {
    val colors = LocalSpofyColors.current
    val reduceMotion = LocalReduceMotion.current
    val isDark = colors.background.luminance() < 0.5f
    var showEditDialog by remember { mutableStateOf(false) }
    val avatarBg = remember(prefs.profileAvatarAccent) { profileAvatarColor(prefs.profileAvatarAccent) }
    val avatarFg = remember(avatarBg) { profileAvatarOnColor(avatarBg) }
    val initials = remember(prefs.profileName) { profileInitials(prefs.profileName) }
    val heroTint = avatarBg.copy(alpha = if (isDark) 0.42f else 0.24f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "profile_hero", contentType = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    heroTint,
                                    heroTint.copy(alpha = heroTint.alpha * 0.35f),
                                    colors.background
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali",
                                    tint = colors.textPrimary
                                )
                            }
                            TextButton(onClick = onOpenStats) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Statistik", color = colors.textPrimary)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(CircleShape)
                                    .background(avatarBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = avatarFg
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = prefs.profileName,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlists.size} playlist • $favoriteCount disukai",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                if (prefs.profileBio.isNotBlank()) {
                                    Text(
                                        text = prefs.profileBio,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary.copy(alpha = 0.85f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.6f)),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Pengaturan",
                                    tint = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            item(key = "pl_header", contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playlist",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    TextButton(onClick = onManagePlaylists) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Kelola", color = colors.textPrimary)
                    }
                }
            }

            if (playlists.isEmpty()) {
                item(key = "pl_empty", contentType = "empty") {
                    Text(
                        text = "Belum ada playlist dibuat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(
                    items = playlists,
                    key = { "prof_pl_${it.id}" },
                    contentType = { "playlist_row" }
                ) { pl ->
                    val tracks = playlistTracksMap[pl.id].orEmpty()
                    val arts = remember(tracks) { tracks.mapNotNull { it.track.artworkUri } }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(pl.id) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PlaylistCollageArtwork(
                            artworkUris = arts,
                            size = 56.dp,
                            isMixed = pl.automixEnabled
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (pl.automixEnabled) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = if (pl.automixEnabled) {
                                        "Mixed playlist • ${tracks.size} lagu"
                                    } else {
                                        "Playlist • ${tracks.size} lagu"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            item(key = "artists_header", contentType = "header") {
                Text(
                    text = "Artis yang baru diputar",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp)
                )
            }

            if (topArtists.isEmpty()) {
                item(key = "artists_empty", contentType = "empty") {
                    Text(
                        text = "Putar beberapa lagu untuk menampilkan artis favoritmu di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            } else {
                items(
                    items = topArtists.take(10),
                    key = { "prof_ar_${it.artist}" },
                    contentType = { "artist_row" }
                ) { artist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onArtistClick(artist.artist) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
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
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            SpofyArtworkImage(
                                uri = artist.sampleArtworkUri,
                                contentDescription = null,
                                sizeDp = 52.dp,
                                crossfade = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.artist,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${artist.playCount}× diputar • ${(artist.totalListenMs / 60_000L)} mnt",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var nameInput by remember(prefs.profileName) { mutableStateOf(prefs.profileName) }
        var bioInput by remember(prefs.profileBio) { mutableStateOf(prefs.profileBio) }
        var accentInput by remember(prefs.profileAvatarAccent) { mutableIntStateOf(prefs.profileAvatarAccent) }
        val previewBg = remember(accentInput) { profileAvatarColor(accentInput) }
        val previewFg = remember(previewBg) { profileAvatarOnColor(previewBg) }
        val previewInitials = remember(nameInput) { profileInitials(nameInput.ifBlank { "Spofy User" }) }
        val sheetBg = if (isDark) Color(0xFF1F1F1F) else colors.surface
        val fieldBg = if (isDark) Color(0xFF2A2A2A) else colors.surfaceMuted
        val cancelBg = if (isDark) Color(0xFF2E2E2E) else colors.surfaceMuted

        ModalBottomSheet(
            onDismissRequest = { showEditDialog = false },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Edit profil",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(previewBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = previewInitials,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = previewFg
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Warna avatar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            (0..5).forEach { idx ->
                                val swatchColor = profileAvatarColor(idx)
                                val selected = accentInput == idx
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.dp, colors.textPrimary, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(if (selected) 3.dp else 0.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .tactileClickable(reduceMotion = reduceMotion) { accentInput = idx },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Warna terpilih",
                                            tint = profileAvatarOnColor(swatchColor),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SpofyInputField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(32) },
                    label = "Nama tampilan",
                    placeholder = "Masukkan nama tampilan",
                    containerColor = fieldBg
                )

                SpofyInputField(
                    value = bioInput,
                    onValueChange = { bioInput = it.take(80) },
                    label = "Bio singkat",
                    placeholder = "Tambahkan bio singkat (opsional)",
                    containerColor = fieldBg
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(cancelBg)
                            .tactileClickable(reduceMotion = reduceMotion) { showEditDialog = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Batal",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(colors.accentPrimary)
                            .tactileClickable(reduceMotion = reduceMotion) {
                                onSaveProfile(nameInput, bioInput, accentInput)
                                showEditDialog = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Simpan",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.onAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ListeningStatsOverlayScreen(
    rangeDays: Int,
    stats: ListeningStatsRow,
    topTracks: List<PersonalTopRow>,
    topArtists: List<TopArtistRow>,
    onBack: () -> Unit,
    onSelectRangeDays: (Int) -> Unit,
    onPlayTopTrack: (PersonalTopRow) -> Unit,
    onArtistClick: (String) -> Unit,
    reduceMotion: Boolean = false,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 110.dp
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val ranges = remember { listOf(7 to "7 Hari", 30 to "30 Hari", 0 to "Semua") }
    val totalMinutes = (stats.totalListenMs / 60_000L).toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) Color(0xFF1F1F1F) else colors.surface)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
            }
            Text(
                text = "Statistik Mendengarkan",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            val selectedRangeIdx = ranges.indexOfFirst { it.first == rangeDays }.coerceAtLeast(0)
            LiquidGlidingPillRow(
                labels = ranges.map { it.second },
                selectedIndex = selectedRangeIdx,
                reduceMotion = reduceMotion,
                onSelect = { idx -> onSelectRangeDays(ranges[idx].first) },
                pillHeight = 36.dp,
                horizontalSpacing = 8.dp
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "stats_kpis", contentType = "kpis") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatKpiCard("Menit Dengar", "$totalMinutes mnt", Modifier.weight(1f))
                        StatKpiCard("Total Putar", "${stats.totalPlays}×", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatKpiCard("Artis Unik", "${stats.uniqueArtists}", Modifier.weight(1f))
                        StatKpiCard("Lagu Unik", "${stats.uniqueTracks}", Modifier.weight(1f))
                    }
                }
            }

            item(key = "top_tracks_hdr", contentType = "header") {
                Text(
                    text = "Lagu Teratas",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (topTracks.isEmpty()) {
                item(key = "top_tracks_empty", contentType = "empty") {
                    Text(
                        text = "Belum ada riwayat putar cukup panjang pada periode ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            } else {
                items(
                    items = topTracks.take(15),
                    key = { "stat_tr_${it.trackId}" },
                    contentType = { "stat_track" }
                ) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPlayTopTrack(row) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                            Text(row.title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(row.artist, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = "${row.playCount}×",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentPrimary
                        )
                    }
                }
            }

            item(key = "top_artists_hdr", contentType = "header") {
                Text(
                    text = "Artis Teratas",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            items(
                items = topArtists.take(10),
                key = { "stat_ar_${it.artist}" },
                contentType = { "stat_artist" }
            ) { artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onArtistClick(artist.artist) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                        SpofyArtworkImage(artist.sampleArtworkUri, null, Modifier.fillMaxSize(), 46.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artist.artist, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${artist.playCount}× • ${(artist.totalListenMs / 60_000L)} mnt", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (isDark) Color(0xFF1F1F1F) else colors.surfaceMuted
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary
            )
        }
    }
}

@Composable
fun RecentsOverlayScreen(
    history: List<RecentHistoryRow>,
    onBack: () -> Unit,
    onPlayTrack: (TrackEntity) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 110.dp
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val grouped = remember(history) { groupHistoryByDay(history) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) Color(0xFF1F1F1F) else colors.surface)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
            }
            Text(
                text = "Baru Diputar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.History, null, tint = colors.textSecondary, modifier = Modifier.size(40.dp))
                    Text("Belum ada riwayat pemutaran.", color = colors.textSecondary)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding)
            ) {
                grouped.forEach { (sectionTitle, rows) ->
                    item(key = "rec_hdr_$sectionTitle", contentType = "header") {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                        )
                    }
                    items(
                        items = rows,
                        key = { it.historyId },
                        contentType = { "recent_row" }
                    ) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(row.track) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                SpofyArtworkImage(row.track.artworkUri, null, Modifier.fillMaxSize(), 48.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.track.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${row.track.artist} • ${formatDurationClock(row.listenDurationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = timeFmt.format(Date(row.playedAtMs)),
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

private fun groupHistoryByDay(rows: List<RecentHistoryRow>): List<Pair<String, List<RecentHistoryRow>>> {
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val todayStart = todayCal.timeInMillis
    val yesterdayStart = todayStart - 86_400_000L
    val weekStart = todayStart - 6L * 86_400_000L
    val buckets = linkedMapOf<String, MutableList<RecentHistoryRow>>()
    rows.forEach { r ->
        val label = when {
            r.playedAtMs >= todayStart -> "Hari ini"
            r.playedAtMs >= yesterdayStart -> "Kemarin"
            r.playedAtMs >= weekStart -> "Minggu ini"
            else -> "Lebih lama"
        }
        buckets.getOrPut(label) { mutableListOf() }.add(r)
    }
    return buckets.entries.map { it.key to it.value }
}

@Composable
fun FullSettingsOverlayScreen(
    prefs: UserPreferences,
    totalCacheBytes: Long,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleLoudnessNorm: (Boolean) -> Unit,
    onToggleDspBypass: (Boolean) -> Unit,
    onSetCacheQuota: (Long) -> Unit,
    onClearUnpinnedCache: () -> Unit,
    onResetBtOffsets: () -> Unit,
    onSetChartRegion: (String) -> Unit,
    reduceMotion: Boolean = false,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 110.dp
) {
    val colors = LocalSpofyColors.current
    var activeSubPage by remember { mutableIntStateOf(0) } // 0=Main, 1=Konten & Tampilan, 2=Playback, 3=Penyimpanan, 4=Privasi & Keamanan, 5=Tentang
    androidx.activity.compose.BackHandler(enabled = activeSubPage != 0) {
        activeSubPage = 0
    }

    val quotaOptions = remember {
        listOf(
            512L * 1024L * 1024L to "512 MB",
            1024L * 1024L * 1024L to "1 GB",
            2L * 1024L * 1024L * 1024L to "2 GB",
            5L * 1024L * 1024L * 1024L to "5 GB"
        )
    }
    val regions = remember { listOf("ID" to "Indonesia", "US" to "US", "GLOBAL" to "Global") }
    val regionLabel = regions.firstOrNull { it.first == prefs.chartRegion }?.second ?: "Indonesia"

    val topTitle = when (activeSubPage) {
        1 -> "Konten dan tampilan"
        2 -> "Playback"
        3 -> "Penyimpanan dan offline"
        4 -> "Privasi dan keamanan"
        5 -> "Tentang"
        else -> "Pengaturan"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Spotify flat #1F1F1F app bar with centered bold title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (prefs.darkTheme) Color(0xFF1F1F1F) else colors.surface)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = { if (activeSubPage != 0) activeSubPage = 0 else onBack() },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
            }
            Text(
                text = topTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

        AnimatedContent(
            targetState = activeSubPage,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                } else {
                    val forward = targetState > initialState
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(220)) { (it * 0.22f * dir).toInt() } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(180)) { -(it * 0.14f * dir).toInt() } + fadeOut(tween(160)))
                }
            },
            label = "SettingsSubPageTransition",
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 18.dp, bottom = bottomContentPadding)
                ) {
                    // Two compact quick-toggle tiles matching real Spotify Settings (sp4_set_0.png)
                    item(key = "set_quick_tiles") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SettingsQuickTile(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Equalizer",
                                status = if (prefs.dspBypass) "Bypass" else "Aktif",
                                active = !prefs.dspBypass,
                                reduceMotion = reduceMotion,
                                onClick = onOpenEqualizer,
                                modifier = Modifier.weight(1f)
                            )
                            SettingsQuickTile(
                                icon = if (prefs.darkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                title = "Tema gelap",
                                status = if (prefs.darkTheme) "Aktif" else "Nonaktif",
                                active = prefs.darkTheme,
                                reduceMotion = reduceMotion,
                                onClick = { onToggleDarkTheme(!prefs.darkTheme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item(key = "set_cat_account") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.Outlined.Person,
                            title = "Akun",
                            subtitle = "${prefs.profileName} · Profil & warna avatar",
                            onClick = onOpenProfile
                        )
                    }
                    item(key = "set_cat_display") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.Outlined.MusicNote,
                            title = "Konten dan tampilan",
                            subtitle = "Wilayah $regionLabel · Tema ${if (prefs.darkTheme) "Gelap" else "Terang"}",
                            onClick = { activeSubPage = 1 }
                        )
                    }
                    item(key = "set_cat_privacy") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.Outlined.Lock,
                            title = "Privasi dan keamanan",
                            subtitle = "Keamanan backend · Screenshot diizinkan",
                            onClick = { activeSubPage = 4 }
                        )
                    }
                    item(key = "set_cat_playback") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            title = "Playback",
                            subtitle = "Normalisasi volume · Equalizer · Bypass DSP",
                            onClick = { activeSubPage = 2 }
                        )
                    }
                    item(key = "set_cat_storage") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.Outlined.ArrowCircleDown,
                            title = "Penyimpanan dan offline",
                            subtitle = "Terpakai ${formatBytesHuman(totalCacheBytes)} dari ${formatBytesHuman(prefs.cacheQuotaBytes)}",
                            onClick = { activeSubPage = 3 }
                        )
                    }
                    item(key = "set_cat_about") {
                        SpotifySettingsCategoryRow(
                            icon = Icons.Outlined.Info,
                            title = "Tentang",
                            subtitle = "Spofy · Versi 1.0.0",
                            onClick = { activeSubPage = 5 }
                        )
                    }
                }

                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding)
                ) {
                    item(key = "disp_hdr") { SpotifySettingsSectionHeader("Tampilan") }
                    item(key = "disp_theme") {
                        SettingsSwitchRow(
                            title = "Mode gelap",
                            subtitle = "Gunakan latar gelap kontras tinggi.",
                            checked = prefs.darkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    item(key = "disp_div") {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    item(key = "disp_region_hdr") { SpotifySettingsSectionHeader("Wilayah chart") }
                    item(key = "disp_region_pills") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Pilih wilayah daftar lagu populer di Beranda.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            val selectedRegionIdx = regions.indexOfFirst { it.first == prefs.chartRegion }.coerceAtLeast(0)
                            LiquidGlidingPillRow(
                                labels = regions.map { it.second },
                                selectedIndex = selectedRegionIdx,
                                reduceMotion = reduceMotion,
                                onSelect = { idx -> onSetChartRegion(regions[idx].first) },
                                pillHeight = 36.dp,
                                horizontalSpacing = 8.dp
                            )
                        }
                    }
                }

                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding)
                ) {
                    item(key = "pb_listen_hdr") { SpotifySettingsSectionHeader("Kontrol mendengarkan") }
                    item(key = "pb_norm") {
                        SettingsSwitchRow(
                            title = "Normalisasi volume",
                            subtitle = "Menetapkan tingkat kenyaringan yang sama untuk semua lagu.",
                            checked = prefs.loudnessNormEnabled,
                            onCheckedChange = onToggleLoudnessNorm,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    item(key = "pb_bypass") {
                        SettingsSwitchRow(
                            title = "Bypass DSP",
                            subtitle = "Lewati equalizer dan limiter untuk output audio langsung.",
                            checked = prefs.dspBypass,
                            onCheckedChange = onToggleDspBypass,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    item(key = "pb_eq") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenEqualizer)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Equalizer",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Sesuaikan frekuensi 60Hz sampai 14kHz secara real-time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    item(key = "pb_div") {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    item(key = "pb_bt_hdr") { SpotifySettingsSectionHeader("Perangkat audio") }
                    item(key = "pb_bt_reset") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onResetBtOffsets)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Reset kalibrasi delay Bluetooth",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Kembalikan kompensasi jeda lirik dan audio Bluetooth ke 0 ms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                3 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding)
                ) {
                    item(key = "st_hdr") { SpotifySettingsSectionHeader("Kapasitas cache offline") }
                    item(key = "st_quota") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Terpakai ${formatBytesHuman(totalCacheBytes)} dari ${formatBytesHuman(prefs.cacheQuotaBytes)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            val selectedQuotaIdx = quotaOptions.indexOfFirst { it.first == prefs.cacheQuotaBytes }.coerceAtLeast(0)
                            LiquidGlidingPillRow(
                                labels = quotaOptions.map { it.second },
                                selectedIndex = selectedQuotaIdx,
                                reduceMotion = reduceMotion,
                                onSelect = { idx -> onSetCacheQuota(quotaOptions[idx].first) },
                                pillHeight = 36.dp,
                                horizontalSpacing = 8.dp
                            )
                        }
                    }
                    item(key = "st_div") {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider, modifier = Modifier.padding(vertical = 10.dp))
                    }
                    item(key = "st_clear") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onClearUnpinnedCache)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, null, tint = colors.errorPrimary, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Hapus cache sementara",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = colors.errorPrimary
                                )
                                Text(
                                    text = "Hapus berkas audio cache yang tidak disematkan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                4 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding)
                ) {
                    item(key = "pr_hdr") { SpotifySettingsSectionHeader("Keamanan backend") }
                    item(key = "pr_tls") {
                        SpotifySettingsInfoRow("Koneksi HTTPS-Only", "Seluruh permintaan jaringan wajib memakai TLS terenkripsi.")
                    }
                    item(key = "pr_ssrf") {
                        SpotifySettingsInfoRow("Filter host SSRF", "Alamat lokal dan IP privat ditolak oleh validasi jaringan.")
                    }
                    item(key = "pr_storage") {
                        SpotifySettingsInfoRow("Validasi path & SQL", "Nama file ekspor dan query lokal disanitasi sebelum diproses.")
                    }
                    item(key = "pr_backup") {
                        SpotifySettingsInfoRow("Cadangan otomatis nonaktif", "AllowBackup dimatikan agar data lokal tidak ikut tersalin keluar perangkat.")
                    }
                    item(key = "pr_div") {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    item(key = "pr_screen_hdr") { SpotifySettingsSectionHeader("Tangkapan layar") }
                    item(key = "pr_screen") {
                        SpotifySettingsInfoRow("Screenshot diizinkan", "Layar aplikasi tidak diblokir FLAG_SECURE sehingga tangkapan layar berjalan normal.")
                    }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding)
                ) {
                    item(key = "ab_hdr") { SpotifySettingsSectionHeader("Aplikasi") }
                    item(key = "ab_ver") { SpotifySettingsInfoRow("Versi", "1.0.0") }
                    item(key = "ab_mode") { SpotifySettingsInfoRow("Penggunaan", "Aplikasi pemutar musik pribadi.") }
                }
            }
        }
    }
}

@Composable
private fun SettingsQuickTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: String,
    active: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    val fgTint = if (active) colors.accentPrimary else colors.textPrimary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (colors.background == Color(0xFF121212)) Color(0xFF282828) else colors.surfaceMuted)
            .tactileClickable(reduceMotion = reduceMotion, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fgTint, modifier = Modifier.size(22.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) colors.accentPrimary else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) colors.accentPrimary.copy(alpha = 0.90f) else colors.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun SpotifySettingsCategoryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, fontSize = 16.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpotifySettingsSectionHeader(title: String) {
    val colors = LocalSpofyColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
        color = colors.textPrimary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun SpotifySettingsInfoRow(title: String, subtitle: String) {
    val colors = LocalSpofyColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSpofyColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = colors.textPrimary, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = colors.accentPrimary,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceMuted,
                uncheckedBorderColor = colors.textSecondary.copy(alpha = 0.65f)
            )
        )
    }
}
