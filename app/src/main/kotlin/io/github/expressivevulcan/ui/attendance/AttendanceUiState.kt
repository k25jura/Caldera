package io.github.expressivevulcan.ui.attendance

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.isAbsence
import io.github.expressivevulcan.ui.calendar.AttendanceSeverity
import io.github.expressivevulcan.ui.calendar.DayMarks
import io.github.expressivevulcan.ui.calendar.attendanceMarks
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

sealed interface AttendancePage {
    data class Entries(val rows: List<AttendanceEntity>) : AttendancePage
    data class Holiday(val name: String) : AttendancePage
    data object NothingMarked : AttendancePage
    data object Loading : AttendancePage
    data object NotLoaded : AttendancePage
}

data class AttendanceUiState(
    val range: ClosedRange<LocalDate>,
    val initialDate: LocalDate,
    val today: LocalDate,
    val marks: Map<LocalDate, DayMarks>,
    val days: Map<LocalDate, List<AttendanceEntity>>,
    val lessons: Map<Pair<LocalDate, Int>, LessonEntity>,
    val monthsLoaded: Set<YearMonth>,
    val monthsFailed: Set<YearMonth>,
    val year: AttendanceYear = AttendanceYear(null, emptyList()),
)

fun attendanceUiState(
    rows: List<AttendanceEntity>,
    lessons: List<LessonEntity>,
    daysOff: List<DayOffEntity>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    monthsLoaded: Set<YearMonth>,
    monthsFailed: Set<YearMonth>,
    year: AttendanceYear = AttendanceYear(null, emptyList()),
): AttendanceUiState = AttendanceUiState(
    range = range,
    initialDate = today.coerceIn(range.start, range.endInclusive),
    today = today,
    marks = attendanceMarks(rows, daysOff),
    days = (rows + tripRows(rows, lessons, today)).groupBy { it.date }.mapValues { (_, day) -> day.sortedBy { it.position } },
    lessons = lessons.associateBy { it.date to it.position },
    monthsLoaded = monthsLoaded,
    monthsFailed = monthsFailed,
    year = year,
)

/**
 * VULCAN shows a trip as a present lesson, though it sends no attendance for it. These rows are for display
 * only: they stay out of [AttendanceUiState.marks] and of [attendancePercent], which read the real rows.
 * A trip still to come is not present yet, so only those up to [today] show.
 */
private fun tripRows(rows: List<AttendanceEntity>, lessons: List<LessonEntity>, today: LocalDate): List<AttendanceEntity> {
    val marked = rows.mapNotNull { row -> row.position?.let { row.date to it } }.toSet()
    return lessons
        .filter { it.tripName != null && it.date <= today && (it.date to it.position) !in marked }
        .distinctBy { it.date to it.position }
        .map { trip ->
            AttendanceEntity(
                id = -trip.id,
                date = trip.date,
                position = trip.position,
                subjectName = trip.tripName,
                topic = null,
                teacherName = trip.teacherName,
                presenceName = null,
                presenceSymbol = null,
                status = AttendanceStatus.Present,
                startTime = trip.startTime,
                endTime = trip.endTime,
                groupName = trip.groupName,
            )
        }
}

/** A weekend or a day to come never reads as failed: there is nothing to have failed to load. */
fun AttendanceUiState.pageFor(date: LocalDate): AttendancePage {
    val month = YearMonth.from(date)
    val holiday = marks[date]?.holiday
    return when {
        holiday != null -> AttendancePage.Holiday(holiday)
        date in days -> AttendancePage.Entries(days.getValue(date))
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY -> AttendancePage.NothingMarked
        date > today -> AttendancePage.NothingMarked
        month in monthsFailed -> AttendancePage.NotLoaded
        month in monthsLoaded -> AttendancePage.NothingMarked
        else -> AttendancePage.Loading
    }
}

fun AttendanceUiState.lessonFor(row: AttendanceEntity): LessonEntity? =
    row.position?.let { lessons[row.date to it] }

/** The statuses to explain for [month], worst first. Presence explains itself. */
fun AttendanceUiState.legend(month: YearMonth): List<AttendanceStatus> {
    val seen = days.filterKeys { YearMonth.from(it) == month }.values.flatten().map { it.status }.toSet()
    return AttendanceSeverity.filter { it in seen }
}

private const val PERCENT = 100.0

/** Earlier terms stay in Room, so everything here is limited to [term]. Null until a lesson is marked. */
fun attendancePercent(rows: List<AttendanceEntity>, term: PeriodEntity? = null): Double? {
    val counts = rows
        .filter { row -> term?.start?.let { row.date >= it } != false && term?.end?.let { row.date <= it } != false }
        .groupingBy { it.status }
        .eachCount()
    fun count(vararg statuses: AttendanceStatus) = statuses.sumOf { counts[it] ?: 0 }
    val attended = count(AttendanceStatus.Present, AttendanceStatus.Late, AttendanceStatus.ExcusedLate)
    val marked = attended + counts.filterKeys { it.isAbsence }.values.sum()
    return if (marked > 0) attended * PERCENT / marked else null
}
