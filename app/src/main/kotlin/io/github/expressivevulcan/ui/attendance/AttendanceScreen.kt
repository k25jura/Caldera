package io.github.expressivevulcan.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.ui.components.CountUpNumber
import io.github.expressivevulcan.ui.components.GlyphTone
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate

@Composable
fun AttendanceScreen(state: AttendanceUiState, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.percent?.let { percent -> item { PercentHero(percent) } }

        if (state.days.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.attendance_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 32.dp, start = 10.dp),
                )
            }
        } else {
            item { CountRows(state) }
        }

        items(state.days, key = { it.date.toEpochDay() }) { day ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(shortDate(day.date))
                RowGroup {
                    day.rows.forEachIndexed { index, row -> AttendanceRow(row, index, day.rows.size) }
                }
            }
        }
    }
}

@Composable
private fun PercentHero(percent: Double, modifier: Modifier = Modifier) {
    val locale = rememberLocale()
    val percentLabel = stringResource(R.string.percent_value)
    Column(modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp)) {
        CountUpNumber(
            value = percent,
            formatted = { percentLabel.format(decimal(it, locale, digits = 1)) },
            style = MaterialTheme.typography.displayLarge,
        )
        Text(
            text = stringResource(R.string.attendance_caption),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CountRows(state: AttendanceUiState, modifier: Modifier = Modifier) {
    RowGroup(modifier) {
        CountRow(R.drawable.ic_check_circle, R.string.attendance_status_present, state.present, RowPosition.First)
        CountRow(R.drawable.ic_schedule, R.string.attendance_status_late, state.late, RowPosition.Middle)
        CountRow(R.drawable.ic_event_busy, R.string.attendance_status_absent, state.absent, RowPosition.Middle, GlyphTone.Error)
        CountRow(R.drawable.ic_task_alt, R.string.attendance_status_excused, state.excused, RowPosition.Last)
    }
}

@Composable
private fun CountRow(icon: Int, label: Int, count: Int, position: RowPosition, tone: GlyphTone = GlyphTone.Primary) {
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(label),
        leading = { RowIcon(icon, tone = tone) },
        trailing = { Text(count.toString(), style = MaterialTheme.typography.titleLarge) },
    )
}

@Composable
private fun AttendanceRow(row: AttendanceEntity, index: Int, count: Int, modifier: Modifier = Modifier) {
    val needsAttention = row.status == AttendanceStatus.Absent || row.status == AttendanceStatus.Late
    GroupRow(
        position = rowPosition(index, count),
        onClick = null,
        title = row.subjectName.orEmpty(),
        subtitle = row.topic?.takeIf { it.isNotBlank() },
        trailing = {
            Text(
                text = row.presenceName ?: statusLabel(row.status),
                style = MaterialTheme.typography.labelLarge,
                color = if (needsAttention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun statusLabel(status: AttendanceStatus): String = stringResource(
    when (status) {
        AttendanceStatus.Present -> R.string.attendance_status_present
        AttendanceStatus.Absent -> R.string.attendance_status_absent
        AttendanceStatus.Excused -> R.string.attendance_status_excused
        AttendanceStatus.Late -> R.string.attendance_status_late
        AttendanceStatus.ExcusedLate -> R.string.attendance_status_excused_late
        AttendanceStatus.Exempt -> R.string.attendance_status_exempt
        AttendanceStatus.SchoolReason -> R.string.attendance_status_school_reason
        AttendanceStatus.Other -> R.string.attendance_status_other
        AttendanceStatus.Unmarked -> R.string.attendance_not_marked
    },
)
