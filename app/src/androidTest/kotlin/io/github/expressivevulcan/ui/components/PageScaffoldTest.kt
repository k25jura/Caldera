package io.github.expressivevulcan.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageScaffoldTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun textDefaultsToOnSurfaceSoItStaysReadableOnEveryPage() {
        var expected = Color.Unspecified
        var inContent = Color.Unspecified
        var inChrome = Color.Unspecified
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                expected = MaterialTheme.colorScheme.onSurface
                PageScaffold(rememberHazeState(), chrome = { inChrome = LocalContentColor.current }) {
                    inContent = LocalContentColor.current
                }
            }
        }
        compose.waitForIdle()

        assertEquals(expected, inContent)
        assertEquals(expected, inChrome)
    }

    @Test
    fun frostedGlassDoesNotTintAnEmptyPage() {
        val glass = mutableStateOf(true)
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                CompositionLocalProvider(LocalGlassEnabled provides glass.value) {
                    PageScaffold(rememberHazeState(), Modifier.testTag("page")) {}
                }
            }
        }
        fun samplePage(): List<Color> {
            val pixels = compose.onNodeWithTag("page").captureToImage().toPixelMap()
            return (1..19).map { pixels[pixels.width / 2, pixels.height * it / 20] }
        }

        val glassOn = samplePage()
        compose.runOnIdle { glass.value = false }

        assertEquals(samplePage(), glassOn)
        assertEquals(1, glassOn.distinct().size)
    }
}
