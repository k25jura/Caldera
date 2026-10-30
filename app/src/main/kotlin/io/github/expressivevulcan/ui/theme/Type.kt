package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private const val TABULAR_FIGURES = "tnum"

/** Material's scale in the app font, with heavy tabular figures where grades and averages sit. */
fun appTypography(family: FontFamily): Typography {
    val base = Typography()

    fun TextStyle.inFamily(weight: FontWeight? = null) = copy(fontFamily = family, fontWeight = weight ?: fontWeight)

    fun TextStyle.numeric() = copy(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = TABULAR_FIGURES)

    return Typography(
        displayLarge = base.displayLarge.numeric(),
        displayMedium = base.displayMedium.numeric(),
        displaySmall = base.displaySmall.numeric(),
        headlineLarge = base.headlineLarge.numeric(),
        headlineMedium = base.headlineMedium.inFamily(FontWeight.Bold),
        headlineSmall = base.headlineSmall.inFamily(FontWeight.Bold),
        titleLarge = base.titleLarge.inFamily(FontWeight.SemiBold),
        titleMedium = base.titleMedium.inFamily(FontWeight.SemiBold),
        titleSmall = base.titleSmall.inFamily(FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.inFamily(),
        bodyMedium = base.bodyMedium.inFamily(),
        bodySmall = base.bodySmall.inFamily(),
        labelLarge = base.labelLarge.inFamily(FontWeight.SemiBold),
        labelMedium = base.labelMedium.inFamily(FontWeight.SemiBold),
        labelSmall = base.labelSmall.inFamily(FontWeight.SemiBold),
    )
}
