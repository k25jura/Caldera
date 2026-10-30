package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimetableUiStateTest {

    @Test
    fun `days group lessons in date order`() {
        val state = timetableUiState(listOf(lesson(1, TODAY.minusDays(1)), lesson(2, TODAY), lesson(3, TODAY)), TODAY)

        assertEquals(listOf(TODAY.minusDays(1), TODAY), state.days.map { it.date })
        assertEquals(listOf(2, 3), state.days[1].lessons.map { it.id })
    }

    @Test
    fun `today is selected when it has lessons`() {
        val state = timetableUiState(listOf(lesson(1, TODAY.minusDays(1)), lesson(2, TODAY)), TODAY)

        assertEquals(1, state.initialDayIndex)
    }

    @Test
    fun `on a day without lessons the next school day is selected`() {
        val saturday = LocalDate.of(2026, 10, 31)
        val monday = LocalDate.of(2026, 11, 2)

        val state = timetableUiState(listOf(lesson(1, LocalDate.of(2026, 10, 30)), lesson(2, monday)), saturday)

        assertEquals(1, state.initialDayIndex)
    }

    @Test
    fun `after the last lesson in the window the final day is selected`() {
        val state = timetableUiState(listOf(lesson(1, TODAY.minusDays(3)), lesson(2, TODAY.minusDays(2))), TODAY)

        assertEquals(1, state.initialDayIndex)
    }

    @Test
    fun `no lessons means no days`() {
        val state = timetableUiState(emptyList(), TODAY)

        assertTrue(state.days.isEmpty())
        assertEquals(0, state.initialDayIndex)
    }
}
