package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassSurfaceTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun turningGlassOffMovesNothing() {
        var glass by mutableStateOf(true)
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                CompositionLocalProvider(LocalGlassEnabled provides glass) {
                    GlassSurface(rememberHazeState(), CircleShape, Modifier.size(120.dp, 62.dp).testTag("glass")) {
                        Box(Modifier.testTag("content")) { Text("Grades") }
                    }
                }
            }
        }
        val glassOn = compose.onNodeWithTag("glass").getBoundsInRoot()
        val contentOn = compose.onNodeWithTag("content").getBoundsInRoot()

        glass = false
        compose.waitForIdle()

        assertEquals(glassOn, compose.onNodeWithTag("glass").getBoundsInRoot())
        assertEquals(contentOn, compose.onNodeWithTag("content").getBoundsInRoot())
    }
}
