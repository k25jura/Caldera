package io.github.expressivevulcan.ui.settings

import io.github.expressivevulcan.data.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRowsTest {

    @Test
    fun `everything is greyed out while both switches are off`() {
        assertEquals(RowsEnabled(false, false, false), notificationRowsEnabled(NotificationSettings()))
    }

    @Test
    fun `turning notifications on frees the interval and the categories`() {
        assertEquals(RowsEnabled(true, true, false), notificationRowsEnabled(NotificationSettings(enabled = true)))
    }

    @Test
    fun `dismiss follows watching and not the master switch`() {
        assertTrue(notificationRowsEnabled(NotificationSettings(watchVulcan = true)).dismiss)
    }

    @Test
    fun `watching shows off without access even when stored on`() {
        assertFalse(watchSwitchOn(stored = true, accessGranted = false))
        assertTrue(watchSwitchOn(stored = true, accessGranted = true))
        assertFalse(watchSwitchOn(stored = false, accessGranted = true))
    }
}
