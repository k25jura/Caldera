package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.ui.calendar.DayMarks
import io.github.expressivevulcan.ui.calendar.dayMarks
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

sealed interface TimetablePage {
    data class Lessons(val lessons: List<LessonEntity>) : TimetablePage
    data class Holiday(val name: String) : TimetablePage
    data object NoLessons : TimetablePage
    data object Loading : TimetablePage
    data object NotLoaded : TimetablePage
}

data class TimetableUiState(
    val range: ClosedRange<LocalDate>,
    val initialDate: LocalDate,
    val today: LocalDate,
    val marks: Map<LocalDate, DayMarks>,
    val days: Map<LocalDate, List<LessonEntity>>,
    val monthsLoaded: Set<YearMonth>,
    val monthsFailed: Set<YearMonth>,
)

fun timetableUiState(
    lessons: List<LessonEntity>,
    exams: List<ExamEntity>,
    daysOff: List<DayOffEntity>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    monthsLoaded: Set<YearMonth>,
    monthsFailed: Set<YearMonth>,
): TimetableUiState {
    val days = lessons.groupBy { it.date }
    return TimetableUiState(
        range = range,
        initialDate = (days.keys.filter { it >= today }.minOrNull() ?: today).coerceIn(range.start, range.endInclusive),
        today = today,
        marks = dayMarks(lessons, exams, daysOff),
        days = days,
        monthsLoaded = monthsLoaded,
        monthsFailed = monthsFailed,
    )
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
