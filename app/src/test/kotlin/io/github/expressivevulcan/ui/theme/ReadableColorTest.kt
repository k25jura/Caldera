package io.github.expressivevulcan.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ReadableColorTest {

    private val darkSurface = Color(0xFF1F1F25)
    private val lightSurface = Color(0xFFEFEDF4)
    private val lightText = Color(0xFFE8E6F0)
    private val darkText = Color(0xFF1B1B21)
    private val mid = Color(0xFFF04C4C)

    private fun contrast(a: Color, b: Color): Float {
        val (x, y) = a.luminance() to b.luminance()
        return (max(x, y) + 0.05f) / (min(x, y) + 0.05f)
    }

    @Test
    fun `a readable colour is kept`() {
        assertEquals(mid, readableOn(mid, darkSurface, lightText))
    }

    @Test
    fun `a dark colour on a dark surface is lightened to 3 to 1`() {
        assertTrue(contrast(readableOn(Color.Black, darkSurface, lightText), darkSurface) >= 3f)
    }

    @Test
    fun `white on a light surface is darkened to 3 to 1`() {
        assertTrue(contrast(readableOn(Color.White, lightSurface, darkText), lightSurface) >= 3f)
    }

    @Test
    fun `gradeColor makes the server's rgb opaque`() {
        assertEquals(1f, gradeColor(0xF04C4C).alpha)
        assertEquals(gradeColor(0xF04C4C), mid)
    }
}
