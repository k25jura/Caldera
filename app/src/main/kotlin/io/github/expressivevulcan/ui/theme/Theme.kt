package io.github.expressivevulcan.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightFallback = lightColorScheme(
    primary = Color(0xFF4A2F8A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF1F0B4F),
    secondary = Color(0xFF9A3412),
    tertiary = Color(0xFF7A4B00),
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF2A1466),
    primaryContainer = Color(0xFF4A2F8A),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFFFB59A),
    tertiary = Color(0xFFFFB866),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveVulcanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    wallpaperColors: Boolean = true,
    languageTag: String = "en",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkFallback
        else -> LightFallback
    }
    val typography = remember(languageTag) { appTypography(appFontFamily(appFontFor(languageTag))) }
    val tokens = remember(colorScheme, darkTheme) { appTokens(colorScheme, darkTheme) }

    CompositionLocalProvider(LocalAppTokens provides tokens) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            content = content,
        )
    }
}
