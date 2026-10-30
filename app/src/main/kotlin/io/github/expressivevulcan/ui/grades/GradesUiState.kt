package io.github.expressivevulcan.ui.grades

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.components.GradeTone
import java.text.Collator
import java.util.Locale

data class SubjectGrades(val name: String, val grades: List<GradeEntity>, val average: Double?)

data class GradesUiState(val average: Double?, val subjects: List<SubjectGrades>)

data class ChipPreview(val shown: List<GradeEntity>, val hiddenCount: Int)

private const val HIGH_GRADE = 4.5
private const val LOW_GRADE = 3.0

fun gradesUiState(grades: List<GradeEntity>): GradesUiState {
    val polish = Collator.getInstance(Locale.forLanguageTag("pl"))
    val subjects = grades
        .groupBy { it.subjectName }
        .map { (name, rows) -> SubjectGrades(name, rows, subjectAverage(rows)) }
        .sortedWith(compareBy(polish) { it.name })

    // A plain mean of subjects, so one with many grades does not dominate the overall figure.
    val averages = subjects.mapNotNull { it.average }
    return GradesUiState(average = averages.takeIf { it.isNotEmpty() }?.average(), subjects = subjects)
}

/** Null when no grade counts, as with only `+` or `nb` marks: unknown is not an average of 0. */
fun subjectAverage(grades: List<GradeEntity>): Double? {
    val usable = grades.filter { it.value != null && it.weight > 0 }
    if (usable.isEmpty()) return null
    return usable.sumOf { it.value!! * it.weight } / usable.sumOf { it.weight }
}

fun gradeTone(value: Double?): GradeTone = when {
    value == null -> GradeTone.Neutral
    value >= HIGH_GRADE -> GradeTone.High
    value < LOW_GRADE -> GradeTone.Low
    else -> GradeTone.Neutral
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

/** Expressive springs overshoot their target, and padding throws on a negative value. */
fun rowGap(animated: Dp): Dp = animated.coerceAtLeast(0.dp)

fun chipPreview(grades: List<GradeEntity>, max: Int = 4): ChipPreview =
    ChipPreview(shown = grades.take(max), hiddenCount = (grades.size - max).coerceAtLeast(0))
