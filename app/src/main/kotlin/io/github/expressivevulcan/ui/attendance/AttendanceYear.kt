package io.github.expressivevulcan.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.ui.calendar.PageMessage
import io.github.expressivevulcan.ui.components.CountUpNumber
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.format.decimal
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import java.time.Month
import java.time.format.TextStyle

data class AttendanceMonth(val month: Int, val allAbsences: Int, val excused: Int, val unexcused: Int, val late: Int)

data class AttendanceYear(val percent: Double?, val months: List<AttendanceMonth>)

// VULCAN keeps the total so far in a row with no month of its own.
private const val TOTAL_MONTH = 0
private const val MONTHS = 12
private const val SEPTEMBER_FIRST = 3

/** Newest first in school-year order. A month that spans two terms adds up. */
fun attendanceYear(months: List<PresenceMonthEntity>, term: PeriodEntity?, calculated: Double?): AttendanceYear {
    val total = months.firstOrNull { it.month == TOTAL_MONTH && it.periodId == term?.id }?.percentage
    return AttendanceYear(
        percent = total ?: calculated,
        months = months
            .filter { it.month in Month.JANUARY.value..Month.DECEMBER.value }
            .groupBy { it.month }
            .map { (month, rows) ->
                val excused = rows.sumOf { it.absencesJustified }
                val unexcused = rows.sumOf { it.absences }
                AttendanceMonth(
                    month = month,
                    allAbsences = excused + unexcused,
                    excused = excused,
                    unexcused = unexcused,
                    late = rows.sumOf { it.lateArrivals + it.lateArrivalsJustified },
                )
            }
            .sortedByDescending { (it.month + SEPTEMBER_FIRST) % MONTHS },
    )
}

@Composable
fun YearView(year: AttendanceYear, padding: PaddingValues, modifier: Modifier = Modifier) {
    if (year.percent == null && year.months.isEmpty()) {
        PageMessage(stringResource(R.string.attendance_empty), padding, modifier)
        return
    }
    LazyColumn(
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        year.percent?.let { percent -> item { YearHero(percent) } }
        items(year.months, key = { it.month }) { MonthGroup(it) }
    }
}

@Composable
private fun YearHero(percent: Double) {
    val locale = rememberLocale()
    val percentLabel = stringResource(R.string.percent_value)
    Column(Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp)) {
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
private fun MonthGroup(month: AttendanceMonth) {
    val locale = rememberLocale()
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(
            Month.of(month.month).getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) },
        )
        RowGroup {
            CountRow(R.drawable.ic_event_busy, scheme.onSurfaceVariant, R.string.attendance_all_absences, month.allAbsences, RowPosition.First)
            CountRow(R.drawable.ic_task_alt, tokens.attendanceExcused, R.string.attendance_excused, month.excused, RowPosition.Middle)
            CountRow(R.drawable.ic_cancel, scheme.error, R.string.attendance_unexcused, month.unexcused, RowPosition.Middle)
            CountRow(R.drawable.ic_schedule, tokens.attendanceLate, R.string.attendance_late, month.late, RowPosition.Last)
        }
    }
}

@Composable
private fun CountRow(icon: Int, tint: Color, label: Int, count: Int, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(label),
        leading = { Icon(painterResource(icon), null, Modifier.size(28.dp), tint) },
        trailing = { Text(count.toString(), style = MaterialTheme.typography.titleLarge) },
    )
}
