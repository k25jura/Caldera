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

    @Test
    fun `coming back from the access page with access turns watching on`() {
        assertEquals(WatchResume(WatchRequest.None, true), watchRequestOnResume(WatchRequest.Left, accessGranted = true))
    }

    @Test
    fun `coming back without access shows the line and turns nothing on`() {
        assertEquals(WatchResume(WatchRequest.Missing, false), watchRequestOnResume(WatchRequest.Left, accessGranted = false))
        assertEquals(WatchResume(WatchRequest.Missing, false), watchRequestOnResume(WatchRequest.Missing, accessGranted = false))
    }

    @Test
    fun `a later grant after an abandoned attempt does not turn watching on`() {
        assertEquals(WatchResume(WatchRequest.None, false), watchRequestOnResume(WatchRequest.Missing, accessGranted = true))
    }

    @Test
    fun `no request means nothing happens on resume`() {
        assertEquals(WatchResume(WatchRequest.None, false), watchRequestOnResume(WatchRequest.None, accessGranted = true))
    }
}
