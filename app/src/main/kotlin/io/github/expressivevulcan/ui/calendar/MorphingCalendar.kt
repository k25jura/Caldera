package io.github.expressivevulcan.ui.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.LocalPageOffset
import io.github.expressivevulcan.ui.components.LocalPageOverlay
import io.github.expressivevulcan.ui.components.LocalTabAlpha
import io.github.expressivevulcan.ui.components.LocalTabRise
import io.github.expressivevulcan.ui.components.PageOverlaySlot
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.format.monthTitle
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDayMonth
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.attendanceStyle
import io.github.expressivevulcan.ui.theme.onAttendanceFill
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val HeaderHeight = 40.dp
private val WeekdaysHeight = 20.dp
private val RowHeight = 48.dp
private val HandleHeight = 20.dp
private val DaySize = 38.dp
private val RunHeight = 34.dp
private val RunInset = 3.dp
private val SheetCorner = 30.dp
private val SheetEdge = 8.dp
private val HolidaysRoom = 120.dp
/** How far below the handle a pull on the folded line can bring it before letting go decides. */
private val PullStop = 56.dp
/** The most the opening sheet may bounce past its height, so it stays clear of the nav bar. */
private val OvershootCap = 24.dp
internal val SwipeThreshold = 48.dp
private val MonthInset = 16.dp
internal const val FLING_VELOCITY = 1_000f
private const val OPEN_POINT = 0.5f
private const val OUTSIDE_MONTH_ALPHA = 0.38f
private const val CIRCLE_START_SCALE = 0.6f
private val NoMarks = DayMarks()
private const val MAX_ROWS = 6
private const val MAX_SLIDE = 2f
private const val MAX_HOLIDAYS = 4
/** The month name slides this fraction of its height as it changes. */
private const val MONTH_SLIDE = 3

/** What a page reserves for the closed calendar, which floats over it. */
val CalendarClosedHeight: Dp = HeaderHeight + WeekdaysHeight + RowHeight + HandleHeight

/**
 * A week line that pulls down into a frosted month. It lives in the overlay at all times, because
 * the sheet has to sit above the list it blurs. Closed, it draws no glass at all.
 *
 * Sideways motion is an offset in panels, positive towards the next one. [weekOffset] is the page
 * under a closed calendar, so the two move as one. [weekCarried] says whether it can show the
 * current week change; when not, the calendar slides by itself. With [pageDrag], dragging the closed
 * calendar moves that page and the week follows it.
 */
