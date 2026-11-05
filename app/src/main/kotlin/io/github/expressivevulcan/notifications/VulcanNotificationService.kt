package io.github.expressivevulcan.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.data.NotificationSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalTime

internal const val VULCAN_PACKAGE = "pl.edu.vulcan.hebe"

data class WatchAction(val sync: Boolean, val dismiss: Boolean)

/**
 * Dismissing needs the watch switch too, and the master switch does not matter: a check run settles that.
 * In quiet hours no check runs, so VULCAN's notification stays: removing it would lose the news.
 */
fun watchAction(packageName: String, settings: NotificationSettings, time: LocalTime): WatchAction {
    if (packageName != VULCAN_PACKAGE || !settings.watchVulcan) return WatchAction(sync = false, dismiss = false)
    return WatchAction(sync = true, dismiss = settings.dismissVulcan && !isQuiet(time))
}

/** Only Android's access page can grant it. It reads the package and key, never what the notification says. */
class VulcanNotificationService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        val key = sbn.key
        scope.launch {
            val container = (applicationContext as ExpressiveVulcanApp).container
            var settings: NotificationSettings? = null
            contained { settings = container.settings.settings.map { it.notifications }.first() }
            val action = settings?.let { watchAction(packageName, it, LocalTime.now(container.clock)) } ?: return@launch
            if (action.sync) contained { container.checks.runNow() }
            if (action.dismiss) contained { cancelNotification(key) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
