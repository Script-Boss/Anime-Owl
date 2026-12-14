package com.scriptboss.animeowl.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val accents = listOf(
    Color(0xFF8B5CF6), // violet
    Color(0xFFEC4899), // pink
    Color(0xFF3B82F6), // blue
    Color(0xFF06B6D4), // cyan
    Color(0xFF22C55E), // green
    Color(0xFFF59E0B), // amber
    Color(0xFFEF4444), // red
    Color(0xFFEAB308), // yellow
)

@Composable
fun AnimeOwlTheme(accent: Color, amoled: Boolean, content: @Composable () -> Unit) {
    val bg = if (amoled) Color.Black else Color(0xFF0F0F16)
    val card = if (amoled) Color(0xFF111116) else Color(0xFF181822)
    val card2 = if (amoled) Color(0xFF17171E) else Color(0xFF20202C)
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.45f) Color.Black else Color.White,
        primaryContainer = accent.copy(alpha = 0.22f),
        onPrimaryContainer = Color.White,
        secondary = accent,
        background = bg,
        onBackground = Color(0xFFECECF3),
        surface = bg,
        onSurface = Color(0xFFECECF3),
        surfaceVariant = card,
        onSurfaceVariant = Color(0xFFA6A6BA),
        surfaceContainerLowest = bg,
        surfaceContainerLow = bg,
        surfaceContainer = card,
        surfaceContainerHigh = card2,
        surfaceContainerHighest = card2,
        outline = Color(0xFF3A3A4C),
        outlineVariant = Color(0xFF262633),
        error = Color(0xFFFF6B6B),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
