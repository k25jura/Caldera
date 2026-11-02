package io.github.expressivevulcan.ui.timetable

import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Test

class LessonTintTest {

    private fun tint(status: LessonStatus, finished: Boolean, trip: String? = null) =
        lessonTint(lesson(1, status = status, tripName = trip), finished)

    @Test
    fun `cancelled and moved lessons are tinted whether or not they are finished`() {
        for (finished in listOf(true, false)) {
            assertEquals(LessonTint.Cancelled, tint(LessonStatus.Cancelled, finished))
            assertEquals(LessonTint.Cancelled, tint(LessonStatus.Moved, finished))
        }
    }

    @Test
    fun `an upcoming substituted, moved here or changed lesson is tinted as changed`() {
        for (status in listOf(LessonStatus.Substituted, LessonStatus.MovedHere, LessonStatus.Changed)) {
            assertEquals(LessonTint.Changed, tint(status, finished = false))
        }
    }

    @Test
    fun `a finished substituted, moved here or changed lesson looks plain`() {
        for (status in listOf(LessonStatus.Substituted, LessonStatus.MovedHere, LessonStatus.Changed)) {
            assertEquals(LessonTint.None, tint(status, finished = true))
        }
    }

    @Test
    fun `a planned lesson has no tint`() {
        assertEquals(LessonTint.None, tint(LessonStatus.Planned, finished = false))
        assertEquals(LessonTint.None, tint(LessonStatus.Planned, finished = true))
    }

    @Test
    fun `a trip has no tint although its lesson is cancelled`() {
        assertEquals(LessonTint.None, tint(LessonStatus.Cancelled, finished = false, trip = "Wycieczka"))
    }
}
