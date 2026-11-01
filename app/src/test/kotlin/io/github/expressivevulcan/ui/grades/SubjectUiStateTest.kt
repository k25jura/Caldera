package io.github.expressivevulcan.ui.grades

import io.github.expressivevulcan.ui.grade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubjectUiStateTest {

    private fun graded(id: Int, value: Double?, subject: String = "Fizyka") =
        grade(id, subject).copy(value = value, weight = 1.0)

    @Test
    fun `the year average covers every term`() {
        val state = subjectUiState("Fizyka", listOf(graded(2, 4.0)), listOf(graded(1, 6.0), graded(2, 4.0)), emptyList())

        assertEquals(4.0, state.termAverage!!, 0.001)
        assertEquals(5.0, state.yearAverage!!, 0.001)
    }

    @Test
    fun `other subjects stay out`() {
        val state = subjectUiState(
            "Fizyka",
            listOf(graded(1, 4.0), graded(2, 6.0, "Chemia")),
            listOf(graded(1, 4.0), graded(2, 6.0, "Chemia")),
            emptyList(),
        )

        assertEquals(listOf(1), state.grades.map { it.id })
        assertEquals(4.0, state.yearAverage!!, 0.001)
    }

    @Test
    fun `a subject with nothing that counts has no averages`() {
        val state = subjectUiState("Fizyka", listOf(graded(1, null)), listOf(graded(1, null)), emptyList())

        assertNull(state.termAverage)
        assertNull(state.yearAverage)
    }

    @Test
    fun `a subject missing from the term still has a page`() {
        val state = subjectUiState("Fizyka", emptyList(), emptyList(), emptyList())

        assertEquals("Fizyka", state.name)
        assertEquals(emptyList<Any>(), state.grades)
    }

    @Test
    fun `results match by subject name`() {
        val results = listOf(TermResult("Chemia", "3", null, null), TermResult("Fizyka", "5", "6", null))

        val state = subjectUiState("Fizyka", emptyList(), emptyList(), results)

        assertEquals("5", state.proposed)
        assertEquals("6", state.final)
    }
}
