package io.github.expressivevulcan.ui.calendar

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.presence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CalendarLogicTest {

    private val day = LocalDate.of(2026, 11, 2)
    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)

    private val week = weekOf(LocalDate.of(2026, 10, 12))

    private fun marks(vararg days: Pair<Int, AttendanceStatus>) =
        days.associate { (index, status) -> week[index] to DayMarks(attendance = status) }

    private fun row(id: Int, status: AttendanceStatus) = presence(id, status, day)

    @Test
    fun `the worst status marks the day`() = assertEquals(
        AttendanceStatus.Absent,
        attendanceMarks(listOf(row(1, AttendanceStatus.Excused), row(2, AttendanceStatus.Absent)), emptyList())[day]?.attendance,
    )

    @Test
    fun `a day of plain presence has no colour`() =
        assertNull(attendanceMarks(listOf(row(1, AttendanceStatus.Present)), emptyList())[day]?.attendance)

    @Test
    fun `late outranks excused late`() = assertEquals(
        AttendanceStatus.Late,
        attendanceMarks(listOf(row(1, AttendanceStatus.ExcusedLate), row(2, AttendanceStatus.Late)), emptyList())[day]?.attendance,
    )

    @Test
    fun `attendance marks keep holidays`() = assertEquals(
        "Święto",
        attendanceMarks(emptyList(), listOf(DayOffEntity(1, "Święto", day, day)))[day]?.holiday,
    )

    @Test
    fun `neighbouring days of one status join`() = assertEquals(
        listOf(AttendanceRun(0, 1, AttendanceStatus.Excused)),
        attendanceRuns(week, marks(0 to AttendanceStatus.Excused, 1 to AttendanceStatus.Excused)),
    )

    @Test
    fun `different statuses stay apart`() = assertEquals(
        listOf(AttendanceRun(0, 0, AttendanceStatus.Excused), AttendanceRun(1, 1, AttendanceStatus.Absent)),
        attendanceRuns(week, marks(0 to AttendanceStatus.Excused, 1 to AttendanceStatus.Absent)),
    )

    @Test
    fun `a gap splits a run`() = assertEquals(
        listOf(AttendanceRun(0, 0, AttendanceStatus.Late), AttendanceRun(2, 2, AttendanceStatus.Late)),
        attendanceRuns(week, marks(0 to AttendanceStatus.Late, 2 to AttendanceStatus.Late)),
    )

    @Test
    fun `a week with no marks has no runs`() = assertEquals(emptyList<AttendanceRun>(), attendanceRuns(week, emptyMap()))

    @Test
    fun `only this school year's terms count`() {
        val lastYear = PeriodEntity(1, 1, false, LocalDate.of(2025, 9, 1), LocalDate.of(2026, 1, 31))
        val thisYear = PeriodEntity(2, 1, true, LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31))
        val undated = PeriodEntity(3, 2, false, null, null)

        assertEquals(listOf(thisYear, undated), termsOfYear(listOf(lastYear, thisYear, undated), year))
    }

    @Test
    fun `the next week lands on Monday`() =
        assertEquals(LocalDate.of(2026, 11, 9), weekTarget(LocalDate.of(2026, 11, 4), 1, TODAY, year))

    @Test
    fun `the previous week lands on Monday too`() = assertEquals(
        LocalDate.of(2026, 10, 19),
        weekTarget(LocalDate.of(2026, 10, 28), -1, LocalDate.of(2026, 12, 1), year),
    )

    @Test
    fun `a week containing today lands on today`() =
        assertEquals(TODAY, weekTarget(TODAY.plusWeeks(1), -1, TODAY, year))

    @Test
    fun `a week starting before the range lands on its first day`() =
        assertEquals(year.start, weekTarget(LocalDate.of(2026, 9, 9), -1, TODAY, year))

    @Test
    fun `a week past the range goes nowhere`() =
        assertNull(weekTarget(LocalDate.of(2027, 8, 31), 1, TODAY, year))

    @Test
    fun `a far jump forwards starts one page short`() = assertEquals(19, pageJump(10, 20))

    @Test
    fun `a far jump backwards starts one page short`() = assertEquals(11, pageJump(20, 10))

    @Test
    fun `a neighbouring page needs no jump`() = assertEquals(10, pageJump(10, 11))

    @Test
    fun `the same page needs no jump`() = assertEquals(10, pageJump(10, 10))

    private fun exam(deadline: LocalDate) = ExamEntity(1, "Matematyka", "Sprawdzian", "", deadline, null, null, null)

    private fun account(start: LocalDate? = null, end: LocalDate? = null) = AccountEntity(
        pupilId = 1,
        pupilName = "J",
        schoolName = null,
        classDisplay = null,
        unitId = 1,
        unitSymbol = "s",
        restUrl = "",
        tenantUrl = "",
        isSample = false,
        journalStart = start,
        journalEnd = end,
    )

    @Test
    fun `a month starting on Monday with 28 days has four rows`() {
        assertEquals(4, monthGrid(YearMonth.of(2027, 2)).size)
    }

    @Test
    fun `a month running over six weeks has six rows`() {
        assertEquals(6, monthGrid(YearMonth.of(2026, 8)).size)
    }

    @Test
    fun `every row is a Monday-first week`() {
        monthGrid(YearMonth.of(2026, 11)).forEach { week ->
            assertEquals(7, week.size)
            assertEquals(DayOfWeek.MONDAY, week.first().dayOfWeek)
        }
    }

    @Test
    fun `the first row reaches back into the previous month`() {
        assertEquals(LocalDate.of(2026, 10, 26), monthGrid(YearMonth.of(2026, 11)).first().first())
    }

    @Test
    fun `the week crosses a year end`() {
        assertEquals(LocalDate.of(2027, 1, 3), weekOf(LocalDate.of(2026, 12, 30)).last())
    }

    @Test
    fun `a planned lesson marks nothing`() {
        assertTrue(dayMarks(listOf(lesson(1, day)), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `a cancelled lesson marks a change`() {
        val marks = dayMarks(listOf(lesson(1, day, status = LessonStatus.Cancelled)), emptyList(), emptyList())

        assertTrue(marks.getValue(day).hasChange)
        assertFalse(marks.getValue(day).hasTest)
    }

    @Test
    fun `a test marks its deadline`() {
        assertTrue(dayMarks(emptyList(), listOf(exam(day)), emptyList()).getValue(day).hasTest)
    }

    @Test
    fun `a holiday marks every day it spans`() {
        val marks = dayMarks(emptyList(), emptyList(), listOf(DayOffEntity(1, "Przerwa", day, day.plusDays(2))))

        assertEquals("Przerwa", marks.getValue(day).holiday)
        assertEquals("Przerwa", marks.getValue(day.plusDays(2)).holiday)
        assertNull(marks[day.plusDays(3)])
    }

    @Test
    fun `closed puts the selected row at the top`() {
        assertEquals(0f, morphRowY(3, 3, 48f, 0f))
    }

    @Test
    fun `open puts each row at its own place`() {
        assertEquals(144f, morphRowY(3, 3, 48f, 1f))
        assertEquals(0f, morphRowY(0, 3, 48f, 1f))
    }

    @Test
    fun `the school year comes from the journal`() {
        val year = schoolYear(account(day, day.plusDays(9)), emptyList(), day)

        assertEquals(day, year.start)
        assertEquals(day.plusDays(9), year.endInclusive)
    }

    @Test
    fun `without a journal it comes from the terms`() {
        val terms = listOf(
            PeriodEntity(1, 1, false, day, day.plusDays(1)),
            PeriodEntity(2, 2, true, day.plusDays(2), day.plusDays(3)),
        )

        val year = schoolYear(account(), terms, day)

        assertEquals(day, year.start)
        assertEquals(day.plusDays(3), year.endInclusive)
    }

    @Test
    fun `without either it is six months each way`() {
        val year = schoolYear(account(), emptyList(), day)

        assertEquals(day.minusMonths(6), year.start)
        assertEquals(day.plusMonths(6), year.endInclusive)
    }

    @Test
    fun `the handle gives nothing at the ends of the pull and less than a straight line between`() {
        assertEquals(0f, handleResponse(0f), 0f)
        assertEquals(1f, handleResponse(1f), 0f)
        assertTrue(handleResponse(0.5f) < 0.5f)
    }

    @Test
    fun `the slope is the handle response's derivative`() {
        listOf(0.1f, 0.5f, 0.9f).forEach { pull ->
            val step = 0.001f
            val measured = (handleResponse(pull + step) - handleResponse(pull - step)) / (2 * step)
            assertEquals(measured, handleSlope(pull), 0.01f)
        }
        assertEquals(0f, handleSlope(0f), 0f)
    }

    @Test
    fun `the pull is recovered from the response`() {
        listOf(0f, 0.2f, 0.5f, 0.8f, 1f).forEach { pull ->
            assertEquals(pull, handlePull(handleResponse(pull)), 0.001f)
        }
    }

    @Test
    fun `the week offset follows the pager`() = assertEquals(0.25f, pagerWeekOffset(5, 0.25f, 5), 0f)

    @Test
    fun `the week offset stops one week either side`() {
        assertEquals(1f, pagerWeekOffset(9, 0f, 5), 0f)
        assertEquals(-1f, pagerWeekOffset(1, 0f, 5), 0f)
    }

    @Test
    fun `a day pager moves the week only across its edges`() {
        assertEquals(0f, pagerDayOffset(12, 0.5f, 10, 16), 0f)
        assertEquals(0.25f, pagerDayOffset(16, 0.25f, 10, 16), 0f)
        assertEquals(-0.25f, pagerDayOffset(9, 0.75f, 10, 16), 0f)
        assertEquals(1f, pagerDayOffset(17, 0f, 10, 16), 0f)
    }

    @Test
    fun `a scroll steps the selection only past a whole page`() {
        assertNull(pagerStep(5.5f, 5))
        assertNull(pagerStep(4.5f, 5))
        assertEquals(6, pagerStep(6f, 5))
        assertEquals(7, pagerStep(7.2f, 5))
        assertEquals(3, pagerStep(2.6f, 5))
    }

    @Test
    fun `the week offset carries across the page flip`() =
        assertEquals(pagerWeekOffset(5, 0.5f, 5), pagerWeekOffset(6, -0.5f, 5), 0f)

    private fun rangesIn(month: YearMonth, vararg daysOff: DayOffEntity) =
        dayOffRanges(month, dayMarks(emptyList(), emptyList(), daysOff.toList()))

    @Test
    fun `a single day off has one date`() = assertEquals(
        listOf(DayOffRange("Święto", day, day)),
        rangesIn(YearMonth.of(2026, 11), DayOffEntity(1, "Święto", day, day)),
    )

    @Test
    fun `a break shows its range once`() = assertEquals(
        listOf(DayOffRange("Ferie", LocalDate.of(2027, 1, 19), LocalDate.of(2027, 1, 30))),
        rangesIn(YearMonth.of(2027, 1), DayOffEntity(1, "Ferie", LocalDate.of(2027, 1, 19), LocalDate.of(2027, 1, 30))),
    )

    @Test
    fun `a range crossing months shows in full in both`() {
        val winter = DayOffEntity(1, "Ferie", LocalDate.of(2027, 1, 19), LocalDate.of(2027, 2, 1))
        val full = listOf(DayOffRange("Ferie", winter.start, winter.end))
        assertEquals(full, rangesIn(YearMonth.of(2027, 1), winter))
        assertEquals(full, rangesIn(YearMonth.of(2027, 2), winter))
    }

    @Test
    fun `ranges are ordered by start`() = assertEquals(
        listOf("Wszystkich Świętych", "Niepodległość"),
        rangesIn(
            YearMonth.of(2026, 11),
            DayOffEntity(2, "Niepodległość", LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 11)),
            DayOffEntity(1, "Wszystkich Świętych", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1)),
        ).map { it.name },
    )

    @Test
    fun `two breaks with one name stay apart`() = assertEquals(
        2,
        rangesIn(
            YearMonth.of(2026, 11),
            DayOffEntity(1, "Dzień wolny", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 2)),
            DayOffEntity(2, "Dzień wolny", LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10)),
        ).size,
    )
}
