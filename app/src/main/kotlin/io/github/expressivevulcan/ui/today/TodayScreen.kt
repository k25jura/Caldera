package io.github.expressivevulcan.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.GradeChip
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.IconTile
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.TileTone
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.lessonTime
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.format.weekdayName
import io.github.expressivevulcan.ui.grades.gradeTone

@Composable
fun TodayScreen(
    state: TodayUiState,
    onOpenGrades: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.next?.let { next -> item { NextLessonCard(next) } }

        if (state.newGrades.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.today_new_grades)) }
            item {
                RowGroup {
                    state.newGrades.forEachIndexed { index, grade ->
                        GroupRow(
                            position = rowPosition(index, state.newGrades.size),
                            onClick = onOpenGrades,
                            title = grade.subjectName,
                            subtitle = listOfNotNull(grade.columnName, grade.createdAt?.let { shortDate(it) })
                                .joinToString(" · "),
                            leading = { GradeChip(grade.content, gradeTone(grade.value), large = true) },
                        )
                    }
                }
            }
        }

        if (state.restOfToday.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.today_rest)) }
            item {
                RowGroup {
                    state.restOfToday.forEachIndexed { index, lesson ->
                        RestOfTodayRow(lesson, index, state.restOfToday.size)
                    }
                }
            }
        }

        if (state.next == null && state.newGrades.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.today_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 32.dp, start = 10.dp, end = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun NextLessonCard(next: NextLesson, modifier: Modifier = Modifier) {
    val lesson = next.lesson
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = when {
                    next.isInProgress -> stringResource(R.string.today_now)
                    next.isToday -> stringResource(R.string.today_next)
                    else -> stringResource(R.string.today_next_on, weekdayName(lesson.date))
                },
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = lesson.subjectName.orEmpty(),
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(lessonDetails(lesson), style = MaterialTheme.typography.bodyMedium)
            if (lesson.status == LessonStatus.Changed) {
                Text(
                    text = listOfNotNull(stringResource(R.string.lesson_changed), lesson.note).joinToString(": "),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun RestOfTodayRow(lesson: LessonEntity, index: Int, count: Int) {
    val cancelled = lesson.status == LessonStatus.Cancelled
    GroupRow(
        position = rowPosition(index, count),
        onClick = null,
        title = lesson.subjectName.orEmpty(),
        subtitle = if (cancelled) {
            listOfNotNull(stringResource(R.string.lesson_cancelled), lesson.note).joinToString(": ")
        } else {
            lessonDetails(lesson)
        },
        leading = {
            IconTile(
                icon = if (cancelled) R.drawable.ic_event_busy else R.drawable.ic_schedule,
                tone = if (cancelled) TileTone.Error else TileTone.Primary,
            )
        },
    )
}

@Composable
private fun lessonDetails(lesson: LessonEntity): String =
    listOfNotNull(lessonTime(lesson.startTime, lesson.endTime), lesson.room, lesson.teacherName).joinToString(" · ")
