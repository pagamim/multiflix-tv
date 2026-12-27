package com.application.multiflix.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object MultiFlixColors {
    val Background = Color(0xFF07090F)
    val BackgroundElevated = Color(0xFF0C1019)
    val Surface = Color(0xFF131924)
    val SurfaceHigh = Color(0xFF1B2332)
    val SurfaceHigher = Color(0xFF263247)
    val Outline = Color(0xFF2E3B51)
    val Accent = Color(0xFFFF4D5E)
    val AccentDeep = Color(0xFFD92D43)
    val AccentWarm = Color(0xFFFFB35C)
    val TextPrimary = Color(0xFFF5F7FB)
    val TextSecondary = Color(0xFFA8B1C2)
    val TextMuted = Color(0xFF7C879B)
    val Success = Color(0xFF4ADE80)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFFF6B7A)
    val Scrim = Color(0xCC05070C)
    val Ink = Color(0xFF150608)
}

val CardCorner = RoundedCornerShape(14.dp)
val PillCorner = RoundedCornerShape(999.dp)

@Composable
fun MultiFlixTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = MultiFlixColors.Accent,
        onPrimary = Color.White,
        secondary = MultiFlixColors.AccentWarm,
        onSecondary = Color.Black,
        background = MultiFlixColors.Background,
        onBackground = MultiFlixColors.TextPrimary,
        surface = MultiFlixColors.Surface,
        onSurface = MultiFlixColors.TextPrimary,
        surfaceVariant = MultiFlixColors.SurfaceHigh,
        onSurfaceVariant = MultiFlixColors.TextSecondary,
        border = MultiFlixColors.Outline,
        borderVariant = MultiFlixColors.SurfaceHigher,
        error = MultiFlixColors.Error,
        onError = MultiFlixColors.Ink
    )
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
