package io.github.expressivevulcan.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryUpdatesTest {

    @Test
    fun `something seen is gone whichever set it was reported in`() {
        val updates = DiaryUpdates(tests = setOf("test:1"), attendance = setOf("attendance:1", "attendance:2"), grades = setOf(1, 2))

        val left = updates - DiaryUpdates(tests = setOf("attendance:1"), grades = setOf(2))

        assertEquals(DiaryUpdates(tests = setOf("test:1"), attendance = setOf("attendance:2"), grades = setOf(1)), left)
        assertTrue(left.any)
        assertFalse((left - updates).any)
    }
}
