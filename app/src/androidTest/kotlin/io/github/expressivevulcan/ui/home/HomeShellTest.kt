package io.github.expressivevulcan.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import io.github.expressivevulcan.data.db.GradeEntity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.shell.SchoolDetails
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.todayUiState
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeShellTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 1)
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]

    private fun state(daysOff: List<DayOffEntity>, hasInfo: Boolean = false, syncing: Boolean = false, grades: List<GradeEntity> = emptyList()): HomeUiState {
        val range = today.minusMonths(3)..today.plusMonths(3)
        return HomeUiState(
            shell = ShellUiState(
                "Jan Kowalski", "JK", null, isSample = true, isSyncing = syncing, lastSyncedAt = null, failure = null, failureDetail = null,
                school = SchoolDetails(hasInfo = hasInfo),
            ),
            term = null,
            today = todayUiState(emptyList(), grades, emptyList(), emptyList(), daysOff, null, LocalDateTime.of(today, java.time.LocalTime.NOON), emptySet()),
            grades = gradesUiState(grades, today = today),
            timetable = timetableUiState(emptyList(), emptyList(), daysOff, range, today, emptySet(), emptySet()),
            attendance = attendanceUiState(emptyList(), emptyList(), daysOff, range, today, emptySet(), emptySet()),
            tests = testsUiState(emptyList(), emptyMap(), range, today),
        )
    }

    private val events = mutableListOf<HomeEvent>()

    private var teachersOpened = 0
    private var infoOpened = 0

    private fun show(daysOff: List<DayOffEntity>, hasInfo: Boolean = false, syncing: Boolean = false, grades: List<GradeEntity> = emptyList(), markAllReadInToolbar: Boolean = false, updates: DiaryUpdates = DiaryUpdates()) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                HomeShell(
                    state(daysOff, hasInfo, syncing, grades).copy(updates = updates),
                    onEvent = { events += it },
                    onOpenAccount = {},
                    onOpenTeachers = { teachersOpened++ },
                    onOpenSchoolInfo = { infoOpened++ },
                    markAllReadInToolbar = markAllReadInToolbar,
                )
            }
        }
    }

    @Test
    fun theToolbarCanMarkTheAccountReadInsteadOfRefreshing() {
        val updates = DiaryUpdates(tests = setOf("test:1"))
        show(emptyList(), markAllReadInToolbar = true, updates = updates)

        compose.onNodeWithContentDescription(context.getString(R.string.today_mark_all_read)).performClick()
        compose.runOnIdle {
            org.junit.Assert.assertEquals(listOf(HomeEvent.MarkAllRead(updates)), events)
        }
        // With nothing left to read the button goes back to refreshing, without waiting for the database.
        compose.onNodeWithContentDescription(context.getString(R.string.action_refresh)).performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(HomeEvent.Refresh, events.last()) }
    }

    @Test
    fun topBarShowsDateAndHoliday() {
        show(listOf(DayOffEntity(1, "Wszystkich Świętych", today, today)))

        compose.onNodeWithTag("page_title").assertTextEquals(weekdayDayMonth(today, locale).replaceFirstChar { it.titlecase(locale) })
        compose.onNodeWithTag("page_subtitle").assertTextEquals("Wszystkich Świętych")
    }

    @Test
    fun topBarHasNoSubtitleOnAnOrdinaryDay() {
        show(emptyList())

        compose.onNodeWithTag("page_subtitle").assertDoesNotExist()
    }

    @Test
    fun titleStaysCentredAboveTheStatusPill() {
        show(emptyList())
        compose.onNodeWithContentDescription(context.getString(R.string.tab_timetable)).performClick()
        compose.onNodeWithText(context.getString(R.string.sample_banner)).assertIsDisplayed()
        val title = compose.onNodeWithTag("page_title").getBoundsInRoot()
        val avatar = compose.onNodeWithTag("avatar_button").getBoundsInRoot()

        assertEquals(((avatar.top + avatar.bottom) / 2).value, ((title.top + title.bottom) / 2).value, 0.5f)
    }

    @Test
    fun pullingDownFromTheHeroRefreshes() {
        show(emptyList())

        val hero = compose.onNodeWithText(context.getString(R.string.today_empty)).getBoundsInRoot()
        compose.onRoot().performTouchInput {
            val x = ((hero.left + hero.right) / 2).toPx()
            val y = ((hero.top + hero.bottom) / 2).toPx()
            swipe(start = Offset(x, y), end = Offset(x, y + 600.dp.toPx()), durationMillis = 400)
        }
        compose.waitForIdle()

        assertTrue(HomeEvent.Refresh in events)
    }

    @Test
    fun moreMenuOpensTeachersAndSchoolInfo() {
        show(emptyList(), hasInfo = true)

        compose.onNodeWithContentDescription(context.getString(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(context.getString(R.string.tab_teachers)).performClick()
        assertEquals(1, teachersOpened)

        compose.onNodeWithContentDescription(context.getString(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(context.getString(R.string.account_school_info)).performClick()
        assertEquals(1, infoOpened)
    }

    @Test
    fun moreMenuHidesSchoolInfoWithNoRows() {
        show(emptyList(), hasInfo = false)

        compose.onNodeWithContentDescription(context.getString(R.string.action_more_pages)).performClick()

        compose.onNodeWithText(context.getString(R.string.tab_teachers)).assertExists()
        compose.onNodeWithText(context.getString(R.string.account_school_info)).assertDoesNotExist()
    }

    @Test
    fun refreshIndicatorIsAboveTheCalendar() {
        show(emptyList(), syncing = true)
        compose.onNodeWithContentDescription(context.getString(R.string.tab_timetable)).performClick()
        compose.waitForIdle()

        val indicator = compose.onNodeWithTag("refresh_indicator").fetchSemanticsNode()
        val calendar = compose.onNodeWithTag("calendar").fetchSemanticsNode()
        // The two only meet while the indicator is pulled down, so what matters is the order they are drawn in.
        // Semantics children come in drawing order, so under the nearest shared parent the indicator is drawn later.
        val calendarPath = generateSequence(calendar) { it.parent }.toList()
        val indicatorPath = generateSequence(indicator) { it.parent }.toList()
        val shared = indicatorPath.first { node -> calendarPath.any { it.id == node.id } }
        val order = shared.children.map { it.id }
        val calendarBranch = calendarPath.first { it.parent?.id == shared.id }
        val indicatorBranch = indicatorPath.first { it.parent?.id == shared.id }
        assertTrue(order.indexOf(indicatorBranch.id) > order.indexOf(calendarBranch.id))
    }

    private fun grade(id: Int, subject: String, column: String) = GradeEntity(
        id = id, periodId = 1, subjectId = id, subjectName = subject, content = "5", value = 5.0, weight = 1.0,
        columnName = column, categoryName = null, comment = null, teacherName = null, createdAt = today,
    )

    @Test
    fun tappingANewGradeOpensItsSubject() {
        show(emptyList(), grades = listOf(grade(1, "Matematyka", "Kartkówka z ułamków"), grade(2, "Historia", "Odpowiedź ustna")))
        compose.onNodeWithText(context.getString(R.string.today_new_grades), substring = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Kartkówka z ułamków").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Kartkówka z ułamków").assertIsDisplayed()
        compose.onNodeWithText("Odpowiedź ustna").assertDoesNotExist()
    }

    @Test
    fun aGradesNotificationOpensItsSubject() {
        val grades = listOf(grade(1, "Matematyka", "Kartkówka z ułamków"), grade(2, "Historia", "Odpowiedź ustna"))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                HomeShell(
                    state(emptyList(), grades = grades),
                    onEvent = { events += it },
                    onOpenAccount = {},
                    openTab = HomeTab.Grades,
                    openSubjectRequest = "Historia",
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Odpowiedź ustna").assertIsDisplayed()
        compose.onNodeWithText("Kartkówka z ułamków").assertDoesNotExist()
    }
}
