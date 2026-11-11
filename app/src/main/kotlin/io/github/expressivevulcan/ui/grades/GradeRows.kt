package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import java.math.BigDecimal

/** Marks a grade whose red dot is showing, so a test can tell it from one that was already read. */
const val UNREAD_GRADE_TAG = "unread_grade"

@Composable
fun GradeRow(grade: GradeEntity, unread: Boolean, modifier: Modifier = Modifier) {
    val weight = stringResource(R.string.grades_weight, BigDecimal.valueOf(grade.weight).stripTrailingZeros().toPlainString())
    val heading = listOfNotNull(grade.categoryName?.takeIf { it != grade.columnName && grade.columnName.isNotEmpty() }, weight)
    GroupRow(
        position = RowPosition.Only,
        onClick = null,
        containerColor = Color.Transparent,
        title = grade.columnName.ifEmpty { grade.categoryName.orEmpty() },
        subtitle = listOfNotNull(
            heading.joinToString(", "),
            grade.createdAt?.let { shortDate(it) },
            grade.comment?.takeIf { it.isNotBlank() && !it.isOnlyThePercent(grade.percent) },
        ).joinToString("\n"),
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                GradeText(grade.content, grade.color, unread = unread)
                // Small lines under the mark: what a corrected grade was, and the percent the teacher entered.
                listOfNotNull(
                    grade.percent?.let { stringResource(R.string.grades_percent, it) },
                    grade.replacedContent?.let { stringResource(R.string.grades_was, it) },
                ).forEach {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        modifier = modifier.then(if (unread) Modifier.testTag(UNREAD_GRADE_TAG) else Modifier),
    )
}

/** VULCAN repeats a percent in the comment, which already shows under the mark. */
internal fun String.isOnlyThePercent(percent: String?): Boolean {
    fun bare(text: String) = text.filterNot { it.isWhitespace() || it in "()[]" }
    return percent != null && bare(this) == bare(percent)
}

/** A behaviour row looks like a grade: heading, comment and date, with its points at the end. No dots. */
@Composable
fun BehaviourRow(row: BehaviourGradeEntity, modifier: Modifier = Modifier) {
    GroupRow(
        position = RowPosition.Only,
        onClick = null,
        containerColor = Color.Transparent,
        title = row.columnName.orEmpty(),
        subtitle = listOfNotNull(
            row.comment?.takeIf { it.isNotBlank() },
            row.createdAt?.let { shortDate(it) },
        ).joinToString("\n"),
        trailing = { GradeText(row.content, color = null) },
        modifier = modifier,
    )
}

/** The term and year averages that open a subject, the only place a subject's average shows. */
@Composable
fun AveragesLine(term: Double?, year: Double?, modifier: Modifier = Modifier) {
    val locale = rememberLocale()
    val parts = listOfNotNull(
        term?.let { stringResource(R.string.grades_term_average) + " " + decimal(it, locale, digits = 2) },
        year?.let { stringResource(R.string.grades_year_average) + " " + decimal(it, locale, digits = 2) },
    )
    Text(
        text = parts.joinToString("  ·  "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
    )
}
