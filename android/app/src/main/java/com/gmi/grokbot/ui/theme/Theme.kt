package com.gmi.grokbot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF070A17)
val SurfaceDark = Color(0xFF121629)
val SurfaceElevated = Color(0xFF202440)
val BorderSubtle = Color(0xFF2B3150)
val TextPrimary = Color(0xFFF3F4F6)
val TextSecondary = Color(0xFF9CA3AF)
val AccentSearch = Color(0xFF6DF0D2)
val AccentThink = Color(0xFFB6A2FF)
val AccentSandbox = Color(0xFF3FB950)
val AccentImagine = Color(0xFFF97316)
val DangerRed = Color(0xFFF85149)

private val GrokDarkScheme = darkColorScheme(
    primary = Color(0xFFE5E7EB),
    onPrimary = Color(0xFF070A17),
    secondary = AccentSearch,
    onSecondary = Color(0xFF070A17),
    tertiary = AccentThink,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = DangerRed,
)

@Composable
fun GrokBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GrokDarkScheme,
        content = content,
    )
}
