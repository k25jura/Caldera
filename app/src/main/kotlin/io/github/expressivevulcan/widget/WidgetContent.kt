package io.github.expressivevulcan.widget

import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.today.TodayHero
import io.github.expressivevulcan.ui.today.TodayUiState
import io.github.expressivevulcan.ui.today.todayUiState
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * How long before its end a lesson gives way to the next. By then the next room is what a pupil looks for, and it
 * puts the change in the middle of the ten minutes the system may take to deliver it.
 */
internal const val EARLY_MINUTES = 5L

/** What the widget says at one moment. */
internal data class WidgetContent(
    val hero: TodayHero,
    val lesson: LessonEntity?,
    /** The lessons after [lesson], of its day and the days after. */
    val after: List<LessonEntity>,
    val date: LocalDate,
    val luckyNumber: Int?,
    val isLucky: Boolean,
    /** When it will have something else to say. */
    val changesAt: LocalDateTime,
)

/** The Today page's own reading of the timetable, so the two never disagree about what is next. */
internal fun widgetContent(
    lessons: List<LessonEntity>,
    daysOff: List<DayOffEntity>,
    luckyNumber: Int?,
    pupilNumber: Int?,
    now: LocalDateTime,
): WidgetContent {
    fun at(time: LocalDateTime): TodayUiState =
        todayUiState(lessons, emptyList(), emptyList(), emptyList(), daysOff, luckyNumber, time, emptySet(), pupilNumber)

    var state = at(now)
    (state.hero as? TodayHero.Current)?.lesson?.end()?.let { end ->
        if (!now.isBefore(end.minusMinutes(EARLY_MINUTES)) && end.toLocalDate() == state.date) state = at(end)
    }
    val lesson = when (val hero = state.hero) {
        is TodayHero.Current -> hero.lesson
        is TodayHero.Next -> hero.lesson
        is TodayHero.Finished -> hero.next
        is TodayHero.NoLessons -> hero.next
        is TodayHero.Holiday -> hero.next
        TodayHero.Empty -> null
    }
    val today = now.toLocalDate()
    val changes = lessons.filter { it.date == today }
        .flatMap { listOfNotNull(it.startTime?.let(today::atTime), it.end()?.minusMinutes(EARLY_MINUTES)) }
    return WidgetContent(
        hero = state.hero,
        lesson = lesson,
        after = lesson?.let { shown ->
            lessons.filter { it.takesPlace && (it.date > shown.date || it.date == shown.date && it.position > shown.position) }
                .sortedWith(compareBy({ it.date }, { it.position }))
        }.orEmpty(),
        date = state.date,
        luckyNumber = luckyNumber,
        isLucky = state.isLucky,
        changesAt = changes.filter { it > now }.minOrNull() ?: today.plusDays(1).atStartOfDay(),
    )
}

/** A line under the main lesson. */
internal sealed interface WidgetRow {
    data class Lesson(val lesson: LessonEntity) : WidgetRow

    /** Heads the lessons of another day. */
    data class Day(val date: LocalDate) : WidgetRow
}

/** What comes after, in at most [room] lines. A day is only named with a lesson of it to follow. */
internal fun WidgetContent.rows(room: Int): List<WidgetRow> {
    val rows = mutableListOf<WidgetRow>()
    var day = lesson?.date
    for (next in after) {
        val lines = if (next.date == day) 1 else 2
        if (rows.size + lines > room) break
        if (next.date != day) rows += WidgetRow.Day(next.date)
        day = next.date
        rows += WidgetRow.Lesson(next)
    }
    return rows
}

private fun LessonEntity.end(): LocalDateTime? = endTime?.let(date::atTime)
