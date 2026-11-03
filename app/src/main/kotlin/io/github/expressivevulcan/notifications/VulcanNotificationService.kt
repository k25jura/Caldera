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

internal const val VULCAN_PACKAGE = "pl.edu.vulcan.hebe"

data class WatchAction(val sync: Boolean, val dismiss: Boolean)

/** Dismissing needs the watch switch too, and the master switch does not matter: a check run settles that. */
fun watchAction(packageName: String, settings: NotificationSettings): WatchAction {
    if (packageName != VULCAN_PACKAGE || !settings.watchVulcan) return WatchAction(sync = false, dismiss = false)
    return WatchAction(sync = true, dismiss = settings.dismissVulcan)
}

/** Only Android's access page can grant it. It reads the package and key, never what the notification says. */
class VulcanNotificationService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        val key = sbn.key
        val container = (applicationContext as ExpressiveVulcanApp).container
        scope.launch {
            val action = watchAction(packageName, container.settings.settings.map { it.notifications }.first())
            if (action.sync) container.checks.runNow()
            if (action.dismiss) cancelNotification(key)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
