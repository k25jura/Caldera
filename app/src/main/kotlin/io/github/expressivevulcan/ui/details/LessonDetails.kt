package io.github.expressivevulcan.ui.details

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.ui.components.DetailRow
import io.github.expressivevulcan.ui.components.DetailSheet
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.format.lessonTime
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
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
    subject = lesson.title,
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
    teacher = lesson.teacherName,
    replaced = lesson.plannedSubject,
    topic = attendance?.topic,
)

/** For a past lesson that fell outside the cached timetable. */
fun lessonDetails(attendance: AttendanceEntity) = LessonDetails(
    subject = attendance.subjectName,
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
    teacher = attendance.teacherName,
    topic = attendance.topic,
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
            details.topic?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_topic), it) },
            when {
                details.position != null && time != null -> stringResource(R.string.lesson_number_time, details.position, time)
                else -> time
            }?.let { DetailRow(stringResource(R.string.detail_time), it) },
            DetailRow(
                stringResource(R.string.detail_status),
                listOfNotNull(
                    state,
                    details.movedDate?.let { shortDate(it) },
                    details.replaced?.let { stringResource(R.string.lesson_replaced, it) },
                ).joinToString(", "),
            ),
            details.reason?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_reason), it) },
            details.attendance?.let {
                DetailRow(stringResource(R.string.detail_attendance), details.presenceName ?: attendanceLabel(it))
            },
            details.room?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_room), it) },
            details.teacher?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_teacher), it) },
        ),
        onDismiss = onDismiss,
    )
}
