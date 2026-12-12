package com.xtap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private val LightColors = lightColorScheme()
private val DarkColors = darkColorScheme()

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