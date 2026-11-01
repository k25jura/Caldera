package io.github.expressivevulcan.ui.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import io.github.expressivevulcan.ui.components.PageOverlaySlot
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.format.monthTitle
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.attendanceStyle
import io.github.expressivevulcan.ui.theme.onAttendanceFill
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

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
private val SwipeThreshold = 48.dp
private val MonthInset = 16.dp
private const val FLING_VELOCITY = 1_000f
private const val OPEN_POINT = 0.5f
private const val OUTSIDE_MONTH_ALPHA = 0.38f
private const val CIRCLE_START_SCALE = 0.6f
private const val SLIDE_FRACTION = 0.25f
private const val MAX_HOLIDAYS = 4

/** What a page reserves for the closed calendar, which floats over it. */
val CalendarClosedHeight: Dp = HeaderHeight + WeekdaysHeight + RowHeight + HandleHeight

/**
 * A week line that pulls down into a frosted month. It lives in the overlay at all times, because
 * the sheet has to sit above the list it blurs. Closed, it draws no glass at all.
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
) {
    val scope = rememberCoroutineScope()
    val handleSpec = AppSpring.handle<Float>()
    val slideSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val density = LocalDensity.current
    val hazeState = LocalPageOverlay.current.hazeState
    val tabAlpha = LocalTabAlpha.current
    val pageOffset = LocalPageOffset.current
    val slide = remember { Animatable(0f) }
    val weeks = monthGrid(state.shownMonth)
    val selectedRow = weeks.indexOfFirst { state.selected in it }.coerceAtLeast(0)
    val travel = with(density) { (RowHeight * (weeks.size - 1).coerceAtLeast(1)).toPx() }
    val lifted by remember { derivedStateOf { state.expansion.value > 0f } }
    var sideways by remember { mutableFloatStateOf(0f) }
    // The finger's own pull, which the sheet follows through handleResponse rather than one to one.
    var pull by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.shownMonth) { onMonthShown(state.shownMonth) }

    fun close() {
        scope.launch { state.settle(open = false, handleSpec) }
    }

    fun move(direction: Int) {
        if (!state.isOpen) {
            weekTarget(state.selected, direction, today, range)?.let(state::select)
            return
        }
        scope.launch {
            val month = state.shownMonth.plusMonths(direction.toLong())
            if (month < YearMonth.from(range.start) || month > YearMonth.from(range.endInclusive)) return@launch
            // Applied first, because the next tap's slide cancels this one.
            state.showMonth(month)
            slide.snapTo(direction.toFloat())
            slide.animateTo(0f, slideSpec)
        }
    }

    // In one place, because tapping, swiping the list and the arrows all change the week.
    LaunchedEffect(state) {
        var shownWeek = weekOf(state.selected).first()
        snapshotFlow { weekOf(state.selected).first() }.collectLatest { week ->
            val direction = week.compareTo(shownWeek).coerceIn(-1, 1)
            shownWeek = week
            if (direction != 0 && !state.isOpen) {
                slide.snapTo(direction.toFloat())
                slide.animateTo(0f, slideSpec)
            }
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
                            .requiredHeight(sheetHeight(weeks.size)),
                    ) {}
                }
            }
            Column(
                Modifier
                    .testTag("calendar")
                    .fillMaxWidth()
                    .draggable(
                        state = rememberDraggableState { delta ->
                            // Undispatched, or a move queued behind a lift would cancel the settle.
                            pull = (pull + delta / travel).coerceIn(0f, 1f)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                state.drag(handleResponse(pull))
                            }
                        },
                        orientation = Orientation.Vertical,
                        onDragStarted = { pull = handlePull(state.expansion.value) },
                        onDragStopped = { velocity ->
                            val open = velocity > FLING_VELOCITY ||
                                velocity > -FLING_VELOCITY && state.expansion.value > OPEN_POINT
                            state.settle(open, handleSpec, velocity / travel * handleSlope(pull))
                        },
                    )
                    .draggable(
                        state = rememberDraggableState { delta -> sideways += delta },
                        orientation = Orientation.Horizontal,
                        onDragStopped = {
                            val threshold = with(density) { SwipeThreshold.toPx() }
                            if (abs(sideways) > threshold) move(if (sideways < 0) 1 else -1)
                            sideways = 0f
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
                    slide = { slide.value },
                    onPick = { date ->
                        state.select(date)
                        if (state.isOpen) close()
                    },
                )
                if (lifted) Holidays(state, marks)
                Handle(
                    open = state.isOpen,
                    onClick = { scope.launch { state.settle(!state.isOpen, handleSpec) } },
                )
            }
        }
    }
}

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
        Text(
            text = monthTitle(state.shownMonth, locale),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            // Clears the sheet's rounded corner as it opens.
            modifier = Modifier.weight(1f).graphicsLayer { translationX = state.expansion.value.coerceIn(0f, 1f) * inset },
        )
        if (if (pickDays) state.selected != today else today !in weekOf(state.selected)) {
            TextButton(onClick = { state.select(today) }) { Text(stringResource(R.string.calendar_today)) }
        }
        if (state.isOpen) {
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

/** Rows sit at [morphRowY], so the selected week stays under the finger as the month opens around it. */
@Composable
private fun Grid(
    state: CalendarState,
    weeks: List<List<LocalDate>>,
    selectedRow: Int,
    marks: Map<LocalDate, DayMarks>,
    range: ClosedRange<LocalDate>,
    today: LocalDate,
    pickDays: Boolean,
    slide: () -> Float,
    onPick: (LocalDate) -> Unit,
) {
    val fraction = { state.expansion.value.coerceIn(0f, 1f) }
    val lifted by remember { derivedStateOf { state.expansion.value > 0f } }
    val shownRows = if (lifted) weeks.indices.toList() else listOf(selectedRow)
    Layout(
        content = {
            shownRows.forEach { row ->
                key(weeks[row].first()) {
                WeekRow(
                    days = weeks[row],
                    month = state.shownMonth,
                    selected = state.selected,
                    marks = marks,
                    range = range,
                    today = today,
                    pickDays = pickDays,
                    fraction = fraction,
                    onPick = onPick,
                    modifier = Modifier.graphicsLayer { if (row != selectedRow) alpha = fraction() },
                )
                }
            }
        },
        modifier = Modifier.clipToBounds().graphicsLayer {
            translationX = slide() * size.width * SLIDE_FRACTION
            alpha = 1f - abs(slide()).coerceIn(0f, 1f)
        },
    ) { measurables, constraints ->
        val rowHeight = RowHeight.roundToPx()
        val height = lerp(rowHeight.toFloat(), rowHeight.toFloat() * weeks.size, fraction()).roundToInt()
        val rows = measurables.map { it.measure(Constraints.fixed(constraints.maxWidth, rowHeight)) }
        layout(constraints.maxWidth, height) {
            rows.forEachIndexed { index, placeable ->
                placeable.place(0, morphRowY(shownRows[index], selectedRow, rowHeight.toFloat(), fraction()).roundToInt())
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
                pickable = pickDays,
                isToday = date == today,
                isOutside = YearMonth.from(date) != month,
                isInRange = date in range,
                marks = marks[date] ?: DayMarks(),
                fraction = fraction,
                onClick = { onPick(date) },
                modifier = Modifier.weight(1f),
            )
            }
        }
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
    fraction: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val locale = rememberLocale()
    val change = stringResource(R.string.calendar_change)
    val test = stringResource(R.string.calendar_test)
    val fill = marks.attendance?.let { attendanceStyle(it).color }
    val description = listOfNotNull(
        dayDescription(date, locale),
        marks.holiday,
        marks.attendance?.let { attendanceLabel(it) },
        change.takeIf { marks.hasChange },
        test.takeIf { marks.hasTest },
    ).joinToString(", ")
    val target = when {
        isSelected -> scheme.onPrimary
        fill != null -> onAttendanceFill(fill)
        marks.holiday != null -> scheme.error
        isToday -> scheme.primary
        weekend -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    val motion = MaterialTheme.motionScheme
    val color by animateColorAsState(target, motion.defaultEffectsSpec())
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .testTag("calendar_day_$date")
            .fillMaxSize()
            .graphicsLayer { if (isOutside) alpha = lerp(1f, OUTSIDE_MONTH_ALPHA, fraction()) }
            .then(if (pickable) Modifier.clickable(enabled = isInRange, role = Role.Button, onClick = onClick) else Modifier)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
    ) {
        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = CIRCLE_START_SCALE),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = CIRCLE_START_SCALE),
        ) {
            Box(Modifier.size(DaySize).clip(CircleShape).background(scheme.primary))
        }
        Text(
            text = date.dayOfMonth.toString(),
            color = color,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else null,
            maxLines = 1,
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
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(4.dp).clip(CircleShape).background(color))
}

/** The month's holidays, which grow in with the sheet. */
@Composable
private fun Holidays(state: CalendarState, marks: Map<LocalDate, DayMarks>) {
    val holidays = (1..state.shownMonth.lengthOfMonth())
        .map { state.shownMonth.atDay(it) }
        .mapNotNull { date -> marks[date]?.holiday?.let { date to it } }
        .distinctBy { it.second }
        .take(MAX_HOLIDAYS)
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
        holidays.forEach { (date, name) ->
            Text(
                text = "${shortDate(date)}: $name",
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
