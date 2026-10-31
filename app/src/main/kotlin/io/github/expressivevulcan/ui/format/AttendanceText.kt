package io.github.expressivevulcan.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceStatus

@Composable
fun attendanceLabel(status: AttendanceStatus): String = stringResource(
    when (status) {
        AttendanceStatus.Present -> R.string.attendance_status_present
        AttendanceStatus.Absent -> R.string.attendance_status_absent
        AttendanceStatus.Excused -> R.string.attendance_status_excused
        AttendanceStatus.Late -> R.string.attendance_status_late
        AttendanceStatus.ExcusedLate -> R.string.attendance_status_excused_late
        AttendanceStatus.Exempt -> R.string.attendance_status_exempt
        AttendanceStatus.SchoolReason -> R.string.attendance_status_school_reason
        AttendanceStatus.Other -> R.string.attendance_status_other
        AttendanceStatus.Unmarked -> R.string.attendance_not_marked
    },
)
