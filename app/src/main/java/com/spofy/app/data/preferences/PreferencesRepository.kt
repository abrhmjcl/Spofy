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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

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
    val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
    val vocalReductionLevel: Int = 0, // 0..100 integer percent
    val profileName: String = "Spofy User",
    val profileBio: String = "",
    val profileAvatarAccent: Int = 0
)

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
        val CROSSFADE_CURVE = stringPreferencesKey("crossfade_curve")
        val VOCAL_REDUCTION_PCT = intPreferencesKey("vocal_reduction_pct")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
        val PROFILE_AVATAR_ACCENT = intPreferencesKey("profile_avatar_accent")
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
            crossfadeCurve = curve,
            vocalReductionLevel = (prefs[Keys.VOCAL_REDUCTION_PCT] ?: 0).coerceIn(0, 100),
            profileName = prefs[Keys.PROFILE_NAME]?.trim()?.takeIf { it.isNotBlank() }?.take(80) ?: "Spofy User",
            profileBio = prefs[Keys.PROFILE_BIO]?.trim()?.take(240).orEmpty(),
            profileAvatarAccent = (prefs[Keys.PROFILE_AVATAR_ACCENT] ?: 0).coerceIn(0, 5)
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

    suspend fun setAutomix(enabled: Boolean, blendSec: Int) {
        context.spofyDataStore.edit {
            it[Keys.AUTOMIX_ENABLED] = enabled
            it[Keys.AUTOMIX_BLEND_SEC] = blendSec.coerceIn(4, 24)
        }
    }

    suspend fun setCrossfadeCurve(curve: CrossfadeCurve) {
        context.spofyDataStore.edit { it[Keys.CROSSFADE_CURVE] = curve.name }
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
}
