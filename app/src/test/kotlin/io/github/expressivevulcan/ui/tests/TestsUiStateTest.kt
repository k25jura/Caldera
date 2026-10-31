package io.github.expressivevulcan.ui.tests

import io.github.expressivevulcan.data.db.ExamEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TestsUiStateTest {

    private val today = LocalDate.of(2026, 10, 30)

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

    @Test
    fun `a test today is upcoming`() {
        val state = testsUiState(listOf(exam(1, today)), today)

        assertEquals(listOf(today), state.upcoming.map { it.date })
        assertEquals(emptyList<TestsDay>(), state.past)
    }

    @Test
    fun `upcoming runs soonest first`() {
        val state = testsUiState(listOf(exam(1, today.plusDays(5)), exam(2, today.plusDays(1))), today)

        assertEquals(listOf(today.plusDays(1), today.plusDays(5)), state.upcoming.map { it.date })
    }

    @Test
    fun `past runs newest first`() {
        val state = testsUiState(listOf(exam(1, today.minusDays(5)), exam(2, today.minusDays(1))), today)

        assertEquals(listOf(today.minusDays(1), today.minusDays(5)), state.past.map { it.date })
    }

    @Test
    fun `tests on one day stay together`() {
        val state = testsUiState(listOf(exam(1, today), exam(2, today)), today)

        assertEquals(listOf(1, 2), state.upcoming.single().exams.map { it.id })
    }
}
