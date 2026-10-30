package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TimetableScreenTest {

    @get:Rule
    val compose = createComposeRule()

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

    @Test
    fun passingMidnightMovesThePageToTheNewDay() {
        val lessons = listOf(lesson(1, thursday, "Thursday lesson"), lesson(2, friday, "Friday lesson"))
        var state by mutableStateOf(timetableUiState(lessons, thursday))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                TimetableScreen(state, PaddingValues(14.dp))
            }
        }
        compose.onNodeWithText("Thursday lesson").assertIsDisplayed()

        state = timetableUiState(lessons, friday)
        compose.waitForIdle()

        compose.onNodeWithText("Friday lesson").assertIsDisplayed()
    }
}
