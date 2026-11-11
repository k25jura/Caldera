package io.github.expressivevulcan.ui.theme

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import io.github.expressivevulcan.data.AccentColor
import io.github.expressivevulcan.data.ThemeMode

// Dzienniczek VULCAN's blue, which is also the dark scheme's primaryContainer.
internal val VulcanBlue = Color(0xFF0026CA)
private val VulcanBlueLight = Color(0xFFB9C3FF)

// Every surface is set, because Material's defaults are tinted purple. Tertiary stays amber so test
// dots can't be mistaken for the blue change dots.
internal val LightFallback = lightColorScheme(
    primary = VulcanBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDEE1FF),
    onPrimaryContainer = Color(0xFF000F5C),
    inversePrimary = VulcanBlueLight,
    secondary = Color(0xFF595E72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDEE1F9),
    onSecondaryContainer = Color(0xFF161B2C),
    tertiary = Color(0xFF7A4B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB8),
    onTertiaryContainer = Color(0xFF2A1700),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE2E1EF),
    onSurfaceVariant = Color(0xFF454652),
    surfaceBright = Color(0xFFFBF8FF),
    surfaceDim = Color(0xFFDBD9E0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFEDF4),
    surfaceContainerHigh = Color(0xFFE9E7EF),
    surfaceContainerHighest = Color(0xFFE3E1E9),
    inverseSurface = Color(0xFF303036),
    inverseOnSurface = Color(0xFFF2EFF7),
    outline = Color(0xFF767684),
    outlineVariant = Color(0xFFC5C5D4),
)

internal val DarkFallback = darkColorScheme(
    primary = VulcanBlueLight,
    onPrimary = Color(0xFF001F8F),
    primaryContainer = VulcanBlue,
    onPrimaryContainer = Color(0xFFDEE1FF),
    inversePrimary = VulcanBlue,
    secondary = Color(0xFFC2C5DD),
    onSecondary = Color(0xFF2B3042),
    secondaryContainer = Color(0xFF424659),
    onSecondaryContainer = Color(0xFFDEE1F9),
    tertiary = Color(0xFFFFB866),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF693C00),
    onTertiaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE3E1E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E1E9),
    surfaceVariant = Color(0xFF454652),
    onSurfaceVariant = Color(0xFFC5C5D4),
    surfaceBright = Color(0xFF38393F),
    surfaceDim = Color(0xFF121318),
    surfaceContainerLowest = Color(0xFF0D0E13),
    surfaceContainerLow = Color(0xFF1B1B21),
    surfaceContainer = Color(0xFF1F1F25),
    surfaceContainerHigh = Color(0xFF292A2F),
    surfaceContainerHighest = Color(0xFF34343A),
    inverseSurface = Color(0xFFE3E1E9),
    inverseOnSurface = Color(0xFF303036),
    outline = Color(0xFF8F8F9E),
    outlineVariant = Color(0xFF454652),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveVulcanTheme(
    themeMode: ThemeMode,
    wallpaperColors: Boolean,
    languageTag: String,
    accent: AccentColor = AccentColor.VulcanBlue,
    systemBarsKey: Any? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity

    // The chosen theme can differ from the system's, and the bar icons have to follow the app's.
    DisposableEffect(activity, darkTheme, systemBarsKey) {
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(Color.Transparent.toArgb())
        } else {
            SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
        }
        activity?.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        onDispose { }
    }

    val colorScheme = when {
        wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> accentScheme(accent, darkTheme)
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
