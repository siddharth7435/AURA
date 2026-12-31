package com.aura.music.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AuraBackground = Color(0xFF050508)
val AuraSurface = Color(0xFF111117)
val AuraSurfaceVariant = Color(0xFF1B1B24)
val AuraLavender = Color(0xFFC9B8FF)
val AuraLavenderDark = Color(0xFF17121F)
val AuraText = Color(0xFFF7F5FA)
val AuraMuted = Color(0xFFA7A3B2)

private val AuraDarkColorScheme = darkColorScheme(
    primary = AuraLavender,
    onPrimary = AuraLavenderDark,
    primaryContainer = Color(0xFF322A45),
    onPrimaryContainer = AuraLavender,
    secondary = Color(0xFFB9B2C5),
    onSecondary = Color(0xFF17121F),
    background = AuraBackground,
    onBackground = AuraText,
    surface = AuraSurface,
    onSurface = AuraText,
    surfaceVariant = AuraSurfaceVariant,
    onSurfaceVariant = AuraMuted,
    outline = Color(0xFF45404F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF381E1E),
)

private val AuraLightColorScheme = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DFFF),
    onPrimaryContainer = Color(0xFF21134D),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F4FB),
    onBackground = Color(0xFF1C1824),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1824),
    surfaceVariant = Color(0xFFEAE5F0),
    onSurfaceVariant = Color(0xFF625B71),
    outline = Color(0xFF8E8798),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

@Composable
fun AuraTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme,
        typography = Typography(),
        content = content,
    )
}
