package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TimetableUiStateTest {

    private val monday = LocalDate.of(2026, 11, 2)
    private val saturday = monday.plusDays(5)
    private val november = YearMonth.of(2026, 11)
    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)

    private fun state(
        lessons: List<LessonEntity> = emptyList(),
        daysOff: List<DayOffEntity> = emptyList(),
        today: LocalDate = monday,
        loaded: Set<YearMonth> = emptySet(),
        failed: Set<YearMonth> = emptySet(),
    ) = timetableUiState(lessons, emptyList(), daysOff, year, today, loaded, failed)

    private val holiday = DayOffEntity(1, "Święto", monday, monday)

    @Test
    fun `a day with lessons shows them`() {
        val page = state(listOf(lesson(1, monday))).pageFor(monday)

        assertEquals(listOf(1), (page as TimetablePage.Lessons).lessons.map { it.id })
    }

    @Test
    fun `lessons win over a holiday`() {
        assertTrue(state(listOf(lesson(1, monday)), listOf(holiday)).pageFor(monday) is TimetablePage.Lessons)
    }

    @Test
    fun `a holiday shows its name`() {
        assertEquals(TimetablePage.Holiday("Święto"), state(daysOff = listOf(holiday)).pageFor(monday))
    }

    @Test
    fun `a holiday wins over a failed month`() {
        assertEquals(TimetablePage.Holiday("Święto"), state(daysOff = listOf(holiday), failed = setOf(november)).pageFor(monday))
    }

    @Test
    fun `a weekend has no lessons even in a failed month`() {
        assertEquals(TimetablePage.NoLessons, state(failed = setOf(november)).pageFor(saturday))
    }

    @Test
    fun `a failed month says so`() {
        assertEquals(TimetablePage.NotLoaded, state(failed = setOf(november)).pageFor(monday))
    }

    @Test
    fun `an empty day in a loaded month has no lessons`() {
        assertEquals(TimetablePage.NoLessons, state(loaded = setOf(november)).pageFor(monday))
    }

    @Test
    fun `a month still being fetched is loading`() {
        assertEquals(TimetablePage.Loading, state().pageFor(monday))
    }

    @Test
    fun `it opens on the next day with lessons`() {
        assertEquals(monday, state(listOf(lesson(1, monday)), today = saturday.minusWeeks(1)).initialDate)
    }

    @Test
    fun `with no lessons ahead it opens today`() {
        assertEquals(monday, state(listOf(lesson(1, monday.minusDays(1)))).initialDate)
    }
}
