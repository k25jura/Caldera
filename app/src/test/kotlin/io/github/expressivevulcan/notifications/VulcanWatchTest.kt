package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class VulcanWatchTest {

    private val nothing = WatchAction(sync = false, dismiss = false)

    @Test
    fun `ignoresOtherApps`() = assertEquals(
        nothing,
        watchAction("com.example.other", NotificationSettings(watchVulcan = true, dismissVulcan = true)),
    )

    @Test
    fun `offDoesNothing`() = assertEquals(nothing, watchAction(VULCAN_PACKAGE, NotificationSettings()))

    @Test
    fun `watchSyncs`() = assertEquals(
        WatchAction(sync = true, dismiss = false),
        watchAction(VULCAN_PACKAGE, NotificationSettings(watchVulcan = true)),
    )

    @Test
    fun `dismissNeedsWatch`() {
        assertEquals(nothing, watchAction(VULCAN_PACKAGE, NotificationSettings(dismissVulcan = true)))
        assertEquals(
            WatchAction(sync = true, dismiss = true),
            watchAction(VULCAN_PACKAGE, NotificationSettings(watchVulcan = true, dismissVulcan = true)),
        )
    }

    @Test
    fun `notificationsMasterOffStillObeysWatch`() {
        assertEquals(
            WatchAction(sync = true, dismiss = false),
            watchAction(VULCAN_PACKAGE, NotificationSettings(enabled = false, watchVulcan = true)),
        )
        assertEquals(
            WatchAction(sync = true, dismiss = true),
            watchAction(VULCAN_PACKAGE, NotificationSettings(enabled = false, watchVulcan = true, dismissVulcan = true)),
        )
    }
}
