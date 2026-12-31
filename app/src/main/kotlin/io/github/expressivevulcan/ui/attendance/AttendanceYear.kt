package io.github.expressivevulcan.ui.attendance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PageHeading
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.bottomCorner
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.topCorner
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.ui.theme.attendanceStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val InnerCorner = 7.dp
private val StepperHeight = 56.dp
private const val MonthWeight = 3f
private const val WideWeight = 1.7f
private const val MIN_WEIGHT = 0.1f
private const val DISABLED_ALPHA = 0.38f
private const val TINT_ALPHA = 0.16f
private const val TAP_HOLD_MILLIS = 140L

/** [present] is null until the month's rows are in. [yearShown] sets apart a month past New Year. */
data class AttendanceMonth(
    val month: Int,
    val allAbsences: Int,
    val excused: Int,
    val unexcused: Int,
    val late: Int,
    val present: Int? = 0,
    val yearShown: Int? = null,
)

data class AttendanceYear(val percent: Double?, val months: List<AttendanceMonth>) {
    val total: AttendanceMonth
        get() = AttendanceMonth(
            month = TOTAL_MONTH,
            allAbsences = months.sumOf { it.allAbsences },
            excused = months.sumOf { it.excused },
            unexcused = months.sumOf { it.unexcused },
            late = months.sumOf { it.late },
            present = if (months.any { it.present == null }) null else months.sumOf { it.present ?: 0 },
        )
}

// VULCAN keeps the total so far in a row with no month of its own.
private const val TOTAL_MONTH = 0
private const val MONTHS = 12
private const val SEPTEMBER_FIRST = 3

/** Every month of the school year so far, which the year's Present counts need. */
fun monthsSoFar(range: ClosedRange<LocalDate>, today: LocalDate): List<YearMonth> {
    val last = YearMonth.from(minOf(today, range.endInclusive))
    return generateSequence(YearMonth.from(range.start)) { it.plusMonths(1) }.takeWhile { it <= last }.toList()
}

/**
 * Newest first in school-year order. A month that spans two terms adds up. VULCAN's monthly figures have no
 * count of present lessons, so those come from [rows], and a month in [range] missing from [loaded] with no
 * rows yet is unknown rather than zero. Trips stay out, as they do of every other total.
 */
fun attendanceYear(
    months: List<PresenceMonthEntity>,
    term: PeriodEntity?,
    calculated: Double?,
    rows: List<AttendanceEntity> = emptyList(),
    range: ClosedRange<LocalDate>? = null,
    loaded: Set<YearMonth> = emptySet(),
): AttendanceYear {
    val total = months.firstOrNull { it.month == TOTAL_MONTH && it.periodId == term?.id }?.percentage
    val present = rows
        .filter { it.status == AttendanceStatus.Present && range?.contains(it.date) != false }
        .groupingBy { YearMonth.from(it.date) }
        .eachCount()
    val perMonth = months.filter { it.month in Month.JANUARY.value..Month.DECEMBER.value }.groupBy { it.month }
    fun inYear(month: Int) = range?.let { if (month >= it.start.monthValue) YearMonth.of(it.start.year, month) else YearMonth.of(it.start.year + 1, month) }
    return AttendanceYear(
        percent = total ?: calculated,
        months = (perMonth.keys + present.keys.map { it.monthValue })
            .map { month ->
                val rowsOfMonth = perMonth[month].orEmpty()
                val excused = rowsOfMonth.sumOf { it.absencesJustified }
                val unexcused = rowsOfMonth.sumOf { it.absences }
                val yearMonth = inYear(month)
                val counted = if (yearMonth == null) present.entries.filter { it.key.monthValue == month }.sumOf { it.value } else present[yearMonth]
                AttendanceMonth(
                    month = month,
                    allAbsences = excused + unexcused,
                    excused = excused,
                    unexcused = unexcused,
                    late = rowsOfMonth.sumOf { it.lateArrivals + it.lateArrivalsJustified },
                    present = counted ?: if (yearMonth == null || yearMonth in loaded) 0 else null,
                    yearShown = yearMonth?.year?.takeIf { it != range?.start?.year },
                )
            }
            .sortedByDescending { (it.month + SEPTEMBER_FIRST) % MONTHS },
    )
}

@Composable
fun YearView(year: AttendanceYear, padding: PaddingValues, modifier: Modifier = Modifier) {
    Arrival(year.percent == null && year.months.isEmpty(), kind = { it }) { empty ->
        if (empty) {
            PageMessage(stringResource(R.string.attendance_empty), padding, modifier, icon = R.drawable.ic_task_alt)
            return@Arrival
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
        ) {
            year.percent?.let { YearHero(it) }
            if (year.months.isNotEmpty()) {
                Totals(year.total)
                MonthPages(year.months.asReversed())
            }
        }
    }
}

@Composable
private fun YearHero(percent: Double) {
    val locale = rememberLocale()
    PageHeading(
        title = stringResource(R.string.attendance_caption),
        value = stringResource(R.string.percent_value, decimal(percent, locale, digits = 1)),
        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
    )
}

private class Count(val icon: Int, val tint: Color, val label: Int, val value: Int?, val container: Color? = null)

