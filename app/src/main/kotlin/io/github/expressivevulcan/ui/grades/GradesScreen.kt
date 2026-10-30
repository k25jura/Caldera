package io.github.expressivevulcan.ui.grades

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.components.CountUpNumber
import io.github.expressivevulcan.ui.components.GradeChip
import io.github.expressivevulcan.ui.components.GradeTone
import io.github.expressivevulcan.ui.components.IconTile
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.TileCorner
import io.github.expressivevulcan.ui.components.pressScale
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import java.math.BigDecimal

private val GroupOuterCorner = 24.dp
private val GroupInnerCorner = 7.dp
private val CircleTileCorner = 21.dp
private val ChipGap = 5.dp
private const val CHIP_WIDTH_SHARE = 0.42f

@Composable
fun GradesScreen(state: GradesUiState, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    // Names, joined rather than a list, because a String saves across recreation with no custom saver.
    var expanded by rememberSaveable { mutableStateOf("") }
    val open = remember(expanded) { expanded.split(SEPARATOR).toSet() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        state.average?.let { average -> item { AverageHero(average) } }

        if (state.subjects.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.grades_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 32.dp, start = 10.dp),
                )
            }
        }

        itemsIndexed(state.subjects, key = { _, subject -> subject.name }) { index, subject ->
            SubjectRow(
                subject = subject,
                position = rowPosition(index, state.subjects.size),
                isExpanded = subject.name in open,
                onToggle = {
                    val names = if (subject.name in open) open - subject.name else open + subject.name
                    expanded = names.filter { it.isNotEmpty() }.joinToString(SEPARATOR)
                },
            )
        }
    }
}

private const val SEPARATOR = "\n"

@Composable
private fun AverageHero(average: Double, modifier: Modifier = Modifier) {
    val locale = rememberLocale()
    Column(modifier.padding(start = 6.dp, top = 4.dp, bottom = 14.dp)) {
        CountUpNumber(
            value = average,
            formatted = { decimal(it, locale, digits = 2) },
            style = MaterialTheme.typography.displayLarge,
        )
        Text(
            text = stringResource(R.string.grades_calculated),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SubjectRow(
    subject: SubjectGrades,
    position: RowPosition,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val isTop = position == RowPosition.First || position == RowPosition.Only
    val isBottom = position == RowPosition.Last || position == RowPosition.Only

    fun corner(outer: Boolean) = if (outer || isExpanded) GroupOuterCorner else GroupInnerCorner
    val topCorner by animateDpAsState(corner(isTop), motion.defaultSpatialSpec())
    val bottomCorner by animateDpAsState(corner(isBottom), motion.defaultSpatialSpec())
    val tileCorner by animateDpAsState(if (isExpanded) CircleTileCorner else TileCorner, motion.fastSpatialSpec())
    val gap by animateDpAsState(if (isExpanded) 5.dp else 0.dp, motion.defaultSpatialSpec())

    Column(
        modifier
            .padding(vertical = rowGap(gap))
            .pressScale(source)
            .fillMaxWidth()
            .clip(RoundedCornerShape(topCorner, topCorner, bottomCorner, bottomCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(source, null, role = Role.Button, onClick = onToggle),
    ) {
        SubjectHeader(subject, isExpanded, tileCorner)
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 16.dp),
            ) {
                subject.grades.forEach { GradeDetail(it) }
            }
        }
    }
}

@Composable
private fun SubjectHeader(subject: SubjectGrades, isExpanded: Boolean, tileCorner: Dp, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    val locale = rememberLocale()
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        // Chips get a fixed share, so the name keeps its room however many or however wide they are.
        val chipBudget = maxWidth * CHIP_WIDTH_SHARE
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconTile(R.drawable.ic_book, corner = tileCorner)
            Column(Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subject.average?.let {
                    Text(
                        text = stringResource(R.string.grades_subject_average, decimal(it, locale, digits = 2)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AnimatedVisibility(
                visible = !isExpanded,
                enter = fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
            ) {
                ChipRow(subject.grades, Modifier.widthIn(max = chipBudget))
            }
        }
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
            preview.shown.forEach { GradeChip(it.content, gradeTone(it.value)) }
        }.map { it.measure(free) }
        val widestCount = subcompose("widest count") {
            GradeChip(stringResource(R.string.grades_more, grades.size), GradeTone.Neutral)
        }.first().measure(free)

        val count = visibleChipCount(chips.map { it.width }, gap, widestCount.width, constraints.maxWidth, grades.size)
        val hidden = grades.size - count
        val more = if (hidden > 0) {
            subcompose("count") {
                GradeChip(stringResource(R.string.grades_more, hidden), GradeTone.Neutral)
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

@Composable
private fun GradeDetail(grade: GradeEntity, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        GradeChip(grade.content, gradeTone(grade.value), large = true)
        Column(Modifier.weight(1f)) {
            Text(
                text = grade.columnName.ifEmpty { grade.categoryName.orEmpty() },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = listOfNotNull(
                    stringResource(R.string.grades_weight, BigDecimal.valueOf(grade.weight).stripTrailingZeros().toPlainString()),
                    grade.createdAt?.let { shortDate(it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            grade.comment?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
