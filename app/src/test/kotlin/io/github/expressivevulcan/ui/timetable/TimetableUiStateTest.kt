package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.presence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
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
    fun `a lesson with an attendance row is complete`() =
        assertTrue(lesson(1, status = LessonStatus.Planned).isComplete(presence(1, AttendanceStatus.Excused)))

    @Test
    fun `a cancelled lesson is never complete`() =
        assertFalse(lesson(1, status = LessonStatus.Cancelled).isComplete(presence(1, AttendanceStatus.Present)))

    @Test
    fun `a lesson with no attendance row is not complete`() =
        assertFalse(lesson(1, status = LessonStatus.Planned).isComplete(null))

    private fun at(hour: Int, minute: Int = 0) = monday.atTime(hour, minute)

    @Test
    fun `a lesson is finished once its end time has passed`() {
        val lesson = lesson(1, monday, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))

        assertFalse(lesson.isFinished(at(8, 44)))
        assertTrue(lesson.isFinished(at(8, 45)))
    }

    @Test
    fun `a lesson on an earlier day is finished and one on a later day is not`() {
        assertTrue(lesson(1, monday.minusDays(1)).isFinished(at(7)))
        assertFalse(lesson(1, monday.plusDays(1)).isFinished(at(23)))
    }

    @Test
    fun `a lesson with no end time lasts its whole day`() {
        val lesson = lesson(1, monday, start = null, end = null)

        assertFalse(lesson.isFinished(at(23)))
        assertTrue(lesson.isFinished(monday.plusDays(1).atStartOfDay()))
    }

    @Test
    fun `an attendance row finishes a lesson whatever the clock says`() =
        assertTrue(lesson(1, monday).isFinished(at(7), presence(1, AttendanceStatus.Present, monday)))

    @Test
    fun `a cancelled lesson is never finished`() =
        assertFalse(lesson(1, monday.minusDays(1), status = LessonStatus.Cancelled).isFinished(at(9), presence(1, AttendanceStatus.Present)))

    @Test
    fun `attendance joins on date and position`() {
        val row = presence(3, AttendanceStatus.Present, monday)
        val state = timetableUiState(emptyList(), emptyList(), emptyList(), year, monday, emptySet(), emptySet(), listOf(row))

        assertEquals(row, state.attendanceFor(lesson(3, monday)))
        assertNull(state.attendanceFor(lesson(4, monday)))
    }

    @Test
    fun `changes leave out planned lessons`() {
        val cancelled = lesson(1, monday, status = LessonStatus.Cancelled)
        val state = state(listOf(cancelled, lesson(2, monday, status = LessonStatus.Planned)))

        assertEquals(TimetablePage.Lessons(listOf(cancelled)), state.changesFor(monday))
    }

    @Test
    fun `a day with only planned lessons has no changes`() {
        val state = state(listOf(lesson(1, monday, status = LessonStatus.Planned)))

        assertEquals(TimetablePage.NoChanges, state.changesFor(monday))
    }

    @Test
    fun `a weekend has no changes`() = assertEquals(TimetablePage.NoChanges, state().changesFor(saturday))

    @Test
    fun `a holiday keeps its name on the changes page`() =
        assertEquals(TimetablePage.Holiday("Święto"), state(daysOff = listOf(holiday)).changesFor(monday))

    @Test
    fun `a month that failed says so on the changes page`() =
        assertEquals(TimetablePage.NotLoaded, state(failed = setOf(november)).changesFor(monday))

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

    @Test
    fun `an assembly marked only as attendance is a lesson named by its topic`() {
        val assembly = presence(4, AttendanceStatus.Present).copy(subjectName = null, topic = "Spotkanie świąteczne.")
        val events = listOf(lesson(5)).withEvents(listOf(assembly, assembly.copy(id = 5, position = 5), assembly.copy(id = 6, position = 6, topic = " ")))
        assertEquals(listOf(5 to "Matematyka", 4 to "Spotkanie świąteczne"), events.map { it.position to it.subjectName })
        val details = io.github.expressivevulcan.ui.details.lessonDetails(events.last(), assembly)
        assertEquals("Spotkanie świąteczne", details.subject)
        assertEquals(null, details.topic)
    }
}
