package com.xtap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

// Brand colors from the launcher icon (blue -> teal, amber accent).
private val LightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF0A5FA8),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFD3E7FA),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF00213F),
    secondary = androidx.compose.ui.graphics.Color(0xFF0E8C84),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFC9F0EC),
    tertiary = androidx.compose.ui.graphics.Color(0xFFB86E00),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE3ECF4),
    background = androidx.compose.ui.graphics.Color(0xFFF7FAFD),
    surface = androidx.compose.ui.graphics.Color(0xFFF7FAFD),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFE3ECF4),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE9F0F7),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFEEF4FA),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF2F7FB)
)
private val DarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF8CC8FF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF00325A),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF0A4A80),
    secondary = androidx.compose.ui.graphics.Color(0xFF5FD8CC),
    tertiary = androidx.compose.ui.graphics.Color(0xFFFFB95C),
    background = androidx.compose.ui.graphics.Color(0xFF0F1418),
    surface = androidx.compose.ui.graphics.Color(0xFF0F1418),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF26313B),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF26313B),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF1F2931),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1A2229),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF151C22)
)

/**
 * App theme.
 *
 * NOTE: dynamic (Material You) color was removed on purpose - it allocates a
 * full color palette from the system wallpaper on every theme change and was
 * recomputed during composition. Static schemes keep first-frame work minimal
 * (cold-start requirement) and the look is consistent across devices.
 */
@Composable
fun XTapTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    // remember: palette objects are stable across recompositions.
    // Static schemes only (dynamic Material You removed - see KDoc): the
    // wallpaper palette allocation is skipped entirely on the start path.
    val colorScheme = remember(dark) { if (dark) DarkColors else LightColors }
    MaterialTheme(colorScheme = colorScheme, content = content)
}