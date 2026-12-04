package io.github.expressivevulcan.ui.grades

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.github.expressivevulcan.R
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import io.github.expressivevulcan.ui.components.ReviewWhenVisible
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PageHeading
import io.github.expressivevulcan.ui.components.PillDropdown
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.ViewSwitchGap
import io.github.expressivevulcan.ui.components.bottomCorner
import io.github.expressivevulcan.ui.components.topCorner
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.home.HomeEvent

private val ChipGap = 10.dp
private const val CHIP_WIDTH_SHARE = 0.42f
private const val FOLLOW_MILLIS = 1_000L
private const val HALF_LUMINANCE = 0.5f
private val OpenGap = 9.dp

/** The key of the Behaviour row among the open rows, kept apart from any subject's name. */
const val BEHAVIOUR_KEY = "behaviour"

/**
 * [openSubject] is a subject's name or [BEHAVIOUR_KEY], and the screen's owner keeps it so Today can set it.
 * [revealRequest] is a counter the owner raises each time Today asks to show that subject: the screen then
 * leaves Term results and scrolls to the subject again, even if it was already open.
 */
@Composable
fun GradesScreen(
    state: GradesUiState,
    openSubject: String?,
    onOpenSubject: (String?) -> Unit,
    contentPadding: PaddingValues,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    revealRequest: Int = 0,
    autoReviewPreviews: Boolean = false,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    // A request is answered once, so coming back to this tab later keeps the view the pupil left it on.
    var answered by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(revealRequest) {
        if (revealRequest != answered) {
            answered = revealRequest
            view = 0
        }
    }
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val listPadding = PaddingValues(start = start, end = end, bottom = contentPadding.calculateBottomPadding())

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
        // The gap goes above the views' clip, not into the lists, or a scrolled list would touch the switch.
        ViewSwitchContent(view, Modifier.fillMaxWidth().weight(1f).padding(top = ViewSwitchGap)) { shown ->
            if (shown == 0) {
                SubjectList(state, openSubject, onOpenSubject, listPadding, onEvent, revealRequest, autoReviewPreviews = autoReviewPreviews && shown == view)
            } else {
                TermResults(state.results, listPadding)
            }
        }
    }
}

@Composable
private fun AverageHeading(state: GradesUiState, onSelectTerm: (Int) -> Unit, modifier: Modifier = Modifier) {
    val locale = rememberLocale()
    PageHeading(
        title = stringResource(R.string.grades_calculated),
        value = state.average?.let { decimal(it, locale, digits = 2) },
        note = stringResource(R.string.grades_may_differ),
        trailing = { TermPicker(state, onSelectTerm) },
        modifier = modifier.padding(start = 6.dp, top = 4.dp, bottom = 10.dp),
    )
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
    openSubject: String?,
    onOpenSubject: (String?) -> Unit,
    padding: PaddingValues,
    onEvent: (HomeEvent) -> Unit,
    revealRequest: Int,
    autoReviewPreviews: Boolean,
) {
    Arrival(state.subjects.isEmpty() && state.behaviour == null, kind = { it }) { empty ->
        if (empty) {
            PageMessage(stringResource(R.string.grades_empty), padding)
            return@Arrival
        }
        val listState = rememberLazyListState()
        val visibleSubjects by remember(listState) {
            derivedStateOf {
                if (listState.isScrollInProgress) emptySet()
                else listState.layoutInfo.run {
                    visibleItemsInfo.filter { it.offset >= viewportStartOffset && it.offset + it.size <= viewportEndOffset }
                        .map { it.key }.toSet()
                }
            }
        }
        val openIndex = when {
            openSubject == null -> -1
            openSubject == BEHAVIOUR_KEY -> if (state.behaviour != null) state.subjects.size else -1
            else -> state.subjects.indexOfFirst { it.name == openSubject }
        }
        // The ids shown with a dot while the subject is open, though the state reports them read by then.
        // It lives as long as the subject stays open, so a rotation or another tab does not drop them.
        var held by rememberSaveable(openSubject) { mutableStateOf(emptyList<Int>()) }
        var scrolledTo by rememberSaveable { mutableStateOf<String?>(null) }
        var revealSeen by rememberSaveable { mutableIntStateOf(revealRequest) }
        // Waits for the row to exist, because Today can ask for a subject before the term's grades have loaded.
        // Once per opening, so coming back to the list keeps the position the pupil scrolled to.
        // A new reveal request counts as a new opening, so a subject that is already open scrolls into view again.
        LaunchedEffect(openSubject, openIndex >= 0, revealRequest) {
            if (openSubject == null || revealRequest != revealSeen) scrolledTo = null
            revealSeen = revealRequest
            if (openIndex >= 0 && scrolledTo != openSubject) {
                scrolledTo = openSubject
                if (!listState.isFullyVisible(openIndex)) listState.animateScrollToItem(openIndex)
                listState.followExpansion(openIndex)
            }
        }
        fun toggle(key: String) = onOpenSubject(if (openSubject == key) null else key)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(state.subjects, key = { _, subject -> subject.name }) { index, subject ->
                SubjectItem(
                    subject = subject,
                    position = subjectPosition(index, state.subjects.size, openIndex),
                    open = openSubject == subject.name,
                    held = held.toSet(),
                    onHold = { held = (held + it).distinct() },
                    onToggle = { toggle(subject.name) },
                    onEvent = onEvent,
                    reviewPreview = autoReviewPreviews && subject.name in visibleSubjects,
                )
            }
            state.behaviour?.let { behaviour ->
                item(key = BEHAVIOUR_KEY) {
                    val open = openSubject == BEHAVIOUR_KEY
                    LaunchedEffect(open, state.unreadBehaviour) {
                        if (open && state.unreadBehaviour.isNotEmpty()) onEvent(HomeEvent.MarkUpdatesRead(state.unreadBehaviour))
                    }
                    BehaviourItem(behaviour, open, onToggle = { toggle(BEHAVIOUR_KEY) }, Modifier.padding(top = 10.dp), unread = state.unreadBehaviour.isNotEmpty())
                }
            }
        }
    }
}

