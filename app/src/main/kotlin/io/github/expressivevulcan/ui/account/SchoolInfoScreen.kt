package io.github.expressivevulcan.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.SchoolInfoEntity
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.shortDate
import java.time.LocalDate

/** What the school announced, newest day first. Rows with no date come last. */
fun schoolInfoByDate(rows: List<SchoolInfoEntity>): List<Pair<LocalDate?, List<SchoolInfoEntity>>> {
    val byDate = rows.groupBy { it.date }
    val dated = byDate.keys.filterNotNull().sortedDescending().map { it to byDate.getValue(it) }
    return dated + listOfNotNull(byDate[null]?.let { null to it })
}

@Composable
fun SchoolInfoScreen(rows: List<SchoolInfoEntity>, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val days = remember(rows) { schoolInfoByDate(rows) }
    SubPageScaffold(stringResource(R.string.account_school_info), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            days.forEach { (date, day) ->
                date?.let { item { SectionLabel(shortDate(it)) } }
                item {
                    RowGroup {
                        day.forEachIndexed { index, row ->
                            GroupRow(
                                position = rowPosition(index, day.size),
                                onClick = null,
                                title = row.topic,
                                subtitle = row.content,
                                titleMaxLines = 3,
                                indicator = RowIndicator.None,
                            )
                        }
                    }
                }
            }
        }
    }
}
