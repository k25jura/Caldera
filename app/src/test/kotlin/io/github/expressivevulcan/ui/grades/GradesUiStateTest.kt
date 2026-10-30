package io.github.expressivevulcan.ui.grades

import io.github.expressivevulcan.ui.components.GradeTone
import io.github.expressivevulcan.ui.grade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GradesUiStateTest {

    @Test
    fun `subjects sort in polish alphabetical order`() {
        val names = gradesUiState(
            listOf(grade(1, "Zajęcia"), grade(2, "Łacina"), grade(3, "Matematyka"), grade(4, "Język")),
        ).subjects.map { it.name }

        assertEquals(listOf("Język", "Łacina", "Matematyka", "Zajęcia"), names)
    }

    @Test
    fun `grades stay grouped under one subject in the order room gave them`() {
        val subject = gradesUiState(listOf(grade(7, "Fizyka"), grade(3, "Fizyka"))).subjects.single()

        assertEquals(listOf(7, 3), subject.grades.map { it.id })
    }

    @Test
    fun `subject average weights values`() {
        val average = subjectAverage(listOf(grade(1, value = 5.0, weight = 3.0), grade(2, value = 2.0, weight = 1.0)))

        assertEquals(4.25, average!!, 0.0001)
    }

    @Test
    fun `grades without a value or with zero weight are ignored by averages but still listed`() {
        val grades = listOf(
            grade(1, value = 4.0, weight = 2.0),
            grade(2, value = null, weight = 2.0),
            grade(3, value = 1.0, weight = 0.0),
        )

        val subject = gradesUiState(grades).subjects.single()

        assertEquals(4.0, subject.average!!, 0.0001)
        assertEquals(3, subject.grades.size)
    }

    @Test
    fun `a subject with no usable grades has a null average`() {
        assertNull(subjectAverage(listOf(grade(1, value = null))))
    }

    @Test
    fun `overall average is the mean of subject averages`() {
        val grades = listOf(
            grade(1, "Fizyka", value = 5.0),
            grade(2, "Fizyka", value = 5.0),
            grade(3, "Fizyka", value = 5.0),
            grade(4, "Historia", value = 3.0),
        )

        assertEquals(4.0, gradesUiState(grades).average!!, 0.0001)
    }

    @Test
    fun `subjects with no average do not drag the overall one to zero`() {
        val grades = listOf(grade(1, "Fizyka", value = 5.0), grade(2, "Historia", value = null))

        assertEquals(5.0, gradesUiState(grades).average!!, 0.0001)
    }

    @Test
    fun `no usable grades gives a null overall average`() {
        assertNull(gradesUiState(listOf(grade(1, value = null))).average)
        assertNull(gradesUiState(emptyList()).average)
    }

    @Test
    fun `tone follows the numeric value`() {
        assertEquals(GradeTone.High, gradeTone(5.0))
        assertEquals(GradeTone.High, gradeTone(4.5))
        assertEquals(GradeTone.Neutral, gradeTone(4.25))
        assertEquals(GradeTone.Neutral, gradeTone(3.0))
        assertEquals(GradeTone.Low, gradeTone(2.75))
        assertEquals(GradeTone.Neutral, gradeTone(null))
    }

    @Test
    fun `chip preview caps the row and counts the rest`() {
        val preview = chipPreview(List(6) { grade(it) })

        assertEquals(listOf(0, 1, 2, 3), preview.shown.map { it.id })
        assertEquals(2, preview.hiddenCount)
    }

    @Test
    fun `chip preview hides nothing when everything fits`() {
        val preview = chipPreview(List(4) { grade(it) })

        assertEquals(4, preview.shown.size)
        assertEquals(0, preview.hiddenCount)
    }
}
