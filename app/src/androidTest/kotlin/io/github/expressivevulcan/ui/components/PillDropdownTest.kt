package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PillDropdownTest {

    @get:Rule
    val compose = createComposeRule()

    private val options = listOf(
        DropdownOption("en", "English"),
        DropdownOption("uk", "Українська"),
    )
    private var chosen: String? = null

    private fun show(selected: String = "en", fontScale: Float = 1f) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    PageScaffold(rememberHazeState()) {
                        Box(Modifier.fillMaxSize()) {
                            DropdownRow(
                                title = "Language",
                                selected = selected,
                                options = options,
                                onSelect = { chosen = it },
                                position = RowPosition.Only,
                                modifier = Modifier.width(332.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun tappingTheRowOpensTheMenuWithTheCurrentOption() {
        show()

        compose.onNodeWithText("Language").performClick()

        compose.onNodeWithText("Українська").assertIsDisplayed()
    }

    @Test
    fun choosingClosesAndReportsIt() {
        show()
        compose.onNodeWithText("Language").performClick()

        compose.onNodeWithText("Українська").performClick()
        compose.waitForIdle()

        assertEquals("uk", chosen)
        compose.onNodeWithText("Українська").assertDoesNotExist()
    }

    @Test
    fun theRowSaysWhetherItIsOpen() {
        show()
        val canExpand = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)
        val canCollapse = SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)
        compose.onNode(canExpand, useUnmergedTree = true).assertExists()

        compose.onNodeWithText("Language").performClick()

        compose.onNode(canCollapse, useUnmergedTree = true).assertExists()
    }

    @Test
    fun aLongValueLeavesRoomForTheTitleAtLargeText() {
        show(selected = "uk", fontScale = 1.3f)

        val title = compose.onNodeWithText("Language", useUnmergedTree = true).getBoundsInRoot()
        val value = compose.onNodeWithText("Українська", useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()

        assertTrue("The title was crushed to ${title.width}", title.width >= MIN_TITLE_WIDTH)
        assertTrue("The value ran past the row", value.right <= 332.dp)
    }

    private companion object {
        val MIN_TITLE_WIDTH = 90.dp
    }
}
