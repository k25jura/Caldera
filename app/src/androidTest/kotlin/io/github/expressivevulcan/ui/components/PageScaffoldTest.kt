package io.github.expressivevulcan.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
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
}
