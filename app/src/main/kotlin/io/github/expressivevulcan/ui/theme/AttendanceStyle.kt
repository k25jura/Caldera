package io.github.expressivevulcan.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceStatus

data class AttendanceStyle(@DrawableRes val icon: Int, val color: Color)

@Composable
@ReadOnlyComposable
fun attendanceStyle(status: AttendanceStatus): AttendanceStyle {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    return when (status) {
        AttendanceStatus.Present -> AttendanceStyle(R.drawable.ic_check_circle, tokens.attendancePresent)
        AttendanceStatus.Absent -> AttendanceStyle(R.drawable.ic_cancel, scheme.error)
        AttendanceStatus.Excused -> AttendanceStyle(R.drawable.ic_task_alt, tokens.attendanceExcused)
        AttendanceStatus.Late -> AttendanceStyle(R.drawable.ic_schedule, tokens.attendanceLate)
        AttendanceStatus.ExcusedLate -> AttendanceStyle(R.drawable.ic_more_time, tokens.attendanceExcusedLate)
        AttendanceStatus.Exempt -> AttendanceStyle(R.drawable.ic_do_not_disturb_on, scheme.secondary)
        AttendanceStatus.SchoolReason -> AttendanceStyle(R.drawable.ic_school, scheme.tertiary)
        AttendanceStatus.Other -> AttendanceStyle(R.drawable.ic_help, scheme.onSurfaceVariant)
        AttendanceStatus.Unmarked -> AttendanceStyle(R.drawable.ic_radio_button_unchecked, scheme.onSurfaceVariant)
    }
}

/** A readable day number on a filled pill of [fill]. */
fun onAttendanceFill(fill: Color): Color = readableOn(Color.White, fill, Color.Black, ON_FILL_CONTRAST)

private const val ON_FILL_CONTRAST = 4.5f
