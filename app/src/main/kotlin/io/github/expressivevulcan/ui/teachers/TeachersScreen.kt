package io.github.expressivevulcan.ui.teachers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.shell.initialsOf

/**
 * The teachers named on this pupil's lessons and grades, then the rest of the school's staff. A section
 * shows only when it has rows, so a school list that has not synced is never read as an empty school.
 */
@Composable
fun TeachersScreen(lists: TeacherLists, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(lists, query) { lists.search(query) }
    SubPageScaffold(stringResource(R.string.tab_teachers), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.teachers_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().testTag("teachers_search"),
                )
            }
            if (shown.yours.isEmpty() && shown.others.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.teachers_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            section(R.string.teachers_yours, shown.yours)
            section(R.string.teachers_everyone, shown.others)
        }
    }
}

private fun LazyListScope.section(title: Int, rows: List<TeacherRow>) {
    if (rows.isEmpty()) return
    item { SectionLabel(stringResource(title)) }
    item {
        RowGroup {
            rows.forEachIndexed { index, teacher -> TeacherItem(teacher, rowPosition(index, rows.size)) }
        }
    }
}

@Composable
private fun TeacherItem(teacher: TeacherRow, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = teacher.name,
        subtitle = teacher.subjects.joinToString(", ").ifEmpty { teacher.role },
        leading = { AccountAvatar(initialsOf(teacher.name), null, 40.dp) },
        indicator = RowIndicator.None,
    )
}