@Composable
fun MorphingCalendar(
    state: CalendarState,
    marks: Map<LocalDate, DayMarks>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    pickDays: Boolean = true,
    weekOffset: (() -> Float)? = null,
    weekCarried: () -> Boolean = { true },
    pageDrag: PageDrag? = null,
) {
    val scope = rememberCoroutineScope()
    val openSpec = AppSpring.sheetOpen<Float>()
    val closeSpec = AppSpring.sheetClose<Float>()
    val slideSpec = AppSpring.page<Float>()
    val density = LocalDensity.current
    val hazeState = LocalPageOverlay.current.hazeState
    val tabAlpha = LocalTabAlpha.current
    val tabRise = LocalTabRise.current
    val pageOffset = LocalPageOffset.current
    val slide = remember { Animatable(0f) }
    val weeks = monthGrid(state.shownMonth)
    val selectedRow = weeks.indexOfFirst { state.selected in it }.coerceAtLeast(0)
    val travel = with(density) { (RowHeight * (weeks.size - 1).coerceAtLeast(1)).toPx() }
    val lifted by remember { derivedStateOf { state.expansion.value > 0f } }
    // Kept apart from slide, whose own value lags while a running slide lets go of it.
    var sideways by remember { mutableFloatStateOf(0f) }
    var swipeStart by remember { mutableFloatStateOf(0f) }
    var pageHeld by remember { mutableStateOf(false) }
    var gridWidth by remember { mutableFloatStateOf(1f) }
    var shownWeek by remember { mutableStateOf(weekOf(state.selected).first()) }
    // The finger's own pull, which the sheet follows through handleResponse rather than one to one.
    var pull by remember { mutableFloatStateOf(0f) }
    // A pull that began on the folded line, in pixels, which the sheet follows with resistance up to PullStop.
    var foldedPull by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val stop = with(density) { PullStop.toPx() }

    LaunchedEffect(state.shownMonth) { onMonthShown(state.shownMonth) }

    fun close() {
        scope.launch { state.settle(open = false, closeSpec) }
    }

    // Closed, panels run the page's full width, so a week arrives from the screen's edge like a page does.
    val bleed = { lerp(ScreenMargin, 0.dp, state.expansion.value.coerceIn(0f, 1f)) }

    fun canMove(direction: Int): Boolean =
        if (state.isOpen) {
            monthTarget(state.shownMonth, direction, range) != null
        } else {
            weekTarget(state.selected, direction, today, range) != null
        }

    fun reach(direction: Int): Float = when {
        canMove(direction * 2) -> direction * 2f
        canMove(direction) -> direction.toFloat()
        else -> 0f
    }

    fun panelWidth() = gridWidth + with(density) { bleed().toPx() } * 2

    fun carried() = weekOffset != null && !lifted && weekCarried()

    // The neighbour is already on screen, so stepping onto it and back by one panel changes nothing.
    fun move(direction: Int, velocity: Float = 0f) {
        scope.launch {
            val moved = if (state.isOpen) {
                // Applied first, because the next tap's slide cancels this one.
                monthTarget(state.shownMonth, direction, range)?.also(state::showMonth)
            } else {
                weekTarget(state.selected, direction, today, range)?.also {
                    shownWeek = weekOf(it).first()
                    state.select(it)
                }
            }
            // The page starts a panel away by itself once the week changes.
            if (moved != null && !carried()) slide.snapTo((slide.value - direction).coerceIn(-MAX_SLIDE, MAX_SLIDE))
            slide.animateTo(0f, slideSpec, velocity)
        }
    }

    // In one place, because tapping, swiping the list and the arrows all change the week.
    LaunchedEffect(state) {
        shownWeek = weekOf(state.selected).first()
        snapshotFlow { weekOf(state.selected).first() }.collectLatest { week ->
            val direction = week.compareTo(shownWeek).coerceIn(-1, 1)
            shownWeek = week
            if (direction != 0 && !lifted && !carried()) {
                slide.snapTo((slide.value - direction).coerceIn(-MAX_SLIDE, MAX_SLIDE))
                slide.animateTo(0f, slideSpec)
            }
        }
    }

    // Added together, so a release carries on while the page takes over the step. The page's offset is read as
    // each frame draws, against the selection as it is now, while the rows are the week composed last, which can
    // be a week behind for a frame; the weeks between keep the two lined up meanwhile.
    val composedWeek = weekOf(state.selected).first()
    val offset = remember(weekOffset, composedWeek) {
        {
            val carried = weekOffset?.invoke()?.let { it + ChronoUnit.WEEKS.between(composedWeek, weekOf(state.selected).first()) }
            (slide.value + if (lifted) 0f else carried ?: 0f).coerceIn(-MAX_SLIDE, MAX_SLIDE)
        }
    }

    PageOverlaySlot {
        if (state.isOpen) BackHandler(onBack = ::close)
        if (lifted) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = ::close))
        }
        Box(
            modifier = modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    alpha = tabAlpha()
                    translationX = pageOffset() * size.width
                    translationY = tabRise()
                }
                .layout { measurable, constraints ->
                    // The sheet leans out past the page margins as it lifts.
                    val edge = lerp(ScreenMargin, SheetEdge, state.expansion.value.coerceIn(0f, 1f)).roundToPx()
                    val inner = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth - edge * 2))
                    layout(constraints.maxWidth, inner.height) { inner.place(edge, 0) }
                },
        ) {
            if (lifted) {
                // The glass keeps one size and only its clip moves, because resizing rebuilds the blur.
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = state.expansion.value.coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(SheetCorner)),
                ) {
                    GlassSurface(
                        state = hazeState,
                        shape = RoundedCornerShape(SheetCorner),
                        modifier = Modifier
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .fillMaxWidth()
                            .requiredHeight(sheetHeight(MAX_ROWS)),
                    ) {}
                }
            }
            Column(
                Modifier
                    .testTag("calendar")
                    .fillMaxWidth()
                    .onSizeChanged { gridWidth = it.width.toFloat() }
                    .draggable(
                        state = rememberDraggableState { delta ->
                            val expansion = if (foldedPull) {
                                dragged += delta
                                resisted(dragged, stop) / travel
                            } else {
                                pull = (pull + delta / travel).coerceIn(0f, 1f)
                                handleResponse(pull)
                            }
                            // Undispatched, or a move queued behind a lift would cancel the settle.
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { state.drag(expansion) }
                        },
                        orientation = Orientation.Vertical,
                        onDragStarted = {
                            foldedPull = !lifted
                            dragged = 0f
                            pull = handlePull(state.expansion.value)
                        },
                        onDragStopped = { velocity ->
                            if (foldedPull) {
                                // Past the stop, or flung down, it springs open; anything less springs back shut.
                                val open = velocity > FLING_VELOCITY || releaseOpens(resisted(dragged, stop), stop)
                                state.settle(open, if (open) openSpec else closeSpec, if (open) velocity.coerceAtLeast(0f) / travel else 0f)
                            } else {
                                val open = velocity > FLING_VELOCITY ||
                                    velocity > -FLING_VELOCITY && state.expansion.value > OPEN_POINT
                                state.settle(open, if (open) openSpec else closeSpec, velocity / travel * handleSlope(pull))
                            }
                        },
                    )
                    .draggable(
                        state = rememberDraggableState { delta ->
                            if (pageHeld) {
                                pageDrag?.move(delta)
                            } else {
                                sideways = (sideways - delta / panelWidth()).coerceIn(reach(-1), reach(1))
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { slide.snapTo(sideways) }
                            }
                        },
                        orientation = Orientation.Horizontal,
                        onDragStarted = {
                            pageHeld = pageDrag != null && !lifted
                            if (pageHeld) pageDrag?.start?.invoke()
                            sideways = slide.value
                            swipeStart = slide.value
                        },
                        onDragStopped = onDragStopped@{ velocity ->
                            if (pageHeld) {
                                pageDrag?.stop(velocity)
                                return@onDragStopped
                            }
                            val travel = (sideways - swipeStart) * panelWidth()
                            val speed = -velocity / panelWidth()
                            if (abs(travel) > with(density) { SwipeThreshold.toPx() } || abs(velocity) > FLING_VELOCITY) {
                                move(if (travel > 0) 1 else -1, speed)
                            } else {
                                scope.launch { slide.animateTo(0f, slideSpec, speed) }
                            }
                        },
                    ),
            ) {
                Header(state, range, today, pickDays, onMove = ::move)
                Weekdays()
                Grid(
                    state = state,
                    weeks = weeks,
                    selectedRow = selectedRow,
                    marks = marks,
                    range = range,
                    today = today,
                    pickDays = pickDays,
                    offset = offset,
                    bleed = bleed,
                    onPick = { date ->
                        state.select(date)
                        if (state.isOpen) close()
                    },
                )
                if (lifted) Holidays(state, marks)
                Handle(
                    open = state.isOpen,
                    onClick = { scope.launch { state.settle(!state.isOpen, if (state.isOpen) closeSpec else openSpec) } },
                )
            }
        }
    }
}

