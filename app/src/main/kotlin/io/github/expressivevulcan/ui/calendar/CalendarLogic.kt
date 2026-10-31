package io.github.expressivevulcan.ui.calendar

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private const val DAYS_IN_WEEK = 7L
private const val YEAR_FALLBACK_MONTHS = 6L

data class DayMarks(val hasChange: Boolean = false, val hasTest: Boolean = false, val holiday: String? = null)

/** Monday first in every language, because the app follows the Polish school week. */
fun weekOf(date: LocalDate): List<LocalDate> {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(DAYS_IN_WEEK.toInt()) { monday.plusDays(it.toLong()) }
}

/** The whole weeks that show [month], from the week of its first day to the week of its last. */
fun monthGrid(month: YearMonth): List<List<LocalDate>> =
    generateSequence(weekOf(month.atDay(1))) { week -> weekOf(week.first().plusDays(DAYS_IN_WEEK)) }
        .takeWhile { it.first() <= month.atEndOfMonth() }
        .toList()

fun dayMarks(lessons: List<LessonEntity>, exams: List<ExamEntity>, daysOff: List<DayOffEntity>): Map<LocalDate, DayMarks> {
    val marks = HashMap<LocalDate, DayMarks>()
    lessons.filter { it.status != LessonStatus.Planned }.forEach { lesson ->
        marks[lesson.date] = marks[lesson.date].orEmpty().copy(hasChange = true)
    }
    exams.forEach { exam -> marks[exam.deadline] = marks[exam.deadline].orEmpty().copy(hasTest = true) }
    daysOff.forEach { dayOff ->
        generateSequence(dayOff.start) { it.plusDays(1) }.takeWhile { it <= dayOff.end }.forEach { date ->
            marks[date] = marks[date].orEmpty().copy(holiday = dayOff.name)
        }
    }
    return marks
}

private fun DayMarks?.orEmpty() = this ?: DayMarks()

/** The selected row sits at the top when closed, and every row sits in its own place when open. */
fun morphRowY(row: Int, selectedRow: Int, rowHeight: Float, fraction: Float): Float =
    (row - (1 - fraction) * selectedRow) * rowHeight

fun schoolYear(account: AccountEntity, terms: List<PeriodEntity>, today: LocalDate): ClosedRange<LocalDate> {
    val start = account.journalStart ?: terms.mapNotNull { it.start }.minOrNull() ?: today.minusMonths(YEAR_FALLBACK_MONTHS)
    val end = account.journalEnd ?: terms.mapNotNull { it.end }.maxOrNull() ?: today.plusMonths(YEAR_FALLBACK_MONTHS)
    return start..end
}
