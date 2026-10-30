package io.github.expressivevulcan.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val ListPadding = PaddingValues(16.dp)
private val ItemSpacing = Arrangement.spacedBy(12.dp)

@Composable
fun GradesTab(subjects: List<SubjectGrades>, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = ItemSpacing) {
        if (subjects.isEmpty()) {
            item { EmptyMessage(stringResource(R.string.grades_empty)) }
        }
        items(subjects, key = { it.name }) { subject ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(subject.name, style = MaterialTheme.typography.titleMedium)
                    subject.grades.forEach { GradeRow(it) }
                }
            }
        }
    }
}

@Composable
private fun GradeRow(grade: GradeEntity, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = grade.content,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(56.dp),
        )
        Column {
            Text(
                text = stringResource(
                    R.string.grade_details,
                    grade.columnName,
                    BigDecimal.valueOf(grade.weight).stripTrailingZeros().toPlainString(),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            grade.createdAt?.let { Text(formatDate(it), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun TimetableTab(
    days: List<TimetableDay>,
    selectedDay: TimetableDay?,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = ItemSpacing) {
        if (selectedDay == null) {
            item { EmptyMessage(stringResource(R.string.timetable_empty)) }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(days, key = { it.date.toEpochDay() }) { day ->
                        FilterChip(
                            selected = day.date == selectedDay.date,
                            onClick = { onSelectDay(day.date) },
                            label = { Text(day.date.format(DAY_CHIP_FORMAT)) },
                        )
                    }
                }
            }
            items(selectedDay.lessons, key = { it.id }) { LessonCard(it) }
        }
    }
}

@Composable
private fun LessonCard(lesson: LessonEntity, modifier: Modifier = Modifier) {
    val cancelled = lesson.status == LessonStatus.Cancelled
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val start = lesson.startTime
            val end = lesson.endTime
            if (start != null && end != null) {
                Text(
                    stringResource(R.string.lesson_time, formatTime(start), formatTime(end)),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Text(
                text = lesson.subjectName.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            )
            val place = listOfNotNull(lesson.room, lesson.teacherName, lesson.groupName).joinToString(" · ")
            if (place.isNotEmpty()) Text(place, style = MaterialTheme.typography.bodySmall)

            val statusLabel = when (lesson.status) {
                LessonStatus.Cancelled -> stringResource(R.string.lesson_cancelled)
                LessonStatus.Changed -> stringResource(R.string.lesson_changed)
                LessonStatus.Planned -> null
            }
            if (statusLabel != null) {
                Text(
                    text = listOfNotNull(statusLabel, lesson.note).joinToString(": "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun AttendanceTab(summary: AttendanceSummary, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = ItemSpacing) {
        if (summary.days.isEmpty()) {
            item { EmptyMessage(stringResource(R.string.attendance_empty)) }
        } else {
            item { AttendanceHeader(summary) }
        }
        items(summary.days, key = { it.date.toEpochDay() }) { day ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(formatDate(day.date), style = MaterialTheme.typography.titleSmall)
                    HorizontalDivider()
                    day.rows.forEach { AttendanceRow(it) }
                }
            }
        }
    }
}

@Composable
private fun AttendanceHeader(summary: AttendanceSummary, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            summary.percent?.let { percent ->
                Text(
                    text = stringResource(R.string.attendance_percent, "%.1f".format(Locale.getDefault(), percent)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(
                    R.string.attendance_counts,
                    summary.present,
                    summary.late,
                    summary.absent,
                    summary.excused,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AttendanceRow(row: AttendanceEntity, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(row.subjectName.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(
            text = row.presenceName ?: statusLabel(row.status),
            style = MaterialTheme.typography.labelMedium,
            color = if (row.status in NEEDS_ATTENTION) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun statusLabel(status: AttendanceStatus): String = stringResource(
    when (status) {
        AttendanceStatus.Present -> R.string.attendance_status_present
        AttendanceStatus.Absent -> R.string.attendance_status_absent
        AttendanceStatus.Excused -> R.string.attendance_status_excused
        AttendanceStatus.Late -> R.string.attendance_status_late
        AttendanceStatus.Other -> R.string.attendance_status_other
        AttendanceStatus.Unmarked -> R.string.attendance_not_marked
    },
)

@Composable
private fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 32.dp),
    )
}

private val NEEDS_ATTENTION = setOf(AttendanceStatus.Absent, AttendanceStatus.Late)
private val DAY_CHIP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d")
private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun formatTime(time: LocalTime): String = time.format(TIME_FORMAT)

private fun formatDate(date: LocalDate): String = date.format(DATE_FORMAT)
