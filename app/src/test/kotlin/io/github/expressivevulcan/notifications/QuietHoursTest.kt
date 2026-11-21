package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.NotificationSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class QuietHoursTest {

    private val defaults = NotificationSettings()

    @Test
    fun `the evening stays open until ten`() = assertFalse(defaults.isQuiet(LocalTime.of(21, 59)))

    @Test
    fun `ten in the evening is quiet`() = assertTrue(defaults.isQuiet(LocalTime.of(22, 0)))

    @Test
    fun `the last minute before six is quiet`() = assertTrue(defaults.isQuiet(LocalTime.of(5, 59)))

    @Test
    fun `six in the morning is open`() = assertFalse(defaults.isQuiet(LocalTime.of(6, 0)))

    @Test
    fun `custom hours can also be within the same day`() {
        val settings = defaults.copy(quietStartsAt = LocalTime.of(13, 24), quietEndsAt = LocalTime.of(14, 35))
        assertFalse(settings.isQuiet(LocalTime.of(13, 23)))
        assertTrue(settings.isQuiet(LocalTime.of(13, 24)))
        assertTrue(settings.isQuiet(LocalTime.of(14, 34)))
        assertFalse(settings.isQuiet(LocalTime.of(14, 35)))
        assertFalse(settings.isQuiet(LocalTime.MIDNIGHT))
    }
}
