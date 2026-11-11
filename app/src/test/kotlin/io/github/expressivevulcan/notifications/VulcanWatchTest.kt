package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class VulcanWatchTest {

    private val nothing = WatchAction(sync = false, dismiss = false)
    private val noon = LocalTime.of(12, 0)

    @Test
    fun `ignoresOtherApps`() = assertEquals(
        nothing,
        watchAction("com.example.other", NotificationSettings(watchVulcan = true, dismissVulcan = true), noon),
    )

    @Test
    fun `offDoesNothing`() = assertEquals(nothing, watchAction(VULCAN_PACKAGE, NotificationSettings(), noon))

    @Test
    fun `watchSyncs`() = assertEquals(
        WatchAction(sync = true, dismiss = false),
        watchAction(VULCAN_PACKAGE, NotificationSettings(watchVulcan = true), noon),
    )

    @Test
    fun `dismissNeedsWatch`() {
        assertEquals(nothing, watchAction(VULCAN_PACKAGE, NotificationSettings(dismissVulcan = true), noon))
        assertEquals(
            WatchAction(sync = true, dismiss = true),
            watchAction(VULCAN_PACKAGE, NotificationSettings(watchVulcan = true, dismissVulcan = true), noon),
        )
    }

    @Test
    fun `notificationsMasterOffStillObeysWatch`() {
        assertEquals(
            WatchAction(sync = true, dismiss = false),
            watchAction(VULCAN_PACKAGE, NotificationSettings(enabled = false, watchVulcan = true), noon),
        )
        assertEquals(
            WatchAction(sync = true, dismiss = true),
            watchAction(VULCAN_PACKAGE, NotificationSettings(enabled = false, watchVulcan = true, dismissVulcan = true), noon),
        )
    }

    @Test
    fun `quietHoursKeepVulcansNotificationButStillSync`() {
        val settings = NotificationSettings(watchVulcan = true, dismissVulcan = true)
        val expected = WatchAction(sync = true, dismiss = false)

        assertEquals(expected, watchAction(VULCAN_PACKAGE, settings, LocalTime.of(22, 0)))
        assertEquals(expected, watchAction(VULCAN_PACKAGE, settings, LocalTime.of(5, 59)))
        assertEquals(WatchAction(sync = true, dismiss = true), watchAction(VULCAN_PACKAGE, settings, LocalTime.of(6, 0)))
    }
}
