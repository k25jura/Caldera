package io.github.expressivevulcan.ui.tests

import io.github.expressivevulcan.data.db.ExamEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TestsUiStateTest {

    private val today = LocalDate.of(2026, 10, 30)
    private val monday = LocalDate.of(2026, 11, 2)
    private val year = LocalDate.of(2026, 9, 1)..LocalDate.of(2027, 8, 31)

    private fun exam(id: Int, deadline: LocalDate) = ExamEntity(
        id = id,
        subjectName = "Matematyka",
        type = "Sprawdzian",
        description = "",
        deadline = deadline,
        createdAt = null,
        modifiedAt = null,
        teacherName = null,
    )

    private fun state(vararg exams: ExamEntity, today: LocalDate = this.today) =
        testsUiState(exams.toList(), emptyMap(), year, today)

    private fun day(date: LocalDate) = TestsDay(date, listOf(exam(1, date)))

    @Test
    fun `tests group by their week's Monday`() {
        val state = state(exam(1, monday.plusDays(1)), exam(2, monday.plusDays(3)))

        assertEquals(listOf(monday), state.weeks.keys.toList())
        assertEquals(listOf(monday.plusDays(1), monday.plusDays(3)), state.weeks.getValue(monday).map { it.date })
    }

    @Test
    fun `days in a week run oldest first`() {
        val state = state(exam(1, monday.plusDays(3)), exam(2, monday.plusDays(1)))

        assertEquals(listOf(monday.plusDays(1), monday.plusDays(3)), state.weeks.getValue(monday).map { it.date })
    }

    @Test
    fun `tests on one day stay together`() {
        val state = state(exam(1, monday), exam(2, monday))

        assertEquals(listOf(1, 2), state.weeks.getValue(monday).single().exams.map { it.id })
    }

    @Test
    fun `the page opens on today`() = assertEquals(today, state().initialDate)

    @Test
    fun `after the school year the page opens on its last day`() =
        assertEquals(year.endInclusive, state(today = LocalDate.of(2027, 9, 10)).initialDate)

    @Test
    fun `a selected day with tests gives its header`() =
        assertEquals(1, headerFor(listOf(day(monday), day(monday.plusDays(2))), monday.plusDays(2)))

    @Test
    fun `a day without tests gives the next header`() =
        assertEquals(1, headerFor(listOf(day(monday), day(monday.plusDays(3))), monday.plusDays(1)))

    @Test
    fun `a day after the last test gives the last header`() =
        assertEquals(0, headerFor(listOf(day(monday)), monday.plusDays(4)))

    @Test
    fun `an empty week has no header`() = assertNull(headerFor(emptyList(), monday))
}
