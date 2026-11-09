package io.github.expressivevulcan.ui.today

import java.time.LocalDate

/** One day's rows on a Home page, under that day's header. */
data class DayGroup<T>(val date: LocalDate, val items: List<T>)

/** Splits [items] into days, earliest first, each day ordered by [order]. */
fun <T> groupByDay(items: List<T>, date: (T) -> LocalDate, order: Comparator<T>): List<DayGroup<T>> =
    items.groupBy(date).toSortedMap().map { (day, rows) -> DayGroup(day, rows.sortedWith(order)) }
