package io.github.expressivevulcan.ui.attendance

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.ui.calendar.CalendarPage
import io.github.expressivevulcan.ui.calendar.CalendarPaging
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.calendar.rememberCalendarState
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.ui.components.FloatingViewSwitch
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.ReviewWhenVisible
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.components.rememberFresh
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.swipeStep
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.details.LessonSheet
import io.github.expressivevulcan.ui.details.OpenLesson
import io.github.expressivevulcan.ui.details.lessonDetails
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.lessonTime
import io.github.expressivevulcan.ui.home.reviewKey
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.attendanceStyle
import java.time.YearMonth

@Composable
fun AttendanceScreen(
    state: AttendanceUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    onYearShown: (List<YearMonth>) -> Unit = {},
    unread: Set<String> = emptySet(),
    onReview: (String) -> Unit = {},
    onJustify: ((AttendanceEntity) -> Unit)? = null,
    requested: Set<String> = emptySet(),
    autoReviewDay: Boolean = false,
    onReviewDay: (Set<String>) -> Unit = {},
) {
    val fresh = rememberFresh(unread)
    var view by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<OpenLesson?>(null) }
    // Above the switch, because the calendar leaves composition while Year is showing.
    val calendar = rememberCalendarState(state.initialDate)
    val spec = AppSpring.sheetClose<Float>()
    val split = firstPaneWidth()
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val top = contentPadding.calculateTopPadding()
    val bottom = contentPadding.calculateBottomPadding()

    LaunchedEffect(view) {
        if (view != 0 && calendar.isOpen) calendar.close(spec)
        if (view != 0) onYearShown(monthsSoFar(state.range, state.today))
    }

    FloatingViewSwitch(
        switch = {
            ViewSwitch(
                options = listOf(stringResource(R.string.attendance_view_calendar), stringResource(R.string.attendance_view_year)),
                selected = view,
                onSelect = { view = it },
                modifier = Modifier.padding(start = start + (split ?: 0.dp), end = end, top = top),
            )
        },
        // Child day and month pagers get first refusal. The switch itself always changes views.
        modifier = modifier.fillMaxSize().swipeStep(Orientation.Horizontal, !calendar.isOpen) {
            view = (view + it).coerceIn(0, 1)
        },
    ) { belowSwitch ->
        val days: @Composable (@Composable (@Composable () -> Unit) -> Unit) -> Unit = { beside ->
            CalendarPage(
                calendar = calendar,
                paging = CalendarPaging.Day,
                range = state.range,
                initialDate = state.initialDate,
                today = state.today,
                marks = state.marks,
                contentPadding = PaddingValues(start = start, end = end, top = belowSwitch, bottom = bottom),
                onMonthShown = onMonthShown,
                monthTop = top,
                beside = beside,
                visibleDay = { date ->
                    val rows = (state.pageFor(date) as? AttendancePage.Entries)?.rows.orEmpty()
                    ReviewWhenVisible(rows.map { it.reviewKey() }.filter { it in unread }.toSet(),
                        autoReviewDay && view == 0, onReviewDay)
                },
            ) { date, padding ->
                Column(Modifier.fillMaxSize()) {
                    Legend(state.legend(calendar.shownMonth), Modifier.padding(start = start, end = end, top = 6.dp))
                    Arrival(state.pageFor(date), kind = { it::class }, Modifier.weight(1f)) { page ->
                        when (page) {
                            is AttendancePage.Entries -> LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                                item {
                                    RowGroup {
                                        page.rows.forEachIndexed { index, row ->
                                            val key = row.reviewKey()
                                            AttendanceRow(row, index, page.rows.size, key in fresh, onJustify, requested) { anchor ->
                                                val details = state.lessonFor(row)?.let { lessonDetails(it, row) } ?: lessonDetails(row)
                                                open = OpenLesson(details, anchor)
                                                if (key in unread) onReview(key)
                                            }
                                        }
                                    }
                                }
                            }
                            is AttendancePage.Holiday -> PageMessage(page.name, padding)
                            AttendancePage.NothingMarked -> PageMessage(stringResource(R.string.attendance_nothing_marked), padding, icon = R.drawable.ic_task_alt)
                            AttendancePage.NotLoaded -> PageMessage(stringResource(R.string.timetable_month_failed), padding)
                            AttendancePage.Loading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                LoadingIndicator()
                            }
                        }
                    }
                }
            }
        }
        val year: @Composable (Dp) -> Unit = { yearTop ->
            // Starts its scroll below the switch's gap, so the year scrolled up stops short of the switch.
            YearView(
                year = state.year,
                padding = PaddingValues(start = start, end = end, bottom = bottom),
                modifier = Modifier.padding(top = yearTop).testTag("attendance_year"),
            )
        }
        if (split == null) {
            ViewSwitchContent(view, Modifier.fillMaxSize()) { shown -> if (shown == 0) days { it() } else year(belowSwitch) }
        } else {
            // The month stays where it is, and the year takes the place of the day beside it.
            days { day -> ViewSwitchContent(view, Modifier.fillMaxSize()) { shown -> if (shown == 0) day() else year(0.dp) } }
        }
    }
    open?.let { LessonSheet(it.details, it.anchor, onDismiss = { open = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(statuses: List<AttendanceStatus>, modifier: Modifier = Modifier) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        statuses.forEach { status ->
            val style = attendanceStyle(status)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(style.icon), null, Modifier.size(16.dp), style.color)
                Text(
                    text = attendanceLabel(status),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AttendanceRow(row: AttendanceEntity, index: Int, count: Int, unread: Boolean,
    onJustify: ((AttendanceEntity) -> Unit)?, requested: Set<String>, onOpen: (Rect) -> Unit) {
    val style = attendanceStyle(row.status)
    val bounds = remember { mutableStateOf(Rect.Zero) }
    val time = lessonTime(row.startTime, row.endTime)
    val canRequest = onJustify != null && row.status == AttendanceStatus.Absent && (row.lessonClassId ?: 0) > 0
    val filed = "requested:${row.lessonClassId}" in requested || row.justificationStatus != null
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        unread = unread,
        title = row.title.orEmpty(),
        subtitle = when {
            row.position != null && time != null -> stringResource(R.string.lesson_number_time, row.position!!, time)
            else -> time
        },
        leading = { Icon(painterResource(style.icon), attendanceLabel(row.status), Modifier.size(28.dp), style.color) },
        statusLine = when {
            !canRequest -> null
            row.justificationStatus != null -> stringResource(R.string.journal_recorded)
            filed -> stringResource(R.string.journal_requested)
            else -> stringResource(R.string.journal_justify)
        },
        statusColor = MaterialTheme.colorScheme.primary,
        trailing = if (!canRequest || filed) null else ({
            androidx.compose.material3.FilledTonalIconButton({ onJustify(row) }) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.journal_justify))
            }
        }),
        modifier = Modifier.trackBounds(bounds),
    )
}
