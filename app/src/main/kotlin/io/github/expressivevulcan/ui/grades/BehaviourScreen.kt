package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.shortDate

/** Null [summary] when a term with no rows is selected behind this page. */
@Composable
fun BehaviourScreen(summary: BehaviourSummary?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SubPageScaffold(title = stringResource(R.string.grades_behaviour), onBack = onBack, modifier = modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            summary?.let { behaviour ->
                item {
                    Text(
                        text = stringResource(R.string.grades_behaviour_total, behaviour.total),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
                    )
                }
                item {
                    RowGroup {
                        behaviour.rows.forEachIndexed { index, row ->
                            GroupRow(
                                position = rowPosition(index, behaviour.rows.size),
                                onClick = null,
                                title = row.columnName.orEmpty(),
                                subtitle = listOfNotNull(
                                    row.comment?.takeIf { it.isNotBlank() },
                                    row.createdAt?.let { shortDate(it) },
                                ).joinToString("\n"),
                                trailing = { GradeText(row.content, color = null) },
                            )
                        }
                    }
                }
            }
        }
    }
}
