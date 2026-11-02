package io.github.expressivevulcan.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.expressivevulcan.data.AccentColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class AccentColorsTest {

    private fun contrast(a: Color, b: Color): Float {
        val (x, y) = a.luminance() + 0.05f to b.luminance() + 0.05f
        return max(x, y) / min(x, y)
    }

    @Test
    fun `everyAccentKeepsAmberTertiary`() {
        for (dark in listOf(false, true)) {
            val amber = accentScheme(AccentColor.VulcanBlue, dark)
            for (accent in AccentColor.entries) {
                val scheme = accentScheme(accent, dark)
                assertEquals("$accent $dark", amber.tertiary, scheme.tertiary)
                assertEquals("$accent $dark", amber.onTertiary, scheme.onTertiary)
                assertEquals("$accent $dark", amber.tertiaryContainer, scheme.tertiaryContainer)
                assertEquals("$accent $dark", amber.onTertiaryContainer, scheme.onTertiaryContainer)
            }
        }
    }

    @Test
    fun `primaryDiffersPerAccent`() {
        for (dark in listOf(false, true)) {
            val primaries = AccentColor.entries.map { accentScheme(it, dark).primary }
            assertEquals("dark=$dark", AccentColor.entries.size, primaries.toSet().size)
        }
    }

    @Test
    fun `onPrimaryIsReadable`() {
        for (dark in listOf(false, true)) {
            for (accent in AccentColor.entries) {
                val scheme = accentScheme(accent, dark)
                assertTrue("$accent dark=$dark", contrast(scheme.onPrimary, scheme.primary) >= 4.5f)
                assertTrue("$accent dark=$dark", contrast(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
            }
        }
    }

    @Test
    fun `surfacesFollowTheAccentExceptForBlue`() {
        for (dark in listOf(false, true)) {
            val blue = accentScheme(AccentColor.VulcanBlue, dark)
            val red = accentScheme(AccentColor.Red, dark)
            assertTrue(blue.surfaceContainer != red.surfaceContainer)
            assertTrue(red.surfaceContainerHighest != Color.Unspecified)
        }
    }
}
