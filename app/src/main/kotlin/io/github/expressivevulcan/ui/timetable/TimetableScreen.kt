package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.calendar.CalendarPage
import io.github.expressivevulcan.ui.calendar.CalendarPaging
import io.github.expressivevulcan.ui.calendar.rememberCalendarState
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.ViewSwitchRoom
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.details.LessonDetails
import io.github.expressivevulcan.ui.details.LessonSheet
import io.github.expressivevulcan.ui.details.lessonDetails
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTimeRoom
import java.time.YearMonth

private data class OpenLesson(val details: LessonDetails, val anchor: Rect)

@Composable
fun TimetableScreen(
    state: TimetableUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<OpenLesson?>(null) }
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val top = contentPadding.calculateTopPadding()

    Box(modifier.fillMaxSize()) {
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
                top = top + ViewSwitchRoom,
                bottom = contentPadding.calculateBottomPadding(),
            ),
            onMonthShown = onMonthShown,
        ) { date, pagePadding ->
            ViewSwitchContent(view, Modifier.fillMaxSize()) { shown ->
                DayPage(
                    state = state,
                    content = if (shown == 0) state.pageFor(date) else state.changesFor(date),
                    padding = pagePadding,
                    onOpen = { lesson, anchor ->
                        open = OpenLesson(lessonDetails(lesson, state.attendanceFor(lesson)), anchor)
                    },
                )
            }
        }
        ViewSwitch(
            options = listOf(stringResource(R.string.timetable_view_lessons), stringResource(R.string.timetable_view_changes)),
            selected = view,
            onSelect = { view = it },
            modifier = Modifier.padding(start = start, end = end, top = top),
        )
    }
    open?.let { LessonSheet(it.details, it.anchor, onDismiss = { open = null }) }
}

@Composable
private fun DayPage(
    state: TimetableUiState,
    content: TimetablePage,
    padding: PaddingValues,
    onOpen: (LessonEntity, Rect) -> Unit,
) {
    when (content) {
        is TimetablePage.Lessons -> LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            item {
                RowGroup {
                    content.lessons.forEachIndexed { index, lesson ->
                        LessonRow(
                            lesson = lesson,
                            isComplete = lesson.isComplete(state.attendanceFor(lesson)),
                            index = index,
                            count = content.lessons.size,
                            onOpen = onOpen,
                        )
                    }
                }
            }
        }
        is TimetablePage.Holiday -> DayMessage(content.name, padding)
        TimetablePage.NoLessons -> DayMessage(stringResource(R.string.timetable_no_lessons), padding)
        TimetablePage.NoChanges -> DayMessage(stringResource(R.string.timetable_no_changes), padding)
        TimetablePage.NotLoaded -> DayMessage(stringResource(R.string.timetable_month_failed), padding)
        TimetablePage.Loading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            LoadingIndicator()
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
private fun LessonRow(
    lesson: LessonEntity,
    isComplete: Boolean,
    index: Int,
    count: Int,
    onOpen: (LessonEntity, Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(lesson, bounds.value) },
        title = lesson.subjectName.orEmpty(),
        subtitle = lessonTimeRoom(lesson),
        statusLine = lessonStatusLine(lesson),
        titleDecoration = if (lesson.takesPlace) null else TextDecoration.LineThrough,
        leading = {
            LessonGlyph(lesson)
        },
        trailing = if (isComplete) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = stringResource(R.string.lesson_finished),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        modifier = modifier.trackBounds(bounds),
    )
}
