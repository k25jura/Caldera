package io.github.expressivevulcan.ui.attendance

import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.presence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttendanceUiStateTest {

    @Test
    fun `percent counts lates as present and skips unmarked and unknown lessons`() {
        val state = attendanceUiState(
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

        assertEquals(60.0, state.percent!!, 0.001)
        assertEquals(2, state.present)
        assertEquals(1, state.late)
        assertEquals(1, state.absent)
        assertEquals(1, state.excused)
    }

    @Test
    fun `percent is unknown rather than zero when nothing is marked`() {
        assertNull(attendanceUiState(listOf(presence(1, AttendanceStatus.Unmarked))).percent)
    }

    @Test
    fun `only the current term counts`() {
        val term = PeriodEntity(1, 2, isCurrent = true, start = TODAY.minusDays(10), end = TODAY.plusDays(10))
        val rows = listOf(
            presence(1, AttendanceStatus.Present, TODAY),
            presence(2, AttendanceStatus.Absent, TODAY.minusDays(10)),
            presence(3, AttendanceStatus.Absent, TODAY.minusDays(11)),
        )

        val state = attendanceUiState(rows, term)

        assertEquals(50.0, state.percent!!, 0.001)
        assertEquals(1, state.absent)
        assertEquals(listOf(TODAY, TODAY.minusDays(10)), state.days.map { it.date })
    }

    @Test
    fun `a term with no dates shows everything rather than nothing`() {
        val term = PeriodEntity(1, 1, isCurrent = true, start = null, end = null)

        assertEquals(1, attendanceUiState(listOf(presence(1, AttendanceStatus.Present)), term).present)
    }

    @Test
    fun `days keep room's newest first order`() {
        val days = attendanceUiState(
            listOf(presence(1, AttendanceStatus.Present), presence(2, AttendanceStatus.Present, TODAY.minusDays(1))),
        ).days

        assertEquals(listOf(TODAY, TODAY.minusDays(1)), days.map { it.date })
    }

    @Test
    fun `an excused late counts as late`() {
        val state = attendanceUiState(listOf(presence(1, AttendanceStatus.ExcusedLate), presence(2, AttendanceStatus.Absent)))

        assertEquals(1, state.late)
        assertEquals(50.0, state.percent!!, 0.0)
    }

    @Test
    fun `exempt and school reasons stay out of the percentage`() {
        val state = attendanceUiState(
            listOf(
                presence(1, AttendanceStatus.Present),
                presence(2, AttendanceStatus.Exempt),
                presence(3, AttendanceStatus.SchoolReason),
            ),
        )

        assertEquals(100.0, state.percent!!, 0.0)
    }
}
