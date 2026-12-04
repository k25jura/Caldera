package io.github.expressivevulcan.ui.grades

import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import java.text.Collator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

data class SubjectGrades(
    val name: String,
    val grades: List<GradeEntity>,
    val average: Double?,
    val yearAverage: Double? = null,
    val unread: Set<Int> = emptySet(),
)

data class TermOption(val id: Int, val number: Int?)

data class TermResult(val subject: String, val proposed: String?, val final: String?)

data class BehaviourSummary(val total: Int, val rows: List<BehaviourGradeEntity>)

data class GradesUiState(
    val average: Double?,
    val subjects: List<SubjectGrades>,
    val terms: List<TermOption> = emptyList(),
    val selectedTermId: Int? = null,
    val results: List<TermResult> = emptyList(),
    val behaviour: BehaviourSummary? = null,
    val unreadBehaviour: Set<String> = emptySet(),
)

data class ChipPreview(val shown: List<GradeEntity>, val hiddenCount: Int)

private operator fun PeriodEntity.contains(date: LocalDate) =
    (start == null || date >= start) && (end == null || date <= end)

/** How long a grade stays new, counted from the day it was given: younger than this many days. */
const val UNREAD_DAYS = 7L

/** A grade with no date can't be called new, so it counts as read. */
fun GradeEntity.isUnread(read: Set<Int>, today: LocalDate): Boolean {
    val given = createdAt ?: return false
    return id !in read && ChronoUnit.DAYS.between(given, today) in 0 until UNREAD_DAYS
}
private val LEADING_NUMBER = Regex("^[+-]?\\d+")

/** The number VULCAN leads a row with, such as `10p`. A row without one adds nothing. */
fun behaviourPoints(content: String): Int = LEADING_NUMBER.find(content.trim())?.value?.toIntOrNull() ?: 0

fun gradesUiState(
    grades: List<GradeEntity>,
    terms: List<PeriodEntity> = emptyList(),
    selectedTerm: PeriodEntity? = null,
    summaries: List<TermSummaryEntity> = emptyList(),
    behaviour: List<BehaviourGradeEntity> = emptyList(),
    allGrades: List<GradeEntity> = emptyList(),
    lessons: List<LessonEntity> = emptyList(),
    read: Set<Int> = emptySet(),
    today: LocalDate = LocalDate.MIN,
): GradesUiState {
    val polish = Collator.getInstance(Locale.forLanguageTag("pl"))
    val subjects = grades
        .groupBy { it.subjectName }
        .map { (name, rows) ->
            SubjectGrades(
                name = name,
                grades = rows,
                average = subjectAverage(rows),
                yearAverage = subjectAverage(allGrades.filter { it.subjectName == name }),
                unread = rows.filter { it.isUnread(read, today) }.map { it.id }.toSet(),
            )
        }
        .sortedWith(compareBy(polish) { it.name })

    // A plain mean of subjects, so one with many grades does not dominate the overall figure.
    val averages = subjects.mapNotNull { it.average }
    // VULCAN lists every subject, so one with no summary yet still gets a row, from its grades or its plan.
    // Only planned lessons count, so a cancelled lesson, which is how a trip arrives, adds no subject.
    val summaryNames = summaries.map { it.subjectName }.toSet()
    val planned = lessons
        .filter { it.status == LessonStatus.Planned && selectedTerm != null && it.date in selectedTerm }
        .mapNotNull { it.subjectName?.takeIf(String::isNotBlank) }
    val extras = (subjects.map { it.name } + planned)
        .distinct()
        .filter { it !in summaryNames }
        .sortedWith(polish)
    return GradesUiState(
        average = averages.takeIf { it.isNotEmpty() }?.average(),
        subjects = subjects,
        terms = terms.map { TermOption(it.id, it.number) },
        selectedTermId = selectedTerm?.id,
        results = summaries.sortedBy { it.position }.map { TermResult(it.subjectName, it.proposed, it.final) } +
            extras.map { TermResult(it, null, null) },
        behaviour = behaviour.takeIf { it.isNotEmpty() }?.let { rows ->
            BehaviourSummary(
                total = rows.sumOf { behaviourPoints(it.content) },
                rows = rows,
            )
        },
    )
}

/** Null when no grade counts, as with only `+` or `nb` marks: unknown is not an average of 0. */
fun subjectAverage(grades: List<GradeEntity>): Double? {
    val usable = grades.filter { it.value != null && it.weight > 0 }
    if (usable.isEmpty()) return null
    return usable.sumOf { it.value!! * it.weight } / usable.sumOf { it.weight }
}

/**
 * How many of the measured chips fit in [maxWidth]. Unless all [total] grades fit, room is kept for
 * the chip that counts the rest. One always shows, so a very wide grade is still seen.
 */
fun visibleChipCount(widths: List<Int>, gap: Int, moreWidth: Int, maxWidth: Int, total: Int): Int {
    fun rowWidth(count: Int) = widths.take(count).sum() + gap * (count - 1)

    if (widths.size == total && rowWidth(total) <= maxWidth) return total
    return (widths.size downTo 1).firstOrNull { rowWidth(it) + gap + moreWidth <= maxWidth } ?: 1
}

fun chipPreview(grades: List<GradeEntity>, max: Int = 4): ChipPreview =
    ChipPreview(shown = grades.take(max), hiddenCount = (grades.size - max).coerceAtLeast(0))

/** A subject's place in the list, where the open one at [open] splits the rows around it into two groups. */
fun subjectPosition(index: Int, count: Int, open: Int): RowPosition {
    val opensGroup = index == 0 || index - 1 == open
    val closesGroup = index == count - 1 || index + 1 == open
    return when {
        opensGroup && closesGroup -> RowPosition.Only
        opensGroup -> RowPosition.First
        closesGroup -> RowPosition.Last
        else -> RowPosition.Middle
    }
}
