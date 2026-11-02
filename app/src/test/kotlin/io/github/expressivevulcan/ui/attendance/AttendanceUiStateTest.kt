package io.github.expressivevulcan.ui.attendance

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.presence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AttendanceUiStateTest {

    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)
    private val october = YearMonth.of(2026, 10)
    private val saturday = LocalDate.of(2026, 10, 31)
    private val monday = LocalDate.of(2026, 10, 26)

    private fun state(
        rows: List<AttendanceEntity> = emptyList(),
        daysOff: List<DayOffEntity> = emptyList(),
        loaded: Set<YearMonth> = emptySet(),
        failed: Set<YearMonth> = emptySet(),
    ) = attendanceUiState(rows, emptyList(), daysOff, year, TODAY, loaded, failed)

    @Test
    fun `percent counts lates as present and skips unmarked and unknown lessons`() {
        val percent = attendancePercent(
            listOf(
                presence(1, AttendanceStatus.Present),
                presence(2, AttendanceStatus.Present),
                presence(3, AttendanceStatus.Late),
                presence(4, AttendanceStatus.Absent),
                presence(5, AttendanceStatus.Excused),
                presence(6, AttendanceStatus.Unmarked),
                presence(7, AttendanceStatus.Other),
            ),
        )

        assertEquals(60.0, percent!!, 0.001)
    }

    @Test
    fun `percent is unknown rather than zero when nothing is marked`() =
        assertNull(attendancePercent(listOf(presence(1, AttendanceStatus.Unmarked))))

    @Test
    fun `only the current term counts`() {
        val term = PeriodEntity(1, 1, true, TODAY.minusDays(5), TODAY.plusDays(5))

        val percent = attendancePercent(
            listOf(presence(1, AttendanceStatus.Present), presence(2, AttendanceStatus.Absent, TODAY.minusDays(9))),
            term,
        )

        assertEquals(100.0, percent!!, 0.001)
    }

    @Test
    fun `a term with no dates counts everything`() {
        val percent = attendancePercent(listOf(presence(1, AttendanceStatus.Present)), PeriodEntity(1, 1, true, null, null))

        assertEquals(100.0, percent!!, 0.001)
    }

    @Test
    fun `an excused late counts as late`() =
        assertEquals(100.0, attendancePercent(listOf(presence(1, AttendanceStatus.ExcusedLate)))!!, 0.001)

    @Test
    fun `exempt and school reasons stay out of the percentage`() {
        val percent = attendancePercent(
            listOf(
                presence(1, AttendanceStatus.Present),
                presence(2, AttendanceStatus.Exempt),
                presence(3, AttendanceStatus.SchoolReason),
            ),
        )

        assertEquals(100.0, percent!!, 0.001)
    }

    @Test
    fun `a day's entries run by lesson number`() {
        val state = state(listOf(presence(2, AttendanceStatus.Present), presence(1, AttendanceStatus.Late)))

        assertEquals(listOf(1, 2), (state.pageFor(TODAY) as AttendancePage.Entries).rows.map { it.position })
    }

    @Test
    fun `a holiday shows its name`() {
        val state = state(daysOff = listOf(DayOffEntity(1, "Święto", monday, monday)))

        assertEquals(AttendancePage.Holiday("Święto"), state.pageFor(monday))
    }

    @Test
    fun `a weekend reads as nothing marked, never as failed`() =
        assertEquals(AttendancePage.NothingMarked, state(failed = setOf(october)).pageFor(saturday))

    @Test
    fun `a day to come reads as nothing marked`() =
        assertEquals(AttendancePage.NothingMarked, state().pageFor(TODAY.plusDays(1)))

    @Test
    fun `a failed month says so`() = assertEquals(AttendancePage.NotLoaded, state(failed = setOf(october)).pageFor(monday))

    @Test
    fun `a month still loading says so`() = assertEquals(AttendancePage.Loading, state().pageFor(monday))

    @Test
    fun `a loaded month with nothing that day is nothing marked`() =
        assertEquals(AttendancePage.NothingMarked, state(loaded = setOf(october)).pageFor(monday))

    @Test
    fun `the legend lists a month's statuses, worst first, without presence`() {
        val state = state(
            listOf(
                presence(1, AttendanceStatus.Excused),
                presence(2, AttendanceStatus.Present),
                presence(3, AttendanceStatus.Absent),
                presence(4, AttendanceStatus.Late, LocalDate.of(2026, 11, 2)),
            ),
        )

        assertEquals(listOf(AttendanceStatus.Absent, AttendanceStatus.Excused), state.legend(october))
    }

    private fun month(month: Int, term: Int = 1, percent: Double? = 80.0, absences: Int = 0, justified: Int = 0) =
        PresenceMonthEntity(term, month, percent, absences, justified, 0, 0, 0, 0)

    private val term = PeriodEntity(1, 1, true, null, null)

    @Test
    fun `the headline comes from month 0 of the current term`() =
        assertEquals(74.42, attendanceYear(listOf(month(0, percent = 74.42), month(9)), term, 50.0).percent!!, 0.001)

    @Test
    fun `the calculation fills in when month 0 is missing`() =
        assertEquals(50.0, attendanceYear(listOf(month(9)), term, 50.0).percent!!, 0.001)

    @Test
    fun `month 0 of another term is not the headline`() =
        assertEquals(50.0, attendanceYear(listOf(month(0, term = 2, percent = 90.0)), term, 50.0).percent!!, 0.001)

    @Test
    fun `no figure at all stays unknown`() = assertNull(attendanceYear(emptyList(), term, null).percent)

    @Test
    fun `month 0 is not a month row`() =
        assertEquals(listOf(9), attendanceYear(listOf(month(0), month(9)), term, null).months.map { it.month })

    @Test
    fun `months run newest first across New Year`() = assertEquals(
        listOf(1, 12, 9),
        attendanceYear(listOf(month(9), month(12), month(1)), term, null).months.map { it.month },
    )

    @Test
    fun `a month in two terms adds up`() {
        val row = attendanceYear(
            listOf(month(1, term = 1, absences = 2, justified = 1), month(1, term = 2, absences = 1, justified = 3)),
            term,
            null,
        ).months.single()

        assertEquals(AttendanceMonth(1, allAbsences = 7, excused = 4, unexcused = 3, late = 0), row)
    }

    @Test
    fun `all absences add excused and unexcused`() = assertEquals(
        AttendanceMonth(9, allAbsences = 5, excused = 3, unexcused = 2, late = 0),
        attendanceYear(listOf(month(9, absences = 2, justified = 3)), term, null).months.single(),
    )

    @Test
    fun `late adds both kinds`() {
        val row = PresenceMonthEntity(1, 9, null, 0, 0, 1, 2, 0, 0)

        assertEquals(3, attendanceYear(listOf(row), term, null).months.single().late)
    }

    @Test
    fun `present comes from the month's rows`() {
        val rows = List(3) { presence(it + 1, AttendanceStatus.Present, LocalDate.of(2026, 10, 5)) }
        val month = attendanceYear(listOf(month(10)), term, null, rows, year, setOf(YearMonth.of(2026, 10))).months.single()

        assertEquals(3, month.present)
    }

    @Test
    fun `a month not loaded yet has an unknown present count, and so has the total`() {
        val state = attendanceYear(listOf(month(10), month(9)), term, null, emptyList(), year, setOf(YearMonth.of(2026, 10)))

        assertEquals(listOf(0, null), state.months.map { it.present })
        assertNull(state.total.present)
    }

    @Test
    fun `only a month past New Year shows its year`() {
        val state = attendanceYear(listOf(month(1), month(12)), term, null, emptyList(), LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 6, 30))

        assertEquals(listOf(2027, null), state.months.map { it.yearShown })
    }

    @Test
    fun `the total adds every month`() {
        val total = AttendanceYear(null, listOf(AttendanceMonth(9, 3, 2, 1, 4, 10), AttendanceMonth(10, 1, 1, 0, 2, 20))).total

        assertEquals(AttendanceMonth(0, 4, 3, 1, 6, 30), total)
    }

    @Test
    fun `the months so far stop at today and at the year's end`() {
        val range = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 6, 30)

        assertEquals(
            listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11)),
            monthsSoFar(range, LocalDate.of(2026, 11, 2)),
        )
        assertEquals(YearMonth.of(2027, 6), monthsSoFar(range, LocalDate.of(2027, 8, 1)).last())
    }

    @Test
    fun `a month number the calendar doesn't have is left out`() =
        assertEquals(listOf(9), attendanceYear(listOf(month(9), month(13)), term, null).months.map { it.month })

    @Test
    fun `a row finds its lesson by date and position`() {
        val lesson = lesson(3)
        val state = attendanceUiState(emptyList(), listOf(lesson), emptyList(), year, TODAY, emptySet(), emptySet())

        assertEquals(lesson, state.lessonFor(presence(3, AttendanceStatus.Present)))
        assertNull(state.lessonFor(presence(4, AttendanceStatus.Present)))
    }

    private val trip = lesson(5, status = LessonStatus.Cancelled, tripName = "Wycieczka")

    private fun withTrip(rows: List<AttendanceEntity> = emptyList()) =
        attendanceUiState(rows, listOf(trip), emptyList(), year, TODAY, emptySet(), emptySet())

    @Test
    fun `a trip shows as a present row named after the trip`() {
        val row = (withTrip().pageFor(TODAY) as AttendancePage.Entries).rows.single()

        assertEquals("Wycieczka", row.subjectName)
        assertEquals(AttendanceStatus.Present, row.status)
        assertEquals(5, row.position)
    }

    @Test
    fun `a trip on a day to come shows nothing`() {
        val future = lesson(5, TODAY.plusDays(1), status = LessonStatus.Cancelled, tripName = "Wycieczka")
        val state = attendanceUiState(emptyList(), listOf(future), emptyList(), year, TODAY, emptySet(), emptySet())

        assertEquals(AttendancePage.NothingMarked, state.pageFor(TODAY.plusDays(1)))
    }

    @Test
    fun `a holiday shows its name over a trip on the same day`() {
        val holiday = DayOffEntity(1, "Wszystkich Świętych", TODAY, TODAY)
        val state = attendanceUiState(emptyList(), listOf(trip), listOf(holiday), year, TODAY, emptySet(), emptySet())

        assertEquals(AttendancePage.Holiday("Wszystkich Świętych"), state.pageFor(TODAY))
    }

    @Test
    fun `trip rows don't count towards totals`() {
        val state = withTrip(listOf(presence(1, AttendanceStatus.Absent)))
        val rows = (state.pageFor(TODAY) as AttendancePage.Entries).rows

        assertEquals(listOf(1, 5), rows.map { it.position })
        assertEquals(AttendanceStatus.Absent, state.marks.getValue(TODAY).attendance)
        assertEquals(listOf(AttendanceStatus.Absent), state.legend(YearMonth.from(TODAY)))
        assertEquals(0.0, attendancePercent(listOf(presence(1, AttendanceStatus.Absent), presence(2, AttendanceStatus.Absent)))!!, 0.001)
        assertNull(withTrip().marks[TODAY]?.attendance)
    }

    @Test
    fun `a real attendance row wins over a trip in the same slot`() {
        val rows = (withTrip(listOf(presence(5, AttendanceStatus.Late))).pageFor(TODAY) as AttendancePage.Entries).rows

        assertEquals(listOf(AttendanceStatus.Late), rows.map { it.status })
    }

    @Test
    fun `a trip row opens its lesson`() {
        val state = withTrip()
        val row = (state.pageFor(TODAY) as AttendancePage.Entries).rows.single()

        assertEquals(trip, state.lessonFor(row))
    }
}
