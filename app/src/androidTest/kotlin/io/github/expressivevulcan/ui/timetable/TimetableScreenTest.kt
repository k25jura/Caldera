package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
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
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class TimetableScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var shown by mutableStateOf(
        timetableUiState(emptyList(), emptyList(), emptyList(), LocalDate.MIN..LocalDate.MIN, LocalDate.MIN, emptySet(), emptySet()),
    )
    private val thursday = LocalDate.of(2026, 10, 29)
    private val friday = LocalDate.of(2026, 10, 30)

    private fun lesson(id: Int, date: LocalDate, subject: String) = LessonEntity(
        id = id,
        date = date,
        startTime = null,
        endTime = null,
        position = id,
        subjectName = subject,
        teacherName = null,
        room = null,
        groupName = null,
        status = LessonStatus.Planned,
        note = null,
    )

    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)
    private val lessons = listOf(lesson(1, thursday, "Thursday lesson"), lesson(2, friday, "Friday lesson"))

    private fun state(
        today: LocalDate = thursday,
        daysOff: List<DayOffEntity> = emptyList(),
        failed: Set<YearMonth> = emptySet(),
    ) = timetableUiState(lessons, emptyList(), daysOff, year, today, setOf(YearMonth.of(2026, 10)), failed)

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(initial: TimetableUiState) {
        shown = initial
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    TimetableScreen(shown, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp), onMonthShown = {})
                }
            }
        }
    }

    @Test
    fun passingMidnightMovesThePageToTheNewDay() {
        show(state())
        compose.onNodeWithText("Thursday lesson").assertIsDisplayed()

        shown = state(today = friday)
        compose.waitForIdle()

        compose.onNodeWithText("Friday lesson").assertIsDisplayed()
    }

    @Test
    fun aHolidayPageShowsItsName() {
        val holiday = DayOffEntity(1, "Święto Wszystkich", thursday.plusDays(1), thursday.plusDays(1))
        val noLessons = timetableUiState(emptyList(), emptyList(), listOf(holiday), year, friday, emptySet(), emptySet())

        show(noLessons)

        compose.onNodeWithText("Święto Wszystkich").assertIsDisplayed()
    }

    @Test
    fun aFailedMonthSaysSo() {
        val failed = timetableUiState(emptyList(), emptyList(), emptyList(), year, friday, emptySet(), setOf(YearMonth.of(2026, 10)))

        show(failed)

        compose.onNodeWithText(text(R.string.timetable_month_failed)).assertIsDisplayed()
    }

    @Test
    fun swipingTheListMovesTheCalendar() {
        show(state())

        compose.onNodeWithText("Thursday lesson").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        compose.onNodeWithText("Friday lesson").assertIsDisplayed()
        compose.onNodeWithTag("calendar_day_$friday").assertIsSelected()
    }

    @Test
    fun pickingADayMovesTheList() {
        show(state())

        compose.onNodeWithTag("calendar_day_$friday").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Friday lesson").assertIsDisplayed()
    }

    @Test
    fun dataArrivingKeepsAChosenDay() {
        show(state())
        compose.onNodeWithTag("calendar_day_$friday").performClick()
        compose.waitForIdle()

        val monday = friday.plusDays(3)
        shown = timetableUiState(lessons + lesson(3, monday, "New lesson"), emptyList(), emptyList(), year, monday.minusDays(1), emptySet(), emptySet())
            .copy(today = thursday, initialDate = monday)
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_$friday").assertIsSelected()
    }

    @Test
    fun dataArrivingMovesADayNobodyChose() {
        val empty = timetableUiState(emptyList(), emptyList(), emptyList(), year, thursday, emptySet(), emptySet())
        show(empty)

        shown = state()
            .copy(initialDate = friday)
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_$friday").assertIsSelected()
    }

    @Test
    fun aNewRangeKeepsTheSelectedDay() {
        show(state())

        shown = state().copy(range = year.start.minusDays(7)..year.endInclusive)
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_$thursday").assertIsSelected()
        compose.onNodeWithText("Thursday lesson").assertIsDisplayed()
    }

    @Test
    fun aLessonWithNoSlotShowsNoNumber() {
        val noSlot = lesson(0, thursday, "School trip")

        show(timetableUiState(listOf(noSlot), emptyList(), emptyList(), year, thursday, emptySet(), emptySet()))

        compose.onNodeWithText("School trip").assertIsDisplayed()
        compose.onNodeWithText("0").assertDoesNotExist()
    }
}
