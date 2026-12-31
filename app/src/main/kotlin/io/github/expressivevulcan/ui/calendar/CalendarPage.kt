package io.github.expressivevulcan.ui.calendar

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.EmptyState
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import io.github.expressivevulcan.ui.theme.AppSpring
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

private const val DAYS_IN_WEEK = 7

enum class CalendarPaging { Day, Week }

/** A page with no list. Scrollable although it is short, so pull to refresh still reaches it. */
@Composable
fun PageMessage(text: String, padding: PaddingValues, modifier: Modifier = Modifier, icon: Int = R.drawable.ic_calendar_month) {
    BoxWithConstraints(modifier.fillMaxSize().padding(padding)) {
        EmptyState(text, icon, Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight))
    }
}

/**
 * The calendar over a pager of days or weeks, which Timetable, Tests and Attendance share. With
 * [CalendarPaging.Week], [page] gets that week's Monday.
 */
@Composable
fun CalendarPage(
    calendar: CalendarState,
    paging: CalendarPaging,
    range: ClosedRange<LocalDate>,
    initialDate: LocalDate,
    today: LocalDate,
    marks: Map<LocalDate, DayMarks>,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    pickDays: Boolean = true,
    visibleDay: @Composable (LocalDate) -> Unit = {},
    /** Where the month starts when it stands beside the days, which a view switch is over. */
    monthTop: Dp = contentPadding.calculateTopPadding(),
    /** Wraps the days beside such a month, for a page that has another view to put there. */
    beside: @Composable (days: @Composable () -> Unit) -> Unit = { it() },
    page: @Composable (date: LocalDate, padding: PaddingValues) -> Unit,
) {
    val split = firstPaneWidth()
    calendar.pinned = split != null
    val unit = if (paging == CalendarPaging.Day) ChronoUnit.DAYS else ChronoUnit.WEEKS
    val first = if (paging == CalendarPaging.Day) range.start else weekOf(range.start).first()
    val pageCount = unit.between(first, range.endInclusive).toInt() + 1
    fun pageOf(date: LocalDate) = unit.between(first, date).toInt().coerceIn(0, pageCount - 1)
    fun dateOf(index: Int): LocalDate = first.plus(index.toLong(), unit)

    // Pages count from the range's start, so a new start needs a new pager or the day would shift.
    val pager = key(first) { rememberPagerState(initialPage = pageOf(calendar.selected)) { pageCount } }
    val spec = AppSpring.page<Float>()
    val direction = LocalLayoutDirection.current
    val top = contentPadding.calculateTopPadding()
    // A count, because a tap during a slide starts the new jump before the old one's finally runs.
    var jumps by remember { mutableIntStateOf(0) }
    // Drags of the calendar itself, which reach the pager as raw deltas and so aren't scrolls to it.
    var holds by remember { mutableIntStateOf(0) }
    // The day a scroll passed through, which the scroll owns and nothing should jump to.
    var stepped by remember { mutableStateOf<LocalDate?>(null) }
    // Where a day pager sat when the calendar's drag began. The drag moves a whole week, so for its
    // length the pages beside this one stand in for the days it would land on.
    var weekDrag by remember { mutableStateOf<Int?>(null) }
    var standIns by remember { mutableStateOf(emptyMap<Int, LocalDate>()) }
    // A week chosen in the open month. The sheet folds onto it, so the week line stays out of the page's slide.
    var pickedInSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    fun position() = pager.currentPage + pager.currentPageOffsetFraction
    fun fingerOwned() = (pager.isScrollInProgress || holds > 0) && jumps == 0

    if (!pager.isScrollInProgress && jumps == 0 && holds == 0 && standIns.isEmpty() &&
        !calendar.isOpen && pageOf(calendar.selected) == pager.settledPage
    ) {
        visibleDay(calendar.selected)
    }

    // Waits for every scroll to end, because a finger can stop a jump on the page it started from.
    LaunchedEffect(pager, first) {
        snapshotFlow { Triple(pager.isScrollInProgress || holds > 0, jumps, pager.settledPage) }.collect { (scrolling, active, settled) ->
            if (scrolling || active > 0) return@collect
            when {
                paging == CalendarPaging.Day -> calendar.select(dateOf(settled))
                pageOf(calendar.selected) != settled -> weekLanding(dateOf(settled), today, range)?.let(calendar::select)
            }
        }
    }
    // Quick swipes pile up before any of them settles, and the selection has to keep up with them.
    LaunchedEffect(pager, first) {
        snapshotFlow { if (fingerOwned() && standIns.isEmpty()) pagerStep(position(), pageOf(calendar.selected)) else null }.collect { page ->
            if (page == null) return@collect
            val landing = if (paging == CalendarPaging.Day) dateOf(page) else weekLanding(dateOf(page), today, range)
            landing?.let {
                stepped = it
                calendar.select(it)
            }
        }
    }
    LaunchedEffect(pager, calendar.selected) {
        if (calendar.selected == stepped && fingerOwned()) return@LaunchedEffect
        val target = pageOf(calendar.selected)
        // The offset counts too: a slide cut short in its first half is still on the page it left.
        if (target == pager.currentPage && pager.currentPageOffsetFraction == 0f) return@LaunchedEffect
        jumps++
        pickedInSheet = calendar.expansion.value > 0f
        try {
            // A neighbour needs no snap, which would also pull a held page out from under the finger.
            if (abs(target - pager.currentPage) > 1) pager.scrollToPage(pageJump(pager.currentPage, target))
            pager.animateScrollToPage(target, animationSpec = spec)
        } finally {
            jumps--
            if (jumps == 0) pickedInSheet = false
        }
    }

    // Saved, so recreating the Activity keeps the day the pupil chose. A new date always moves it, and
    // data arriving only moves a day nobody has changed: loading a month must not pull the pupil away.
    val openingDate = initialDate.toString()
    val todayDate = today.toString()
    var seenOpeningDate by rememberSaveable { mutableStateOf(openingDate) }
    var seenToday by rememberSaveable { mutableStateOf(todayDate) }
    LaunchedEffect(openingDate, todayDate) {
        val untouched = calendar.selected.toString() == seenOpeningDate && !calendar.isOpen
        val newDay = todayDate != seenToday
        seenOpeningDate = openingDate
        seenToday = todayDate
        if (newDay || untouched) calendar.select(initialDate)
    }

    fun mondayPage() = unit.between(first, weekOf(calendar.selected).first()).toInt()

    // A day pager can't show a week change that lands mid-week, because it snaps there past the edge.
    val weekCarried: () -> Boolean = remember(pager, pageCount) {
        {
            val monday = mondayPage()
            val sunday = monday + DAYS_IN_WEEK - 1
            val page = pageOf(calendar.selected)
            val at = position()
            paging == CalendarPaging.Week || holds > 0 || at >= monday && at <= sunday || at < monday && page == monday ||
                at > sunday && page == sunday
        }
    }
    val weekOffset: () -> Float = remember(pager, pageCount) {
        {
            when {
                pickedInSheet -> 0f
                paging == CalendarPaging.Week ->
                    pagerWeekOffset(pager.currentPage, pager.currentPageOffsetFraction, pageOf(calendar.selected))
                weekDrag != null -> position() - (weekDrag ?: 0)
                holds > 0 -> 0f
                weekCarried() -> mondayPage().let { monday ->
                    pagerDayOffset(pager.currentPage, pager.currentPageOffsetFraction, monday, monday + DAYS_IN_WEEK - 1)
                }
                else -> 0f
            }
        }
    }
    // The same motion as a swipe of the page, and the only one a closed calendar has.
    val pageDrag = remember(pager, first, pageCount, threshold, paging, today, range) {
        var from = 0f
        // A release still springing to its page, and that page, so the next drag can take over from it.
        var settling: Job? = null
        var settlingTo = 0
        var takenOver = false
        // Set while a finished slide moves the pager from a stand-in onto its day's own page, which is at rest.
        var remapping = false
        // The page a drag counts its steps from, which after a takeover is the one the settle was heading for.
        var startPage = 0
        // Open while a drag is still being set up, which can wait on a settle to stop. The finger's first
        // moves queue meanwhile, or a quick reversal would be measured from after them and read as no move.
        var ready = CompletableDeferred(Unit)
        var queued = 0f
        fun moveBy(delta: Float) {
            val held = weekDrag
            // A week has nowhere to go past the year's ends, however many days are left.
            val allowed = if (held == null) {
                -delta
            } else {
                val lowest = if (held - 1 in standIns) held - 1f else held.toFloat()
                val highest = if (held + 1 in standIns) held + 1f else held.toFloat()
                val size = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
                ((position() - delta / size).coerceIn(lowest, highest) - position()) * size
            }
            pager.dispatchRawDelta(allowed)
        }
        PageDrag(
            start = {
                val gate = CompletableDeferred<Unit>()
                ready = gate
                queued = 0f
                // Opened however this ends, or a release waiting on it would hold the drag count up for good.
                try {
                    // Counted first, so nothing reads the half-settled pager as a resting one meanwhile.
                    holds++
                    // Only one still moving: a finished one has already put the pager on its landing page.
                    val running = settling?.takeIf { it.isActive }
                    // One that has stopped sliding is only moving onto its day's page, which nothing on screen shows.
                    val midSlide = running != null && !remapping
                    settling = null
                    takenOver = running != null
                    running?.cancelAndJoin()
                    takenOver = false
                    pager.stopScroll()
                    startPage = when {
                        midSlide -> settlingTo
                        running != null && paging == CalendarPaging.Day -> pageOf(calendar.selected)
                        else -> position().roundToInt()
                    }
                    if (paging == CalendarPaging.Day) {
                        // Mid-settle, the pager is between stand-ins and the selection has already moved on, so the
                        // drag carries on around the page the settle was heading for, just as it stands on screen.
                        // Moving the pager to the day's own page now would skip the rest of the slide.
                        val page = startPage
                        if (!midSlide) pager.scrollToPage(page)
                        weekDrag = page
                        standIns = listOf(-1, 1).mapNotNull { side ->
                            weekTarget(calendar.selected, side, today, range)?.let { page + side to it }
                        }.toMap() + (page to calendar.selected)
                    }
                    from = position()
                    moveBy(queued)
                    queued = 0f
                } finally {
                    gate.complete(Unit)
                }
            },
            move = { delta -> if (ready.isCompleted) moveBy(delta) else queued += delta },
            stop = { velocity ->
                val gate = ready
                settling = scope.launch {
                    try {
                        gate.await()
                        val at = position()
                        val pageSize = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
                        val travel = (at - from) * pageSize
                        // The drag's own page, as a drag that took over a settle starts between two pages.
                        val start = startPage
                        val forward = if (travel != 0f) travel > 0 else velocity < 0
                        val moved = abs(travel) > threshold || abs(velocity) > FLING_VELOCITY
                        val next = (if (moved) start + (if (forward) 1 else -1) else start).coerceIn(0, pageCount - 1)
                        val target = if (weekDrag != null && next !in standIns) start else next
                        settlingTo = target
                        // Chosen as soon as the release decides, so the week arrives with its day already
                        // picked. The drag's page moves with it, so the week line stays where it is.
                        val landing = standIns[target] ?: if (paging == CalendarPaging.Week) weekLanding(dateOf(target), today, range) else null
                        if (landing != null && landing != calendar.selected) {
                            if (weekDrag != null) weekDrag = target
                            stepped = landing
                            calendar.select(landing)
                        }
                        // By hand, because animateScrollToPage drops the finger's speed.
                        pager.scroll {
                            var scrolled = 0f
                            animate(0f, (target - at) * pageSize, -velocity, spec) { value, _ ->
                                scrolled += scrollBy(value - scrolled)
                            }
                        }
                        weekDrag = null
                        remapping = true
                        // The page on show already holds this day, so moving under it changes nothing.
                        pager.scrollToPage(if (standIns[target] != null) pageOf(standIns.getValue(target)) else target)
                    } finally {
                        remapping = false
                        // A drag taking over sets these again itself, and clearing them first would show the
                        // pager's own day for a frame where a week's stand-in should be.
                        if (!takenOver) {
                            weekDrag = null
                            standIns = emptyMap()
                        }
                        holds--
                    }
                }
            },
        )
    }

    // The day the pager is at, part ways between two while it moves, for the circle to go along with it. A jump has
    // no such day, as it skips the pages between, and neither does a drag of the week.
    val dayPosition: () -> Double? = remember(pager, first) {
        {
            if (paging == CalendarPaging.Day && jumps == 0 && holds == 0 && weekDrag == null && standIns.isEmpty()) {
                first.toEpochDay() + position().toDouble()
            } else {
                null
            }
        }
    }

    val month: @Composable (Modifier) -> Unit = { place -> MorphingCalendar(
        state = calendar,
        marks = marks,
        range = range,
        today = today,
        onMonthShown = onMonthShown,
        modifier = place,
        pickDays = pickDays,
        weekOffset = weekOffset,
        weekCarried = weekCarried,
        pageDrag = pageDrag,
        dayPosition = dayPosition,
    ) }
    val start = contentPadding.calculateStartPadding(direction)
    val rows = PaddingValues(
        start = start,
        end = contentPadding.calculateEndPadding(direction),
        top = 6.dp,
        bottom = contentPadding.calculateBottomPadding(),
    )
    if (split == null) {
        month(Modifier.padding(top = top))
        HorizontalPager(
            state = pager,
            modifier = modifier.fillMaxSize().padding(top = top + CalendarClosedHeight).clipToBounds(),
        ) { index -> page(standIns[index] ?: dateOf(index), rows) }
        return
    }
    val locale = rememberLocale()
    Row(modifier.fillMaxSize()) {
        month(Modifier.width(split).padding(start = start, top = monthTop))
        Box(Modifier.weight(1f).fillMaxHeight().padding(top = top).clipToBounds()) {
            beside {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
                    val date = dateOf(index)
                    // A week's page heads each of its days itself.
                    if (paging == CalendarPaging.Week) page(date, rows) else Column(Modifier.fillMaxSize()) {
                        SectionLabel(
                            weekdayDayMonth(date, locale).replaceFirstChar { it.titlecase(locale) },
                            Modifier.padding(start = start).semantics { heading() },
                        )
                        Box(Modifier.weight(1f)) { page(date, rows) }
                    }
                }
            }
        }
    }
}
