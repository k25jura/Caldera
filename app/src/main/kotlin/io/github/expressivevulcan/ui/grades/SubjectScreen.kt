package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import java.math.BigDecimal

@Composable
fun SubjectScreen(state: SubjectUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SubPageScaffold(title = state.name, onBack = onBack, modifier = modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.termAverage != null || state.yearAverage != null) {
                item { Averages(state) }
            }
            if (state.grades.isNotEmpty()) {
                item {
                    RowGroup {
                        state.grades.forEachIndexed { index, grade ->
                            GradeRow(grade, rowPosition(index, state.grades.size))
                        }
                    }
                }
            }
            if (state.proposed != null || state.final != null) {
                item { TermGrades(state) }
            }
        }
    }
}

@Composable
private fun Averages(state: SubjectUiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)) {
        state.termAverage?.let { Average(it, stringResource(R.string.grades_term_average)) }
        state.yearAverage?.let { Average(it, stringResource(R.string.grades_year_average)) }
    }
}

@Composable
private fun Average(value: Double, label: String) {
    Column {
        Text(
            text = decimal(value, rememberLocale(), digits = 2),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GradeRow(grade: GradeEntity, position: RowPosition) {
    val weight = stringResource(R.string.grades_weight, BigDecimal.valueOf(grade.weight).stripTrailingZeros().toPlainString())
    val heading = listOfNotNull(grade.categoryName?.takeIf { it != grade.columnName && grade.columnName.isNotEmpty() }, weight)
    GroupRow(
        position = position,
        onClick = null,
        title = grade.columnName.ifEmpty { grade.categoryName.orEmpty() },
        subtitle = listOfNotNull(
            heading.joinToString(", "),
            grade.createdAt?.let { shortDate(it) },
            grade.comment?.takeIf { it.isNotBlank() },
        ).joinToString("\n"),
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                GradeText(grade.content, grade.color)
                grade.replacedContent?.let {
                    Text(
                        text = stringResource(R.string.grades_was, it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

@Composable
private fun TermGrades(state: SubjectUiState) {
    val rows = listOfNotNull(
        state.proposed?.let { stringResource(R.string.grades_proposed) to it },
        state.final?.let { stringResource(R.string.grades_final) to it },
    )
    RowGroup {
        rows.forEachIndexed { index, (label, value) ->
            GroupRow(
                position = rowPosition(index, rows.size),
                onClick = null,
                title = label,
                trailing = { GradeText(value, color = null) },
            )
        }
    }
}
