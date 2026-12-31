package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.ui.calendar.CalendarPage
import io.github.expressivevulcan.ui.calendar.CalendarPaging
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.calendar.rememberCalendarState
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.ui.components.FloatingViewSwitch
import io.github.expressivevulcan.ui.components.ReviewWhenVisible
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.components.rememberFresh
import io.github.expressivevulcan.ui.details.LessonSheet
import io.github.expressivevulcan.ui.details.OpenLesson
import io.github.expressivevulcan.ui.details.lessonDetails
import io.github.expressivevulcan.ui.home.reviewKey
import java.time.YearMonth

@Composable
fun TimetableScreen(
    state: TimetableUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    unread: Set<String> = emptySet(),
    unreadAttendance: Set<String> = emptySet(),
    onReview: (String) -> Unit = {},
    autoReviewDay: Boolean = false,
    onReviewDay: (Set<String>) -> Unit = {},
) {
    val fresh = rememberFresh(unread)
    var view by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<OpenLesson?>(null) }
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val top = contentPadding.calculateTopPadding()

    FloatingViewSwitch(
        switch = {
            ViewSwitch(
                options = listOf(stringResource(R.string.timetable_view_lessons), stringResource(R.string.timetable_view_changes)),
                selected = view,
                onSelect = { view = it },
                modifier = Modifier.padding(start = start + (firstPaneWidth() ?: 0.dp), end = end, top = top),
            )
        },
        modifier = modifier.fillMaxSize(),
    ) { belowSwitch ->
        CalendarPage(
            calendar = rememberCalendarState(state.initialDate),
            paging = CalendarPaging.Day,
            range = state.range,
            initialDate = state.initialDate,
            today = state.today,
            marks = state.marks,
            contentPadding = PaddingValues(
                start = start,
                end = end,
                top = belowSwitch,
                bottom = contentPadding.calculateBottomPadding(),
            ),
            onMonthShown = onMonthShown,
            monthTop = top,
            visibleDay = { date ->
                val page = if (view == 0) state.pageFor(date) else state.changesFor(date)
                val keys = (page as? TimetablePage.Lessons)?.lessons.orEmpty().flatMap { lesson ->
                    listOfNotNull(lesson.reviewKey().takeIf { it in unread },
                        state.attendanceFor(lesson)?.reviewKey()?.takeIf { it in unreadAttendance })
                }
                ReviewWhenVisible(keys.toSet(), autoReviewDay, onReviewDay)
            },
        ) { date, pagePadding ->
            ViewSwitchContent(view, Modifier.fillMaxSize()) { shown ->
                DayPage(
                    state = state,
                    content = if (shown == 0) state.pageFor(date) else state.changesFor(date),
                    padding = pagePadding,
                    unread = fresh,
                    onOpen = { lesson, anchor ->
                        val attendance = state.attendanceFor(lesson)
                        open = OpenLesson(lessonDetails(lesson, attendance), anchor)
                        if (lesson.reviewKey() in unread) onReview(lesson.reviewKey())
                        if (attendance != null && attendance.reviewKey() in unreadAttendance) onReview(attendance.reviewKey())
                    },
                )
            }
        }
    }
    open?.let { LessonSheet(it.details, it.anchor, onDismiss = { open = null }) }
}

@Composable
private fun DayPage(
    state: TimetableUiState,
    content: TimetablePage,
    padding: PaddingValues,
    unread: Set<String>,
    onOpen: (LessonEntity, Rect) -> Unit,
) {
    // A day still loading gives way to its lessons gently, rather than the spinner snapping to rows.
    Arrival(content, kind = { it::class }) { page ->
        when (page) {
            is TimetablePage.Lessons -> LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                item {
                    RowGroup {
                        page.lessons.forEachIndexed { index, lesson ->
                            val attendance = state.attendanceFor(lesson)
                            LessonRow(
                                lesson = lesson,
                                isFinished = lesson.isFinished(state.now, attendance),
                                index = index,
                                count = page.lessons.size,
                                onOpen = { anchor -> onOpen(lesson, anchor) },
                                showCheck = lesson.isComplete(attendance),
                                unread = lesson.reviewKey() in unread,
                                isCurrent = lesson.isCurrent(state.now),
                            )
                        }
                    }
                }
            }
            is TimetablePage.Holiday -> PageMessage(page.name, padding)
            TimetablePage.NoLessons -> PageMessage(stringResource(R.string.timetable_no_lessons), padding)
            TimetablePage.NoChanges -> PageMessage(stringResource(R.string.timetable_no_changes), padding)
            TimetablePage.NotLoaded -> PageMessage(stringResource(R.string.timetable_month_failed), padding)
            TimetablePage.Loading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                LoadingIndicator()
            }
        }
    }
}
