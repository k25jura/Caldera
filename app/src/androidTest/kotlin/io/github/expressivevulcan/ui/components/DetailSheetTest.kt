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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DetailSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var open by mutableStateOf(true)
    private var pageBacks = 0

    private fun show(anchor: Rect = Rect(100f, 300f, 700f, 400f)) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    BackHandler { pageBacks++ }
                    Text("Page", Modifier.fillMaxSize())
                    if (open) {
                        DetailSheet(
                            anchor = anchor,
                            title = "Matematyka",
                            subtitle = "Tuesday",
                            rows = listOf(DetailRow("Room", "202A")),
                            onDismiss = { open = false },
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Matematyka").assertIsDisplayed()
    }

    @Test
    fun backClosesTheSheet() {
        show()

        Espresso.pressBack()
        compose.waitForIdle()

        compose.onNodeWithText("Matematyka").assertDoesNotExist()
        assertEquals(0, pageBacks)
    }

    @Test
    fun tappingOutsideClosesTheSheet() {
        show()

        compose.onNodeWithTag("detail_sheet_scrim").performTouchInput { click(Offset(10f, 10f)) }
        compose.waitForIdle()

        compose.onNodeWithText("Matematyka").assertDoesNotExist()
    }

    @Test
    fun aVeryLongSheetStillReachesItsLastRow() {
        val height = compose.activity.resources.displayMetrics.heightPixels
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    DetailSheet(
                        anchor = Rect(100f, 300f, 700f, 400f),
                        title = "Matematyka",
                        subtitle = null,
                        rows = List(40) { DetailRow("Row $it", "Value") },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Row 39").performScrollTo().assertIsDisplayed()
        assertTrue(compose.onNodeWithTag("detail_sheet").fetchSemanticsNode().boundsInRoot.bottom <= height)
    }

    @Test
    fun theSheetOpensOverItsRow() {
        show()

        val sheet = compose.onNodeWithTag("detail_sheet").fetchSemanticsNode().boundsInRoot
        assertEquals(300f, sheet.top, 1f)
    }

    @Test
    fun aSheetNearTheBottomStaysOnThePage() {
        val height = compose.activity.resources.displayMetrics.heightPixels
        show(anchor = Rect(100f, height - 60f, 700f, height - 10f))

        val sheet = compose.onNodeWithTag("detail_sheet").fetchSemanticsNode().boundsInRoot
        assertTrue(sheet.bottom <= height)
        assertTrue(sheet.top >= 0f)
    }
}
