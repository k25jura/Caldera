package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.calendar.CalendarClosedHeight
import io.github.expressivevulcan.ui.calendar.MorphingCalendar
import io.github.expressivevulcan.ui.calendar.rememberCalendarState
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTime
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val NEARBY_PAGES = 1

@Composable
fun TimetableScreen(
    state: TimetableUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = state.range.start
    val pageCount = ChronoUnit.DAYS.between(first, state.range.endInclusive).toInt() + 1
    fun pageOf(date: LocalDate) = ChronoUnit.DAYS.between(first, date).toInt().coerceIn(0, pageCount - 1)

    val calendar = rememberCalendarState(state.initialDate)
    // Pages count from the range's start, so a new start needs a new pager or the day would shift.
    val pager = key(first) { rememberPagerState(initialPage = pageOf(calendar.selected)) { pageCount } }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val direction = LocalLayoutDirection.current
    val top = contentPadding.calculateTopPadding()

    LaunchedEffect(pager, first) {
        snapshotFlow { pager.settledPage }.collect { calendar.select(first.plusDays(it.toLong())) }
    }
    LaunchedEffect(calendar.selected) {
        val target = pageOf(calendar.selected)
        when {
            target == pager.currentPage -> Unit
            abs(target - pager.currentPage) <= NEARBY_PAGES -> pager.animateScrollToPage(target, animationSpec = spec)
            else -> pager.scrollToPage(target)
        }
    }

    // Saved, so recreating the Activity keeps the day the pupil chose. A new date always moves it, and
    // data arriving only moves a day nobody has changed: loading a month must not pull the pupil away.
    val openingDate = state.initialDate.toString()
    val todayDate = state.today.toString()
    var seenOpeningDate by rememberSaveable { mutableStateOf(openingDate) }
    var seenToday by rememberSaveable { mutableStateOf(todayDate) }
    LaunchedEffect(openingDate, todayDate) {
        val untouched = calendar.selected.toString() == seenOpeningDate && !calendar.isOpen
        val newDay = todayDate != seenToday
        seenOpeningDate = openingDate
        seenToday = todayDate
        if (newDay || untouched) calendar.select(state.initialDate)
    }

    MorphingCalendar(
        state = calendar,
        marks = state.marks,
        range = state.range,
        today = state.today,
        onMonthShown = onMonthShown,
        modifier = Modifier.padding(top = top),
    )
    HorizontalPager(
        state = pager,
        modifier = modifier.fillMaxSize().padding(top = top + CalendarClosedHeight).clipToBounds(),
    ) { page ->
        val pagePadding = PaddingValues(
            start = contentPadding.calculateStartPadding(direction),
            end = contentPadding.calculateEndPadding(direction),
            top = 6.dp,
            bottom = contentPadding.calculateBottomPadding(),
        )
        when (val content = state.pageFor(first.plusDays(page.toLong()))) {
            is TimetablePage.Lessons -> LazyColumn(contentPadding = pagePadding, modifier = Modifier.fillMaxSize()) {
                item {
                    RowGroup {
                        content.lessons.forEachIndexed { index, lesson -> LessonRow(lesson, index, content.lessons.size) }
                    }
                }
            }
            is TimetablePage.Holiday -> DayMessage(content.name, pagePadding)
            TimetablePage.NoLessons -> DayMessage(stringResource(R.string.timetable_no_lessons), pagePadding)
            TimetablePage.NotLoaded -> DayMessage(stringResource(R.string.timetable_month_failed), pagePadding)
            TimetablePage.Loading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                LoadingIndicator()
            }
        }
    }
}

/** Scrollable although it is short, so pull to refresh still reaches it. */
@Composable
private fun DayMessage(text: String, padding: PaddingValues, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 26.dp, start = 10.dp),
        )
    }
}

@Composable
private fun LessonRow(lesson: LessonEntity, index: Int, count: Int, modifier: Modifier = Modifier) {
    val cancelled = !lesson.takesPlace
    val statusLine = lessonStatusLine(lesson)
    GroupRow(
        position = rowPosition(index, count),
        onClick = null,
        title = lesson.subjectName.orEmpty(),
        subtitle = listOfNotNull(lessonTime(lesson.startTime, lesson.endTime), lesson.room, lesson.teacherName)
            .joinToString(" · ")
            .ifEmpty { null },
        statusLine = statusLine,
        titleDecoration = if (cancelled) TextDecoration.LineThrough else null,
        leading = {
            LessonGlyph(lesson)
        },
        modifier = modifier,
    )
}
