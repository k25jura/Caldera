package io.github.expressivevulcan.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.RowNumber
import io.github.expressivevulcan.ui.format.monthTitle
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val MID_FOLD_MILLIS = 120L
private const val MAX_FOLD_DRIFT = 12f
private const val MID_SWIPE_MILLIS = 100L
private val MAX_RELEASE_DRIFT = 8.dp
private const val OPEN_FRAMES = 40
private const val FLICK_PX = 60f

@RunWith(AndroidJUnit4::class)
class MorphingCalendarTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 4)
    private val range = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)
    private val marks = mapOf(
        LocalDate.of(2026, 11, 11) to DayMarks(
            holiday = "Święto Niepodległości",
            dayOff = DayOffRange("Święto Niepodległości", LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 11)),
            hasTest = true,
        ),
    )
    private lateinit var state: CalendarState
    private var shown by mutableStateOf(true)

    private fun show(initial: LocalDate = today, fontScale: Float = 1f, width: Int = 400, pickDays: Boolean = true) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    Box(Modifier.width(width.dp)) {
                        PageScaffold(rememberHazeState()) {
                            Text("List", Modifier.fillMaxSize())
                            state = rememberCalendarState(initial)
                            if (shown) {
                                MorphingCalendar(
                                    state, marks, range, today, onMonthShown = {},
                                    modifier = Modifier.statusBarsPadding(), pickDays = pickDays,
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The phone's language decides the strings, whatever the theme's font is. */
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun handle() = compose.onNodeWithTag("calendar_handle")
    private fun cell(date: LocalDate) = compose.onNodeWithTag("calendar_day_$date")

    private fun open() {
        handle().performClick()
        compose.waitForIdle()
        assertTrue(state.isOpen)
    }

    @Test
    fun pickingADayInAnotherWeekFoldsWithoutASlide() {
        show()
        open()
        val picked = LocalDate.of(2026, 11, 19)

        compose.mainClock.autoAdvance = false
        cell(picked).performClick()
        compose.mainClock.advanceTimeBy(MID_FOLD_MILLIS)
        val during = cell(picked).getBoundsInRoot().left
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(cell(picked).getBoundsInRoot().left.value, during.value, MAX_FOLD_DRIFT)
    }

    @Test
    fun draggingTheHandleDownOpensTheMonth() {
        show()

        handle().performTouchInput { swipeDown(endY = centerY + 900f, durationMillis = 300) }
        compose.waitForIdle()

        assertTrue(state.isOpen)
        cell(LocalDate.of(2026, 11, 30)).assertIsDisplayed()
    }

    @Test
    fun tappingTheHandleOpensIt() {
        show()

        open()

        cell(LocalDate.of(2026, 11, 30)).assertIsDisplayed()
    }

    @Test
    fun pickingADaySelectsItAndCloses() {
        show()
        open()

        cell(LocalDate.of(2026, 11, 24)).performClick()
        compose.waitForIdle()

        assertEquals(LocalDate.of(2026, 11, 24), state.selected)
        assertFalse(state.isOpen)
    }

    @Test
    fun tappingOutsideCloses() {
        show()
        open()

        compose.onRoot().performTouchInput { click(bottomCenter) }
        compose.waitForIdle()

        assertFalse(state.isOpen)
    }

    @Test
    fun backCloses() {
        show()
        open()

        Espresso.pressBack()
        compose.waitForIdle()

        assertFalse(state.isOpen)
    }

    @Test
    fun swipingSidewaysWhenClosedMovesAWeek() {
        show()

        compose.onNodeWithTag("calendar").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(weekOf(today).first().plusWeeks(1), state.selected)
    }

    @Test
    fun daysAreNotTappableWithoutPicking() {
        show(pickDays = false)
        val other = today.plusDays(1)

        cell(other).performClick()
        compose.waitForIdle()

        assertEquals(today, state.selected)
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun arrowsStillMoveWeeksWithoutPicking() {
        show(pickDays = false)
        open()

        compose.onNodeWithContentDescription(text(R.string.calendar_next_month)).performClick()
        compose.waitForIdle()
        assertEquals(YearMonth.of(2026, 12), state.shownMonth)
        assertEquals(today, state.selected)

    }

    @Test
    fun aDayInTheOpenMonthJumpsToItsWeekWithoutPicking() {
        show(pickDays = false)
        open()
        val tapped = LocalDate.of(2026, 11, 26)

        cell(tapped).performClick()
        compose.waitForIdle()

        assertEquals(weekOf(tapped), weekOf(state.selected))
        assertFalse(state.isOpen)
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun openingOvershootsAndSettles() {
        show()
        compose.mainClock.autoAdvance = false
        handle().performClick()
        var furthest = 0f
        var lowest = 0.dp
        repeat(OPEN_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            furthest = maxOf(furthest, state.expansion.value)
            lowest = maxOf(lowest, handle().getBoundsInRoot().bottom)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertTrue("It never ran past open: $furthest", furthest > 1f)
        assertEquals(1f, state.expansion.value)
        assertTrue("The sheet never stretched", lowest > handle().getBoundsInRoot().bottom)
    }

    @Test
    fun swipingSidewaysWhenOpenMovesAMonth() {
        show()
        open()

        compose.onNodeWithTag("calendar").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(YearMonth.of(2026, 12), state.shownMonth)
        assertEquals(today, state.selected)
    }

    @Test
    fun theArrowsStopAtTheRangeEnds() {
        show(LocalDate.of(2026, 9, 2))
        open()

        compose.onNodeWithContentDescription(text(R.string.calendar_previous_month)).performClick()
        compose.waitForIdle()

        assertEquals(YearMonth.of(2026, 9), state.shownMonth)
    }

    @Test
    fun todayAppearsOnlyWhenAnotherDayIsSelected() {
        show()
        compose.onNodeWithText(text(R.string.calendar_today)).assertDoesNotExist()

        cell(today.plusDays(1)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.calendar_today)).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(today, state.selected)
    }

    @Test
    fun aHolidayIsNamedInTheOpenSheet() {
        show()
        open()

        compose.onNodeWithText("Święto Niepodległości", substring = true).assertIsDisplayed()
    }

    @Test
    fun aDaysDescriptionIncludesItsHolidayAndTest() {
        show()
        open()

        compose.onNodeWithContentDescription("Święto Niepodległości", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription(text(R.string.calendar_test), substring = true, useUnmergedTree = true).assertExists()
    }

    private fun assertStaysAligned(day: LocalDate) {
        show(day)
        val closedTop = cell(day).getBoundsInRoot().top
        open()

        handle().performClick()
        compose.waitForIdle()

        assertEquals(closedTop, cell(day).getBoundsInRoot().top)
    }

    @Test
    fun theLastRowOfAFourRowMonthStaysAligned() = assertStaysAligned(LocalDate.of(2027, 2, 24))

    @Test
    fun theLastRowOfAFiveRowMonthStaysAligned() = assertStaysAligned(LocalDate.of(2026, 10, 30))

    @Test
    fun theLastRowOfASixRowMonthStaysAligned() = assertStaysAligned(LocalDate.of(2027, 5, 31))

    @Test
    fun leavingTheCompositionRemovesTheSheet() {
        show()
        open()

        shown = false
        compose.waitForIdle()

        cell(today).assertDoesNotExist()
    }

    @Test
    fun recreationKeepsTheSelectedDay() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    state = rememberCalendarState(today)
                    MorphingCalendar(state, marks, range, today, onMonthShown = {}, modifier = Modifier.statusBarsPadding())
                }
            }
        }
        state.select(today.plusDays(1))

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(today.plusDays(1), state.selected)
    }

    @Test
    fun aWholeMonthFitsAtLargeTextOnANarrowScreen() {
        show(LocalDate.of(2026, 8, 31).coerceAtLeast(range.start), fontScale = 1.3f, width = 360)
        open()

        cell(LocalDate.of(2026, 9, 30)).assertIsDisplayed()
        handle().assertIsDisplayed()
    }

    @Test
    fun aFlickAlwaysSettlesFullyOpenOrClosed() {
        show()

        compose.mainClock.autoAdvance = false
        handle().performTouchInput {
            down(center)
            moveBy(Offset(0f, 120f))
            moveBy(Offset(0f, 120f))
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        val fraction = state.expansion.value
        assertTrue("The sheet stopped at $fraction", fraction == 0f || fraction == 1f)
    }

    @Test
    fun quickArrowTapsAllCount() {
        show()
        open()
        val next = compose.onNodeWithContentDescription(text(R.string.calendar_next_month))
        compose.mainClock.autoAdvance = false

        repeat(3) {
            next.performClick()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(YearMonth.of(2027, 2), state.shownMonth)
    }

    /** Past the touch slop, then a quarter of the way to the next panel, with the finger left down. */
    private fun holdDrag(towards: Float) {
        compose.onNodeWithTag("calendar").performTouchInput {
            down(center)
            moveBy(Offset(towards * width / 8f, 0f))
            moveBy(Offset(towards * width / 8f, 0f))
        }
        compose.waitForIdle()
    }

    private fun release() {
        compose.onNodeWithTag("calendar").performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun neighbourWeekIsDrawnWhileSliding() {
        show()
        val next = weekOf(today).first().plusWeeks(1)
        cell(next).assertDoesNotExist()

        holdDrag(-1f)

        cell(today).assertIsDisplayed()
        cell(next).assertIsDisplayed()
        assertTrue(cell(today).getBoundsInRoot().right < cell(next).getBoundsInRoot().left)
        release()
    }

    @Test
    fun neighbourMonthIsDrawnWhileSliding() {
        show()
        open()

        holdDrag(-1f)

        cell(LocalDate.of(2026, 11, 18)).assertIsDisplayed()
        cell(LocalDate.of(2026, 12, 7)).assertIsDisplayed()
        release()
    }

    @Test
    fun aShortDragSpringsBackAndDropsTheNeighbour() {
        show()
        val left = cell(today).getBoundsInRoot().left

        compose.onNodeWithTag("calendar").performTouchInput {
            down(center)
            moveBy(Offset(-viewConfiguration.touchSlop - 1f, 0f))
            moveBy(Offset(-1f, 0f))
            up()
        }
        compose.waitForIdle()

        assertEquals(today, state.selected)
        assertEquals(left, cell(today).getBoundsInRoot().left)
        cell(today.plusWeeks(1)).assertDoesNotExist()
    }

    @Test
    fun aReleasedDragLandsWithoutTheOldWeek() {
        show()

        holdDrag(-1f)
        release()

        assertEquals(weekOf(today).first().plusWeeks(1), state.selected)
        cell(today).assertDoesNotExist()
    }

    @Test
    fun theFirstWeekHasNothingToItsLeft() {
        show(LocalDate.of(2026, 9, 2))
        val left = cell(LocalDate.of(2026, 9, 2)).getBoundsInRoot().left

        holdDrag(1f)

        assertEquals(left, cell(LocalDate.of(2026, 9, 2)).getBoundsInRoot().left)
        cell(LocalDate.of(2026, 8, 26)).assertDoesNotExist()
        release()
    }

    @Test
    fun aReleaseCarriesOnFromWhereTheFingerLeft() {
        show()
        val next = weekOf(today).first().plusWeeks(1)
        holdDrag(-1f)
        val held = cell(next).getBoundsInRoot().left

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("calendar").performTouchInput { up() }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        val released = cell(next).getBoundsInRoot().left
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val landed = cell(next).getBoundsInRoot().left

        assertTrue("It jumped back from $held to $released", released <= held + MAX_RELEASE_DRIFT)
        assertTrue("It jumped past $landed to $released", released >= landed - MAX_RELEASE_DRIFT)
    }

    private fun showPage(paging: CalendarPaging) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    state = rememberCalendarState(today)
                    CalendarPage(
                        calendar = state, paging = paging, range = range, initialDate = today, today = today,
                        marks = marks, contentPadding = PaddingValues(), onMonthShown = {}, pickDays = false,
                    ) { date, _ -> Text("page $date", Modifier.fillMaxSize().testTag("page")) }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun draggingTheCalendarMovesThePage() {
        showPage(CalendarPaging.Week)
        val monday = weekOf(today).first()

        holdDrag(-1f)

        compose.onNodeWithText("page $monday").assertIsDisplayed()
        compose.onNodeWithText("page ${monday.plusWeeks(1)}").assertIsDisplayed()
        release()
        assertEquals(monday.plusWeeks(1), state.selected)
    }

    @Test
    fun draggingTheCalendarOverDaysShowsTheNextWeeksFirstDay() {
        showPage(CalendarPaging.Day)
        val nextMonday = weekOf(today).first().plusWeeks(1)

        holdDrag(-1f)

        compose.onNodeWithText("page $today").assertIsDisplayed()
        compose.onNodeWithText("page $nextMonday").assertIsDisplayed()
        release()
        assertEquals(nextMonday, state.selected)
        compose.onNodeWithText("page $nextMonday").assertIsDisplayed()
        compose.onNodeWithText("page $today").assertDoesNotExist()
    }

    @Test
    fun aDayPickedInTheOpenMonthFoldsWithoutASlideOverWeeks() {
        showPage(CalendarPaging.Week)
        open()
        val picked = LocalDate.of(2026, 11, 26)

        compose.mainClock.autoAdvance = false
        cell(picked).performClick()
        val lefts = List(OPEN_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            cell(picked).getBoundsInRoot().left
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        val landed = cell(picked).getBoundsInRoot().left.value
        lefts.forEach { assertEquals(landed, it.value, MAX_FOLD_DRIFT) }
    }

    @Test
    fun aQuickFlickOfTheCalendarMovesAWeek() {
        showPage(CalendarPaging.Day)

        compose.onNodeWithTag("calendar").performTouchInput {
            swipe(center, center - Offset(FLICK_PX, 0f), durationMillis = 40)
        }
        compose.waitForIdle()

        assertEquals(weekOf(today).first().plusWeeks(1), state.selected)
    }

    @Test
    fun twoQuickSwipesOfThePageBothCount() {
        showPage(CalendarPaging.Week)
        val monday = weekOf(today).first()
        val page = compose.onNodeWithText("page $monday")
        compose.mainClock.autoAdvance = false

        page.performTouchInput { swipeLeft(durationMillis = 100) }
        compose.mainClock.advanceTimeBy(MID_SWIPE_MILLIS)
        compose.onRoot().performTouchInput { swipeLeft(durationMillis = 100) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(monday.plusWeeks(2), state.selected)
    }

    @Test
    fun theWeekOffsetDrivesTheClosedGrid() {
        var offset by mutableStateOf(0f)
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    state = rememberCalendarState(today)
                    MorphingCalendar(state, marks, range, today, onMonthShown = {}, weekOffset = { offset })
                }
            }
        }
        val next = weekOf(today).first().plusWeeks(1)
        cell(next).assertDoesNotExist()

        offset = 0.25f
        compose.waitForIdle()

        cell(today).assertIsDisplayed()
        cell(next).assertIsDisplayed()
    }

    @Test
    fun aTwoDigitLessonNumberStaysWholeAtLargeText() {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                    RowNumber("10")
                }
            }
        }

        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("10").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)

        assertEquals("The number was cut", 2, results.single().getLineEnd(0))
    }

    @Test
    fun monthArrowsShowOnlyWhenOpen() {
        show()
        compose.onNodeWithContentDescription(text(R.string.calendar_previous_month)).assertDoesNotExist()
        open()
        compose.onNodeWithContentDescription(text(R.string.calendar_previous_month)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.calendar_next_month)).assertIsDisplayed()
        handle().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.calendar_previous_month)).assertDoesNotExist()
    }

    @Test
    fun theMonthNameStaysWhileFolded() {
        show()
        compose.onNodeWithText(monthTitle(YearMonth.from(today), InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]), substring = true).assertIsDisplayed()
    }

    @Test
    fun aPinnedMonthsLastDayOffScrollsClearOfTheBottom() {
        val days = listOf(2, 9, 11, 23).associate { day ->
            val date = LocalDate.of(2026, 11, day)
            date to DayMarks(holiday = "Free $day", dayOff = DayOffRange("Free $day", date, date), hasTest = true, hasChange = true)
        }
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    state = rememberCalendarState(today).also { it.pinned = true }
                    MorphingCalendar(state, days, range, today, onMonthShown = {},
                        modifier = Modifier.size(360.dp, 400.dp).testTag("month"))
                }
            }
        }
        compose.onNodeWithTag("month").performTouchInput { swipeUp() }
        compose.waitForIdle()
        val last = compose.onNodeWithText("Free 23", substring = true).getBoundsInRoot().bottom
        val month = compose.onNodeWithTag("month").getBoundsInRoot().bottom
        assertTrue("The last day off ends at $last of $month", last <= month - 13.dp)
    }
}
