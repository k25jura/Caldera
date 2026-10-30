package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colours with no Material role. Everything else comes from the colour scheme. */
@Immutable
data class AppTokens(
    val lowGradeContainer: Color,
    val onLowGrade: Color,
    val ambientGlow: Color,
    val pageBackground: Color,
)

fun appTokens(scheme: ColorScheme, darkTheme: Boolean) = AppTokens(
    lowGradeContainer = scheme.errorContainer,
    onLowGrade = scheme.onErrorContainer,
    ambientGlow = scheme.primary.copy(alpha = if (darkTheme) GLOW_ALPHA_DARK else GLOW_ALPHA_LIGHT),
    pageBackground = scheme.surface,
)

private const val GLOW_ALPHA_DARK = 0.22f
private const val GLOW_ALPHA_LIGHT = 0.16f

val LocalAppTokens = staticCompositionLocalOf<AppTokens> { error("No AppTokens: wrap in ExpressiveVulcanTheme") }
