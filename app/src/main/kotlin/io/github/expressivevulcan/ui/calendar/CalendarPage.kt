package io.github.expressivevulcan.ui.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class CalendarPaging { Day, Week }

/** A page with no list. Scrollable although it is short, so pull to refresh still reaches it. */
@Composable
fun PageMessage(text: String, padding: PaddingValues, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 26.dp, start = 10.dp),
        )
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
    page: @Composable (date: LocalDate, padding: PaddingValues) -> Unit,
) {
    val unit = if (paging == CalendarPaging.Day) ChronoUnit.DAYS else ChronoUnit.WEEKS
    val first = if (paging == CalendarPaging.Day) range.start else weekOf(range.start).first()
    val pageCount = unit.between(first, range.endInclusive).toInt() + 1
    fun pageOf(date: LocalDate) = unit.between(first, date).toInt().coerceIn(0, pageCount - 1)
    fun dateOf(index: Int): LocalDate = first.plus(index.toLong(), unit)

    // Pages count from the range's start, so a new start needs a new pager or the day would shift.
    val pager = key(first) { rememberPagerState(initialPage = pageOf(calendar.selected)) { pageCount } }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val direction = LocalLayoutDirection.current
    val top = contentPadding.calculateTopPadding()
    // A count, because a tap during a slide starts the new jump before the old one's finally runs.
    var jumps by remember { mutableIntStateOf(0) }

    // Waits for every scroll to end, because a finger can stop a jump on the page it started from.
    LaunchedEffect(pager, first) {
        snapshotFlow { Triple(pager.isScrollInProgress, jumps, pager.settledPage) }.collect { (scrolling, active, settled) ->
            if (scrolling || active > 0) return@collect
            when {
                paging == CalendarPaging.Day -> calendar.select(dateOf(settled))
                pageOf(calendar.selected) != settled -> weekLanding(dateOf(settled), today, range)?.let(calendar::select)
            }
        }
    }
    LaunchedEffect(pager, calendar.selected) {
        val target = pageOf(calendar.selected)
        // The offset counts too: a slide cut short in its first half is still on the page it left.
        if (target == pager.currentPage && pager.currentPageOffsetFraction == 0f) return@LaunchedEffect
        jumps++
        try {
            if (target != pager.currentPage) pager.scrollToPage(pageJump(pager.currentPage, target))
            pager.animateScrollToPage(target, animationSpec = spec)
        } finally {
            jumps--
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

    val weekOffset: (() -> Float)? = if (paging == CalendarPaging.Week) {
        remember(pager, pageCount) {
            { pagerWeekOffset(pager.currentPage, pager.currentPageOffsetFraction, pageOf(calendar.selected)) }
        }
    } else {
        null
    }

    MorphingCalendar(
        state = calendar,
        marks = marks,
        range = range,
        today = today,
        onMonthShown = onMonthShown,
        modifier = Modifier.padding(top = top),
        pickDays = pickDays,
        weekOffset = weekOffset,
    )
    HorizontalPager(
        state = pager,
        modifier = modifier.fillMaxSize().padding(top = top + CalendarClosedHeight).clipToBounds(),
    ) { index ->
        page(
            dateOf(index),
            PaddingValues(
                start = contentPadding.calculateStartPadding(direction),
                end = contentPadding.calculateEndPadding(direction),
                top = 6.dp,
                bottom = contentPadding.calculateBottomPadding(),
            ),
        )
    }
}
