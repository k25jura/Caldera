package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.home.reviewKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

private const val FRAMES_INTO_THE_SLIDE = 120L
private const val EARLY_IN_THE_SLIDE = 48L
private const val LARGE_TEXT = 1.3f

// The gap under the page title, which the switch is to match.
private val SWITCH_GAP = 8.dp

// Bounds land on whole pixels, which can take a fraction of a dp off the gap.
private const val ROUNDING = 0.5f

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
    private val tuesday = LocalDate.of(2026, 10, 27)
    private val nextMonday = LocalDate.of(2026, 11, 2)
    private val farDay = LocalDate.of(2026, 10, 5)
    private val lessons = listOf(
        lesson(1, thursday, "Thursday lesson"),
        lesson(2, friday, "Friday lesson"),
        lesson(3, tuesday, "Tuesday lesson"),
        lesson(4, nextMonday, "Next Monday lesson"),
        lesson(5, farDay, "Far lesson"),
    )

    private fun state(
        today: LocalDate = thursday,
        daysOff: List<DayOffEntity> = emptyList(),
        failed: Set<YearMonth> = emptySet(),
    ) = timetableUiState(lessons, emptyList(), daysOff, year, today, setOf(YearMonth.of(2026, 10)), failed)

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(initial: TimetableUiState, fontScale: Float? = null) {
        shown = initial
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
                    PageScaffold(rememberHazeState()) {
                        TimetableScreen(shown, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp), onMonthShown = {})
                    }
                }
            }
        }
    }

    @Test
    fun settledDayReviewsAllItsChangesWithoutTappingLessonsOrReviewingTomorrow() {
        val changed = listOf(lesson(1, thursday, "Maths"), lesson(2, thursday, "Physics"), lesson(3, friday, "Biology"))
            .map { it.copy(status = LessonStatus.Changed) }
        val state = timetableUiState(changed, emptyList(), emptyList(), year, thursday, emptySet(), emptySet())
        val read = java.util.concurrent.ConcurrentLinkedQueue<Set<String>>()
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    TimetableScreen(state, PaddingValues(14.dp), onMonthShown = {},
                        unread = changed.map { it.reviewKey() }.toSet(), autoReviewDay = true, onReviewDay = { read.add(it) })
                }
            }
        }
        compose.waitUntil(5_000) { read.isNotEmpty() }
        assertEquals(listOf(changed.take(2).map { it.reviewKey() }.toSet()), read.toList())
    }

    @Test
    fun atLargeTextTheCalendarStartsAGapBelowTheSwitch() {
        show(state(), fontScale = LARGE_TEXT)

        val switch = compose.onNodeWithTag("view_switch").getBoundsInRoot()
        val gap = (compose.onNodeWithTag("calendar").getBoundsInRoot().top - switch.bottom).value

        assertTrue("The calendar is $gap dp under the switch", gap >= SWITCH_GAP.value - ROUNDING)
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
    fun aFarDayJumpEndsOnThatDay() {
        show(state())

        compose.onNodeWithTag("calendar_handle").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_$farDay").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Far lesson").assertIsDisplayed()
    }

    private fun left(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.left

    private fun assertSlidesIn(tapped: LocalDate, text: String) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("calendar_day_$tapped").performClick()
        compose.mainClock.advanceTimeBy(FRAMES_INTO_THE_SLIDE)
        val during = left(text)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertNotEquals(left(text), during, 1f)
    }

    @Test
    fun tappingBackDuringASlideLeavesNoHalfPage() {
        show(state())
        val settled = left("Thursday lesson")

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("calendar_day_$friday").performClick()
        compose.mainClock.advanceTimeBy(EARLY_IN_THE_SLIDE)
        compose.onNodeWithTag("calendar_day_$thursday").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(settled, left("Thursday lesson"), 1f)
    }

    @Test
    fun aSwipeBackDuringASlideKeepsCalendarAndListTogether() {
        show(state())

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("calendar_day_$friday").performClick()
        compose.mainClock.advanceTimeBy(FRAMES_INTO_THE_SLIDE)
        compose.mainClock.autoAdvance = true
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()

        val shown = compose.onAllNodesWithText("Thursday lesson").fetchSemanticsNodes().isNotEmpty()
        compose.onNodeWithTag("calendar_day_${if (shown) thursday else friday}").assertIsSelected()
    }

    @Test
    fun aFarDayTapSlidesIn() {
        show(state())

        assertSlidesIn(tuesday, "Tuesday lesson")
    }

    @Test
    fun theDayBeforeSlidesIn() {
        show(state())

        assertSlidesIn(thursday.minusDays(1), text(R.string.timetable_no_lessons))
    }

    @Test
    fun twoQuickDayTapsEndOnTheLastDay() {
        show(state())

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("calendar_day_$friday").performClick()
        compose.mainClock.advanceTimeBy(FRAMES_INTO_THE_SLIDE)
        compose.onNodeWithTag("calendar_day_$tuesday").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithText("Tuesday lesson").assertIsDisplayed()
        compose.onNodeWithTag("calendar_day_$tuesday").assertIsSelected()
    }

    @Test
    fun aWeekSwipeLandsOnMonday() {
        show(state())

        compose.onNodeWithTag("calendar").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_$nextMonday").assertIsSelected()
        compose.onNodeWithText("Next Monday lesson").assertIsDisplayed()
    }

    @Test
    fun aSwipeIntoANewWeekMovesTheCalendar() {
        show(state())
        compose.onNodeWithTag("calendar_day_${nextMonday.minusDays(1)}").performClick()
        compose.waitForIdle()

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_$nextMonday").assertIsSelected()
    }

    @Test
    fun theSwitchShowsOnlyChanges() {
        val cancelled = lesson(9, thursday, "Cancelled lesson").copy(status = LessonStatus.Cancelled)
        show(timetableUiState(lessons + cancelled, emptyList(), emptyList(), year, thursday, setOf(YearMonth.of(2026, 10)), emptySet()))

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Cancelled lesson").assertIsDisplayed()
        compose.onNodeWithText("Thursday lesson").assertDoesNotExist()
    }

    @Test
    fun aChangelessDaySaysSo() {
        show(state())

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.timetable_no_changes)).assertIsDisplayed()
    }

    @Test
    fun aCompletedLessonHasATick() {
        val row = AttendanceEntity(1, thursday, 1, "Thursday lesson", null, null, null, null, AttendanceStatus.Present)
        show(timetableUiState(lessons, emptyList(), emptyList(), year, thursday, setOf(YearMonth.of(2026, 10)), emptySet(), listOf(row)))

        compose.onNodeWithContentDescription(text(R.string.lesson_finished)).assertIsDisplayed()
    }

    @Test
    fun tappingALessonOpensItsDetails() {
        show(state())

        compose.onNodeWithText("Thursday lesson").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("detail_sheet").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lesson_planned)).assertIsDisplayed()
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

    private fun substitution(planned: String?) = lesson(6, thursday, "Substitute lesson")
        .copy(status = LessonStatus.Substituted, plannedSubject = planned)

    private fun showWith(lesson: LessonEntity, attendance: List<AttendanceEntity> = emptyList()) = show(
        timetableUiState(
            listOf(lesson), emptyList(), emptyList(), year, thursday, setOf(YearMonth.of(2026, 10)), emptySet(), attendance,
        ),
    )

    private fun presentAt(lesson: LessonEntity) = AttendanceEntity(
        id = lesson.id,
        date = lesson.date,
        position = lesson.position,
        subjectName = lesson.subjectName,
        topic = null,
        teacherName = null,
        presenceName = null,
        presenceSymbol = null,
        status = AttendanceStatus.Present,
    )

    @Test
    fun finishedSubstitutionHasNoStatusLine() {
        val lesson = substitution("Geografia")
        showWith(lesson, listOf(presentAt(lesson)))

        // The switch also says "Substitutions". Only the lesson row describes its status.
        compose.onNodeWithText("Substitute lesson").assertIsDisplayed()
            .assert(!hasText(text(R.string.lesson_substituted), substring = true))
    }

    @Test
    fun upcomingSubstitutionNamesThePlannedLesson() {
        showWith(substitution("Geografia"))

        val expected = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.lesson_substituted_for, "Geografia")
        compose.onNodeWithText(expected, substring = true).assertIsDisplayed()
    }

    @Test
    fun substitutionWithUnknownPlanSaysSubstitution() {
        showWith(substitution(null))

        compose.onNodeWithText("Substitute lesson").assertIsDisplayed()
            .assert(hasText(text(R.string.lesson_substituted), substring = true))
    }

    @Test
    fun aTripShowsItsNameWithNoStatusLine() {
        showWith(lesson(7, thursday, "Cancelled slot").copy(status = LessonStatus.Cancelled, tripName = "Wycieczka"))

        compose.onNodeWithText("Wycieczka").assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.lesson_cancelled), substring = true).assertCountEquals(0)
    }
}
