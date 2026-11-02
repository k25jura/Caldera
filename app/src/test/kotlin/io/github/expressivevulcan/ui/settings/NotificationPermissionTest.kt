package io.github.expressivevulcan.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionTest {

    @Test
    fun `android 13 asks when the permission is missing`() {
        assertTrue(needsNotificationPermission(sdk = 33, granted = false))
        assertTrue(needsNotificationPermission(sdk = 35, granted = false))
    }

    @Test
    fun `a granted permission is not asked for again`() {
        assertFalse(needsNotificationPermission(sdk = 34, granted = true))
    }

    @Test
    fun `before android 13 there is nothing to ask`() {
        assertFalse(needsNotificationPermission(sdk = 32, granted = false))
    }
}
