package io.github.expressivevulcan.ui.grades

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.ui.components.CardDivider
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.ExpandingCard
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PillDropdown
import io.github.expressivevulcan.ui.components.ReviewWhenVisible
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.components.isWide
import io.github.expressivevulcan.ui.components.paneSwap
import io.github.expressivevulcan.ui.components.pickedInk
import io.github.expressivevulcan.ui.components.rememberFresh
import io.github.expressivevulcan.ui.components.rowShape
import io.github.expressivevulcan.ui.components.swipeStep
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.fine
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val ChipGap = 10.dp
private const val CHIP_WIDTH_SHARE = 0.42f
private const val FOLLOW_MILLIS = 1_000L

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
    val bottom = contentPadding.calculateBottomPadding()
    // The second pane has a margin of its own.
    val listEnd = if (isWide()) 0.dp else end
    val locale = rememberLocale()
    val subjects = rememberLazyListState()
    val results = rememberLazyListState()
    // Rows are keyed by subject, so without this a new term opens on whichever subject was at the top of the old one.
    var shownTerm by rememberSaveable { mutableStateOf(state.selectedTermId) }
    LaunchedEffect(state.selectedTermId) {
        if (shownTerm != null && shownTerm != state.selectedTermId) {
            subjects.requestScrollToItem(0)
            results.requestScrollToItem(0)
        }
        shownTerm = state.selectedTermId
    }
    val position by animateFloatAsState(view.toFloat(), AppSpring.view<Float>().fine())

    val split = firstPaneWidth()
    // Beside the list something is always open, the first subject until one is picked.
    val shownBeside = if (split == null) null else openSubject?.takeIf { key ->
        if (key == BEHAVIOUR_KEY) state.behaviour != null else state.subjects.any { it.name == key }
    } ?: state.subjects.firstOrNull()?.name ?: BEHAVIOUR_KEY.takeIf { state.behaviour != null }

    val list: @Composable (Modifier) -> Unit = { place ->
        // The switch and the term stay when a term has no grades, so the pupil can always switch back.
        StickyAverage(
            title = stringResource(R.string.grades_calculated),
            value = state.average?.let { decimal(it, locale, digits = 2) },
            note = stringResource(R.string.grades_may_differ),
            lists = listOf(subjects, results),
            view = { position },
            scrollable = if (view == 0) subjects else results,
            trailing = { TermPicker(state, onSelectTerm = { onEvent(HomeEvent.SelectTerm(it)) }) },
            switch = {
                ViewSwitch(
                    options = listOf(stringResource(R.string.grades_view_grades), stringResource(R.string.grades_view_results)),
                    selected = view,
                    onSelect = { view = it },
                )
            },
            modifier = place.fillMaxSize().padding(top = contentPadding.calculateTopPadding())
                .swipeStep(Orientation.Horizontal) { view = (view + it).coerceIn(0, 1) },
            headerModifier = Modifier.padding(start = start, end = listEnd),
        ) { top, covered ->
            val padding = PaddingValues(start = start, end = listEnd, top = top, bottom = bottom)
            ViewSwitchContent(view, Modifier.fillMaxSize()) { shown ->
                if (shown == 0) {
                    SubjectList(state, openSubject, onOpenSubject, padding, covered, subjects, onEvent, revealRequest,
                        autoReviewPreviews = autoReviewPreviews && shown == view, shownBeside = shownBeside)
                } else {
                    TermResults(state.results, padding, state = results)
                }
            }
        }
    }
    if (split == null) {
        list(modifier)
        return
    }
    Row(modifier.fillMaxSize()) {
        list(Modifier.width(split))
        AnimatedContent(
            shownBeside,
            Modifier.weight(1f).fillMaxHeight(),
            transitionSpec = { paneSwap() },
            label = "subject",
        ) { key ->
            SubjectPane(state, key, PaddingValues(start = start, end = end, top = contentPadding.calculateTopPadding(), bottom = bottom),
                review = autoReviewPreviews, onEvent)
        }
    }
}

