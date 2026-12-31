package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.grade
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.presence
import io.github.expressivevulcan.ui.timetable.isCurrent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayUiStateTest {

    private fun at(hour: Int, minute: Int = 0) = TODAY.atTime(hour, minute)

    private val first = lesson(1, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))
    private val second = lesson(2, start = LocalTime.of(8, 55), end = LocalTime.of(9, 40))
    private val tomorrow = lesson(3, TODAY.plusDays(1))
    private fun date(month: Int, day: Int) = LocalDate.of(2026, month, day)
    private val saturday = LocalDate.of(2026, 10, 31)

    private fun exam(id: Int, date: LocalDate) = ExamEntity(id, "Fizyka", "Sprawdzian", "", date, null, null, null)

    private fun state(
        lessons: List<LessonEntity> = emptyList(),
        now: LocalDateTime = at(9),
        grades: List<GradeEntity> = emptyList(),
        exams: List<ExamEntity> = emptyList(),
        attendance: List<AttendanceEntity> = emptyList(),
        daysOff: List<DayOffEntity> = emptyList(),
        lucky: Int? = null,
        read: Set<Int> = emptySet(),
    ) = todayUiState(lessons, grades, exams, attendance, daysOff, lucky, now, read)

    @Test
    fun `during a lesson the hero is the current lesson`() =
        assertEquals(TodayHero.Current(first), state(listOf(first, second), at(8, 20)).hero)

    @Test
    fun `before lessons the hero is the next lesson`() =
        assertEquals(TodayHero.Next(first), state(listOf(first, second), at(7, 30)).hero)

    @Test
    fun `between lessons the hero is the next lesson`() =
        assertEquals(TodayHero.Next(second), state(listOf(first, second), at(8, 50)).hero)

    @Test
    fun `a lesson stops being current the minute it ends`() =
        assertEquals(TodayHero.Next(second), state(listOf(first, second), at(8, 45)).hero)

    @Test
    fun `a cancelled lesson is skipped`() {
        val cancelled = lesson(1, status = LessonStatus.Cancelled, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))

        assertEquals(TodayHero.Next(second), state(listOf(cancelled, second), at(7)).hero)
    }

    @Test
    fun `a moved lesson is skipped`() {
        val moved = lesson(1, status = LessonStatus.Moved, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))

        assertEquals(TodayHero.Next(second), state(listOf(moved, second), at(7)).hero)
    }

    @Test
    fun `a lesson with no times lasts its whole day`() {
        val untimed = lesson(1, start = null, end = null)

        assertEquals(TodayHero.Next(untimed), state(listOf(untimed), at(23, 30)).hero)
    }

    @Test
    fun `after class show the next school day or the last completed schedule`() {
        val later = tomorrow.copy(id = 9, date = tomorrow.date.plusDays(2))
        assertEquals(listOf(tomorrow), state(listOf(first, later, tomorrow), at(15)).lessons)
        assertEquals(listOf(first), state(listOf(first), at(15)).lessons)
    }

    @Test
    fun `after the last lesson the hero points to the next school day`() =
        assertEquals(TodayHero.Finished(tomorrow), state(listOf(first, tomorrow), at(15)).hero)

    @Test
    fun `after the year's last lesson there is nothing to point to`() =
        assertEquals(TodayHero.Finished(null), state(listOf(first), at(15)).hero)

    @Test
    fun `a weekend has no lessons and points ahead`() {
        val monday = lesson(4, LocalDate.of(2026, 11, 2))

        assertEquals(TodayHero.NoLessons(monday), state(listOf(monday), saturday.atTime(10, 0)).hero)
    }

    @Test
    fun `a weekday without lessons has no lessons too`() =
        assertEquals(TodayHero.NoLessons(tomorrow), state(listOf(tomorrow), at(9)).hero)

    @Test
    fun `a day of only cancelled lessons has no lessons`() {
        val cancelled = lesson(1, status = LessonStatus.Cancelled)

        assertEquals(TodayHero.NoLessons(tomorrow), state(listOf(cancelled, tomorrow), at(7)).hero)
    }

    @Test
    fun `a holiday gives its name`() {
        val holiday = DayOffEntity(1, "Wszystkich Świętych", TODAY, TODAY)

        assertEquals(TodayHero.Holiday(tomorrow), state(listOf(tomorrow), daysOff = listOf(holiday)).hero)
    }

    @Test
    fun `the next lesson can be past the window`() {
        val afterTheBreak = lesson(5, TODAY.plusDays(30))

        assertEquals(TodayHero.NoLessons(afterTheBreak), state(listOf(afterTheBreak)).hero)
    }

    @Test
    fun `the lucky number is mine only when it matches my journal number`() {
        val lucky = { number: Int? -> todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 12, at(9), emptySet(), number).isLucky }

        assertTrue(lucky(12))
        assertFalse(lucky(13))
        assertFalse(lucky(null))
    }

    @Test
    fun `nothing synced is empty`() = assertEquals(TodayHero.Empty, state().hero)

    @Test
    fun `the lucky number passes through`() = assertEquals(8, state(lucky = 8).luckyNumber)

    @Test
    fun `the lessons chip keeps the hero and cancelled lessons but leaves out finished ones`() {
        val third = lesson(3, start = LocalTime.of(9, 50), end = LocalTime.of(10, 35))
        val cancelled = lesson(4, status = LessonStatus.Cancelled, start = LocalTime.of(10, 45), end = LocalTime.of(11, 30))

        val lessons = state(listOf(first, second, third, cancelled), at(8, 50)).lessons

        assertEquals(listOf(2, 3, 4), lessons.map { it.id })
    }

    @Test
    fun `another day's lessons are not in the lessons chip`() =
        assertEquals(listOf(first), state(listOf(first, tomorrow), at(7)).lessons)

    @Test
    fun `the window runs from today to this Sunday on a weekday`() {
        assertEquals(date(11, 2)..date(11, 8), todayWindow(date(11, 2)))
        assertEquals(date(11, 4)..date(11, 8), todayWindow(date(11, 4)))
    }

    @Test
    fun `the window ends this Sunday from a Tuesday and a Friday`() {
        assertEquals(date(11, 3)..date(11, 8), todayWindow(date(11, 3)))
        assertEquals(date(11, 6)..date(11, 8), todayWindow(date(11, 6)))
    }

    @Test
    fun `the window is next week on a weekend`() {
        assertEquals(date(11, 9)..date(11, 15), todayWindow(date(11, 8)))
        assertEquals(date(11, 9)..date(11, 15), todayWindow(date(11, 7)))
    }

    @Test
    fun `the window can cross the new year`() =
        assertEquals(date(12, 31)..LocalDate.of(2027, 1, 3), todayWindow(date(12, 31)))

    @Test
    fun `tests stop at the window`() {
        // TODAY is Thursday 29 October, so the window ends on Sunday 1 November.
        val exams = listOf(exam(1, date(11, 2)), exam(2, date(11, 1)), exam(3, TODAY), exam(4, TODAY.minusDays(1)))

        assertEquals(listOf(3, 2), state(exams = exams).tests.map { it.id })
    }

    @Test
    fun `changes stop at the window`() {
        val inside = lesson(5, date(11, 1), status = LessonStatus.Cancelled)
        val after = lesson(6, date(11, 2), status = LessonStatus.Cancelled)

        assertEquals(listOf(5), state(listOf(first, inside, after)).changes.map { it.id })
    }

    @Test
    fun `new grades leave out read ones, newest first`() {
        val grades = listOf(
            grade(1, createdAt = TODAY.minusDays(8)),
            grade(2, createdAt = TODAY.minusDays(6)),
            grade(3, createdAt = TODAY.minusDays(2)),
            grade(4, createdAt = TODAY),
            grade(5, createdAt = TODAY.minusDays(1)),
        )

        assertEquals(listOf(4, 5, 2), state(grades = grades, read = setOf(3)).newGrades.map { it.id })
    }

    @Test
    fun `marking every grade read drops the chip`() {
        val grades = listOf(grade(1), grade(2))
        val before = state(listOf(first, second), at(7), grades = grades)
        val after = state(listOf(first, second), at(7), grades = grades, read = setOf(1, 2))

        assertEquals(listOf(TodayChip.Lessons, TodayChip.NewGrades), before.chips)
        assertEquals(listOf(TodayChip.Lessons), after.chips)
        assertEquals(TodayChip.Lessons, shownChip(TodayChip.NewGrades, after.chips))
        assertNull(shownChip(TodayChip.NewGrades, state(grades = grades, read = setOf(1, 2)).chips))
    }

    @Test
    fun `the holiday name is set on a day off`() {
        val holiday = DayOffEntity(1, "Wszystkich Świętych", TODAY.minusDays(1), TODAY)

        assertEquals("Wszystkich Świętych", state(listOf(tomorrow), daysOff = listOf(holiday)).holiday)
        assertNull(state(listOf(tomorrow)).holiday)
    }

    @Test
    fun `grades with no date are not new`() =
        assertTrue(state(grades = listOf(grade(1, createdAt = null))).newGrades.isEmpty())

    @Test
    fun `attendance leaves out presence`() {
        val rows = listOf(
            presence(1, AttendanceStatus.Present),
            presence(2, AttendanceStatus.Unmarked),
            presence(3, AttendanceStatus.Late),
            presence(4, AttendanceStatus.Absent, TODAY.minusDays(8)),
        )

        assertEquals(listOf(3), state(attendance = rows).attendance.map { it.id })
    }

    @Test
    fun `attendance shows new corrections and drops stale entries`() {
        val stale = presence(2, AttendanceStatus.Late, TODAY.minusDays(1))
        val corrected = presence(3, AttendanceStatus.Absent, TODAY.minusDays(3)).copy(observedChangeOn = TODAY)
        val today = presence(4, AttendanceStatus.Late)
        val state = todayUiState(
            emptyList(), emptyList(), emptyList(), listOf(stale, corrected, today),
            emptyList(), null, TODAY.atTime(12, 0), emptySet(),
        )
        assertEquals(listOf(4, 3), state.attendanceDays.flatMap { it.items }.map { it.id })
    }

    @Test
    fun `a lesson is current from its start until its end and only if it takes place`() {
        val maths = lesson(1, TODAY).copy(startTime = java.time.LocalTime.of(8, 0), endTime = java.time.LocalTime.of(8, 40))
        fun LessonEntity.at(hour: Int, minute: Int) = isCurrent(TODAY.atTime(hour, minute))

        assertEquals(listOf(false, true, true, false), listOf(maths.at(7, 59), maths.at(8, 0), maths.at(8, 39), maths.at(8, 40)))
        assertEquals(false, maths.copy(status = LessonStatus.Cancelled).at(8, 20))
        assertEquals(false, maths.isCurrent(TODAY.plusDays(1).atTime(8, 20)))
    }

    @Test
    fun `a lesson's progress needs both its times`() {
        val maths = lesson(1, TODAY).copy(startTime = java.time.LocalTime.of(8, 0), endTime = java.time.LocalTime.of(8, 40))

        assertEquals(0.5f, lessonProgress(maths, TODAY.atTime(8, 20))!!, 1e-6f)
        assertEquals(1f, lessonProgress(maths, TODAY.atTime(9, 0))!!, 0f)
        assertEquals(null, lessonProgress(maths.copy(endTime = null), TODAY.atTime(8, 20)))
    }

    @Test
    fun `changes leave out planned lessons`() {
        val cancelled = lesson(5, TODAY.plusDays(2), status = LessonStatus.Cancelled)
        val past = lesson(6, TODAY.minusDays(1), status = LessonStatus.Cancelled)
        val far = lesson(7, TODAY.plusDays(14), status = LessonStatus.Cancelled)

        assertEquals(listOf(5), state(listOf(first, cancelled, past, far)).changes.map { it.id })
    }

    @Test
    fun `an ended change is hidden`() {
        val ended = lesson(1, status = LessonStatus.Substituted, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))
        val running = lesson(2, status = LessonStatus.Substituted, start = LocalTime.of(8, 55), end = LocalTime.of(9, 40))

        assertEquals(listOf(2), state(listOf(ended, running), at(9)).changes.map { it.id })
        assertEquals(listOf(2), state(listOf(ended, running), at(8, 45)).changes.map { it.id })
    }

    @Test
    fun `a change without an end lasts the day`() {
        val untimed = lesson(1, status = LessonStatus.Changed, start = null, end = null)

        assertEquals(listOf(untimed), upcomingChanges(listOf(untimed), at(23, 59)))
        assertEquals(emptyList<LessonEntity>(), upcomingChanges(listOf(untimed), TODAY.plusDays(1).atStartOfDay()))
    }

    @Test
    fun `a change ending at 00 05 tomorrow stays tonight`() {
        val late = lesson(1, status = LessonStatus.Changed, start = LocalTime.of(23, 0), end = LocalTime.of(0, 5))

        assertEquals(listOf(late), state(listOf(late), at(23, 50)).changes)
        assertEquals(listOf(late), upcomingChanges(listOf(late), TODAY.plusDays(1).atTime(0, 3)))
        assertEquals(emptyList<LessonEntity>(), upcomingChanges(listOf(late), TODAY.plusDays(1).atTime(0, 5)))
    }

    @Test
    fun `a change running past midnight stays on Home after midnight under its own day`() {
        val late = lesson(1, status = LessonStatus.Changed, start = LocalTime.of(23, 0), end = LocalTime.of(0, 5))
        val earlier = lesson(2, status = LessonStatus.Cancelled)

        val state = state(listOf(late, earlier), TODAY.plusDays(1).atTime(0, 3))

        assertEquals(listOf(late), state.changes)
        assertEquals(listOf(TODAY), state.changeDays.map { it.date })
        assertTrue(state(listOf(late), TODAY.plusDays(1).atTime(0, 5)).changes.isEmpty())
    }

    @Test
    fun `a moved lesson with no new day stays`() {
        val moved = lesson(2, status = LessonStatus.Moved, start = LocalTime.of(10, 0), end = LocalTime.of(10, 45))

        assertEquals(listOf(moved), state(listOf(moved), at(9)).changes)
    }

    @Test
    fun `a moved lesson shows on its new day only`() {
        val friday = TODAY.plusDays(1)
        val source = lesson(2, status = LessonStatus.Moved).copy(movedTo = friday)
        val target = lesson(5, friday, status = LessonStatus.MovedHere).copy(id = 2, movedFrom = TODAY)

        val state = state(listOf(source, target), at(7))

        assertEquals(listOf(target), state.changes)
        assertEquals(listOf(friday), state.changeDays.map { it.date })
    }

    @Test
    fun `a lesson moved from a past day stays until it has run`() {
        val source = lesson(2, TODAY.minusDays(1), status = LessonStatus.Moved).copy(movedTo = TODAY)
        val target = lesson(5, status = LessonStatus.MovedHere, start = LocalTime.of(11, 50), end = LocalTime.of(12, 35))
            .copy(id = 2, movedFrom = TODAY.minusDays(1))

        assertEquals(listOf(target), state(listOf(source, target), at(12)).changes)
        assertTrue(state(listOf(source, target), at(12, 35)).changes.isEmpty())
    }

    @Test
    fun `a lesson moved past the window shows where it was`() {
        val later = date(11, 4)
        val source = lesson(2, status = LessonStatus.Moved).copy(movedTo = later)
        val target = lesson(5, later, status = LessonStatus.MovedHere).copy(id = 2, movedFrom = TODAY)

        assertEquals(listOf(source), state(listOf(source, target), at(7)).changes)
    }

    @Test
    fun `upcoming changes are today's move then tomorrow's cancellation`() {
        // The user's day: a lesson moved to today from tomorrow, a cancellation tomorrow and a substitution
        // that ended this morning.
        val tomorrow = TODAY.plusDays(1)
        val source = lesson(1, tomorrow, status = LessonStatus.Moved).copy(movedTo = TODAY)
        val target = lesson(8, status = LessonStatus.MovedHere, start = LocalTime.of(14, 25), end = LocalTime.of(15, 10))
            .copy(id = 1, movedFrom = tomorrow)
        val cancelled = lesson(2, tomorrow, status = LessonStatus.Cancelled)
        val substituted = lesson(3, status = LessonStatus.Substituted, start = LocalTime.of(9, 50), end = LocalTime.of(10, 35))

        val state = state(listOf(source, target, cancelled, substituted), at(11))

        assertEquals(listOf(target, cancelled), state.changes)
        assertEquals(listOf(TODAY to listOf(8), tomorrow to listOf(2)), state.changeDays.map { day -> day.date to day.items.map { it.position } })
        assertEquals(2, state.count(TodayChip.Changes))
    }

    @Test
    fun `an empty chip is hidden`() {
        val state = state(listOf(first, second), at(7), exams = emptyList(), grades = listOf(grade(1)))

        assertEquals(listOf(TodayChip.Lessons, TodayChip.NewGrades), state.chips)
    }

    @Test
    fun `a saved chip is kept while it has rows`() =
        assertEquals(TodayChip.Tests, shownChip(TodayChip.Tests, listOf(TodayChip.Lessons, TodayChip.Tests)))

    @Test
    fun `an emptied chip falls back to the first`() =
        assertEquals(TodayChip.Lessons, shownChip(TodayChip.Tests, listOf(TodayChip.Lessons)))

    @Test
    fun `no chips means none is shown`() = assertNull(shownChip(TodayChip.Tests, emptyList()))
}
