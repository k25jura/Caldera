package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.LessonEntity
import java.time.LocalDate

data class TimetableDay(val date: LocalDate, val lessons: List<LessonEntity>)

data class TimetableUiState(val days: List<TimetableDay>, val initialDayIndex: Int)

fun timetableUiState(lessons: List<LessonEntity>, today: LocalDate): TimetableUiState {
    val days = lessons.groupBy { it.date }.map { (date, rows) -> TimetableDay(date, rows) }
    val upcoming = days.indexOfFirst { it.date >= today }
    return TimetableUiState(days, initialDayIndex = if (upcoming >= 0) upcoming else days.lastIndex.coerceAtLeast(0))
}
