package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.CountUpNumber
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PillDropdown
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.home.HomeEvent

private val ChipGap = 10.dp
private const val CHIP_WIDTH_SHARE = 0.42f

@Composable
fun GradesScreen(
    state: GradesUiState,
    contentPadding: PaddingValues,
    onEvent: (HomeEvent) -> Unit,
    onOpenSubject: (String) -> Unit,
    onOpenBehaviour: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val listPadding = PaddingValues(start = start, end = end, top = 8.dp, bottom = contentPadding.calculateBottomPadding())

    Column(modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Column(Modifier.padding(start = start, end = end)) {
            // Stays when a term has no grades, so the pupil can always switch back.
            AverageHeading(state, onSelectTerm = { onEvent(HomeEvent.SelectTerm(it)) })
            ViewSwitch(
                options = listOf(stringResource(R.string.grades_view_grades), stringResource(R.string.grades_view_results)),
                selected = view,
                onSelect = { view = it },
            )
        }
        ViewSwitchContent(view, Modifier.fillMaxWidth().weight(1f)) { shown ->
            if (shown == 0) {
                SubjectList(state, listPadding, onOpenSubject, onOpenBehaviour)
            } else {
                TermResults(state.results, listPadding)
            }
        }
    }
}

@Composable
private fun AverageHeading(state: GradesUiState, onSelectTerm: (Int) -> Unit, modifier: Modifier = Modifier) {
    val locale = rememberLocale()
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(start = 6.dp, top = 4.dp, bottom = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.grades_calculated), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.grades_may_differ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.average?.let { average ->
                CountUpNumber(
                    value = average,
                    formatted = { decimal(it, locale, digits = 2) },
                    style = MaterialTheme.typography.displayLarge,
                )
            }
        }
        TermPicker(state, onSelectTerm, Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun TermPicker(state: GradesUiState, onSelectTerm: (Int) -> Unit, modifier: Modifier = Modifier) {
    val selected = state.selectedTermId ?: return
    val options = state.terms.mapIndexed { index, term ->
        DropdownOption(term.id, stringResource(R.string.account_term_value, term.number ?: (index + 1)))
    }
    if (options.size > 1) {
        PillDropdown(selected, options, onSelectTerm, modifier)
    } else {
        options.firstOrNull()?.let {
            Text(
                text = it.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun SubjectList(
    state: GradesUiState,
    padding: PaddingValues,
    onOpenSubject: (String) -> Unit,
    onOpenBehaviour: () -> Unit,
) {
    if (state.subjects.isEmpty() && state.behaviour == null) {
        PageMessage(stringResource(R.string.grades_empty), padding)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(state.subjects, key = { _, subject -> subject.name }) { index, subject ->
            SubjectRow(subject, rowPosition(index, state.subjects.size), onClick = { onOpenSubject(subject.name) })
        }
        state.behaviour?.let { behaviour ->
            item(key = "behaviour") {
                GroupRow(
                    position = RowPosition.Only,
                    onClick = onOpenBehaviour,
                    title = stringResource(R.string.grades_behaviour),
                    subtitle = stringResource(R.string.grades_behaviour_total, behaviour.total),
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(ChipGap)) {
                            behaviour.latest.forEach { GradeText(it, color = null, small = true) }
                        }
                    },
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun SubjectRow(subject: SubjectGrades, position: RowPosition, onClick: () -> Unit) {
    val locale = rememberLocale()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Chips get a fixed share, so the name keeps its room however many or however wide they are.
        val chipBudget = maxWidth * CHIP_WIDTH_SHARE
        GroupRow(
            position = position,
            onClick = onClick,
            title = subject.name,
            subtitle = subject.average?.let { stringResource(R.string.grades_subject_average, decimal(it, locale, digits = 2)) },
            trailing = { ChipRow(subject.grades, Modifier.widthIn(max = chipBudget)) },
        )
    }
}

/** Shows as many chips as fit its width and counts the rest, in a chip that can no longer be squeezed out. */
@Composable
private fun ChipRow(grades: List<GradeEntity>, modifier: Modifier = Modifier) {
    val preview = chipPreview(grades)
    SubcomposeLayout(modifier) { constraints ->
        val gap = ChipGap.roundToPx()
        val free = Constraints()
        val chips = subcompose("chips") {
            preview.shown.forEach { GradeText(it.content, it.color, small = true) }
        }.map { it.measure(free) }
        val widestCount = subcompose("widest count") {
            GradeText(stringResource(R.string.grades_more, grades.size), color = null, small = true)
        }.first().measure(free)

        val count = visibleChipCount(chips.map { it.width }, gap, widestCount.width, constraints.maxWidth, grades.size)
        val hidden = grades.size - count
        val more = if (hidden > 0) {
            subcompose("count") {
                GradeText(stringResource(R.string.grades_more, hidden), color = null, small = true)
            }.first().measure(free)
        } else {
            null
        }

        val shown = chips.take(count) + listOfNotNull(more)
        val width = shown.sumOf { it.width } + gap * (shown.size - 1)
        layout(width.coerceAtMost(constraints.maxWidth), shown.maxOf { it.height }) {
            var x = 0
            shown.forEach { chip ->
                chip.placeRelative(x, 0)
                x += chip.width + gap
            }
        }
    }
}
