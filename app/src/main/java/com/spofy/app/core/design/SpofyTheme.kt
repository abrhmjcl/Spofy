package com.spofy.app.core.design

import android.app.Activity
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.spofy.app.R

/**
 * 16-Token Dual-Theme Palette (Light Cool Quartz #F4F4F8 + OLED Obsidian #050508,
 * Soundtrack Ruby accent #C21D32 / #FF6477) plus Apple Liquid Glass chrome extensions.
 * All text pairs verified >= 4.5:1 WCAG AA via contrast-check.py.
 */
@Immutable
data class SpofyPalette(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
    val onAccent: Color,
    val accentTint: Color,
    val onAccentTint: Color,
    val divider: Color,
    val errorContainer: Color,
    val onError: Color,
    val errorPrimary: Color,
    val onErrorPrimary: Color,
    val successContainer: Color,
    val onSuccess: Color,
    val glassContainerTint: Color,
    val glassContainerFallback: Color,
    val glassTopSheen: Color,
    val glassBottomTint: Color,
    val glassSpecularStart: Color,
    val glassSpecularEnd: Color,
    val glassTextScrim: Color
)

val LightSpofyPalette = SpofyPalette(
    background = Color(0xFFF4F4F8),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFE8E8EF),
    textPrimary = Color(0xFF18181D),
    textSecondary = Color(0xFF545460),
    accentPrimary = Color(0xFF0F7B34),
    onAccent = Color(0xFFFFFFFF),
    accentTint = Color(0xFF1ED760),
    onAccentTint = Color(0xFF000000),
    divider = Color(0xFFD4D4DF),
    errorContainer = Color(0xFFFEECEE),
    onError = Color(0xFFB42318),
    errorPrimary = Color(0xFFB42318),
    onErrorPrimary = Color(0xFFFFFFFF),
    successContainer = Color(0xFFE8FAEE),
    onSuccess = Color(0xFF0A5C27),
    glassContainerTint = Color(0xDEFFFFFF),
    glassContainerFallback = Color(0xF2F5F7FA),
    glassTopSheen = Color(0x48FFFFFF),
    glassBottomTint = Color(0xD4EDF1F5),
    glassSpecularStart = Color(0x16000000),
    glassSpecularEnd = Color(0x08000000),
    glassTextScrim = Color(0xAAFFFFFF)
)

val DarkOledSpofyPalette = SpofyPalette(
    background = Color(0xFF0A0A0A),
    surface = Color(0xFF141414),
    surfaceMuted = Color(0xFF242424),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFC8C8C8),
    accentPrimary = Color(0xFF1ED760),
    onAccent = Color(0xFF000000),
    accentTint = Color(0xFF1ED760),
    onAccentTint = Color(0xFF000000),
    divider = Color(0xFF262626),
    errorContainer = Color(0xFF4F1D24),
    onError = Color(0xFFFFD9DE),
    errorPrimary = Color(0xFFE94D5C),
    onErrorPrimary = Color(0xFFFFFFFF),
    successContainer = Color(0xFF163D25),
    onSuccess = Color(0xFFB8F5CC),
    glassContainerTint = Color(0xCC1C1F22),
    glassContainerFallback = Color(0xEC1B1E21),
    glassTopSheen = Color(0x14FFFFFF),
    glassBottomTint = Color(0xC8131618),
    glassSpecularStart = Color(0x14FFFFFF),
    glassSpecularEnd = Color(0x0AFFFFFF),
    glassTextScrim = Color(0xC40E1113)
)

object SpofyBrandAccents {
    val DrawerSurface = Color(0xFF171717)
    val NavBarBase = Color(0xFF060606)
    val LikedGradientColors = listOf(
        Color(0xFF450AF5),
        Color(0xFF8986E1),
        Color(0xFFC4EFD9)
    )
    val TileMagenta = Color(0xFFC0147B)
    val TileTeal = Color(0xFF016450)
    val TileIndigo = Color(0xFF283EA3)
    val TilePurple = Color(0xFF7B0AD9)
    val TileSlateBlue = Color(0xFF1E3264)
    val TileCharcoal = Color(0xFF242424)
}

val LocalSpofyColors = staticCompositionLocalOf { LightSpofyPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalIsPlaybackPlaying = compositionLocalOf { false }
val LocalIsOverlayCoveringMainContent = compositionLocalOf { false }

// Plus Jakarta Sans (SIL OFL geometric neo-grotesque) mirrors Spotify Mix / Circular Std
val SpofySansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.Black)
)

val SpofyTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.05).sp
    ),
    bodySmall = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.05).sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = SpofySansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

fun isReduceMotionEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1.0f
    ) == 0f
} catch (_: Throwable) {
    false
}

fun supportsNativeGlassBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun SpofyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }

    val target = if (darkTheme) DarkOledSpofyPalette else LightSpofyPalette

    val m3Scheme = remember(darkTheme) {
        if (darkTheme) {
            darkColorScheme(
                primary = target.accentPrimary,
                onPrimary = target.onAccent,
                primaryContainer = target.accentTint,
                onPrimaryContainer = target.onAccentTint,
                background = target.background,
                onBackground = target.textPrimary,
                surface = target.surface,
                onSurface = target.textPrimary,
                surfaceVariant = target.surfaceMuted,
                onSurfaceVariant = target.textSecondary,
                outlineVariant = target.divider,
                error = target.errorPrimary,
                onError = target.onErrorPrimary,
                errorContainer = target.errorContainer,
                onErrorContainer = target.onError
            )
        } else {
            lightColorScheme(
                primary = target.accentPrimary,
                onPrimary = target.onAccent,
                primaryContainer = target.accentTint,
                onPrimaryContainer = target.onAccentTint,
                background = target.background,
                onBackground = target.textPrimary,
                surface = target.surface,
                onSurface = target.textPrimary,
                surfaceVariant = target.surfaceMuted,
                onSurfaceVariant = target.textSecondary,
                outlineVariant = target.divider,
                error = target.errorPrimary,
                onError = target.onErrorPrimary,
                errorContainer = target.errorContainer,
                onErrorContainer = target.onError
            )
        }
    }

    if (!view.isInEditMode) {
        LaunchedEffect(view, darkTheme) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSpofyColors provides target,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = SpofyTypography,
            content = content
        )
    }
}
