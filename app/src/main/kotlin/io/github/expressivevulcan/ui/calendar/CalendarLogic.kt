package io.github.expressivevulcan.ui.calendar

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

private const val DAYS_IN_WEEK = 7L
private const val YEAR_FALLBACK_MONTHS = 6L

data class DayMarks(
    val hasChange: Boolean = false,
    val hasTest: Boolean = false,
    val holiday: String? = null,
    /** The whole day off [holiday] belongs to, which can reach into other months. */
    val dayOff: DayOffRange? = null,
    /** The day's worst status, or null when nothing needs colouring. */
    val attendance: AttendanceStatus? = null,
    val hasUnread: Boolean = false,
)

/** A named day off, or a break of several days, from [start] to [end] inclusive. */
data class DayOffRange(val name: String, val start: LocalDate, val end: LocalDate)

/** Neighbouring days of one status in a week, as cell indexes. */
data class AttendanceRun(val first: Int, val last: Int, val status: AttendanceStatus)

// Worst first. VULCAN's colour for a partly absent day is unseen, so this order is the app's own.
val AttendanceSeverity = listOf(
    AttendanceStatus.Absent,
    AttendanceStatus.Late,
    AttendanceStatus.ExcusedLate,
    AttendanceStatus.Excused,
    AttendanceStatus.Exempt,
    AttendanceStatus.SchoolReason,
)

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
            marks[date] = marks[date].orEmpty().copy(
                holiday = dayOff.name,
                dayOff = DayOffRange(dayOff.name, dayOff.start, dayOff.end),
            )
        }
    }
    return marks
}

/**
 * The days off that touch [month], each once and in full even where it runs into another month, so a
 * break across the turn of a month reads the same on both. Ordered by their first day.
 */
fun dayOffRanges(month: YearMonth, marks: Map<LocalDate, DayMarks>): List<DayOffRange> =
    (1..month.lengthOfMonth())
        .mapNotNull { marks[month.atDay(it)]?.dayOff }
        .distinct()
        .sortedBy { it.start }

fun attendanceMarks(rows: List<AttendanceEntity>, daysOff: List<DayOffEntity>): Map<LocalDate, DayMarks> {
    val marks = HashMap(dayMarks(emptyList(), emptyList(), daysOff))
    rows.groupBy { it.date }.forEach { (date, day) ->
        val worst = AttendanceSeverity.firstOrNull { status -> day.any { it.status == status } } ?: return@forEach
        marks[date] = marks[date].orEmpty().copy(attendance = worst)
    }
    return marks
}

fun attendanceRuns(week: List<LocalDate>, marks: Map<LocalDate, DayMarks>): List<AttendanceRun> {
    val runs = mutableListOf<AttendanceRun>()
    week.forEachIndexed { index, date ->
        val status = marks[date]?.attendance ?: return@forEachIndexed
        val last = runs.lastOrNull()
        if (last != null && last.status == status && last.last == index - 1) {
            runs[runs.lastIndex] = last.copy(last = index)
        } else {
            runs += AttendanceRun(index, index, status)
        }
    }
    return runs
}

private fun DayMarks?.orEmpty() = this ?: DayMarks()

/** Where a week lands: today if the week holds it, else its Monday, or the first day still in [range]. */
fun weekLanding(monday: LocalDate, today: LocalDate, range: ClosedRange<LocalDate>): LocalDate? {
    val week = weekOf(monday)
    return when {
        week.none { it in range } -> null
        today in week && today in range -> today
        else -> week.first { it in range }
    }
}

/** The day to select after moving [direction] weeks from [selected], or null past the range's end. */
fun weekTarget(selected: LocalDate, direction: Int, today: LocalDate, range: ClosedRange<LocalDate>): LocalDate? =
    weekLanding(weekOf(selected).first().plusWeeks(direction.toLong()), today, range)

private const val HANDLE_EXPONENT = 1.6f

/** How far the sheet opens for a finger [pull] of 0..1: little at first, so the start resists. */
fun handleResponse(pull: Float): Float = pull.coerceIn(0f, 1f).pow(HANDLE_EXPONENT)

/** How fast the sheet opens per unit of finger speed at [pull], so a release keeps its speed along the curve. */
fun handleSlope(pull: Float): Float = HANDLE_EXPONENT * pull.coerceIn(0f, 1f).pow(HANDLE_EXPONENT - 1f)

/** The finger's pull that [handleResponse] turns into [expansion], so a grab mid-settle carries on from there. */
fun handlePull(expansion: Float): Float = expansion.coerceIn(0f, 1f).pow(1f / HANDLE_EXPONENT)

/** The page to snap to before animating, so a far jump slides the right way past no other pages. */
fun pageJump(from: Int, to: Int): Int = when {
    to > from -> to - 1
    to < from -> to + 1
    else -> from
}

/** How far the pager sits past [selectedPage], in pages, held to one page either way. */
fun pagerWeekOffset(currentPage: Int, offset: Float, selectedPage: Int): Float =
    pagerDayOffset(currentPage, offset, selectedPage, selectedPage)

/** The same for days: the week only moves while the pager crosses [monday] or [sunday], the selected week's edges. */
fun pagerDayOffset(currentPage: Int, offset: Float, monday: Int, sunday: Int): Float {
    val position = currentPage + offset
    return (position - sunday).coerceIn(0f, 1f) + (position - monday).coerceIn(-1f, 0f)
}

/** The whole page a scroll at [position] has reached past [selectedPage], or null while it is within one page. */
fun pagerStep(position: Float, selectedPage: Int): Int? = when {
    position - selectedPage >= 1f -> floor(position).toInt()
    selectedPage - position >= 1f -> ceil(position).toInt()
    else -> null
}

/** The selected row sits at the top when closed, and every row sits in its own place when open. */
fun morphRowY(row: Int, selectedRow: Int, rowHeight: Float, fraction: Float): Float =
    (row - (1 - fraction) * selectedRow) * rowHeight

/** Kept terms from past years stay cached, but must not read as this year's. Undated terms stay. */
fun termsOfYear(terms: List<PeriodEntity>, range: ClosedRange<LocalDate>): List<PeriodEntity> =
    terms.filter { term -> term.start?.let { it in range } != false }

fun schoolYear(account: AccountEntity, terms: List<PeriodEntity>, today: LocalDate): ClosedRange<LocalDate> {
    val start = account.journalStart ?: terms.mapNotNull { it.start }.minOrNull() ?: today.minusMonths(YEAR_FALLBACK_MONTHS)
    val end = account.journalEnd ?: terms.mapNotNull { it.end }.maxOrNull() ?: today.plusMonths(YEAR_FALLBACK_MONTHS)
    return start..end
}
