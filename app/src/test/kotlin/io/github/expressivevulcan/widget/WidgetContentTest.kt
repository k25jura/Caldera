package io.github.expressivevulcan.widget

import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.today.TodayHero
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetContentTest {

    private val first = lesson(1, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))
    private val second = lesson(2, start = LocalTime.of(8, 55), end = LocalTime.of(9, 40))
    private val third = lesson(3, start = LocalTime.of(9, 50), end = LocalTime.of(10, 35))
    private val tomorrow = lesson(1, date = TODAY.plusDays(1))

    private fun at(hour: Int, minute: Int, lessons: List<LessonEntity> = listOf(first, second, third, tomorrow)) =
        widgetContent(lessons, emptyList(), 7, 7, TODAY.atTime(hour, minute))

    @Test
    fun `before school it shows the first lesson and the one after`() {
        val content = at(7, 0)
        assertEquals(TodayHero.Next(first), content.hero)
        assertEquals(listOf(second, third, tomorrow), content.after)
        assertEquals(TODAY.atTime(8, 0), content.changesAt)
        assertEquals(true, content.isLucky)
    }

    @Test
    fun `during a lesson it changes five minutes before the bell`() {
        val content = at(8, 10)
        assertEquals(TodayHero.Current(first), content.hero)
        assertEquals(TODAY.atTime(8, 40), content.changesAt)
    }

    @Test
    fun `in a lesson's last minutes it already shows the next one`() {
        val content = at(8, 40)
        assertEquals(TodayHero.Next(second), content.hero)
        assertEquals(TODAY.atTime(8, 55), content.changesAt)
    }

    @Test
    fun `after the last lesson it shows the next school day until midnight`() {
        val content = at(10, 31)
        assertEquals(TodayHero.Finished(tomorrow), content.hero)
        assertEquals(tomorrow, content.lesson)
        assertEquals(emptyList<LessonEntity>(), content.after)
        assertEquals(TODAY.plusDays(1).atStartOfDay(), content.changesAt)
    }

    @Test
    fun `a cancelled lesson is neither next nor the one after`() {
        val off = second.copy(status = LessonStatus.Cancelled)
        assertEquals(listOf(third), at(7, 0, listOf(first, off, third)).after)
        assertEquals(TodayHero.Next(third), at(8, 50, listOf(first, off, third)).hero)
    }

    @Test
    fun `the lines name another day, and never one with no lesson to follow`() {
        val content = at(8, 50)
        assertEquals(listOf(WidgetRow.Lesson(third)), content.rows(2))
        assertEquals(listOf(WidgetRow.Lesson(third), WidgetRow.Day(tomorrow.date), WidgetRow.Lesson(tomorrow)), content.rows(3))
        assertEquals(emptyList<WidgetRow>(), content.rows(0))
    }

    @Test
    fun `without lessons there is only the day to say`() {
        val content = at(8, 0, emptyList())
        assertEquals(TodayHero.Empty, content.hero)
        assertNull(content.lesson)
    }
}