@Composable
private fun counts(month: AttendanceMonth, absent: Int): List<Count> {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    val present = attendanceStyle(AttendanceStatus.Present)
    return listOf(
        Count(present.icon, present.color, R.string.attendance_status_present, month.present, present.color.copy(alpha = TINT_ALPHA)),
        Count(R.drawable.ic_event_busy, scheme.onSurfaceVariant, absent, month.allAbsences),
        Count(R.drawable.ic_task_alt, tokens.attendanceExcused, R.string.attendance_excused, month.excused),
        Count(R.drawable.ic_cancel, scheme.error, R.string.attendance_unexcused, month.unexcused),
        Count(R.drawable.ic_schedule, tokens.attendanceLate, R.string.attendance_late, month.late),
    )
}

@Composable
private fun countText(value: Int?) = value?.toString() ?: stringResource(R.string.grades_no_value)

/** One block: Present across the whole width, as the figure most lessons fall under, and the rest in pairs below it. */
@Composable
private fun Totals(total: AttendanceMonth) {
    val all = counts(total, R.string.attendance_status_absent)
    val outer = topCorner(RowPosition.First)
    val inner = bottomCorner(RowPosition.First)
    val rows = all.drop(1).chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Tile(all.first(), RoundedCornerShape(outer, outer, inner, inner), Modifier.fillMaxWidth())
        rows.forEachIndexed { row, pair ->
            val bottom = if (row == rows.lastIndex) outer else inner
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                Tile(pair.first(), RoundedCornerShape(inner, inner, inner, bottom), Modifier.weight(1f).fillMaxHeight())
                Tile(pair.last(), RoundedCornerShape(inner, inner, bottom, inner), Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun Tile(count: Count, shape: Shape, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(shape)
            .background(count.container ?: MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Icon(painterResource(count.icon), null, Modifier.size(24.dp), count.tint)
        Column {
            Text(countText(count.value), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(count.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Oldest to newest, opening on the newest, so the left arrow goes back as it does on the calendar. */
@Composable
private fun MonthPages(months: List<AttendanceMonth>) {
    val pager = rememberPagerState(initialPage = months.lastIndex) { months.size }
    val scope = rememberCoroutineScope()
    fun step(by: Int) {
        scope.launch { pager.animateScrollToPage(pager.currentPage + by, animationSpec = AppSpring.page()) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MonthStepper(
            months = months,
            page = pager.currentPage,
            onBack = { step(-1) },
            onNext = { step(1) },
        )
        HorizontalPager(state = pager, pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
            RowGroup {
                val rows = counts(months[page], R.string.attendance_all_absences)
                rows.forEachIndexed { index, count -> CountRow(count, rowPosition(index, rows.size)) }
            }
        }
    }
}

/** Two arrows and the month between them. The arrow in use widens and squeezes the month, as media controls do. */
@Composable
private fun MonthStepper(months: List<AttendanceMonth>, page: Int, onBack: () -> Unit, onNext: () -> Unit) {
    val locale = rememberLocale()
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth().height(StepperHeight)) {
        StepButton(R.drawable.ic_chevron_left, R.string.calendar_previous_month, page > 0, onBack)
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                val motion = AppSpring.page<IntOffset>()
                (fadeIn(AppSpring.page()) + slideInHorizontally(motion) { it / 4 * direction })
                    .togetherWith(fadeOut(AppSpring.page()) + slideOutHorizontally(motion) { -it / 4 * direction })
            },
            contentAlignment = Alignment.Center,
            label = "month",
            modifier = Modifier
                .weight(MonthWeight)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = TINT_ALPHA)),
        ) { shown ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = monthLabel(months[shown], locale),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
        StepButton(R.drawable.ic_chevron_right, R.string.calendar_next_month, page < months.lastIndex, onNext)
    }
}

private fun monthLabel(month: AttendanceMonth, locale: Locale): String {
    val name = Month.of(month.month).getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
    return listOfNotNull(name, month.yearShown?.toString()).joinToString(" ")
}

@Composable
private fun RowScope.StepButton(icon: Int, description: Int, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // A tap is over sooner than the spring can show it, so it holds the wide shape a moment longer.
    var tapped by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(tapped) {
        if (tapped > 0) {
            held = true
            delay(TAP_HOLD_MILLIS)
            held = false
        }
    }
    val wide = pressed || held
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val width by animateFloatAsState(if (wide) WideWeight else 1f, spring)
    val corner by animateDpAsState(if (wide) InnerCorner else StepperHeight / 2, MaterialTheme.motionScheme.fastSpatialSpec())
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(width.coerceAtLeast(MIN_WEIGHT))
            .fillMaxHeight()
            .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(source, ripple(), enabled, role = Role.Button) {
                tapped++
                onClick()
            },
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(description),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
        )
    }
}

@Composable
private fun CountRow(count: Count, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(count.label),
        leading = { Icon(painterResource(count.icon), null, Modifier.size(28.dp), count.tint) },
        trailing = { Text(countText(count.value), style = MaterialTheme.typography.titleLarge) },
        containerColor = count.container ?: MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
