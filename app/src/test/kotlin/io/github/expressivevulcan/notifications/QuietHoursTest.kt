package io.github.expressivevulcan.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class QuietHoursTest {

    @Test
    fun `the evening stays open until ten`() = assertFalse(isQuiet(LocalTime.of(21, 59)))

    @Test
    fun `ten in the evening is quiet`() = assertTrue(isQuiet(LocalTime.of(22, 0)))

    @Test
    fun `the last minute before six is quiet`() = assertTrue(isQuiet(LocalTime.of(5, 59)))

    @Test
    fun `six in the morning is open`() = assertFalse(isQuiet(LocalTime.of(6, 0)))
}