/** The grades of the subject picked in the list beside, or the behaviour points. */
@Composable
private fun SubjectPane(state: GradesUiState, key: String?, padding: PaddingValues, review: Boolean, onEvent: (HomeEvent) -> Unit) {
    val subject = state.subjects.firstOrNull { it.name == key }
    val behaviour = state.behaviour.takeIf { key == BEHAVIOUR_KEY }
    val unread = subject?.unread.orEmpty()
    val unreadBehaviour = if (behaviour != null) state.unreadBehaviour else emptySet()
    // Held from when it opened, so the dots stay while the grades are being looked at.
    val fresh = rememberFresh(unread)
    LaunchedEffect(review, unread, unreadBehaviour) {
        if (review && unread.isNotEmpty()) onEvent(HomeEvent.MarkGradesRead(unread))
        if (review && unreadBehaviour.isNotEmpty()) onEvent(HomeEvent.MarkUpdatesRead(unreadBehaviour))
    }
    val rows = subject?.grades?.size ?: behaviour?.rows?.size ?: return
    LazyColumn(Modifier.fillMaxSize().testTag("subject_pane"), contentPadding = padding) {
        item(key = "title") {
            Text(
                subject?.name ?: stringResource(R.string.grades_behaviour_total, behaviour?.total ?: 0),
                Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        if (subject != null && (subject.average != null || subject.yearAverage != null)) {
            item(key = "average") { AveragesLine(subject.average, subject.yearAverage) }
        }
        item(key = "rows") {
            Column(Modifier.clip(rowShape(RowPosition.Only)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                repeat(rows) { index ->
                    if (index > 0) CardDivider()
                    if (subject != null) GradeRow(subject.grades[index], unread = subject.grades[index].id in fresh)
                    else BehaviourRow(behaviour!!.rows[index])
                }
            }
        }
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
    openSubject: String?,
    onOpenSubject: (String?) -> Unit,
    padding: PaddingValues,
    /** How much of the top the folded header still covers. */
    covered: Dp,
    listState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    revealRequest: Int,
    autoReviewPreviews: Boolean,
    /** What the pane beside the list shows, or null without one, where a subject opens in its own row. */
    shownBeside: String?,
) {
    val fresh = rememberFresh(remember(state.subjects) { state.subjects.flatMapTo(mutableSetOf()) { it.unread } })
    val freshBehaviour = rememberFresh(state.unreadBehaviour)
    Arrival(state.subjects.isEmpty() && state.behaviour == null, kind = { it }) { empty ->
        if (empty) {
            PageMessage(stringResource(R.string.grades_empty), padding, icon = R.drawable.ic_star)
            return@Arrival
        }
        val hidden = with(LocalDensity.current) { covered.roundToPx() }
        val visibleSubjects by remember(listState, hidden) {
            derivedStateOf {
                if (listState.isScrollInProgress) emptySet()
                else listState.layoutInfo.run {
                    visibleItemsInfo.filter { it.offset >= viewportStartOffset + hidden && it.offset + it.size <= viewportEndOffset }
                        .map { it.key }.toSet()
                }
            }
        }
        val openIndex = when {
            openSubject == null -> -1
            openSubject == BEHAVIOUR_KEY -> if (state.behaviour != null) state.subjects.size else -1
            else -> state.subjects.indexOfFirst { it.name == openSubject }
        }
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
                if (!listState.isFullyVisible(openIndex, hidden)) listState.animateScrollToItem(openIndex)
                listState.followExpansion(openIndex, hidden)
            }
        }
        val beside = shownBeside != null
        fun toggle(key: String) = onOpenSubject(if (openSubject == key && !beside) null else key)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(state.subjects, key = { _, subject -> subject.name }) { index, subject ->
                SubjectItem(
                    subject = subject,
                    fresh = fresh,
                    position = subjectPosition(index, state.subjects.size, if (beside) -1 else openIndex),
                    open = !beside && openSubject == subject.name,
                    picked = if (beside) shownBeside == subject.name else null,
                    onToggle = { toggle(subject.name) },
                    onEvent = onEvent,
                    reviewPreview = autoReviewPreviews && subject.name in visibleSubjects,
                )
            }
            state.behaviour?.let { behaviour ->
                item(key = BEHAVIOUR_KEY) {
                    val open = !beside && openSubject == BEHAVIOUR_KEY
                    LaunchedEffect(open, state.unreadBehaviour) {
                        if (open && state.unreadBehaviour.isNotEmpty()) onEvent(HomeEvent.MarkUpdatesRead(state.unreadBehaviour))
                    }
                    BehaviourItem(behaviour, open, onToggle = { toggle(BEHAVIOUR_KEY) }, Modifier.padding(top = 10.dp), unread = freshBehaviour.isNotEmpty(),
                        picked = if (beside) shownBeside == BEHAVIOUR_KEY else null)
                }
            }
        }
    }
}

/**
 * While the item at [index] grows open, scrolls the least that keeps its end in view, or its header at
 * the top when it is taller than the list. Stops once the expansion has had time to settle, or on a drag.
 */
private suspend fun LazyListState.followExpansion(index: Int, hidden: Int) = coroutineScope {
    val follow = launch {
        withTimeoutOrNull(FOLLOW_MILLIS) {
            snapshotFlow { layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } }
                .filterNotNull()
                .collect { item ->
                    val info = layoutInfo
                    val overflow = item.offset + item.size - info.viewportEndOffset
                    if (overflow <= 0) return@collect
                    val toHeader = item.offset - info.viewportStartOffset - hidden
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

private fun LazyListState.isFullyVisible(index: Int, hidden: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return item.offset >= layoutInfo.viewportStartOffset + hidden && item.offset + item.size <= layoutInfo.viewportEndOffset
}

@Composable
private fun SubjectItem(
    subject: SubjectGrades,
    fresh: Set<Int>,
    position: RowPosition,
    open: Boolean,
    onToggle: () -> Unit,
    onEvent: (HomeEvent) -> Unit,
    reviewPreview: Boolean,
    /** Whether the pane beside shows it, or null without one. */
    picked: Boolean?,
) {
    LaunchedEffect(open, subject.name, subject.unread) {
        if (open && subject.unread.isNotEmpty()) {
            onEvent(HomeEvent.MarkGradesRead(subject.unread))
        }
    }
    ExpandingCard(
        position = position,
        open = open,
        picked = picked == true,
        header = {
            SubjectRow(subject, open, picked, fresh, onToggle, onPreviewRead = if (reviewPreview && !open) {
                { ids -> onEvent(HomeEvent.MarkGradesRead(ids)) }
            } else null)
        },
    ) {
        if (subject.average != null || subject.yearAverage != null) {
            AveragesLine(subject.average, subject.yearAverage)
        }
        subject.grades.forEach { grade ->
            CardDivider()
            GradeRow(grade, unread = grade.id in fresh)
        }
    }
}

@Composable
private fun BehaviourItem(behaviour: BehaviourSummary, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier,
    unread: Boolean = false, picked: Boolean? = null) {
    ExpandingCard(
        position = RowPosition.Only,
        open = open,
        picked = picked == true,
        modifier = modifier,
        header = {
            GroupRow(
                position = RowPosition.Only,
                onClick = onToggle,
                title = stringResource(R.string.grades_behaviour_total, behaviour.total),
                unread = unread,
                indicator = if (picked == null) RowIndicator.Expand(open) else RowIndicator.Auto,
                containerColor = Color.Transparent,
                titleColor = pickedInk(picked == true),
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
    picked: Boolean?,
    fresh: Set<Int>,
    onClick: () -> Unit,
    onPreviewRead: ((Set<Int>) -> Unit)?,
) {
    // The preview repeats what the open list shows, so it steps aside.
    val preview by animateFloatAsState(if (open || picked == true) 0f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Chips get a fixed share, so the name keeps its room however many or however wide they are.
        val chipBudget = maxWidth * CHIP_WIDTH_SHARE
        GroupRow(
            position = RowPosition.Only,
            onClick = onClick,
            title = subject.name,
            trailing = {
                ChipRow(subject.grades, fresh, subject.unread, Modifier.widthIn(max = chipBudget).graphicsLayer { alpha = preview }, onPreviewRead)
            },
            indicator = if (picked == null) RowIndicator.Expand(open) else RowIndicator.Auto,
            containerColor = Color.Transparent,
            titleColor = pickedInk(picked == true),
        )
    }
}

/** Shows as many chips as fit its width and counts the rest, in a count that can no longer be squeezed out. */
@Composable
private fun ChipRow(grades: List<GradeEntity>, fresh: Set<Int>, unread: Set<Int>, modifier: Modifier = Modifier, onPreviewRead: ((Set<Int>) -> Unit)?) {
    val preview = chipPreview(grades)
    SubcomposeLayout(modifier) { constraints ->
        val gap = ChipGap.roundToPx()
        val free = Constraints()
        val chips = subcompose("chips") {
            preview.shown.forEach {
                val dot = it.id in fresh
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
        val height = shown.maxOf { it.height }
        val width = shown.sumOf { it.width } + gap * (shown.size - 1)
        layout(width.coerceAtMost(constraints.maxWidth), height) {
            var x = 0
            shown.forEach { chip ->
                chip.placeRelative(x, (height - chip.height) / 2)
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
