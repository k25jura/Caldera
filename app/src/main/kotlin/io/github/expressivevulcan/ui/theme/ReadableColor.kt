package io.github.expressivevulcan.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

private const val BLEND_STEPS = 20
private const val LUMINANCE_OFFSET = 0.05f
private const val OPAQUE = 0xFF000000.toInt()

/** VULCAN sends a colour as a plain RGB int. */
fun gradeColor(rgb: Int): Color = Color(OPAQUE or rgb)

/** A teacher picks a colour for paper, so it is blended towards [text] until it reads on [background]. */
fun readableOn(color: Color, background: Color, text: Color, minContrast: Float = 3f): Color =
    (0..BLEND_STEPS).asSequence()
        .map { step -> lerp(color, text, step / BLEND_STEPS.toFloat()) }
        .firstOrNull { contrast(it, background) >= minContrast }
        ?: text

private fun contrast(first: Color, second: Color): Float {
    val a = first.luminance() + LUMINANCE_OFFSET
    val b = second.luminance() + LUMINANCE_OFFSET
    return max(a, b) / min(a, b)
}
