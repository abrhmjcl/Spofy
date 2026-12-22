package com.spofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spofy.app.core.design.LocalSpofyColors
import com.spofy.app.data.preferences.FollowedArtist
import com.spofy.app.data.remote.ArtistSummary
import com.spofy.app.ui.components.SpofyArtworkImage
import com.spofy.app.ui.components.tactileClickable
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Full-screen Spotify-style "Beri nama playlist-mu" creation overlay.
 */
@Composable
fun CreatePlaylistNameOverlay(
    defaultNumber: Int,
    reduceMotion: Boolean,
    initialIsMixed: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (name: String, isMixed: Boolean) -> Unit
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    val defaultName = remember(defaultNumber) { "Playlist-ku No.$defaultNumber" }
    var nameField by remember(defaultName) {
        mutableStateOf(
            TextFieldValue(
                text = defaultName,
                selection = TextRange(0, defaultName.length)
            )
        )
    }
    var isMixed by remember(initialIsMixed) { mutableStateOf(initialIsMixed) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler {
        keyboard?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        delay(120L)
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    val bgBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(Color(0xFF454545), Color(0xFF282828), Color(0xFF141414))
        )
    } else {
        Brush.verticalGradient(
            listOf(colors.surfaceMuted, colors.background, colors.background)
        )
    }
    val fgPrimary = if (isDark) Color.White else colors.textPrimary
    val fgMuted = if (isDark) Color.White.copy(alpha = 0.65f) else colors.textSecondary

    fun submit() {
        val trimmed = nameField.text.trim()
        if (trimmed.isEmpty()) {
            errorText = "Nama playlist wajib diisi."
            return
        }
        keyboard?.hide()
        onCreate(trimmed.take(80), isMixed)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = "Beri nama playlist-mu",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = fgPrimary,
                textAlign = TextAlign.Center
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BasicTextField(
                    value = nameField,
                    onValueChange = { next ->
                        val capped = if (next.text.length > 80) {
                            next.copy(
                                text = next.text.take(80),
                                selection = TextRange(next.selection.start.coerceAtMost(80), next.selection.end.coerceAtMost(80))
                            )
                        } else {
                            next
                        }
                        nameField = capped
                        errorText = null
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = fgPrimary,
                        textAlign = TextAlign.Center
                    ),
                    cursorBrush = SolidColor(colors.accentPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .padding(vertical = 8.dp),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (nameField.text.isEmpty()) {
                                Text(
                                    text = "Nama playlist",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = fgMuted.copy(alpha = 0.55f),
                                    textAlign = TextAlign.Center
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(if (errorText != null) colors.errorPrimary else fgMuted.copy(alpha = 0.55f))
                )
                if (errorText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.errorPrimary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        keyboard?.hide()
                        onDismiss()
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, fgMuted.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = "Batal",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = fgPrimary
                    )
                }
                Button(
                    onClick = { submit() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = "Buat",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Quiet toggle preserving Mixed Playlist creation without cluttering the modal.
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isMixed) colors.accentPrimary.copy(alpha = 0.18f) else fgMuted.copy(alpha = 0.12f))
                    .tactileClickable(reduceMotion = reduceMotion) { isMixed = !isMixed }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = if (isMixed) colors.accentPrimary else fgMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isMixed) "Mode Mixed aktif" else "Aktifkan mode Mixed (BPM)",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isMixed) colors.accentPrimary else fgMuted
                )
            }
        }
    }
}

/**
 * Full-screen Spotify-style "Pilih artis lain yang kamu suka." picker overlay.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AddArtistPickerOverlay(
    existingFollowed: List<FollowedArtist>,
    candidates: List<ArtistSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    reduceMotion: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onRetry: (String) -> Unit,
    onSave: (List<FollowedArtist>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSpofyColors.current
    val isDark = colors.background.luminance() < 0.5f
    var query by remember { mutableStateOf("") }
    val selectedMap = remember {
        mutableStateMapOf<String, FollowedArtist>().apply {
            existingFollowed.forEach { put(it.name.lowercase(Locale.ROOT), it) }
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler {
        keyboard?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        onSearchQueryChange("")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) {
                detectTapGestures { focusManager.clearFocus() }
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = colors.textPrimary
                    )
                }
                Text(
                    text = "Pilih artis lain yang kamu suka.",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp)
                )
            }

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(46.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color(0xFF191919),
                        modifier = Modifier.size(22.dp)
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { raw ->
                            val clean = raw.take(80)
                            query = clean
                            onSearchQueryChange(clean)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = Color(0xFF121212),
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(Color(0xFF121212)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                                onSearchQueryChange(query)
                            }
                        ),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "Cari",
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = Color(0xFF535353)
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                onSearchQueryChange("")
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus pencarian",
                                tint = Color(0xFF191919),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading && candidates.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = colors.accentPrimary)
                                Text(
                                    text = "Memuat artis...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    candidates.isEmpty() && !errorMessage.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                TextButton(onClick = { onRetry(query) }) {
                                    Text(
                                        text = "Coba lagi",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.accentPrimary
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 96.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            items(
                                items = candidates,
                                key = { "pick_${it.name.lowercase(Locale.ROOT)}_${it.id}" }
                            ) { artist ->
                                val normKey = artist.name.trim().lowercase(Locale.ROOT)
                                val isSelected = selectedMap.containsKey(normKey)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tactileClickable(reduceMotion = reduceMotion) {
                                            focusManager.clearFocus()
                                            if (isSelected) {
                                                selectedMap.remove(normKey)
                                            } else {
                                                selectedMap[normKey] = FollowedArtist(
                                                    name = artist.name.trim(),
                                                    browseId = artist.id.takeIf { it.startsWith("UC") || it.startsWith("MP") }.orEmpty(),
                                                    artworkUri = artist.artworkUri
                                                )
                                            }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(colors.surfaceMuted)
                                                .then(
                                                    if (isSelected) {
                                                        Modifier.border(3.dp, colors.accentPrimary, CircleShape)
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(34.dp)
                                            )
                                            if (!artist.artworkUri.isNullOrBlank()) {
                                                SpofyArtworkImage(
                                                    uri = artist.artworkUri,
                                                    contentDescription = artist.name,
                                                    sizeDp = 120.dp,
                                                    crossfade = false,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.accentPrimary)
                                                    .border(2.dp, colors.background, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Dipilih",
                                                    tint = colors.onAccent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isSelected) colors.accentPrimary else colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = isLoading,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        ) {
                            Surface(
                                color = colors.surface,
                                shape = CircleShape,
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.accentPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Mencari...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom floating white "Selesai" pill matching the reference screen
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            colors.background.copy(alpha = 0.85f),
                            colors.background
                        )
                    )
                )
                .padding(top = 20.dp, bottom = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = {
                    keyboard?.hide()
                    onSave(selectedMap.values.toList())
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) Color.White else colors.textPrimary,
                    contentColor = if (isDark) Color.Black else colors.background
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                contentPadding = PaddingValues(horizontal = 34.dp, vertical = 12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = 132.dp)
            ) {
                Text(
                    text = "Selesai",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