/** The month [direction] away from [month], or null outside [range]. */
private fun monthTarget(month: YearMonth, direction: Int, range: ClosedRange<LocalDate>): YearMonth? =
    month.plusMonths(direction.toLong()).takeIf { it >= YearMonth.from(range.start) && it <= YearMonth.from(range.endInclusive) }

private fun sheetHeight(rows: Int): Dp = HeaderHeight + WeekdaysHeight + RowHeight * rows + HandleHeight + HolidaysRoom

@Composable
private fun Header(
    state: CalendarState,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    pickDays: Boolean,
    onMove: (Int) -> Unit,
) {
    val locale = rememberLocale()
    val inset = with(LocalDensity.current) { MonthInset.toPx() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(HeaderHeight).padding(horizontal = 12.dp),
    ) {
        val motion = MaterialTheme.motionScheme
        // A later month comes up from below and an earlier one down from above, a short way and with no
        // overshoot, so the name never runs past its line. The size stays put: the title has the row's width.
        AnimatedContent(
            targetState = state.shownMonth,
            transitionSpec = {
                val down = if (targetState > initialState) 1 else -1
                (fadeIn(motion.defaultEffectsSpec()) + slideInVertically(AppSpring.view()) { it / MONTH_SLIDE * down })
                    .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(AppSpring.view()) { -it / MONTH_SLIDE * down })
                    .using(null)
            },
            contentAlignment = Alignment.CenterStart,
            label = "month",
            // Clears the sheet's rounded corner as it opens.
            modifier = Modifier.weight(1f).graphicsLayer { translationX = state.expansion.value.coerceIn(0f, 1f) * inset },
        ) { month ->
            Text(text = monthTitle(month, locale), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        HeaderControl(visible = if (pickDays) state.selected != today else today !in weekOf(state.selected)) {
            TextButton(onClick = { state.select(today) }) { Text(stringResource(R.string.calendar_today)) }
        }
        HeaderControl(visible = state.isOpen) {
            Row {
                IconButton(
                    onClick = { onMove(-1) },
                    enabled = state.shownMonth > YearMonth.from(range.start),
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.calendar_previous_month))
                }
                IconButton(
                    onClick = { onMove(1) },
                    enabled = state.shownMonth < YearMonth.from(range.endInclusive),
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.calendar_next_month))
                }
            }
        }
    }
}

