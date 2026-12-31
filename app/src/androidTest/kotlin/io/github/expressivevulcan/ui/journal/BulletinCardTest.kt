package io.github.expressivevulcan.ui.journal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BulletinCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theHomeworkPreviewComesBackFromAboveNotFromTheSide() {
        val today = LocalDate.of(2026, 10, 29)
        val row = JournalEntry(Shelf.Homework, "1", "Matematyka", body = PREVIEW, date = today.plusDays(1))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    Box(Modifier.padding(top = 80.dp)) { BulletinCard(row, SchoolPage.Homework, RowPosition.Only, done = false, today = today) {} }
                }
            }
        }
        val rest = compose.onNodeWithText(PREVIEW).fetchSemanticsNode().positionInRoot.x

        compose.onNodeWithText("Matematyka").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Matematyka").performClick()

        val lefts = List(FRAMES) {
            compose.mainClock.advanceTimeBy(FRAME_MILLIS)
            compose.onAllNodesWithText(PREVIEW).fetchSemanticsNodes().map { node -> node.positionInRoot.x }
        }.flatten()
        assertTrue("$lefts", lefts.isNotEmpty() && lefts.all { it == rest })
    }

    private companion object {
        const val PREVIEW = "Zadania 1, 2 i 3 ze strony 41"
        const val FRAMES = 7
        const val FRAME_MILLIS = 48L
    }
}
