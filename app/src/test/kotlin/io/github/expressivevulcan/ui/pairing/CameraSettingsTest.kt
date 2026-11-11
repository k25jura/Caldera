package io.github.expressivevulcan.ui.pairing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraSettingsTest {

    @Test
    fun `a request the system will show is made`() {
        assertFalse(opensAppSettings(asked = true, canAskAgain = true))
    }

    @Test
    fun `a request the system won't show opens the app's settings`() {
        assertTrue(opensAppSettings(asked = true, canAskAgain = false))
    }

    @Test
    fun `before the first request the system is asked`() {
        assertFalse(opensAppSettings(asked = false, canAskAgain = false))
    }
}
