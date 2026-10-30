package io.github.expressivevulcan.ui.attendance

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import java.time.LocalDate

data class AttendanceDay(val date: LocalDate, val rows: List<AttendanceEntity>)

data class AttendanceUiState(
    /** Null until a lesson is marked: nothing recorded is not the same as 0% attendance. */
    val percent: Double?,
    val present: Int,
    val late: Int,
    val absent: Int,
    val excused: Int,
    val days: List<AttendanceDay>,
)

private const val PERCENT = 100.0

/** Earlier terms stay in Room, so everything here is limited to [term] to match its caption. */
fun attendanceUiState(rows: List<AttendanceEntity>, term: PeriodEntity? = null): AttendanceUiState {
    val inTerm = rows.filter { row ->
        term?.start?.let { row.date >= it } != false && term?.end?.let { row.date <= it } != false
    }
    val counts = inTerm.groupingBy { it.status }.eachCount()
    val present = counts[AttendanceStatus.Present] ?: 0
    val late = (counts[AttendanceStatus.Late] ?: 0) + (counts[AttendanceStatus.ExcusedLate] ?: 0)
    val absent = counts[AttendanceStatus.Absent] ?: 0
    val excused = counts[AttendanceStatus.Excused] ?: 0
    val marked = present + late + absent + excused

    return AttendanceUiState(
        percent = if (marked > 0) (present + late) * PERCENT / marked else null,
        present = present,
        late = late,
        absent = absent,
        excused = excused,
        days = inTerm.groupBy { it.date }.map { (date, dayRows) -> AttendanceDay(date, dayRows) },
    )
}