/**
 * A header button that fades in as it opens its width, and fades as it closes it, so whatever sits beside
 * it slides over rather than jumping once it has gone.
 */
@Composable
private fun HeaderControl(visible: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(AppSpring.view(), expandFrom = Alignment.Start),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(AppSpring.view(), shrinkTowards = Alignment.Start),
    ) {
        content()
    }
}

@Composable
private fun Weekdays() {
    val locale = rememberLocale()
    Row(Modifier.fillMaxWidth().height(WeekdaysHeight)) {
        DayOfWeek.entries.forEach { day ->
            Text(
                text = day.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The calendar's drag handed over to the pager under it. */
class PageDrag(val start: suspend () -> Unit, val move: (Float) -> Unit, val stop: (Float) -> Unit)

/** One line of the grid, [side] panels from the one on show. [anchor] is the row that stays put through the morph. */
private class GridRow(
    val key: Any,
    val side: Int,
    val month: YearMonth,
    val row: Int,
    val anchor: Int,
    val days: List<LocalDate>,
)

private fun gridRows(
    state: CalendarState,
    weeks: List<List<LocalDate>>,
    selectedRow: Int,
    allRows: Boolean,
    sides: List<Int>,
    today: LocalDate,
    range: ClosedRange<LocalDate>,
    limit: (side: Int, month: YearMonth) -> Int,
): List<GridRow> {
    // A week can sit in two months at once, so its month is part of the key. A row then keeps its key
    // whichever side it is on, and a month swipe moves rows rather than rebuilding them.
    fun line(side: Int, month: YearMonth, row: Int, anchor: Int, days: List<LocalDate>) =
        GridRow(month to days.first(), side, month, row, anchor, days)
    return buildList {
        (if (allRows) weeks.indices else selectedRow..selectedRow).forEach { row ->
            add(line(0, state.shownMonth, row, selectedRow, weeks[row]))
        }
        sides.forEach { side ->
            if (state.isOpen) {
                monthTarget(state.shownMonth, side, range)?.let { month ->
                    monthGrid(month).take(limit(side, month)).forEachIndexed { row, days -> add(line(side, month, row, 0, days)) }
                }
            } else {
                weekTarget(state.selected, side, today, range)?.let { day ->
                    add(line(side, YearMonth.from(day), selectedRow, selectedRow, weekOf(day)))
                }
            }
        }
    }
}

/**
 * Rows sit at [morphRowY], so the selected week stays under the finger as the month opens around it.
 * Neighbouring panels sit one width to each side. Only those on screen are composed while [offset] isn't 0, and
 * an open month at rest has both of its neighbours waiting off screen, so a swipe never builds a month on its first frame.
 * [bleed] widens the grid past the calendar's margins while its cells stay under the weekdays.
 */
@Composable
private fun Grid(
    state: CalendarState,
    weeks: List<List<LocalDate>>,
    selectedRow: Int,
    marks: Map<LocalDate, DayMarks>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    pickDays: Boolean,
    offset: () -> Float,
    bleed: () -> Dp,
    onPick: (LocalDate) -> Unit,
) {
    val fraction = { state.expansion.value.coerceIn(0f, 1f) }
    // Not held at 1, so the month stretches past its height as the sheet overshoots.
    val stretch = { state.expansion.value.coerceAtLeast(0f) }
    val lifted by remember { derivedStateOf { state.expansion.value > 0f } }
    val sliding by remember(offset) { derivedStateOf { offset() != 0f } }
    val stacked by remember(offset) { derivedStateOf { abs(offset()) > 1f } }
    // Only once the opening has settled, so the opening spring doesn't build them on one of its frames.
    val restingOpen by remember { derivedStateOf { state.isOpen && state.expansion.value >= 1f && !state.expansion.isRunning } }
    val direction by remember(offset) { derivedStateOf { offset().sign.toInt() } }
    fun onScreen(side: Int) = side.sign == direction && (abs(side) == 1 || stacked)
    // How many rows of each month off screen are built. An open month at rest builds its neighbours a row
    // per frame, from the third frame on, so no single frame builds a month, and a month just left keeps
    // its rows. Panels on screen are always whole.
    val built = remember { mutableStateMapOf<YearMonth, Int>() }
    LaunchedEffect(restingOpen, sliding, state.shownMonth) {
        val shown = state.shownMonth
        built.keys.retainAll { abs(ChronoUnit.MONTHS.between(shown, it)) <= 1 }
        built[shown] = MAX_ROWS
        if (!restingOpen || sliding) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        repeat(MAX_ROWS) {
            listOf(1, -1).forEach { side ->
                val month = monthTarget(shown, side, range) ?: return@forEach
                val rows = built[month] ?: 0
                if (rows < MAX_ROWS) {
                    withFrameNanos { }
                    built[month] = rows + 1
                }
            }
        }
    }
    val sides = listOf(-2, -1, 1, 2).filter { side -> onScreen(side) || abs(side) == 1 && restingOpen }
    val limit = { side: Int, month: YearMonth -> if (onScreen(side) || !state.isOpen) MAX_ROWS else built[month] ?: 0 }
    val rows = gridRows(state, weeks, selectedRow, allRows = lifted, sides, today, range, limit)
    val locale = rememberLocale()
    val change = stringResource(R.string.calendar_change)
    val test = stringResource(R.string.calendar_test)
    val words = remember(locale, change, test) { DayWords(locale, change, test) }
    val selection = remember { DaySelection(state.selected.takeIf { pickDays }) }
    val selectionSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(state.selected, pickDays) { selection.moveTo(state.selected.takeIf { pickDays }, selectionSpec) }
    Layout(
        content = {
            rows.forEach { line ->
                key(line.key) {
                WeekRow(
                    days = line.days,
                    month = line.month,
                    selected = state.selected,
                    marks = marks,
                    range = range,
                    today = today,
                    pickDays = pickDays,
                    // Without picking, the open month is still how to jump to a week.
                    tappable = pickDays || state.isOpen,
                    words = words,
                    selection = selection,
                    fraction = fraction,
                    onPick = onPick,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = (line.side - offset()) * (size.width + bleed().toPx() * 2)
                            if (line.row != line.anchor) alpha = fraction()
                        }
                        // A neighbouring panel waiting off screen is not there to read until it slides in.
                        .then(if (line.side != 0 && !sliding) Modifier.clearAndSetSemantics {} else Modifier),
                )
                }
            }
        },
        modifier = Modifier
            .layout { measurable, constraints ->
                val margin = bleed().roundToPx()
                val width = constraints.maxWidth + margin * 2
                val wide = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(constraints.maxWidth, wide.height) { wide.place(-margin, 0) }
            }
            .clipToBounds(),
    ) { measurables, constraints ->
        val rowHeight = RowHeight.roundToPx()
        // A month of another length grows into place as it slides in.
        var rowCount = weeks.size.toFloat()
        if (sliding && state.isOpen) {
            val shift = offset()
            val direction = if (shift > 0) 1 else -1
            val beside = rows.count { it.side == direction }.takeIf { it > 0 } ?: weeks.size
            val further = rows.count { it.side == direction * 2 }.takeIf { it > 0 } ?: beside
            rowCount = if (abs(shift) > 1f) {
                lerp(beside.toFloat(), further.toFloat(), abs(shift) - 1f)
            } else {
                lerp(rowCount, beside.toFloat(), abs(shift))
            }
        }
        val full = rowHeight * rowCount
        val stretched = lerp(rowHeight.toFloat(), full, stretch())
        // The bounce past the open height eases off before OvershootCap, however hard the sheet was flung.
        val height = (if (stretched > full) full + cappedOvershoot(stretched - full, OvershootCap.toPx()) else stretched).roundToInt()
        val margin = bleed().roundToPx()
        val placeables = measurables.map { it.measure(Constraints.fixed(constraints.maxWidth - margin * 2, rowHeight)) }
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { index, placeable ->
                val line = rows[index]
                placeable.place(margin, morphRowY(line.row, line.anchor, rowHeight.toFloat(), stretch()).roundToInt())
            }
        }
    }
}

@Composable
private fun WeekRow(
    days: List<LocalDate>,
    month: YearMonth,
    selected: LocalDate,
    marks: Map<LocalDate, DayMarks>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    pickDays: Boolean,
    tappable: Boolean,
    words: DayWords,
    selection: DaySelection,
    fraction: () -> Float,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val runs = attendanceRuns(days, marks)
    val fills = runs.map { attendanceStyle(it.status).color }
    Row(
        modifier.fillMaxWidth().drawBehind {
            val cell = size.width / days.size
            val height = RunHeight.toPx()
            val inset = RunInset.toPx()
            runs.forEachIndexed { index, run ->
                drawRoundRect(
                    color = fills[index],
                    topLeft = Offset(run.first * cell + inset, (size.height - height) / 2),
                    size = Size((run.last - run.first + 1) * cell - inset * 2, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            }
        },
    ) {
        days.forEach { date ->
            key(date) {
            Day(
                date = date,
                isSelected = pickDays && date == selected,
                pickable = tappable,
                isToday = date == today,
                isOutside = YearMonth.from(date) != month,
                isInRange = date in range,
                marks = marks[date] ?: NoMarks,
                words = words,
                selection = selection,
                fraction = fraction,
                onClick = { onPick(date) },
                modifier = Modifier.weight(1f),
            )
            }
        }
    }
}

/** Resolved once per grid rather than once per day: a month swipe composes dozens of days in one frame. */
private class DayWords(val locale: java.util.Locale, val change: String, val test: String)

/**
 * The selection's one animation, shared by every day: the new day's circle grows in as the old one's
 * shrinks away. Days read it as they draw, so a month of them carries no animations of its own, and
 * building one stays cheap.
 */
@Stable
private class DaySelection(initial: LocalDate?) {
    var current by mutableStateOf(initial)
        private set
    private var previous by mutableStateOf<LocalDate?>(null)
    private val progress = Animatable(1f)

    fun of(date: LocalDate): Float = when (date) {
        current -> progress.value
        previous -> 1f - progress.value
        else -> 0f
    }

    suspend fun moveTo(date: LocalDate?, spec: AnimationSpec<Float>) {
        if (date == current) return
        previous = current
        current = date
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
    }
}

@Composable
private fun Day(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isOutside: Boolean,
    isInRange: Boolean,
    pickable: Boolean,
    marks: DayMarks,
    words: DayWords,
    selection: DaySelection,
    fraction: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val fill = marks.attendance?.let { attendanceStyle(it).color }
    val attendance = marks.attendance?.let { attendanceLabel(it) }
    val unread = stringResource(R.string.unread_update)
    val base = when {
        fill != null -> onAttendanceFill(fill)
        marks.holiday != null -> scheme.error
        isToday -> scheme.primary
        weekend -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    val primary = scheme.primary
    val onPrimary = scheme.onPrimary
    val style = MaterialTheme.typography.bodyMedium.let { if (isSelected || isToday) it.copy(fontWeight = FontWeight.Bold) else it }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .testTag("calendar_day_$date")
            .fillMaxSize()
            .graphicsLayer { if (isOutside) alpha = lerp(1f, OUTSIDE_MONTH_ALPHA, fraction()) }
            .drawBehind {
                val shown = selection.of(date)
                if (shown > 0f) {
                    drawCircle(primary, radius = DaySize.toPx() / 2 * lerp(CIRCLE_START_SCALE, 1f, shown), alpha = shown.coerceIn(0f, 1f))
                }
            }
            .then(if (pickable) Modifier.clickable(enabled = isInRange, role = Role.Button, onClick = onClick) else Modifier)
            // Built only when something reads the tree, since the full date is slow to format.
            .semantics {
                contentDescription = listOfNotNull(
                    dayDescription(date, words.locale),
                    marks.holiday,
                    attendance,
                    words.change.takeIf { marks.hasChange },
                    words.test.takeIf { marks.hasTest },
                    unread.takeIf { marks.hasUnread },
                ).joinToString(", ")
                selected = isSelected
            },
    ) {
        BasicText(
            text = date.dayOfMonth.toString(),
            style = style,
            maxLines = 1,
            color = { androidx.compose.ui.graphics.lerp(base, onPrimary, selection.of(date).coerceIn(0f, 1f)) },
        )
        if (!isSelected && (marks.hasChange || marks.hasTest)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
            ) {
                if (marks.hasChange) Dot(scheme.primary)
                if (marks.hasTest) Dot(scheme.tertiary)
            }
        }
        if (marks.hasUnread) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 5.dp)) {
                Dot(if (isSelected) scheme.onPrimary else scheme.error)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(4.dp).clip(CircleShape).background(color))
}

/** The month's days off, a break as one line with its first and last day, which grow in with the sheet. */
@Composable
private fun Holidays(state: CalendarState, marks: Map<LocalDate, DayMarks>) {
    val holidays = dayOffRanges(state.shownMonth, marks).take(MAX_HOLIDAYS)
    Column(
        modifier = Modifier
            .clipToBounds()
            .graphicsLayer { alpha = state.expansion.value.coerceIn(0f, 1f) }
            .layout { measurable, constraints ->
                val content = measurable.measure(constraints)
                val height = (content.height * state.expansion.value.coerceIn(0f, 1f)).roundToInt()
                layout(content.width, height) { content.place(0, 0) }
            }
            .padding(horizontal = 12.dp),
    ) {
        holidays.forEach { range ->
            Text(
                text = if (range.start == range.end) {
                    stringResource(R.string.calendar_day_off_single, range.name, shortDayMonth(range.start))
                } else {
                    stringResource(R.string.calendar_day_off_range, range.name, shortDayMonth(range.start), shortDayMonth(range.end))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Handle(open: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .testTag("calendar_handle")
            .fillMaxWidth()
            .height(HandleHeight)
            .clickable(
                onClickLabel = stringResource(if (open) R.string.calendar_close else R.string.calendar_open),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Box(
            Modifier
                .width(34.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}
