package io.github.expressivevulcan.ui.attendance

import io.github.expressivevulcan.data.db.AttendanceStatus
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
    fun `days keep room's newest first order`() {
        val days = attendanceUiState(
            listOf(presence(1, AttendanceStatus.Present), presence(2, AttendanceStatus.Present, TODAY.minusDays(1))),
        ).days

        assertEquals(listOf(TODAY, TODAY.minusDays(1)), days.map { it.date })
    }
}
