package io.github.expressivevulcan.ui.details

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.lessonTopic
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.data.properName
import io.github.expressivevulcan.ui.components.DetailRow
import io.github.expressivevulcan.ui.components.DetailSheet
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.format.lessonTime
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.ui.theme.attendanceStyle
import java.time.LocalDate
import java.time.LocalTime

/** A lesson whose sheet is showing, and the row it grew from. */
data class OpenLesson(val details: LessonDetails, val anchor: Rect)

enum class LessonState { Planned, TookPlace, Cancelled, Substituted, Moved }

data class LessonDetails(
    val subject: String?,
    val date: LocalDate,
    val position: Int?,
    val start: LocalTime?,
    val end: LocalTime?,
    val state: LessonState,
    val movedDate: LocalDate?,
    val reason: String?,
    val attendance: AttendanceStatus?,
    val presenceName: String?,
    val room: String?,
    val teacher: String?,
    /** The planned lesson a substitute stands in for, shown after its status. */
    val replaced: String? = null,
    /** What the lesson covered, which only attendance records. */
    val topic: String? = null,
)

fun lessonDetails(lesson: LessonEntity, attendance: AttendanceEntity?) = LessonDetails(
    subject = lesson.title?.takeIf { it.isNotBlank() } ?: attendance?.title,
    date = lesson.date,
    position = lesson.position.takeIf { it > 0 },
    start = lesson.startTime,
    end = lesson.endTime,
    state = when (if (lesson.tripName != null) LessonStatus.Planned else lesson.status) {
        LessonStatus.Cancelled -> LessonState.Cancelled
        LessonStatus.Substituted -> LessonState.Substituted
        LessonStatus.Moved, LessonStatus.MovedHere -> LessonState.Moved
        LessonStatus.Planned, LessonStatus.Changed -> if (attendance != null) LessonState.TookPlace else LessonState.Planned
    },
    movedDate = lesson.movedTo ?: lesson.movedFrom,
    // A trip says its own name and nothing more, so its note would only repeat it.
    reason = lesson.note.takeIf { lesson.tripName == null },
    attendance = attendance?.status,
    presenceName = attendance?.presenceName,
    room = lesson.room,
    teacher = lesson.teacherName?.let(::properName),
    replaced = lesson.plannedSubject,
    topic = attendance?.lessonTopic,
)

/** For a past lesson that fell outside the cached timetable. */
fun lessonDetails(attendance: AttendanceEntity) = LessonDetails(
    subject = attendance.title,
    date = attendance.date,
    position = attendance.position,
    start = attendance.startTime,
    end = attendance.endTime,
    state = LessonState.TookPlace,
    movedDate = null,
    reason = null,
    attendance = attendance.status,
    presenceName = attendance.presenceName,
    room = null,
    teacher = attendance.teacherName?.let(::properName),
    topic = attendance.lessonTopic,
)

@Composable
fun LessonSheet(details: LessonDetails, anchor: Rect, onDismiss: () -> Unit) {
    val time = lessonTime(details.start, details.end)
    val state = stringResource(
        when (details.state) {
            LessonState.Planned -> R.string.lesson_planned
            LessonState.TookPlace -> R.string.lesson_took_place
            LessonState.Cancelled -> R.string.lesson_cancelled
            LessonState.Substituted -> R.string.lesson_substituted
            LessonState.Moved -> R.string.lesson_moved
        },
    )
    DetailSheet(
        anchor = anchor,
        title = details.subject.orEmpty(),
        subtitle = dayDescription(details.date, rememberLocale()),
        rows = listOfNotNull(
            details.topic?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_topic), it, R.drawable.ic_menu_book) },
            when {
                details.position != null && time != null -> stringResource(R.string.lesson_number_time, details.position, time)
                else -> time
            }?.let { DetailRow(stringResource(R.string.detail_time), it, R.drawable.ic_schedule) },
            DetailRow(
                stringResource(R.string.detail_status),
                listOfNotNull(
                    state,
                    details.movedDate?.let { shortDate(it) },
                    details.replaced?.let { stringResource(R.string.lesson_replaced, it) },
                ).joinToString(", "),
                when (details.state) {
                    LessonState.Planned -> R.drawable.ic_event_note
                    LessonState.TookPlace -> R.drawable.ic_check_circle
                    LessonState.Cancelled -> R.drawable.ic_cancel
                    LessonState.Substituted -> R.drawable.ic_sync
                    LessonState.Moved -> R.drawable.ic_forward
                },
                when (details.state) {
                    LessonState.Planned, LessonState.TookPlace -> Color.Unspecified
                    LessonState.Cancelled -> MaterialTheme.colorScheme.error
                    LessonState.Substituted, LessonState.Moved -> LocalAppTokens.current.onChangeContainer
                },
            ),
            details.reason?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_reason), it, R.drawable.ic_info) },
            details.attendance?.let {
                val style = attendanceStyle(it)
                DetailRow(stringResource(R.string.detail_attendance), details.presenceName ?: attendanceLabel(it), style.icon, style.color)
            },
            details.room?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_room), it, R.drawable.ic_door) },
            details.teacher?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_teacher), it, R.drawable.ic_person) },
        ),
        onDismiss = onDismiss,
    )
}
