package io.github.expressivevulcan.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.DayOffEntity
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.unit.Density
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
import org.junit.Assert.assertTrue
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
    private var markedAll = 0

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale: Locale get() = context.resources.configuration.locales[0]

    /** What `shortDate` shows, in the phone's language, which the screen follows. */
    private fun shortDate(date: LocalDate) = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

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
                    TodayScreen(state, { opened = opened + it }, { markedAll++ }, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp))
                }
            }
        }
    }

    private fun state(lucky: Int? = null, exams: List<ExamEntity> = listOf(exam), grades: List<GradeEntity> = listOf(grade)) =
        todayUiState(listOf(lesson(1, "Matematyka", 10), lesson(2, "Biologia", 11)), grades, exams, emptyList(), emptyList(), lucky, now, emptySet())

    @Test
    fun theHeroShowsTheLessonWithoutTheTeacher() {
        show(state())

        compose.onNodeWithText("Matematyka").assertIsDisplayed()
        compose.onNodeWithText("Anna Nowak", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLongSubjectLeavesRoomForTheNumberAtLargeTextOnANarrowScreen() {
        val long = lesson(1, "Edukacja dla bezpieczeństwa i wychowanie do życia w rodzinie", 10)
        val state = todayUiState(listOf(long), emptyList(), emptyList(), emptyList(), emptyList(), 12, now, emptySet())
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "pl") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                    Box(Modifier.width(360.dp).testTag("page")) {
                        TodayScreen(state, {}, {}, PaddingValues(14.dp))
                    }
                }
            }
        }

        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val lucky = compose.onNodeWithTag("lucky_number").assertIsDisplayed().getBoundsInRoot()
        assertTrue(lucky.right <= page.right)
        assertTrue(lucky.left > page.left + 180.dp)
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

    @Test
    fun testRowShowsDateDashDescription() {
        val described = ExamEntity(2, "Fizyka", "Sprawdzian", "ruch drgający (II termin)", today.plusDays(1), today, null, null)
        show(state(exams = listOf(described)))

        compose.onNodeWithTag("today_chip_Tests").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("${shortDate(today.plusDays(1))} - ruch drgający (II termin)").assertIsDisplayed()
        compose.onNodeWithText("Sprawdzian", substring = true).assertDoesNotExist()
    }

    @Test
    fun gradeRowShowsDateDashColumn() {
        show(state())

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()

        val detail = compose.onNodeWithText("${shortDate(today)} - Kartkówka").assertIsDisplayed().getBoundsInRoot()
        val mark = compose.onNodeWithText("5").assertIsDisplayed().getBoundsInRoot()
        assertTrue(mark.left > detail.left)
    }

    @Test
    fun markAllReadCallsBack() {
        show(state())

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.today_mark_all_read)).performClick()

        assertEquals(1, markedAll)
    }

    @Test
    fun heroShowsNextClassOnDayOff() {
        val monday = today.plusDays(4)
        val holiday = DayOffEntity(1, "Wszystkich Świętych", today, today)
        val state = todayUiState(
            listOf(lesson(1, "Matematyka", 10).copy(date = monday)),
            emptyList(), emptyList(), emptyList(), listOf(holiday), null, now, emptySet(),
        )
        show(state)

        val weekday = monday.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        compose.onNodeWithText(context.getString(R.string.today_next_class, weekday)).assertIsDisplayed()
        compose.onNodeWithText("Matematyka").assertIsDisplayed()
        compose.onNodeWithText("Wszystkich Świętych").assertDoesNotExist()
    }

    @Test
    fun withNoRowsThePageStillScrollsForRefresh() {
        show(todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, now, emptySet()))

        compose.onNode(androidx.compose.ui.test.hasScrollAction()).assertExists()
    }
}
