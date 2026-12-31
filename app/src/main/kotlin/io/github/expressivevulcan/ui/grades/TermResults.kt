package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.rowPosition

private val GradeColumn = 92.dp

@Composable
fun TermResults(results: List<TermResult>, padding: PaddingValues, modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState()) {
    Arrival(results.isEmpty(), kind = { it }) { empty ->
        if (empty) {
            PageMessage(stringResource(R.string.grades_empty), padding, modifier, icon = R.drawable.ic_star)
            return@Arrival
        }
        LazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            item { ResultsHeader() }
            // No key: names can repeat, since a subject's real identity is its id.
            itemsIndexed(results) { index, result ->
                GroupRow(
                    position = rowPosition(index, results.size),
                    onClick = null,
                    title = result.subject,
                    // A long name wraps instead of narrowing the grade columns.
                    titleMaxLines = Int.MAX_VALUE,
                    trailing = {
                        ResultGrade(result.proposed, MaterialTheme.colorScheme.onSurfaceVariant)
                        ResultGrade(result.final, MaterialTheme.colorScheme.primary)
                    },
                )
            }
        }
    }
}

/** Lines up with the rows below: the same inset and gap, and the grade columns of the same width. */
@Composable
private fun ResultsHeader() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        HeaderCell(stringResource(R.string.grades_subject), Modifier.weight(1f), TextAlign.Start)
        HeaderCell(stringResource(R.string.grades_proposed), Modifier.width(GradeColumn), TextAlign.Center)
        HeaderCell(stringResource(R.string.grades_final), Modifier.width(GradeColumn), TextAlign.Center)
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier, align: TextAlign) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        // One line that shrinks to fit, so a long header never splits mid-word.
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
        modifier = modifier,
    )
}

@Composable
private fun ResultGrade(content: String?, tint: Color) {
    if (content == null) {
        Text(
            text = stringResource(R.string.grades_no_value),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(GradeColumn),
        )
    } else {
        GradeText(content, color = null, modifier = Modifier.width(GradeColumn), small = true, tint = tint)
    }
}
