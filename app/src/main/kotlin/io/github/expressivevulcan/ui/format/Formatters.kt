package io.github.expressivevulcan.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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
fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))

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
