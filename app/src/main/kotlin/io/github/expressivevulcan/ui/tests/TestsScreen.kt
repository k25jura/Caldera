package io.github.expressivevulcan.ui.tests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.ui.calendar.CalendarPage
import io.github.expressivevulcan.ui.calendar.CalendarPaging
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.calendar.rememberCalendarState
import io.github.expressivevulcan.ui.calendar.weekOf
import io.github.expressivevulcan.ui.components.Arrival
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.ReviewWhenVisible
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.rememberFresh
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.details.TestSheet
import io.github.expressivevulcan.ui.format.dayDescription
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.home.reviewKey
import io.github.expressivevulcan.ui.theme.testTypeColor
import java.time.LocalDate
import java.time.YearMonth

private data class OpenTest(val exam: ExamEntity, val anchor: Rect)

@Composable
fun TestsScreen(
    state: TestsUiState,
    contentPadding: PaddingValues,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    unread: Set<String> = emptySet(),
    onReview: (String) -> Unit = {},
    autoReviewDay: Boolean = false,
    onReviewDay: (Set<String>) -> Unit = {},
) {
    val fresh = rememberFresh(unread)
    val calendar = rememberCalendarState(state.initialDate)
    var open by remember { mutableStateOf<OpenTest?>(null) }

    CalendarPage(
        calendar = calendar,
        paging = CalendarPaging.Week,
        range = state.range,
        initialDate = state.initialDate,
        today = state.today,
        marks = state.marks,
        contentPadding = contentPadding,
        onMonthShown = onMonthShown,
        modifier = modifier,
        visibleDay = { date ->
            val exams = state.weeks[weekOf(date).first()]?.firstOrNull { it.date == date }?.exams.orEmpty()
            ReviewWhenVisible(exams.map { it.reviewKey() }.filter { it in unread }.toSet(), autoReviewDay, onReviewDay)
        },
    ) { monday, padding ->
        WeekPage(
            monday = monday,
            days = state.weeks[monday].orEmpty(),
            selected = calendar.selected,
            padding = padding,
            unread = fresh,
            onOpen = { exam, anchor ->
                open = OpenTest(exam, anchor)
                if (exam.reviewKey() in unread) onReview(exam.reviewKey())
            },
        )
    }
    open?.let { TestSheet(it.exam, it.anchor, onDismiss = { open = null }) }
}

@Composable
private fun WeekPage(
    monday: LocalDate,
    days: List<TestsDay>,
    selected: LocalDate,
    padding: PaddingValues,
    unread: Set<String>,
    onOpen: (ExamEntity, Rect) -> Unit,
) {
    Arrival(days.isEmpty(), kind = { it }) { empty ->
        if (empty) {
            PageMessage(stringResource(R.string.tests_empty_week), padding, icon = R.drawable.ic_assignment)
            return@Arrival
        }
        val list = rememberLazyListState()
        val locale = rememberLocale()
        LaunchedEffect(selected, days) {
            if (selected in weekOf(monday)) headerFor(days, selected)?.let { list.animateScrollToItem(it) }
        }
        LazyColumn(
            state = list,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(days, key = { it.date.toEpochDay() }) { day ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel(dayDescription(day.date, locale))
                    RowGroup {
                        day.exams.forEachIndexed { index, exam ->
                            TestRow(exam, index, day.exams.size, exam.reviewKey() in unread, onOpen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TestRow(exam: ExamEntity, index: Int, count: Int, unread: Boolean, onOpen: (ExamEntity, Rect) -> Unit) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(exam, bounds.value) },
        title = exam.subjectName,
        titleColor = testTypeColor(exam.type),
        unread = unread,
        subtitle = exam.description.ifBlank { null },
        modifier = Modifier.trackBounds(bounds),
    )
}
