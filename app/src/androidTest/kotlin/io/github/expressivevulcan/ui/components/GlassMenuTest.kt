package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassMenuTest {

    @get:Rule
    val compose = createComposeRule()

    private var open by mutableStateOf(true)
    private var owned by mutableStateOf(true)
    private var chosen = 0
    private var pageBacks = 0

    private fun show(items: List<GlassMenuItem> = listOf(GlassMenuItem("Choice", onClick = { chosen++ }))) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    BackHandler { pageBacks++ }
                    Text("Page", Modifier.fillMaxSize())
                    if (owned) {
                        GlassMenu(
                            expanded = open,
                            anchor = Rect(200f, 100f, 300f, 150f),
                            onDismiss = { open = false },
                            items = items,
                        )
                    }
                }
            }
        }
        compose.onNodeWithText(items.first().label).assertIsDisplayed()
    }

    private fun assertClosed() {
        compose.waitForIdle()
        compose.onNodeWithText("Choice").assertDoesNotExist()
    }

    @Test
    fun tappingAnItemRunsItAndCloses() {
        show()

        compose.onNodeWithText("Choice").performClick()

        assertEquals(1, chosen)
        assertFalse(open)
        assertClosed()
    }

    @Test
    fun tappingOutsideCloses() {
        show()

        compose.onRoot().performTouchInput { click(bottomCenter) }

        assertFalse(open)
        assertClosed()
    }

    @Test
    fun backClosesBeforeThePageHandlesIt() {
        show()

        Espresso.pressBack()

        assertFalse(open)
        assertEquals(0, pageBacks)
        assertClosed()
    }

    @Test
    fun removingTheOwnerRemovesTheMenu() {
        show()

        owned = false

        assertClosed()
    }

    @Test
    fun rowsFillTheMenu() {
        show(listOf(GlassMenuItem("A", onClick = {}), GlassMenuItem("B", onClick = {})))

        // The menu is 178dp at least and pads its rows by 6dp on each side.
        compose.onNodeWithText("A").assertWidthIsEqualTo(166.dp)
        compose.onNodeWithText("B").assertWidthIsEqualTo(166.dp)
    }
}
