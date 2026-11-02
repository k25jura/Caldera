package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamicColorScheme
import io.github.expressivevulcan.data.AccentColor

/** The colour each accent is generated from, and what its swatch shows. */
val AccentColor.seed: Color
    get() = when (this) {
        AccentColor.VulcanBlue -> VulcanBlue
        AccentColor.Violet -> Color(0xFF6E3DD9)
        AccentColor.Red -> Color(0xFFD32F2F)
        AccentColor.Orange -> Color(0xFFE65100)
        AccentColor.Gold -> Color(0xFFB88700)
        AccentColor.Green -> Color(0xFF2E7D32)
        AccentColor.Teal -> Color(0xFF00796B)
        AccentColor.Pink -> Color(0xFFD81B60)
    }

/**
 * VULCAN blue is the hand-tuned fallback. The rest are generated from a seed, with the fallback's amber
 * tertiary kept so test dots can't be mistaken for the change dots.
 */
fun accentScheme(accent: AccentColor, dark: Boolean): ColorScheme {
    val fallback = if (dark) DarkFallback else LightFallback
    if (accent == AccentColor.VulcanBlue) return fallback
    return dynamicColorScheme(seedColor = accent.seed, isDark = dark, isAmoled = false).copy(
        tertiary = fallback.tertiary,
        onTertiary = fallback.onTertiary,
        tertiaryContainer = fallback.tertiaryContainer,
        onTertiaryContainer = fallback.onTertiaryContainer,
    )
}