/**
 * While the item at [index] grows open, scrolls the least that keeps its end in view, or its header at
 * the top when it is taller than the list. Stops once the expansion has had time to settle, or on a drag.
 */
private suspend fun LazyListState.followExpansion(index: Int) = coroutineScope {
    val follow = launch {
        withTimeoutOrNull(FOLLOW_MILLIS) {
            snapshotFlow { layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } }
                .filterNotNull()
                .collect { item ->
                    val info = layoutInfo
                    val overflow = item.offset + item.size - info.viewportEndOffset
                    if (overflow <= 0) return@collect
                    val toHeader = item.offset - info.viewportStartOffset
                    scrollBy(minOf(overflow, toHeader).toFloat())
                }
        }
    }
    val drag = launch {
        interactionSource.interactions.first { it is DragInteraction.Start }
        follow.cancel()
    }
    follow.join()
    drag.cancel()
}

private fun LazyListState.isFullyVisible(index: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return item.offset >= layoutInfo.viewportStartOffset && item.offset + item.size <= layoutInfo.viewportEndOffset
}

/** A darker step than the rows around it, in either theme, so the open subject stands apart from them. */
@Composable
private fun openCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > HALF_LUMINANCE) scheme.surfaceContainerHighest else scheme.surfaceContainerLow
}

/**
 * One container for a row and what it opens, which grows as the content below its [header] comes in.
 * Open, it lifts apart from the rows around it and rounds all four corners.
 */
