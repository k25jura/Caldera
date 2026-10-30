package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteEmployee
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteRoom
import io.github.expressivevulcan.hebe.RemoteSubject
import io.github.expressivevulcan.hebe.RemoteSubstitution
import io.github.expressivevulcan.hebe.RemoteTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RemoteMappersTest {

    private val date = LocalDate.of(2026, 10, 30)
    private val slot = RemoteTimeSlot(LocalTime.of(8, 0), LocalTime.of(8, 45), position = 1)
    private val maths = RemoteSubject(5, "Matematyka")
    private val plannedLesson = RemoteLesson(
        id = 100,
        date = date,
        room = RemoteRoom("12"),
        timeSlot = slot,
        subject = maths,
        teacherPrimary = RemoteEmployee(1, "Anna Nowak"),
    )

    @Test
    fun `a planned lesson is kept as it is`() {
        val lesson = listOf(plannedLesson).toLessonEntities().single()

        assertEquals(LessonStatus.Planned, lesson.status)
        assertEquals("Matematyka", lesson.subjectName)
        assertEquals("12", lesson.room)
        assertEquals("Anna Nowak", lesson.teacherName)
        assertEquals(LocalTime.of(8, 0), lesson.startTime)
        assertNull(lesson.note)
    }

    @Test
    fun `a substitution overrides only what it changes`() {
        val lesson = listOf(
            plannedLesson.copy(
                substitution = RemoteSubstitution(subject = RemoteSubject(6, "Fizyka"), pupilNote = "Zastępstwo"),
            ),
        ).toLessonEntities().single()

        assertEquals(LessonStatus.Changed, lesson.status)
        assertEquals("Fizyka", lesson.subjectName)
        assertEquals("12", lesson.room)
        assertEquals("Anna Nowak", lesson.teacherName)
        assertEquals("Zastępstwo", lesson.note)
    }

    @Test
    fun `a class absence cancels the lesson and keeps the reason`() {
        val lesson = listOf(
            plannedLesson.copy(substitution = RemoteSubstitution(classAbsence = true, reason = "Wycieczka")),
        ).toLessonEntities().single()

        assertEquals(LessonStatus.Cancelled, lesson.status)
        assertEquals("Matematyka", lesson.subjectName)
        assertEquals("Wycieczka", lesson.note)
    }

    @Test
    fun `an event stands in for the subject of a lesson without one`() {
        val lesson = listOf(plannedLesson.copy(subject = null, event = "Apel")).toLessonEntities().single()

        assertEquals("Apel", lesson.subjectName)
    }

    @Test
    fun `lessons the server hides from this pupil are dropped`() {
        assertTrue(listOf(plannedLesson.copy(visible = false)).toLessonEntities().isEmpty())
    }

    private fun attendance(presence: RemotePresenceType?) =
        listOf(RemoteAttendance(id = 1, date = date, presenceType = presence)).toAttendanceEntities().single().status

    @Test
    fun `attendance status follows the flags the server sets`() {
        assertEquals(AttendanceStatus.Present, attendance(RemotePresenceType(presence = true)))
        assertEquals(AttendanceStatus.Absent, attendance(RemotePresenceType(absence = true)))
        assertEquals(AttendanceStatus.Excused, attendance(RemotePresenceType(absence = true, absenceJustified = true)))
        assertEquals(AttendanceStatus.Late, attendance(RemotePresenceType(presence = true, late = true)))
    }

    @Test
    fun `an unmarked lesson is not reported as attended`() {
        assertEquals(AttendanceStatus.Unmarked, attendance(null))
    }

    @Test
    fun `a presence type with no known flag stays other rather than present`() {
        assertEquals(AttendanceStatus.Other, attendance(RemotePresenceType(name = "Zwolnienie")))
    }

    @Test
    fun `a grade flattens its column for the list`() {
        val grade = listOf(
            RemoteGrade(
                id = 9,
                content = "5+",
                value = 5.5,
                comment = "Kartkówka",
                createdAt = date,
                creator = RemoteEmployee(1, "Anna Nowak"),
                column = RemoteGradeColumn(id = 3, periodId = 41, name = "K1", weight = 2.0, subject = maths),
            ),
        ).toGradeEntities().single()

        assertEquals(41, grade.periodId)
        assertEquals("Matematyka", grade.subjectName)
        assertEquals(5, grade.subjectId)
        assertEquals("K1", grade.columnName)
        assertEquals(2.0, grade.weight, 0.0)
        assertEquals("Anna Nowak", grade.teacherName)
    }
}
