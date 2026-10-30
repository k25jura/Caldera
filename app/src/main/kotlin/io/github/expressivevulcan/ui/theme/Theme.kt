package io.github.expressivevulcan.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightFallback = lightColorScheme(
    primary = Color(0xFF4A2F8A),
    secondary = Color(0xFF9A3412),
    tertiary = Color(0xFF7A4B00),
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    secondary = Color(0xFFFFB59A),
    tertiary = Color(0xFFFFB866),
)

/** The plain starting point. Milestone 3 replaces this with the Expressive theme from the brief. */
@Composable
fun ExpressiveVulcanTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkFallback
        else -> LightFallback
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
