package io.github.expressivevulcan.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.GlyphColorKey
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ROW_NUMBER_TAG
import io.github.expressivevulcan.ui.format.dayMonth
import io.github.expressivevulcan.ui.format.shortWeekdayDayMonth
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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

        // Once in the hero and once in the list below it.
        compose.onAllNodesWithText("Matematyka", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("Anna Nowak", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLongSubjectIsNeverCutAtLargeTextOnANarrowScreen() {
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
        val lucky = compose.onNodeWithTag("lucky_number", useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        assertTrue(lucky.right <= page.right)
        val title = compose.onAllNodesWithText("Edukacja dla", substring = true, useUnmergedTree = true)[0]
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        title.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(!layouts.single().hasVisualOverflow)
    }

    @Test
    fun theLuckyNumberShowsOnlyWhenKnown() {
        show(state(lucky = 12))

        compose.onNodeWithTag("lucky_number", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("12").assertIsDisplayed()
    }

    @Test
    fun myOwnLuckyNumberSaysSo() {
        val mine = todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 12, now, emptySet(), pupilNumber = 12)
        show(mine)

        compose.onNodeWithText(context.getString(R.string.today_lucky_yours)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.today_lucky_number)).assertDoesNotExist()
    }

    @Test
    fun noLuckyNumberLeavesNoGap() {
        show(state())

        compose.onNodeWithTag("lucky_number", useUnmergedTree = true).assertDoesNotExist()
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
    fun swipingChangesTheChip() {
        show(state())

        compose.onNodeWithTag("today_pages").performTouchInput { swipeLeft() }
        compose.waitForIdle()

        compose.onNodeWithText("Chemia").assertIsDisplayed()
        compose.onNodeWithTag("today_chip_Tests").assertIsSelected()
    }

    @Test
    fun datesAreHeadersNotInCards() {
        val tomorrow = today.plusDays(1)
        val saturday = today.plusDays(2)
        val moved = lesson(3, "Geografia", 12).copy(date = tomorrow, status = LessonStatus.Changed)
        val later = ExamEntity(2, "Fizyka", "Sprawdzian", "", saturday, today, null, null)
        show(todayUiState(listOf(moved), listOf(grade), listOf(exam, later), emptyList(), emptyList(), null, now, emptySet()))

        compose.onNodeWithTag("today_chip_Tests").performClick()
        compose.waitForIdle()
        val header = compose.onNodeWithText(context.getString(R.string.today_header_tomorrow, shortWeekdayDayMonth(tomorrow, locale)))
            .assertIsDisplayed().getBoundsInRoot()
        val card = compose.onNodeWithText("Chemia").assertIsDisplayed().getBoundsInRoot()
        assertTrue(header.bottom <= card.top)
        compose.onNodeWithText(shortWeekdayDayMonth(saturday, locale).replaceFirstChar { it.titlecase(locale) }).assertIsDisplayed()
        compose.onNodeWithText(dayMonth(tomorrow), substring = true, useUnmergedTree = true).assertDoesNotExist()

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.today_header_today, shortWeekdayDayMonth(today, locale))).assertIsDisplayed()
        compose.onNodeWithText(dayMonth(today), substring = true, useUnmergedTree = true).assertDoesNotExist()

        compose.onNodeWithTag("today_chip_Changes").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.today_header_tomorrow, shortWeekdayDayMonth(tomorrow, locale))).assertIsDisplayed()
        compose.onNodeWithText(dayMonth(tomorrow), substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun changedLessonNumberUsesTheChangeColour() {
        val changed = lesson(3, "Geografia", 12).copy(date = today.plusDays(1), status = LessonStatus.Changed)
        val state = todayUiState(listOf(changed), emptyList(), emptyList(), emptyList(), emptyList(), null, now, emptySet())
        var change = Color.Unspecified
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                change = LocalAppTokens.current.onChangeContainer
                TodayScreen(state, {}, {}, PaddingValues(14.dp))
            }
        }

        // Tomorrow's timetable is now available after the last lesson. Check both views.
        compose.onNodeWithTag("today_chip_Lessons").assertIsSelected()
        compose.onNodeWithTag(ROW_NUMBER_TAG, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlyphColorKey, change))
        compose.onNodeWithTag("today_chip_Changes").performClick()
        compose.onNodeWithTag("today_chip_Changes").assertIsSelected()
        compose.onNodeWithTag(ROW_NUMBER_TAG, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlyphColorKey, change))
    }

    @Test
    fun aMovedLessonSaysWhichDayItCameFrom() {
        val tomorrow = today.plusDays(1)
        val source = lesson(1, "Geografia", 8).copy(date = tomorrow, status = LessonStatus.Moved, movedTo = today)
        val target = lesson(8, "Geografia", 14).copy(id = 1, status = LessonStatus.MovedHere, movedFrom = tomorrow)
        // A lesson before the move keeps the hero off the moved one, so its line shows only in the list.
        val lessons = listOf(lesson(2, "Biologia", 11), source, target)
        show(todayUiState(lessons, emptyList(), emptyList(), emptyList(), emptyList(), null, now, emptySet()))

        compose.onNodeWithTag("today_chip_Changes").performClick()
        compose.waitForIdle()

        compose.onAllNodesWithText("Geografia").assertCountEquals(1)
        val from = context.getString(R.string.lesson_moved_here_from, shortWeekdayDayMonth(tomorrow, locale))
        compose.onNodeWithText(from, substring = true, useUnmergedTree = true).assertIsDisplayed()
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
    fun testRowShowsTheDescriptionAlone() {
        val described = ExamEntity(2, "Fizyka", "Sprawdzian", "ruch drgający (II termin)", today.plusDays(1), today, null, null)
        show(state(exams = listOf(described)))

        compose.onNodeWithTag("today_chip_Tests").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("ruch drgający (II termin)").assertIsDisplayed()
        compose.onNodeWithText("Sprawdzian", substring = true).assertDoesNotExist()
    }

    @Test
    fun gradeRowShowsTheColumnBesideTheMark() {
        show(state())

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()

        val detail = compose.onNodeWithText("Kartkówka", useUnmergedTree = true)
            .assertIsDisplayed().getBoundsInRoot()
        val mark = compose.onNodeWithText("5", useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        assertTrue(mark.left >= detail.right)
    }

    @Test
    fun markAllReadCallsBack() {
        show(state())

        compose.onNodeWithTag("today_chip_NewGrades").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(context.getString(R.string.journal_read_grades)).performClick()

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
        compose.onAllNodesWithText("Matematyka", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("today_chip_Lessons").assertIsSelected()
        compose.onNodeWithText("Wszystkich Świętych").assertDoesNotExist()
    }
}
