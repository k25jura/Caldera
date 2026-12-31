package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.ui.calendar.DayMarks
import io.github.expressivevulcan.ui.calendar.dayMarks
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

sealed interface TimetablePage {
    data class Lessons(val lessons: List<LessonEntity>) : TimetablePage
    data class Holiday(val name: String) : TimetablePage
    data object NoLessons : TimetablePage
    data object NoChanges : TimetablePage
    data object Loading : TimetablePage
    data object NotLoaded : TimetablePage
}

data class TimetableUiState(
    val range: ClosedRange<LocalDate>,
    val initialDate: LocalDate,
    val today: LocalDate,
    val now: LocalDateTime,
    val marks: Map<LocalDate, DayMarks>,
    val days: Map<LocalDate, List<LessonEntity>>,
    val monthsLoaded: Set<YearMonth>,
    val monthsFailed: Set<YearMonth>,
    val attendance: Map<Pair<LocalDate, Int>, AttendanceEntity> = emptyMap(),
)

fun timetableUiState(
    lessons: List<LessonEntity>,
    exams: List<ExamEntity>,
    daysOff: List<DayOffEntity>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    monthsLoaded: Set<YearMonth>,
    monthsFailed: Set<YearMonth>,
    attendance: List<AttendanceEntity> = emptyList(),
    now: LocalDateTime = today.atStartOfDay(),
): TimetableUiState {
    val days = lessons.withEvents(attendance).groupBy { it.date }.mapValues { (_, day) -> day.sortedBy { it.position } }
    return TimetableUiState(
        range = range,
        initialDate = (days.keys.filter { it >= today }.minOrNull() ?: today).coerceIn(range.start, range.endInclusive),
        today = today,
        now = now,
        marks = dayMarks(lessons, exams, daysOff),
        days = days,
        monthsLoaded = monthsLoaded,
        monthsFailed = monthsFailed,
        attendance = attendance.mapNotNull { row -> row.position?.let { (row.date to it) to row } }.toMap(),
    )
}

/**
 * VULCAN leaves an assembly or a school event out of the timetable and only marks it as attendance, so without
 * this the day would read as having no lessons.
 */
fun List<LessonEntity>.withEvents(attendance: List<AttendanceEntity>): List<LessonEntity> {
    val taken = mapTo(mutableSetOf()) { it.date to it.position }
    val events = attendance.mapNotNull { row ->
        val position = row.position ?: return@mapNotNull null
        if (!row.subjectName.isNullOrBlank() || row.title == null || !taken.add(row.date to position)) return@mapNotNull null
        LessonEntity(
            id = -row.id,
            date = row.date,
            startTime = row.startTime,
            endTime = row.endTime,
            position = position,
            subjectName = row.title,
            teacherName = row.teacherName,
            room = null,
            groupName = row.groupName,
            status = LessonStatus.Planned,
            note = null,
        )
    }
    return if (events.isEmpty()) this else this + events
}

fun TimetableUiState.attendanceFor(lesson: LessonEntity): AttendanceEntity? = attendance[lesson.date to lesson.position]

/** VULCAN's own rule isn't known. Attendance is entered once a lesson has happened, whatever its status. */
fun LessonEntity.isComplete(attendance: AttendanceEntity?): Boolean = takesPlace && attendance != null

/** A lesson with no end time has no moment to finish at, so it lasts its whole day. */
fun LessonEntity.isOver(now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    return when {
        date != today -> date < today
        else -> endTime?.let { it <= now.toLocalTime() } == true
    }
}

/** Going on at [now], which takes both its times to know. */
fun LessonEntity.isCurrent(now: LocalDateTime): Boolean {
    val start = startTime ?: return false
    val end = endTime ?: return false
    return takesPlace && date == now.toLocalDate() && start <= now.toLocalTime() && now.toLocalTime() < end
}

/**
 * A lesson that takes place is finished once its time has passed, and an [attendance] row says so too,
 * whatever the clock. This drives the tint and the status line; the check icon follows [isComplete].
 */
fun LessonEntity.isFinished(now: LocalDateTime, attendance: AttendanceEntity? = null): Boolean =
    takesPlace && (isOver(now) || attendance != null)

fun TimetableUiState.changesFor(date: LocalDate): TimetablePage = when (val page = pageFor(date)) {
    is TimetablePage.Lessons -> page.lessons.filter { it.status != LessonStatus.Planned }
        .takeIf { it.isNotEmpty() }
        ?.let { TimetablePage.Lessons(it) }
        ?: TimetablePage.NoChanges
    TimetablePage.NoLessons -> TimetablePage.NoChanges
    else -> page
}

/** A weekend never reads as failed: there is nothing to have failed to load. */
fun TimetableUiState.pageFor(date: LocalDate): TimetablePage {
    val month = YearMonth.from(date)
    val holiday = marks[date]?.holiday
    return when {
        date in days -> TimetablePage.Lessons(days.getValue(date))
        holiday != null -> TimetablePage.Holiday(holiday)
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY -> TimetablePage.NoLessons
        month in monthsFailed -> TimetablePage.NotLoaded
        month in monthsLoaded -> TimetablePage.NoLessons
        else -> TimetablePage.Loading
    }
}
