package io.github.expressivevulcan.ui.tests

import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.ui.calendar.DayMarks
import io.github.expressivevulcan.ui.calendar.weekOf
import java.time.LocalDate

data class TestsDay(val date: LocalDate, val exams: List<ExamEntity>)

data class TestsUiState(
    val range: ClosedRange<LocalDate>,
    val initialDate: LocalDate,
    val today: LocalDate,
    val marks: Map<LocalDate, DayMarks>,
    /** Keyed by each week's Monday. */
    val weeks: Map<LocalDate, List<TestsDay>>,
)

fun testsUiState(
    exams: List<ExamEntity>,
    marks: Map<LocalDate, DayMarks>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
): TestsUiState = TestsUiState(
    range = range,
    initialDate = today.coerceIn(range.start, range.endInclusive),
    today = today,
    marks = marks,
    weeks = exams
        .groupBy { it.deadline }
        .map { (date, rows) -> TestsDay(date, rows) }
        .sortedBy { it.date }
        .groupBy { weekOf(it.date).first() },
)

/** Which of a week's [days] to scroll to for [selected]: that day, the next with tests, or the last. */
fun headerFor(days: List<TestsDay>, selected: LocalDate): Int? {
    if (days.isEmpty()) return null
    return days.indexOfFirst { it.date >= selected }.takeIf { it >= 0 } ?: days.lastIndex
}
