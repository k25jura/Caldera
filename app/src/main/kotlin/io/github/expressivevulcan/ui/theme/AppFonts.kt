package io.github.expressivevulcan.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.expressivevulcan.R

/** One bundled font per language: subsets of Google Sans Flex and Google Sans, under the OFL. */
enum class AppFont { Latin, Cyrillic }

fun appFontFor(languageTag: String): AppFont =
    if (languageTag.substringBefore('-') == "uk") AppFont.Cyrillic else AppFont.Latin

private val WEIGHTS = listOf(
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
)

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes font: Int) = FontFamily(
    WEIGHTS.map { weight ->
        Font(font, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private val LatinFamily = variableFamily(R.font.app_sans_latin)
private val CyrillicFamily = variableFamily(R.font.app_sans_cyrillic)

fun appFontFamily(font: AppFont): FontFamily = when (font) {
    AppFont.Latin -> LatinFamily
    AppFont.Cyrillic -> CyrillicFamily
}
