package com.spofy.app.core.design

import android.app.Activity
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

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
    glassContainerTint = Color(0xC8FFFFFF),
    glassContainerFallback = Color(0xF0FAFBFD),
    glassTopSheen = Color(0xE8FFFFFF),
    glassBottomTint = Color(0xB8E6EFEA),
    glassSpecularStart = Color(0xE6FFFFFF),
    glassSpecularEnd = Color(0x661ED760),
    glassTextScrim = Color(0x99FFFFFF)
)

val DarkOledSpofyPalette = SpofyPalette(
    background = Color(0xFF121212),
    surface = Color(0xFF181818),
    surfaceMuted = Color(0xFF2A2A2A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB3B3B3),
    accentPrimary = Color(0xFF1ED760),
    onAccent = Color(0xFF000000),
    accentTint = Color(0xFF1ED760),
    onAccentTint = Color(0xFF000000),
    divider = Color(0xFF2E2E2E),
    errorContainer = Color(0xFF4F1D24),
    onError = Color(0xFFFFD9DE),
    errorPrimary = Color(0xFFE94D5C),
    onErrorPrimary = Color(0xFFFFFFFF),
    successContainer = Color(0xFF163D25),
    onSuccess = Color(0xFFB8F5CC),
    glassContainerTint = Color(0xCC1B1D20),
    glassContainerFallback = Color(0xEE1F2124),
    glassTopSheen = Color(0x30FFFFFF),
    glassBottomTint = Color(0xD8121416),
    glassSpecularStart = Color(0x78FFFFFF),
    glassSpecularEnd = Color(0x401ED760),
    glassTextScrim = Color(0xCC0D0D10)
)

object SpofyBrandAccents {
    val DrawerSurface = Color(0xFF1F1F1F)
    val NavBarBase = Color(0xFF080808)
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
    val TileCharcoal = Color(0xFF282828)
}

val LocalSpofyColors = staticCompositionLocalOf { LightSpofyPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }

val SpofyTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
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
    val animSpec = if (reduceMotion) {
        tween<Color>(durationMillis = 120)
    } else {
        tween<Color>(durationMillis = 360, easing = FastOutSlowInEasing)
    }

    val animatedPalette = SpofyPalette(
        background = animateColorAsState(target.background, animSpec, label = "bg").value,
        surface = animateColorAsState(target.surface, animSpec, label = "surface").value,
        surfaceMuted = animateColorAsState(target.surfaceMuted, animSpec, label = "surfaceMuted").value,
        textPrimary = animateColorAsState(target.textPrimary, animSpec, label = "textPrimary").value,
        textSecondary = animateColorAsState(target.textSecondary, animSpec, label = "textSecondary").value,
        accentPrimary = animateColorAsState(target.accentPrimary, animSpec, label = "accentPrimary").value,
        onAccent = animateColorAsState(target.onAccent, animSpec, label = "onAccent").value,
        accentTint = animateColorAsState(target.accentTint, animSpec, label = "accentTint").value,
        onAccentTint = animateColorAsState(target.onAccentTint, animSpec, label = "onAccentTint").value,
        divider = animateColorAsState(target.divider, animSpec, label = "divider").value,
        errorContainer = animateColorAsState(target.errorContainer, animSpec, label = "errorContainer").value,
        onError = animateColorAsState(target.onError, animSpec, label = "onError").value,
        errorPrimary = animateColorAsState(target.errorPrimary, animSpec, label = "errorPrimary").value,
        onErrorPrimary = animateColorAsState(target.onErrorPrimary, animSpec, label = "onErrorPrimary").value,
        successContainer = animateColorAsState(target.successContainer, animSpec, label = "successContainer").value,
        onSuccess = animateColorAsState(target.onSuccess, animSpec, label = "onSuccess").value,
        glassContainerTint = animateColorAsState(target.glassContainerTint, animSpec, label = "glassTint").value,
        glassContainerFallback = animateColorAsState(target.glassContainerFallback, animSpec, label = "glassFallback").value,
        glassTopSheen = animateColorAsState(target.glassTopSheen, animSpec, label = "glassTopSheen").value,
        glassBottomTint = animateColorAsState(target.glassBottomTint, animSpec, label = "glassBottomTint").value,
        glassSpecularStart = animateColorAsState(target.glassSpecularStart, animSpec, label = "glassSpecStart").value,
        glassSpecularEnd = animateColorAsState(target.glassSpecularEnd, animSpec, label = "glassSpecEnd").value,
        glassTextScrim = animateColorAsState(target.glassTextScrim, animSpec, label = "glassScrim").value
    )

    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = animatedPalette.accentPrimary,
            onPrimary = animatedPalette.onAccent,
            primaryContainer = animatedPalette.accentTint,
            onPrimaryContainer = animatedPalette.onAccentTint,
            background = animatedPalette.background,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.surface,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.surfaceMuted,
            onSurfaceVariant = animatedPalette.textSecondary,
            outlineVariant = animatedPalette.divider,
            error = animatedPalette.errorPrimary,
            onError = animatedPalette.onErrorPrimary,
            errorContainer = animatedPalette.errorContainer,
            onErrorContainer = animatedPalette.onError
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accentPrimary,
            onPrimary = animatedPalette.onAccent,
            primaryContainer = animatedPalette.accentTint,
            onPrimaryContainer = animatedPalette.onAccentTint,
            background = animatedPalette.background,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.surface,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.surfaceMuted,
            onSurfaceVariant = animatedPalette.textSecondary,
            outlineVariant = animatedPalette.divider,
            error = animatedPalette.errorPrimary,
            onError = animatedPalette.onErrorPrimary,
            errorContainer = animatedPalette.errorContainer,
            onErrorContainer = animatedPalette.onError
        )
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSpofyColors provides animatedPalette,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = SpofyTypography,
            content = content
        )
    }
}
