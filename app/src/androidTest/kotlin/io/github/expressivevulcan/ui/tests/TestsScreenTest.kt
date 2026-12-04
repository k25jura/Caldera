package io.github.expressivevulcan.ui.tests

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.home.reviewKey
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TestsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate.of(2026, 11, 2)
    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)

    private fun exam(id: Int, date: LocalDate, subject: String) = ExamEntity(
        id = id,
        subjectName = subject,
        type = "Sprawdzian",
        description = "ruch drgający",
        deadline = date,
        createdAt = date.minusDays(7),
        modifiedAt = null,
        teacherName = "Anna Nowak",
    )

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(vararg exams: ExamEntity, onReviewDay: ((Set<String>) -> Unit)? = null) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    TestsScreen(
                        testsUiState(exams.toList(), emptyMap(), year, monday),
                        PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp),
                        onMonthShown = {},
                        unread = if (onReviewDay == null) emptySet() else exams.map { it.reviewKey() }.toSet(),
                        autoReviewDay = onReviewDay != null,
                        onReviewDay = onReviewDay ?: {},
                    )
                }
            }
        }
    }

    @Test
    fun onlyTheSelectedDayIsMarkedRead() {
        val first = exam(1, monday, "Fizyka")
        val later = exam(2, monday.plusDays(3), "Chemia")
        val reviewed = java.util.concurrent.CopyOnWriteArrayList<Set<String>>()
        show(first, later, onReviewDay = { reviewed += it })

        compose.waitUntil(5_000) { reviewed.isNotEmpty() }
        assertEquals(listOf(setOf(first.reviewKey())), reviewed.toList())

        compose.onNodeWithTag("calendar_day_${later.deadline}").performClick()
        compose.waitUntil(5_000) { reviewed.size == 2 }
        assertEquals(setOf(later.reviewKey()), reviewed.last())
    }

    @Test
    fun aWeekListsItsTestsByDay() {
        show(exam(1, monday, "Fizyka"), exam(2, monday.plusDays(3), "Chemia"))

        compose.onNodeWithText("Fizyka").assertIsDisplayed()
        compose.onNodeWithText("Chemia").assertIsDisplayed()
    }

    @Test
    fun swipingTheCalendarToAnotherWeekShowsItsTests() {
        show(exam(1, monday.plusDays(7), "Fizyka"))

        compose.onNodeWithTag("calendar").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        compose.onNodeWithText("Fizyka").assertIsDisplayed()
    }

    @Test
    fun tappingATestOpensItsDetails() {
        show(exam(1, monday, "Fizyka"))

        compose.onNodeWithText("Fizyka").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("detail_sheet").assertIsDisplayed()
        compose.onNodeWithText("Anna Nowak").assertIsDisplayed()
    }

    @Test
    fun anEmptyWeekSaysSo() {
        show()

        compose.onNodeWithText(text(R.string.tests_empty_week)).assertIsDisplayed()
    }

    @Test
    fun aTestRowShowsItsDescriptionNotItsType() {
        show(exam(1, monday, "Fizyka"))

        compose.onNodeWithText("ruch drgający").assertIsDisplayed()
        compose.onAllNodesWithText("Sprawdzian", substring = true).assertCountEquals(0)
    }
}
