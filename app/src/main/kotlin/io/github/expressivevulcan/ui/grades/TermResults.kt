package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale

@Composable
fun TermResults(results: List<TermResult>, padding: PaddingValues, modifier: Modifier = Modifier) {
    if (results.isEmpty()) {
        PageMessage(stringResource(R.string.grades_empty), padding, modifier)
        return
    }
    val locale = rememberLocale()
    val none = stringResource(R.string.grades_no_value)
    LazyColumn(
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // No key: names can repeat, since a subject's real identity is its id.
        itemsIndexed(results) { index, result ->
            GroupRow(
                position = rowPosition(index, results.size),
                onClick = null,
                title = result.subject,
                subtitle = stringResource(
                    R.string.grades_result_line,
                    result.proposed ?: none,
                    result.final ?: none,
                    result.average?.let { decimal(it, locale, digits = 2) } ?: none,
                ),
            )
        }
    }
}
