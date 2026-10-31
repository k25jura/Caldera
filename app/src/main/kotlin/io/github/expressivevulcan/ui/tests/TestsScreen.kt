package io.github.expressivevulcan.ui.tests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.shortDate

/** A plain list by deadline. The calendar and detail pages arrive with the full Tests page. */
@Composable
fun TestsScreen(state: TestsUiState, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (state.upcoming.isEmpty() && state.past.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.tests_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 32.dp, start = 10.dp),
                )
            }
        }
        testDays(state.upcoming)
        if (state.past.isNotEmpty()) {
            item { Text(stringResource(R.string.tests_past), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, start = 10.dp)) }
            testDays(state.past)
        }
    }
}

private fun LazyListScope.testDays(days: List<TestsDay>) {
    items(days, key = { it.date.toEpochDay() }) { day ->
        SectionLabel(shortDate(day.date))
        RowGroup {
            day.exams.forEachIndexed { index, exam ->
                GroupRow(
                    position = rowPosition(index, day.exams.size),
                    onClick = null,
                    title = exam.subjectName,
                    subtitle = listOf(exam.type, exam.description).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null },
                    leading = { RowIcon(R.drawable.ic_assignment) },
                )
            }
        }
    }
}