@Composable
private fun ExpandingCard(
    position: RowPosition,
    open: Boolean,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val shown = if (open) RowPosition.Only else position
    val top by animateDpAsState(topCorner(shown), motion.fastSpatialSpec())
    val bottom by animateDpAsState(bottomCorner(shown), motion.fastSpatialSpec())
    val gap by animateDpAsState(if (open) OpenGap else 0.dp, motion.defaultSpatialSpec())
    val rest = MaterialTheme.colorScheme.surfaceContainerHigh
    val color by animateColorAsState(if (open) openCardColor() else rest, motion.defaultEffectsSpec())
    Column(
        modifier
            .padding(vertical = gap.coerceAtLeast(0.dp))
            .clip(RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp)))
            .drawBehind { drawRect(color) },
    ) {
        header()
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(motion.defaultSpatialSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()),
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SubjectItem(
    subject: SubjectGrades,
    position: RowPosition,
    open: Boolean,
    held: Set<Int>,
    onHold: (Set<Int>) -> Unit,
    onToggle: () -> Unit,
    onEvent: (HomeEvent) -> Unit,
    reviewPreview: Boolean,
) {
    // Opening marks these read and the state then stops reporting them, so the dots hold until it closes.
    // Grades that arrive while it stays open, as on a term switch, are marked and held the same way.
    val unread = if (open) held + subject.unread else subject.unread
    LaunchedEffect(open, subject.name, subject.unread) {
        if (open && subject.unread.isNotEmpty()) {
            onHold(subject.unread)
            onEvent(HomeEvent.MarkGradesRead(subject.unread))
        }
    }
    ExpandingCard(
        position = position,
        open = open,
        header = {
            SubjectRow(subject, open, unread, onToggle, onPreviewRead = if (reviewPreview && !open) {
                { ids -> onEvent(HomeEvent.MarkGradesRead(ids)) }
            } else null)
        },
    ) {
        if (subject.average != null || subject.yearAverage != null) {
            AveragesLine(subject.average, subject.yearAverage)
        }
        subject.grades.forEach { grade ->
            CardDivider()
            GradeRow(grade, unread = grade.id in unread)
        }
    }
}

@Composable
private fun BehaviourItem(behaviour: BehaviourSummary, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, unread: Boolean = false) {
    ExpandingCard(
        position = RowPosition.Only,
        open = open,
        modifier = modifier,
        header = {
            GroupRow(
                position = RowPosition.Only,
                onClick = onToggle,
                title = stringResource(R.string.grades_behaviour_total, behaviour.total),
                unread = unread,
                indicator = RowIndicator.Expand(open),
                containerColor = Color.Transparent,
            )
        },
    ) {
        behaviour.rows.forEach { row ->
            CardDivider()
            BehaviourRow(row)
        }
    }
}

@Composable
private fun SubjectRow(
    subject: SubjectGrades,
    open: Boolean,
    unread: Set<Int>,
    onClick: () -> Unit,
    onPreviewRead: ((Set<Int>) -> Unit)?,
) {
    // The preview repeats what the open list shows, so it steps aside.
    val preview by animateFloatAsState(if (open) 0f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Chips get a fixed share, so the name keeps its room however many or however wide they are.
        val chipBudget = maxWidth * CHIP_WIDTH_SHARE
        GroupRow(
            position = RowPosition.Only,
            onClick = onClick,
            title = subject.name,
            trailing = {
                ChipRow(subject.grades, unread, Modifier.widthIn(max = chipBudget).graphicsLayer { alpha = preview }, onPreviewRead)
            },
            indicator = RowIndicator.Expand(open),
            containerColor = Color.Transparent,
        )
    }
}

/** Shows as many chips as fit its width and counts the rest, in a count that can no longer be squeezed out. */
@Composable
private fun ChipRow(grades: List<GradeEntity>, unread: Set<Int>, modifier: Modifier = Modifier, onPreviewRead: ((Set<Int>) -> Unit)?) {
    val preview = chipPreview(grades)
    SubcomposeLayout(modifier) { constraints ->
        val gap = ChipGap.roundToPx()
        val free = Constraints()
        val chips = subcompose("chips") {
            preview.shown.forEach {
                val dot = it.id in unread
                GradeText(
                    it.content,
                    it.color,
                    small = true,
                    unread = dot,
                    modifier = if (dot) Modifier.testTag(UNREAD_GRADE_TAG) else Modifier,
                )
            }
        }.map { it.measure(free) }
        val widestCount = subcompose("widest count") { MoreCount(grades.size) }.first().measure(free)

        val count = visibleChipCount(chips.map { it.width }, gap, widestCount.width, constraints.maxWidth, grades.size)
        subcompose("review") {
            if (onPreviewRead != null) {
                val visibleUnread = preview.shown.take(count).map { it.id }.filter { it in unread }.toSet()
                ReviewWhenVisible(visibleUnread, enabled = true, onReview = onPreviewRead)
            }
        }
        val hidden = grades.size - count
        val more = if (hidden > 0) subcompose("count") { MoreCount(hidden) }.first().measure(free) else null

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

/** Quieter than the grades before it, so the eye goes to the grades. */
@Composable
private fun MoreCount(count: Int) {
    Text(
        text = stringResource(R.string.grades_more, count),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.outline,
        maxLines = 1,
    )
}
