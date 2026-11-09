package io.github.expressivevulcan.ui.today

import java.time.LocalDate

/** One day's rows on a Home page, under that day's header. */
data class DayGroup<T>(val date: LocalDate, val items: List<T>)

/** Splits [items] into days, earliest first, each day ordered by [order]. An item with no [date] has no day and is left out. */
fun <T> groupByDay(items: List<T>, date: (T) -> LocalDate?, order: Comparator<T>): List<DayGroup<T>> =
    items.mapNotNull { item -> date(item)?.let { it to item } }
        .groupBy({ it.first }, { it.second })
        .toSortedMap()
        .map { (day, rows) -> DayGroup(day, rows.sortedWith(order)) }
