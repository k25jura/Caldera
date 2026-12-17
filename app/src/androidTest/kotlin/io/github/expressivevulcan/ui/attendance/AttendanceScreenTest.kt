package io.github.expressivevulcan.ui.attendance

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle

@RunWith(AndroidJUnit4::class)
class AttendanceScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 10, 29)
    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)
    private var showing by mutableStateOf(true)

    private fun row(position: Int, status: AttendanceStatus, date: LocalDate = today) = AttendanceEntity(
        id = position,
        date = date,
        position = position,
        subjectName = "Subject $position",
        topic = null,
        teacherName = "Anna Nowak",
        presenceName = null,
        presenceSymbol = null,
        status = status,
    )

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(
        vararg rows: AttendanceEntity,
        lessons: List<LessonEntity> = emptyList(),
        fontScale: Float? = null,
        justify: ((AttendanceEntity) -> Unit)? = null,
    ) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
                    PageScaffold(rememberHazeState()) {
                        if (showing) {
                            AttendanceScreen(
                                attendanceUiState(rows.toList(), lessons, emptyList(), year, today, emptySet(), emptySet()),
                                PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp),
                                onMonthShown = {},
                                onJustify = justify,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun onlyEligibleAbsencesGetTheGuardianAction() {
        val missing = row(1, AttendanceStatus.Absent).copy(lessonClassId = 12)
        var selected: AttendanceEntity? = null
        show(missing, row(2, AttendanceStatus.Excused).copy(lessonClassId = 14),
            row(3, AttendanceStatus.Absent).copy(lessonClassId = 15, justificationStatus = 1),
            justify = { selected = it })
        compose.onNodeWithContentDescription(text(R.string.journal_justify)).performClick()
        compose.runOnIdle { assertTrue(selected == missing) }
        compose.onNodeWithText(text(R.string.journal_recorded)).assertExists()
    }

    @Test
    fun studentNeverSeesTheGuardianAction() {
        show(row(1, AttendanceStatus.Absent).copy(lessonClassId = 12))
        compose.onNodeWithContentDescription(text(R.string.journal_justify)).assertDoesNotExist()
    }

    private fun gapUnder(tag: String): Float {
        val switch = compose.onNodeWithTag("view_switch").getBoundsInRoot()
        return (compose.onNodeWithTag(tag).getBoundsInRoot().top - switch.bottom).value
    }

    /** Large text makes the switch taller, and the content has to move down with it rather than run under it. */
    @Test
    fun atLargeTextBothViewsStartAGapBelowTheSwitch() {
        show(row(1, AttendanceStatus.Present), fontScale = LARGE_TEXT)

        val calendarGap = gapUnder("calendar")
        assertTrue("The calendar is $calendarGap dp under the switch", calendarGap >= SWITCH_GAP.value - ROUNDING)

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        val yearGap = gapUnder("attendance_year")
        assertTrue("The year is $yearGap dp under the switch", yearGap >= SWITCH_GAP.value - ROUNDING)
    }

    @Test
    fun aDayShowsItsLessonsAndIcons() {
        show(row(1, AttendanceStatus.Present), row(2, AttendanceStatus.Absent))

        compose.onNodeWithText("Subject 2").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.attendance_status_present)).assertIsDisplayed()
    }

    @Test
    fun theMonthDescribesMarkedDays() {
        show(row(1, AttendanceStatus.Excused, today.minusDays(1)))

        compose.onNodeWithTag("calendar_handle").performClick()
        compose.waitForIdle()

        compose.onNode(
            hasContentDescription(text(R.string.attendance_status_excused), substring = true),
        ).assertExists()
    }

    @Test
    fun switchingToYearClosesTheCalendar() {
        show(row(1, AttendanceStatus.Present))
        compose.onNodeWithTag("calendar_handle").performClick()
        compose.waitForIdle()

        // The open month's scrim takes the first tap, as with every other floating sheet.
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar").assertDoesNotExist()

        compose.onNodeWithTag("view_switch_0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar").assertIsDisplayed()
        compose.onAllNodesWithTag("calendar_day_${today.minusDays(today.dayOfMonth.toLong() - 1)}").assertCountEquals(0)
    }

    @Test
    fun leavingTheTabClosesTheCalendar() {
        show(row(1, AttendanceStatus.Present))
        compose.onNodeWithTag("calendar_handle").performClick()
        compose.waitForIdle()

        showing = false
        compose.waitForIdle()

        compose.onNodeWithTag("calendar").assertDoesNotExist()
    }

    private val locale: java.util.Locale
        get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]

    @Test
    fun theYearShowsThePercentAndMonths() {
        val year = AttendanceYear(74.4, listOf(AttendanceMonth(10, 22, 22, 0, 0)))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    YearView(year, PaddingValues(top = 48.dp))
                }
            }
        }

        compose.onNodeWithText(text(R.string.attendance_all_absences)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.attendance_caption)).assertIsDisplayed()
    }

    @Test
    fun tappingARowOpensItsDetails() {
        show(row(1, AttendanceStatus.Late).copy(topic = "Ułamki"))

        compose.onNodeWithText("Subject 1").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("detail_sheet").assertIsDisplayed()
        compose.onNodeWithText("Anna Nowak").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.detail_topic)).assertIsDisplayed()
        compose.onNodeWithText("Ułamki").assertIsDisplayed()
    }

    @Test
    fun theArrowsStepThroughTheMonthsWithPresentCounts() {
        val year = AttendanceYear(90.0, listOf(AttendanceMonth(1, 1, 1, 0, 0, present = 41, yearShown = 2027), AttendanceMonth(12, 2, 1, 1, 0, present = 37)))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    YearView(year, PaddingValues(top = 48.dp))
                }
            }
        }
        val january = Month.JANUARY.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

        compose.onNodeWithText("$january 2027").assertIsDisplayed()
        compose.onNodeWithText("41").assertIsDisplayed()
        compose.onNodeWithText("78").assertIsDisplayed()

        compose.onNodeWithContentDescription(text(R.string.calendar_previous_month)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("37").assertIsDisplayed()
    }

    @Test
    fun yearHeadingShowsCaptionAboveTheFigure() {
        var figureText = ""
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                figureText = text(R.string.percent_value).format(decimal(74.4, rememberLocale(), digits = 1))
                PageScaffold(rememberHazeState()) {
                    YearView(AttendanceYear(74.4, listOf(AttendanceMonth(10, 22, 22, 0, 0))), PaddingValues(top = 48.dp))
                }
            }
        }

        val caption = compose.onNodeWithText(text(R.string.attendance_caption)).fetchSemanticsNode().boundsInRoot.top
        val figure = compose.onNodeWithText(figureText).fetchSemanticsNode().boundsInRoot.top

        assertTrue("caption $caption should sit above the figure $figure", caption < figure)
    }

    @Test
    fun tripRowShowsItsName() {
        val trip = LessonEntity(
            id = 9,
            date = today,
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(8, 45),
            position = 1,
            subjectName = null,
            teacherName = null,
            room = null,
            groupName = null,
            status = LessonStatus.Cancelled,
            note = null,
            tripName = "Wycieczka do Krakowa",
        )

        show(lessons = listOf(trip))

        compose.onNodeWithText("Wycieczka do Krakowa").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.attendance_status_present)).assertIsDisplayed()
    }

    private companion object {
        const val LARGE_TEXT = 1.3f

        // The gap under the page title, which the switch is to match.
        val SWITCH_GAP = 8.dp

        // Bounds land on whole pixels, which can take a fraction of a dp off the gap.
        const val ROUNDING = 0.5f
    }
}
