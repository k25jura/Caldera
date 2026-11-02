package io.github.expressivevulcan.ui.details

import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.isStruckOut
import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.lesson
import io.github.expressivevulcan.ui.presence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LessonDetailsTest {

    private val present = presence(1, AttendanceStatus.Present)

    @Test
    fun `a planned lesson with no attendance is planned`() =
        assertEquals(LessonState.Planned, lessonDetails(lesson(1), null).state)

    @Test
    fun `a planned lesson with attendance took place`() =
        assertEquals(LessonState.TookPlace, lessonDetails(lesson(1), present).state)

    @Test
    fun `a substituted lesson stays substituted once complete`() =
        assertEquals(LessonState.Substituted, lessonDetails(lesson(1, status = LessonStatus.Substituted), present).state)

    @Test
    fun `a trip is named after the trip and gives no reason`() {
        val trip = lesson(1, status = LessonStatus.Cancelled, tripName = "Wycieczka").copy(note = "Wycieczka")

        val details = lessonDetails(trip, null)

        assertEquals("Wycieczka", details.subject)
        assertNull(details.reason)
    }

    @Test
    fun `a trip is not struck out but a cancelled lesson is`() {
        assertEquals(false, lesson(1, status = LessonStatus.Cancelled, tripName = "Wycieczka").isStruckOut)
        assertEquals(true, lesson(1, status = LessonStatus.Cancelled).isStruckOut)
        assertEquals(false, lesson(1, status = LessonStatus.Substituted).isStruckOut)
    }

    @Test
    fun `a cancelled lesson stays cancelled`() =
        assertEquals(LessonState.Cancelled, lessonDetails(lesson(1, status = LessonStatus.Cancelled), null).state)

    @Test
    fun `a moved lesson carries the day it moved to`() {
        val moved = lesson(1, status = LessonStatus.Moved).copy(movedTo = TODAY.plusDays(2))

        val details = lessonDetails(moved, null)

        assertEquals(LessonState.Moved, details.state)
        assertEquals(TODAY.plusDays(2), details.movedDate)
    }

    @Test
    fun `a lesson moved here carries the day it came from`() {
        val moved = lesson(1, status = LessonStatus.MovedHere).copy(movedFrom = TODAY.minusDays(2))

        assertEquals(TODAY.minusDays(2), lessonDetails(moved, null).movedDate)
    }

    @Test
    fun `the attendance status comes from its row`() =
        assertEquals(AttendanceStatus.Excused, lessonDetails(lesson(1), presence(1, AttendanceStatus.Excused)).attendance)

    @Test
    fun `no attendance row gives no status`() = assertNull(lessonDetails(lesson(1), null).attendance)

    @Test
    fun `an attendance row alone still gives details`() {
        val details = lessonDetails(presence(3, AttendanceStatus.Late))

        assertEquals("Matematyka", details.subject)
        assertEquals(3, details.position)
        assertEquals(LessonState.TookPlace, details.state)
        assertEquals(AttendanceStatus.Late, details.attendance)
    }
}
