package io.github.expressivevulcan.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTime
import java.time.YearMonth

@Composable
fun TimetableScreen(
    state: TimetableUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    CalendarPage(
        calendar = rememberCalendarState(state.initialDate),
        paging = CalendarPaging.Day,
        range = state.range,
        initialDate = state.initialDate,
        today = state.today,
        marks = state.marks,
        contentPadding = contentPadding,
        onMonthShown = onMonthShown,
        modifier = modifier,
    ) { date, pagePadding ->
        when (val content = state.pageFor(date)) {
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
