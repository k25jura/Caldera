package io.github.expressivevulcan.ui.today

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class TodayScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 10, 29)
    private val now = LocalDateTime.of(today, LocalTime.of(10, 20))
    private var opened = emptyList<GradeEntity>()

    private fun lesson(id: Int, subject: String, hour: Int) = LessonEntity(
        id = id,
        date = today,
        startTime = LocalTime.of(hour, 0),
        endTime = LocalTime.of(hour, 45),
        position = id,
        subjectName = subject,
        teacherName = "Anna Nowak",
        room = "202A",
        groupName = null,
        status = LessonStatus.Planned,
        note = null,
    )

    private val exam = ExamEntity(1, "Chemia", "Sprawdzian", "", today.plusDays(1), today, null, "Anna Nowak")
    private val grade = GradeEntity(1, 1, 1, "Fizyka", "5", 5.0, 1.0, "Kartkówka", null, null, null, today)

    private fun show(state: TodayUiState) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    TodayScreen(state, { opened = opened + it }, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp))
                }
            }
        }
    }

    private fun state(lucky: Int? = null, exams: List<ExamEntity> = listOf(exam), grades: List<GradeEntity> = listOf(grade)) =
        todayUiState(listOf(lesson(1, "Matematyka", 10), lesson(2, "Biologia", 11)), grades, exams, emptyList(), emptyList(), lucky, now)

    @Test
    fun theHeroShowsTheLessonWithoutTheTeacher() {
        show(state())

        compose.onNodeWithText("Matematyka").assertIsDisplayed()
        compose.onNodeWithText("Anna Nowak", substring = true).assertDoesNotExist()
    }

    @Test
    fun theLuckyNumberShowsOnlyWhenKnown() {
        show(state(lucky = 12))

        compose.onNodeWithTag("lucky_number").assertIsDisplayed()
        compose.onNodeWithText("12").assertIsDisplayed()
    }

    @Test
    fun noLuckyNumberLeavesNoGap() {
        show(state())

        compose.onNodeWithTag("lucky_number").assertDoesNotExist()
    }

    @Test
    fun chipsChangeTheList() {
        show(state())
        compose.onNodeWithText("Biologia").assertIsDisplayed()

        compose.onNodeWithTag("today_chip_Tests").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Chemia").assertIsDisplayed()
        compose.onNodeWithText("Biologia").assertDoesNotExist()
    }

    @Test
    fun anEmptyChipIsHidden() {
        show(state(exams = emptyList()))

        compose.onNodeWithTag("today_chip_Tests").assertDoesNotExist()
    }

    @Test
    fun aTestRowOpensItsSheet() {
        show(state())

        compose.onNodeWithTag("today_chip_Tests").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Chemia").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("detail_sheet").assertIsDisplayed()
    }

    @Test
    fun aGradeRowOpensTheSubject() {
        show(state())

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Fizyka").performClick()

        assertEquals(listOf(grade), opened)
    }
}
