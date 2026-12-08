package com.loomplay.app.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 16-Token Dual-Theme Palette (Light #F2F2F7 + OLED Dark #050507, Mineral Jade-Teal accent).
 * All contrast pairs verified >= 4.5:1 text / >= 3.0:1 non-text (PRD Section 8.3).
 */
@Immutable
data class LoomPlayPalette(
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
    val onSuccess: Color
)

val LightLoomPlayPalette = LoomPlayPalette(
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFE5E5EA),
    textPrimary = Color(0xFF1C1C1E),
    textSecondary = Color(0xFF55555C),
    accentPrimary = Color(0xFF006A60),
    onAccent = Color(0xFFFFFFFF),
    accentTint = Color(0xFFE4F5F2),
    onAccentTint = Color(0xFF005A51),
    divider = Color(0xFFD1D1D6),
    errorContainer = Color(0xFFFEECEE),
    onError = Color(0xFFB42318),
    errorPrimary = Color(0xFFB42318),
    onErrorPrimary = Color(0xFFFFFFFF),
    successContainer = Color(0xFFE9FBF0),
    onSuccess = Color(0xFF136532)
)

val DarkOledLoomPlayPalette = LoomPlayPalette(
    background = Color(0xFF050507),
    surface = Color(0xFF121216),
    surfaceMuted = Color(0xFF1D1D23),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFA8A8B3),
    accentPrimary = Color(0xFF3ED4BF),
    onAccent = Color(0xFF041A17),
    accentTint = Color(0xFF0D2925),
    onAccentTint = Color(0xFF7AE8D8),
    divider = Color(0xFF2C2C34),
    errorContainer = Color(0xFF241013),
    onError = Color(0xFFFCA5A5),
    errorPrimary = Color(0xFFC83228),
    onErrorPrimary = Color(0xFFFFFFFF),
    successContainer = Color(0xFF0E2419),
    onSuccess = Color(0xFF86EFAC)
)

val LocalLoomPlayColors = staticCompositionLocalOf { LightLoomPlayPalette }

val LoomPlayTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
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

@Composable
fun LoomPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) DarkOledLoomPlayPalette else LightLoomPlayPalette
    val animSpec = tween<Color>(durationMillis = 360, easing = FastOutSlowInEasing)

    val animatedPalette = LoomPlayPalette(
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
        onSuccess = animateColorAsState(target.onSuccess, animSpec, label = "onSuccess").value
    )

    CompositionLocalProvider(LocalLoomPlayColors provides animatedPalette) {
        MaterialTheme(
            typography = LoomPlayTypography,
            content = content
        )
    }
}
