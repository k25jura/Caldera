package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.grade
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class TodayUiStateTest {

    private fun at(hour: Int, minute: Int = 0) = TODAY.atTime(hour, minute)

    private val first = lesson(1, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))
    private val second = lesson(2, start = LocalTime.of(8, 55), end = LocalTime.of(9, 40))
    private val third = lesson(3, start = LocalTime.of(9, 50), end = LocalTime.of(10, 35))

    @Test
    fun `next is the lesson in progress`() {
        val next = todayUiState(listOf(first, second), emptyList(), at(8, 20)).next!!

        assertEquals(1, next.lesson.id)
        assertTrue(next.isInProgress)
        assertTrue(next.isToday)
    }

    @Test
    fun `a lesson that has not started is not in progress`() {
        val next = todayUiState(listOf(first), emptyList(), at(7, 30)).next!!

        assertEquals(1, next.lesson.id)
        assertFalse(next.isInProgress)
    }

    @Test
    fun `next skips finished lessons`() {
        assertEquals(2, todayUiState(listOf(first, second), emptyList(), at(8, 50)).next?.lesson?.id)
    }

    @Test
    fun `a lesson stops being next the minute it ends`() {
        assertEquals(2, todayUiState(listOf(first, second), emptyList(), at(8, 45)).next?.lesson?.id)
    }

    @Test
    fun `next skips cancelled lessons`() {
        val cancelled = first.copy(status = LessonStatus.Cancelled)

        assertEquals(2, todayUiState(listOf(cancelled, second), emptyList(), at(7)).next?.lesson?.id)
    }

    @Test
    fun `after the last lesson next is the next school day`() {
        val tomorrow = lesson(4, date = TODAY.plusDays(1))

        val next = todayUiState(listOf(first, tomorrow), emptyList(), at(15)).next!!

        assertEquals(4, next.lesson.id)
        assertFalse(next.isToday)
        assertFalse(next.isInProgress)
    }

    @Test
    fun `a lesson with no times counts for its whole day`() {
        val untimed = lesson(5, start = null, end = null)

        val next = todayUiState(listOf(untimed), emptyList(), at(23, 30)).next!!

        assertEquals(5, next.lesson.id)
        assertFalse(next.isInProgress)
    }

    @Test
    fun `no future lessons gives no next`() {
        assertNull(todayUiState(listOf(first), emptyList(), at(15)).next)
    }

    @Test
    fun `rest of today excludes next and past lessons but keeps cancelled ones`() {
        val cancelled = third.copy(status = LessonStatus.Cancelled)

        val rest = todayUiState(listOf(first, second, cancelled), emptyList(), at(8, 50)).restOfToday

        assertEquals(listOf(3), rest.map { it.id })
    }

    @Test
    fun `another day's lessons are not in the rest of today`() {
        val tomorrow = lesson(4, date = TODAY.plusDays(1))

        assertTrue(todayUiState(listOf(first, tomorrow), emptyList(), at(7)).restOfToday.isEmpty())
    }

    @Test
    fun `new grades cover seven days inclusive, newest first, at most three`() {
        val grades = listOf(
            grade(1, createdAt = TODAY.minusDays(8)),
            grade(2, createdAt = TODAY.minusDays(7)),
            grade(3, createdAt = TODAY.minusDays(1)),
            grade(4, createdAt = TODAY),
            grade(5, createdAt = TODAY.minusDays(2)),
        )

        assertEquals(listOf(4, 3, 5), todayUiState(emptyList(), grades, at(9)).newGrades.map { it.id })
    }

    @Test
    fun `the oldest grade inside the window still counts`() {
        val grades = listOf(grade(1, createdAt = TODAY.minusDays(8)), grade(2, createdAt = TODAY.minusDays(7)))

        assertEquals(listOf(2), todayUiState(emptyList(), grades, at(9)).newGrades.map { it.id })
    }

    @Test
    fun `grades with no date are not new`() {
        assertTrue(todayUiState(emptyList(), listOf(grade(1, createdAt = null)), at(9)).newGrades.isEmpty())
    }

    @Test
    fun `a moved lesson is not next`() {
        val moved = lesson(1, status = LessonStatus.Moved, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45))
        val after = lesson(2, start = LocalTime.of(9, 0), end = LocalTime.of(9, 45))

        val state = todayUiState(listOf(moved, after), emptyList(), TODAY.atTime(7, 0))

        assertEquals(2, state.next?.lesson?.id)
    }
}
