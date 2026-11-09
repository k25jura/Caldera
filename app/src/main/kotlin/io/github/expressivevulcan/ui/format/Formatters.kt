package io.github.expressivevulcan.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** The app's language, which can differ from the phone's. */
@Composable
@ReadOnlyComposable
private fun appLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
@ReadOnlyComposable
fun lessonTime(start: LocalTime?, end: LocalTime?): String? =
    if (start != null && end != null) stringResource(R.string.lesson_time, start.format(TIME), end.format(TIME)) else null

@Composable
@ReadOnlyComposable
fun lessonTimeRoom(lesson: LessonEntity): String? {
    val time = lessonTime(lesson.startTime, lesson.endTime)
    val room = lesson.room?.takeIf { it.isNotBlank() }
    return if (time != null && room != null) stringResource(R.string.lesson_time_room, time, room) else time ?: room
}

/**
 * Null for a lesson running as planned, for a trip, and for a substitution that is already [isFinished],
 * which VULCAN shows like any other lesson.
 */
@Composable
@ReadOnlyComposable
fun lessonStatusLine(lesson: LessonEntity, isFinished: Boolean = false): String? {
    if (lesson.tripName != null) return null
    val label = when (lesson.status) {
        LessonStatus.Planned -> return null
        LessonStatus.Cancelled -> stringResource(R.string.lesson_cancelled)
        LessonStatus.Substituted -> when {
            isFinished -> return null
            lesson.plannedSubject != null -> stringResource(R.string.lesson_substituted_for, lesson.plannedSubject.orEmpty())
            else -> stringResource(R.string.lesson_substituted)
        }
        LessonStatus.Moved -> stringResource(R.string.lesson_moved)
        // A move within one day has no other day to name.
        LessonStatus.MovedHere -> lesson.movedFrom?.takeIf { it != lesson.date }?.let { from ->
            stringResource(R.string.lesson_moved_here_from, shortWeekdayDayMonth(from, appLocale()))
        } ?: stringResource(R.string.lesson_moved_here)
        LessonStatus.Changed -> stringResource(R.string.lesson_changed)
    }
    // A lesson moved here names its source day in the label already.
    val otherDate = lesson.movedTo
    return listOfNotNull(
        label,
        otherDate?.let { shortWeekdayDayMonth(it, appLocale()) },
        lesson.changeGroup,
        lesson.note,
    ).joinToString(" · ")
}

@Composable
@ReadOnlyComposable
fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))

/** Day and month in words, as `31 Jan`, for a deadline whose year is obvious. */
@Composable
@ReadOnlyComposable
fun shortDayMonth(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM", appLocale()))

private val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")

/** Day and month as `02.11`, for rows whose year is obvious. */
fun dayMonth(date: LocalDate): String = date.format(DAY_MONTH)

fun monthTitle(month: YearMonth, locale: Locale): String =
    DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(month).replaceFirstChar { it.titlecase(locale) }

fun dayDescription(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))

/** Weekday, day and month with no year, as `Sunday 1 November`, short enough for the top bar at large text. */
fun weekdayDayMonth(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))

/** Short weekday, day and month, as `Wed 5 Nov`, for a date header in a list across days. */
fun shortWeekdayDayMonth(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))

@Composable
@ReadOnlyComposable
fun weekdayName(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, appLocale())

@Composable
@ReadOnlyComposable
fun dayChip(date: LocalDate): String {
    val locale = appLocale()
    return "${date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale)} ${date.dayOfMonth}"
}

@Composable
@ReadOnlyComposable
fun syncTime(instant: Instant): String =
    DateTimeFormatter.ofPattern("d MMM HH:mm", appLocale()).withZone(ZoneId.systemDefault()).format(instant)

fun decimal(value: Double, locale: Locale, digits: Int): String = NumberFormat.getNumberInstance(locale).apply {
    minimumFractionDigits = digits
    maximumFractionDigits = digits
}.format(value)

@Composable
@ReadOnlyComposable
fun rememberLocale(): Locale = appLocale()
