package com.spofy.app.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spofy.app.data.db.CrossfadeCurve
import com.spofy.app.data.remote.AlbumSummary
import com.spofy.app.ui.LibraryCollectionLogic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

@Immutable
data class FollowedArtist(
    val name: String,
    val browseId: String = "",
    val artworkUri: String? = null
)

@Immutable
data class SavedAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val artworkUri: String? = null,
    val trackCount: Long = 0L,
    val category: String = "ALBUM",
    val year: Int = 0,
    val savedAtMs: Long = 0L
)

private val Context.spofyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spofy_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

@Immutable
data class UserPreferences(
    val darkTheme: Boolean = true,
    val chartRegion: String = "ID",
    val eqBandsTenthsDb: List<Int> = listOf(0, 0, 0, 0, 0),
    val loudnessNormEnabled: Boolean = true,
    val dspBypass: Boolean = false,
    val cacheQuotaBytes: Long = 2L * 1024L * 1024L * 1024L, // 2 GB
    val automixEnabled: Boolean = false,
    val automixBlendSec: Int = 12,
    val playlistAutoplayEnabled: Boolean = true,
    val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
    val vocalReductionLevel: Int = 0, // 0..100 integer percent
    val profileName: String = "Spofy User",
    val profileBio: String = "",
    val profileAvatarAccent: Int = 0,
    val profileAvatarPath: String? = null,
    val followedArtists: List<FollowedArtist> = emptyList(),
    val savedAlbums: List<SavedAlbum> = emptyList(),
    val offlineTrackOrder: List<String> = emptyList(),
    val lastPlayedTrackId: String? = null,
    val lastPlayedPositionMs: Long = 0L,
    val lastPlayedPlaylistId: String? = null,
    val lastPlayedAutomixPlaylistId: String? = null,
    val navbarStyle: Int = NAVBAR_STYLE_CLASSIC
) {
    companion object {
        const val NAVBAR_STYLE_CLASSIC = 0
        const val NAVBAR_STYLE_COMPACT_DOCK = 1
    }
}

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val CHART_REGION = stringPreferencesKey("chart_region")
        val EQ_BAND_0 = intPreferencesKey("eq_band_0")
        val EQ_BAND_1 = intPreferencesKey("eq_band_1")
        val EQ_BAND_2 = intPreferencesKey("eq_band_2")
        val EQ_BAND_3 = intPreferencesKey("eq_band_3")
        val EQ_BAND_4 = intPreferencesKey("eq_band_4")
        val LOUDNESS_NORM = booleanPreferencesKey("loudness_norm")
        val DSP_BYPASS = booleanPreferencesKey("dsp_bypass")
        val CACHE_QUOTA_BYTES = longPreferencesKey("cache_quota_bytes")
        val AUTOMIX_ENABLED = booleanPreferencesKey("automix_enabled")
        val AUTOMIX_BLEND_SEC = intPreferencesKey("automix_blend_sec")
        val PLAYLIST_AUTOPLAY_ENABLED = booleanPreferencesKey("playlist_autoplay_enabled")
        val CROSSFADE_CURVE = stringPreferencesKey("crossfade_curve")
        val VOCAL_REDUCTION_PCT = intPreferencesKey("vocal_reduction_pct")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
        val PROFILE_AVATAR_ACCENT = intPreferencesKey("profile_avatar_accent")
        val PROFILE_AVATAR_PATH = stringPreferencesKey("profile_avatar_path")
        val FOLLOWED_ARTISTS = stringPreferencesKey("followed_artists_json")
        val SAVED_ALBUMS = stringPreferencesKey("saved_albums_json")
        val OFFLINE_TRACK_ORDER = stringPreferencesKey("offline_track_order_json")
        val LAST_PLAYED_TRACK_ID = stringPreferencesKey("last_played_track_id")
        val LAST_PLAYED_POSITION_MS = longPreferencesKey("last_played_position_ms")
        val LAST_PLAYED_PLAYLIST_ID = stringPreferencesKey("last_played_playlist_id")
        val LAST_PLAYED_AUTOMIX_PLAYLIST_ID = stringPreferencesKey("last_played_automix_playlist_id")
        val NAVBAR_STYLE = intPreferencesKey("navbar_style")
    }

    val preferences: Flow<UserPreferences> = context.spofyDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
        val curveName = prefs[Keys.CROSSFADE_CURVE] ?: CrossfadeCurve.EQUAL_POWER.name
        val curve = CrossfadeCurve.entries.firstOrNull { it.name == curveName }
            ?: CrossfadeCurve.EQUAL_POWER
        val allowedRegions = setOf("ID", "US", "GLOBAL")
        val allowedQuotas = setOf(
            512L * 1024L * 1024L,
            1024L * 1024L * 1024L,
            2L * 1024L * 1024L * 1024L,
            5L * 1024L * 1024L * 1024L,
            10L * 1024L * 1024L * 1024L
        )
        UserPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            chartRegion = prefs[Keys.CHART_REGION]?.takeIf { it in allowedRegions } ?: "ID",
            eqBandsTenthsDb = listOf(
                (prefs[Keys.EQ_BAND_0] ?: 0).coerceIn(-120, 120),
                (prefs[Keys.EQ_BAND_1] ?: 0).coerceIn(-120, 120),
                (prefs[Keys.EQ_BAND_2] ?: 0).coerceIn(-120, 120),
                (prefs[Keys.EQ_BAND_3] ?: 0).coerceIn(-120, 120),
                (prefs[Keys.EQ_BAND_4] ?: 0).coerceIn(-120, 120)
            ),
            loudnessNormEnabled = prefs[Keys.LOUDNESS_NORM] ?: true,
            dspBypass = prefs[Keys.DSP_BYPASS] ?: false,
            cacheQuotaBytes = prefs[Keys.CACHE_QUOTA_BYTES]?.takeIf { it in allowedQuotas } ?: (2L * 1024L * 1024L * 1024L),
            automixEnabled = prefs[Keys.AUTOMIX_ENABLED] ?: false,
            automixBlendSec = (prefs[Keys.AUTOMIX_BLEND_SEC] ?: 12).coerceIn(4, 24),
            playlistAutoplayEnabled = prefs[Keys.PLAYLIST_AUTOPLAY_ENABLED] ?: true,
            crossfadeCurve = curve,
            vocalReductionLevel = (prefs[Keys.VOCAL_REDUCTION_PCT] ?: 0).coerceIn(0, 100),
            profileName = prefs[Keys.PROFILE_NAME]?.trim()?.takeIf { it.isNotBlank() }?.take(80) ?: "Spofy User",
            profileBio = prefs[Keys.PROFILE_BIO]?.trim()?.take(240).orEmpty(),
            profileAvatarAccent = (prefs[Keys.PROFILE_AVATAR_ACCENT] ?: 0).coerceIn(0, 5),
            profileAvatarPath = prefs[Keys.PROFILE_AVATAR_PATH]?.trim()?.takeIf { it.isNotBlank() },
            followedArtists = decodeFollowedArtists(prefs[Keys.FOLLOWED_ARTISTS]),
            savedAlbums = decodeSavedAlbums(prefs[Keys.SAVED_ALBUMS]),
            offlineTrackOrder = decodeStringList(prefs[Keys.OFFLINE_TRACK_ORDER]),
            lastPlayedTrackId = prefs[Keys.LAST_PLAYED_TRACK_ID]?.trim()?.takeIf { it.isNotBlank() },
            lastPlayedPositionMs = (prefs[Keys.LAST_PLAYED_POSITION_MS] ?: 0L).coerceAtLeast(0L),
            lastPlayedPlaylistId = prefs[Keys.LAST_PLAYED_PLAYLIST_ID]?.trim()?.takeIf { it.isNotBlank() },
            lastPlayedAutomixPlaylistId = prefs[Keys.LAST_PLAYED_AUTOMIX_PLAYLIST_ID]?.trim()?.takeIf { it.isNotBlank() },
            navbarStyle = (prefs[Keys.NAVBAR_STYLE] ?: UserPreferences.NAVBAR_STYLE_CLASSIC)
                .takeIf { it == UserPreferences.NAVBAR_STYLE_CLASSIC || it == UserPreferences.NAVBAR_STYLE_COMPACT_DOCK }
                ?: UserPreferences.NAVBAR_STYLE_CLASSIC
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.spofyDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setChartRegion(region: String) {
        val safe = if (region in listOf("ID", "US", "GLOBAL")) region else "ID"
        context.spofyDataStore.edit { it[Keys.CHART_REGION] = safe }
    }

    suspend fun setEqBandTenthsDb(index: Int, tenthsDb: Int) {
        val clamped = tenthsDb.coerceIn(-120, 120)
        val key = when (index) {
            0 -> Keys.EQ_BAND_0
            1 -> Keys.EQ_BAND_1
            2 -> Keys.EQ_BAND_2
            3 -> Keys.EQ_BAND_3
            4 -> Keys.EQ_BAND_4
            else -> return
        }
        context.spofyDataStore.edit { it[key] = clamped }
    }

    suspend fun setEqBands(bandsTenthsDb: List<Int>) {
        if (bandsTenthsDb.size < 5) return
        context.spofyDataStore.edit { prefs ->
            prefs[Keys.EQ_BAND_0] = bandsTenthsDb[0].coerceIn(-120, 120)
            prefs[Keys.EQ_BAND_1] = bandsTenthsDb[1].coerceIn(-120, 120)
            prefs[Keys.EQ_BAND_2] = bandsTenthsDb[2].coerceIn(-120, 120)
            prefs[Keys.EQ_BAND_3] = bandsTenthsDb[3].coerceIn(-120, 120)
            prefs[Keys.EQ_BAND_4] = bandsTenthsDb[4].coerceIn(-120, 120)
        }
    }

    suspend fun resetEqBands() {
        context.spofyDataStore.edit { prefs ->
            prefs[Keys.EQ_BAND_0] = 0
            prefs[Keys.EQ_BAND_1] = 0
            prefs[Keys.EQ_BAND_2] = 0
            prefs[Keys.EQ_BAND_3] = 0
            prefs[Keys.EQ_BAND_4] = 0
        }
    }

    suspend fun setLoudnessNorm(enabled: Boolean) {
        context.spofyDataStore.edit { it[Keys.LOUDNESS_NORM] = enabled }
    }

    suspend fun setDspBypass(enabled: Boolean) {
        context.spofyDataStore.edit { it[Keys.DSP_BYPASS] = enabled }
    }

    suspend fun setCacheQuotaBytes(bytes: Long) {
        val allowed = listOf(
            512L * 1024L * 1024L,
            1024L * 1024L * 1024L,
            2L * 1024L * 1024L * 1024L,
            5L * 1024L * 1024L * 1024L,
            10L * 1024L * 1024L * 1024L
        )
        val safe = if (bytes in allowed) bytes else 2L * 1024L * 1024L * 1024L
        context.spofyDataStore.edit { it[Keys.CACHE_QUOTA_BYTES] = safe }
    }

    suspend fun setPlaylistAutoplay(enabled: Boolean) {
        context.spofyDataStore.edit {
            it[Keys.PLAYLIST_AUTOPLAY_ENABLED] = enabled
        }
    }

    suspend fun setVocalReductionPercent(percent: Int) {
        context.spofyDataStore.edit { it[Keys.VOCAL_REDUCTION_PCT] = percent.coerceIn(0, 100) }
    }

    suspend fun setProfile(name: String, bio: String, accentIndex: Int) {
        context.spofyDataStore.edit {
            it[Keys.PROFILE_NAME] = name.trim().ifBlank { "Spofy User" }.take(32)
            it[Keys.PROFILE_BIO] = bio.trim().take(80)
            it[Keys.PROFILE_AVATAR_ACCENT] = accentIndex.coerceIn(0, 5)
        }
    }

    suspend fun setProfileAvatarPath(absolutePath: String?) {
        context.spofyDataStore.edit {
            if (absolutePath.isNullOrBlank()) {
                it.remove(Keys.PROFILE_AVATAR_PATH)
            } else {
                it[Keys.PROFILE_AVATAR_PATH] = absolutePath
            }
        }
    }

    suspend fun setFollowedArtists(artists: List<FollowedArtist>) {
        val clean = artists
            .mapNotNull { artist ->
                val name = artist.name.trim()
                if (name.isBlank()) null else artist.copy(
                    name = name.take(100),
                    browseId = artist.browseId.trim().take(120),
                    artworkUri = artist.artworkUri?.trim()?.takeIf { it.isNotBlank() && it.length <= 1024 }
                )
            }
            .distinctBy { it.name.lowercase(java.util.Locale.ROOT) }
            .take(100)
        val arr = JSONArray()
        clean.forEach { artist ->
            arr.put(
                JSONObject().apply {
                    put("name", artist.name)
                    if (artist.browseId.isNotBlank()) put("browseId", artist.browseId)
                    if (!artist.artworkUri.isNullOrBlank()) put("artworkUri", artist.artworkUri)
                }
            )
        }
        context.spofyDataStore.edit { it[Keys.FOLLOWED_ARTISTS] = arr.toString() }
    }

    suspend fun toggleSavedAlbum(
        album: AlbumSummary,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        var added = false
        context.spofyDataStore.edit { prefs ->
            val current = decodeSavedAlbums(prefs[Keys.SAVED_ALBUMS])
            val (updated, wasAdded) = LibraryCollectionLogic.toggleSavedAlbum(current, album, nowMs)
            added = wasAdded
            prefs[Keys.SAVED_ALBUMS] = encodeSavedAlbums(updated)
        }
        return added
    }

    suspend fun removeSavedAlbum(album: SavedAlbum) {
        context.spofyDataStore.edit { prefs ->
            val current = decodeSavedAlbums(prefs[Keys.SAVED_ALBUMS])
            val updated = LibraryCollectionLogic.removeSavedAlbum(current, album)
            prefs[Keys.SAVED_ALBUMS] = encodeSavedAlbums(updated)
        }
    }

    private fun encodeSavedAlbums(albums: List<SavedAlbum>): String {
        val clean = LibraryCollectionLogic.normalizeSavedAlbums(albums, maxCount = 200)
        val arr = JSONArray()
        clean.forEach { album ->
            arr.put(
                JSONObject().apply {
                    put("id", album.id)
                    put("title", album.title)
                    put("artist", album.artist)
                    put("url", album.url)
                    if (!album.artworkUri.isNullOrBlank()) put("artworkUri", album.artworkUri)
                    put("trackCount", album.trackCount)
                    put("category", album.category)
                    put("year", album.year)
                    put("savedAtMs", album.savedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeSavedAlbums(raw: String?): List<SavedAlbum> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = ArrayList<SavedAlbum>(minOf(arr.length(), 200))
            for (i in 0 until minOf(arr.length(), 200)) {
                val obj = arr.optJSONObject(i) ?: continue
                parsed.add(
                    SavedAlbum(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        artist = obj.optString("artist", ""),
                        url = obj.optString("url", ""),
                        artworkUri = obj.optString("artworkUri", "").takeIf { it.isNotBlank() },
                        trackCount = obj.optLong("trackCount", 0L),
                        category = obj.optString("category", "ALBUM"),
                        year = obj.optInt("year", 0),
                        savedAtMs = obj.optLong("savedAtMs", 0L)
                    )
                )
            }
            LibraryCollectionLogic.normalizeSavedAlbums(parsed, maxCount = 200)
        }.getOrDefault(emptyList())
    }

    private fun decodeFollowedArtists(raw: String?): List<FollowedArtist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FollowedArtist>(minOf(arr.length(), 100))
            val seen = HashSet<String>()
            for (i in 0 until minOf(arr.length(), 100)) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) continue
                val key = name.lowercase(java.util.Locale.ROOT)
                if (!seen.add(key)) continue
                out.add(
                    FollowedArtist(
                        name = name.take(100),
                        browseId = obj.optString("browseId", "").trim().take(120),
                        artworkUri = obj.optString("artworkUri", "").trim().takeIf { it.isNotBlank() && it.length <= 1024 }
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun setOfflineTrackOrder(trackIds: List<String>) {
        val clean = trackIds
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length <= 200 }
            .distinct()
            .take(500)
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        context.spofyDataStore.edit { it[Keys.OFFLINE_TRACK_ORDER] = arr.toString() }
    }

    suspend fun saveLastPlayedState(
        trackId: String,
        positionMs: Long,
        playlistId: String? = null,
        automixPlaylistId: String? = null
    ) {
        val cleanId = trackId.trim().take(128)
        if (cleanId.isBlank()) return
        val safePos = positionMs.coerceAtLeast(0L)
        val cleanPlId = playlistId?.trim()?.takeIf { it.isNotBlank() }?.take(128)
        val cleanMixId = automixPlaylistId?.trim()?.takeIf { it.isNotBlank() }?.take(128)
        context.spofyDataStore.edit {
            it[Keys.LAST_PLAYED_TRACK_ID] = cleanId
            it[Keys.LAST_PLAYED_POSITION_MS] = safePos
            if (cleanPlId != null) {
                it[Keys.LAST_PLAYED_PLAYLIST_ID] = cleanPlId
            } else {
                it.remove(Keys.LAST_PLAYED_PLAYLIST_ID)
            }
            if (cleanMixId != null) {
                it[Keys.LAST_PLAYED_AUTOMIX_PLAYLIST_ID] = cleanMixId
            } else {
                it.remove(Keys.LAST_PLAYED_AUTOMIX_PLAYLIST_ID)
            }
        }
    }

    suspend fun setNavbarStyle(style: Int) {
        val safe = if (style == UserPreferences.NAVBAR_STYLE_COMPACT_DOCK) {
            UserPreferences.NAVBAR_STYLE_COMPACT_DOCK
        } else {
            UserPreferences.NAVBAR_STYLE_CLASSIC
        }
        context.spofyDataStore.edit { it[Keys.NAVBAR_STYLE] = safe }
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<String>(minOf(arr.length(), 500))
            val seen = HashSet<String>()
            for (i in 0 until minOf(arr.length(), 500)) {
                val id = arr.optString(i, "").trim()
                if (id.isNotBlank() && seen.add(id)) out.add(id)
            }
            out
        }.getOrDefault(emptyList())
    }
}
