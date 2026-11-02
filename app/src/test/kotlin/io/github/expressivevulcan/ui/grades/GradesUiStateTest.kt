package io.github.expressivevulcan.ui.grades

import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import io.github.expressivevulcan.ui.grade
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.lesson
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class GradesUiStateTest {

    private val term = PeriodEntity(1, 1, true, null, null)
    private val secondTerm = PeriodEntity(2, 2, false, null, null)

    private fun behaviour(id: Int, content: String) =
        BehaviourGradeEntity(id, 1, content, "Inne", null, null, null)

    @Test
    fun `points read the leading number`() = assertEquals(230, behaviourPoints("230p"))

    @Test
    fun `points keep a minus sign`() = assertEquals(-5, behaviourPoints("-5p"))

    @Test
    fun `a row without a number counts as nothing`() = assertEquals(0, behaviourPoints("wzorowe"))

    @Test
    fun `an empty row counts as nothing`() = assertEquals(0, behaviourPoints(""))

    @Test
    fun `the summary adds every row`() {
        val rows = listOf("230p", "10p", "10p", "10p").mapIndexed { index, content -> behaviour(index, content) }

        val summary = gradesUiState(emptyList(), behaviour = rows).behaviour!!

        assertEquals(260, summary.total)
        assertEquals(4, summary.rows.size)
    }

    @Test
    fun `no behaviour rows gives no summary`() = assertNull(gradesUiState(emptyList()).behaviour)

    @Test
    fun `results keep VULCAN's order`() {
        val summaries = listOf(
            TermSummaryEntity(1, 1, "Fizyka", 2, "5", null, 4.5),
            TermSummaryEntity(1, 2, "Biologia", 1, null, "6", null),
        )

        val results = gradesUiState(emptyList(), summaries = summaries).results

        assertEquals(listOf("Biologia", "Fizyka"), results.map { it.subject })
        assertEquals(TermResult("Fizyka", "5", null), results.last())
    }

    private val september = PeriodEntity(1, 1, true, TODAY.minusDays(30), TODAY.plusDays(30))

    private fun planned(id: Int, subject: String, date: LocalDate = TODAY, status: LessonStatus = LessonStatus.Planned) =
        lesson(id, date = date, status = status).copy(subjectName = subject)

    @Test
    fun `term results list subjects with no summary`() {
        val summaries = listOf(TermSummaryEntity(1, 1, "Fizyka", 0, "5", "5", null))
        val grades = listOf(grade(1, subject = "Chemia"))
        val lessons = listOf(planned(1, "Plastyka"))

        val results = gradesUiState(grades, listOf(september), september, summaries, lessons = lessons).results

        assertEquals(
            listOf(TermResult("Fizyka", "5", "5"), TermResult("Chemia", null, null), TermResult("Plastyka", null, null)),
            results,
        )
    }

    @Test
    fun `term results ignore cancelled and out of term lessons`() {
        val lessons = listOf(
            planned(1, "Wycieczka do Krakowa", status = LessonStatus.Cancelled),
            planned(2, "Historia", date = TODAY.plusDays(90)),
            planned(3, "Geografia", date = TODAY.minusDays(90)),
        )

        val results = gradesUiState(emptyList(), listOf(september), september, lessons = lessons).results

        assertEquals(emptyList<TermResult>(), results)
    }

    @Test
    fun `summary subjects keep their order with extras after them`() {
        val summaries = listOf(
            TermSummaryEntity(1, 1, "Zoologia", 0, null, null, null),
            TermSummaryEntity(1, 2, "Biologia", 1, null, null, null),
        )
        val lessons = listOf(planned(1, "Łacina"), planned(2, "Chemia"), planned(3, "Zoologia"))

        val results = gradesUiState(emptyList(), listOf(september), september, summaries, lessons = lessons).results

        assertEquals(listOf("Zoologia", "Biologia", "Chemia", "Łacina"), results.map { it.subject })
    }

    @Test
    fun `a term with no grades still lists the terms`() {
        val state = gradesUiState(emptyList(), terms = listOf(term, secondTerm), selectedTerm = secondTerm)

        assertEquals(emptyList<SubjectGrades>(), state.subjects)
        assertEquals(listOf(TermOption(1, 1), TermOption(2, 2)), state.terms)
        assertEquals(2, state.selectedTermId)
    }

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
    fun `chip preview caps the row and counts the rest`() {
        val preview = chipPreview(List(6) { grade(it) })

        assertEquals(listOf(0, 1, 2, 3), preview.shown.map { it.id })
        assertEquals(2, preview.hiddenCount)
    }

    @Test
    fun `chips stop before they would overflow, leaving room for the count`() {
        // Four 40 wide chips with 5 gaps need 175, so 120 fits two plus a 30 wide count chip.
        assertEquals(2, visibleChipCount(List(4) { 40 }, gap = 5, moreWidth = 30, maxWidth = 120, total = 6))
    }

    @Test
    fun `all chips show when they fit and nothing is hidden`() {
        assertEquals(3, visibleChipCount(List(3) { 40 }, gap = 5, moreWidth = 30, maxWidth = 130, total = 3))
    }

    @Test
    fun `no count chip is reserved when the last chip fits exactly`() {
        assertEquals(2, visibleChipCount(List(2) { 40 }, gap = 5, moreWidth = 30, maxWidth = 85, total = 2))
    }

    @Test
    fun `at least one chip always shows`() {
        assertEquals(1, visibleChipCount(listOf(200, 200), gap = 5, moreWidth = 30, maxWidth = 50, total = 2))
    }

    @Test
    fun `chip preview hides nothing when everything fits`() {
        val preview = chipPreview(List(4) { grade(it) })

        assertEquals(4, preview.shown.size)
        assertEquals(0, preview.hiddenCount)
    }

    @Test
    fun `grade from six days ago is unread`() =
        assertTrue(grade(1, createdAt = TODAY.minusDays(6)).isUnread(emptySet(), TODAY))

    @Test
    fun `grade from seven days ago counts as read`() =
        assertFalse(grade(1, createdAt = TODAY.minusDays(7)).isUnread(emptySet(), TODAY))

    @Test
    fun `grade in the read set is not unread`() =
        assertFalse(grade(1).isUnread(setOf(1), TODAY))

    @Test
    fun `grade with no date counts as read`() =
        assertFalse(grade(1, createdAt = null).isUnread(emptySet(), TODAY))

    @Test
    fun `subject lists its unread grades`() {
        val subject = gradesUiState(listOf(grade(1), grade(2), grade(3, createdAt = TODAY.minusDays(30))), read = setOf(2), today = TODAY)
            .subjects.single()

        assertEquals(setOf(1), subject.unread)
    }

    @Test
    fun `subject carries its year average`() {
        val termGrades = listOf(grade(2, "Fizyka", value = 4.0))
        val yearGrades = listOf(grade(1, "Fizyka", value = 6.0), grade(2, "Fizyka", value = 4.0))

        val subject = gradesUiState(termGrades, allGrades = yearGrades).subjects.single()

        assertEquals(4.0, subject.average!!, 0.0001)
        assertEquals(5.0, subject.yearAverage!!, 0.0001)
    }

    @Test
    fun `an open subject splits its neighbours into two groups`() {
        val positions = List(5) { subjectPosition(it, 5, open = 2) }

        assertEquals(
            listOf(RowPosition.First, RowPosition.Last, RowPosition.Middle, RowPosition.First, RowPosition.Last),
            positions,
        )
    }

    @Test
    fun `nothing open keeps one group`() {
        assertEquals(RowPosition.First, subjectPosition(0, 3, open = -1))
        assertEquals(RowPosition.Middle, subjectPosition(1, 3, open = -1))
        assertEquals(RowPosition.Last, subjectPosition(2, 3, open = -1))
    }
}
