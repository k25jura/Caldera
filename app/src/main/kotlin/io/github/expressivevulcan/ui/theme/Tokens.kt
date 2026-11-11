package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colours with no Material role. Everything else comes from the colour scheme. */
@Immutable
data class AppTokens(
    val ambientGlow: Color,
    val pageBackground: Color,
    val attendancePresent: Color,
    val attendanceExcused: Color,
    val attendanceLate: Color,
    val attendanceExcusedLate: Color,
    val changeContainer: Color,
    val onChangeContainer: Color,
    val testQuiz: Color,
    val testTest: Color,
    val testClassWork: Color,
    val unreadDot: Color,
    /** A grade drawn on an [unreadDot] circle. */
    val onUnreadDot: Color,
)

fun appTokens(scheme: ColorScheme, darkTheme: Boolean) = AppTokens(
    ambientGlow = scheme.primary.copy(alpha = if (darkTheme) GLOW_ALPHA_DARK else GLOW_ALPHA_LIGHT),
    pageBackground = scheme.surface,
    attendancePresent = if (darkTheme) Color(0xFF7AD69A) else Color(0xFF1B7A3D),
    attendanceExcused = if (darkTheme) Color(0xFF7FB6FF) else Color(0xFF1565C0),
    attendanceLate = if (darkTheme) Color(0xFFFFB866) else Color(0xFF9A6700),
    attendanceExcusedLate = if (darkTheme) Color(0xFFD0A6FF) else Color(0xFF7B3FA8),
    changeContainer = if (darkTheme) Color(0xFF4D3A10) else Color(0xFFFFE2A8),
    onChangeContainer = if (darkTheme) Color(0xFFFFCF7A) else Color(0xFF5C4300),
    testQuiz = if (darkTheme) Color(0xFF8EC5FF) else Color(0xFF1565C0),
    testTest = if (darkTheme) Color(0xFFFF8A80) else Color(0xFFC62828),
    testClassWork = if (darkTheme) Color(0xFFD0A6FF) else Color(0xFF7B3FA8),
    unreadDot = Color(0xFFFF5449),
    onUnreadDot = Color(0xFFFFFFFF),
)

private const val GLOW_ALPHA_DARK = 0.22f
private const val GLOW_ALPHA_LIGHT = 0.16f

val LocalAppTokens = staticCompositionLocalOf<AppTokens> { error("No AppTokens: wrap in ExpressiveVulcanTheme") }
