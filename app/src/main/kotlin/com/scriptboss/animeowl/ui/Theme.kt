package com.scriptboss.animeowl.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
fun AnimeOwlTheme(accent: Color, amoled: Boolean, dark: Boolean, content: @Composable () -> Unit) {
    val onPrimary = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val scheme = if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF0F0F16)
        val card = if (amoled) Color(0xFF111116) else Color(0xFF181822)
        val card2 = if (amoled) Color(0xFF17171E) else Color(0xFF20202C)
        darkColorScheme(
            primary = accent,
            onPrimary = onPrimary,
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
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onPrimary,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF111118),
            secondary = accent,
            background = Color(0xFFF5F5FA),
            onBackground = Color(0xFF14141C),
            surface = Color(0xFFF5F5FA),
            onSurface = Color(0xFF14141C),
            surfaceVariant = Color.White,
            onSurfaceVariant = Color(0xFF5D5D70),
            surfaceContainerLowest = Color(0xFFF5F5FA),
            surfaceContainerLow = Color(0xFFF5F5FA),
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color(0xFFEAEAF2),
            surfaceContainerHighest = Color(0xFFEAEAF2),
            outline = Color(0xFFC4C4D2),
            outlineVariant = Color(0xFFE0E0EA),
            error = Color(0xFFD93B3B),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
