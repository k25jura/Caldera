package io.github.expressivevulcan.ui.home

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.todayUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class HomeShellTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 1)
    private val locale = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]

    private fun state(daysOff: List<DayOffEntity>): HomeUiState {
        val range = today.minusMonths(3)..today.plusMonths(3)
        return HomeUiState(
            shell = ShellUiState("Jan Kowalski", "JK", null, isSample = true, isSyncing = false, lastSyncedAt = null, failure = null, failureDetail = null),
            term = null,
            today = todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), daysOff, null, LocalDateTime.of(today, java.time.LocalTime.NOON), emptySet()),
            grades = gradesUiState(emptyList()),
            timetable = timetableUiState(emptyList(), emptyList(), daysOff, range, today, emptySet(), emptySet()),
            attendance = attendanceUiState(emptyList(), emptyList(), daysOff, range, today, emptySet(), emptySet()),
            tests = testsUiState(emptyList(), emptyMap(), range, today),
        )
    }

    private fun show(daysOff: List<DayOffEntity>) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                HomeShell(state(daysOff), onEvent = {}, onOpenAccount = {})
            }
        }
    }

    @Test
    fun topBarShowsDateAndHoliday() {
        show(listOf(DayOffEntity(1, "Wszystkich Świętych", today, today)))

        compose.onNodeWithTag("page_title").assertTextEquals(dayDescription(today, locale).replaceFirstChar { it.titlecase(locale) })
        compose.onNodeWithTag("page_subtitle").assertTextEquals("Wszystkich Świętych")
    }

    @Test
    fun topBarHasNoSubtitleOnAnOrdinaryDay() {
        show(emptyList())

        compose.onNodeWithTag("page_subtitle").assertDoesNotExist()
    }
}
