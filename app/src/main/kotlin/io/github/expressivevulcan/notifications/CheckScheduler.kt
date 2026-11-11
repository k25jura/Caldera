package io.github.expressivevulcan.notifications

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.expressivevulcan.data.NotificationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.TimeUnit

internal const val ONE_TIME_TAG = "check-now"

/**
 * Follows the settings and accounts. The master switch being off forgets before the work is cancelled,
 * so turning it on later is a first run. It does so on every start too: a process killed just after
 * the switch went off would otherwise keep what it knew.
 */
internal suspend fun keepScheduled(
    state: Flow<Pair<NotificationSettings, Boolean>>,
    forget: suspend () -> Unit,
    apply: (NotificationSettings, Boolean) -> Unit,
) {
    state.distinctUntilChanged().collect { (settings, hasAccounts) ->
        if (!settings.enabled) contained { forget() }
        apply(settings, hasAccounts)
    }
}

class CheckScheduler(private val workManager: WorkManager) {

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun apply(settings: NotificationSettings, hasAccounts: Boolean) {
        if (settings.enabled && hasAccounts) {
            val request = PeriodicWorkRequestBuilder<CheckWorker>(settings.intervalMinutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(network)
                .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            workManager.cancelUniqueWork(PERIODIC_WORK)
        }
    }

    /** With [ExistingWorkPolicy.KEEP], a burst of requests becomes one sync. */
    fun runNow() {
        val request = OneTimeWorkRequestBuilder<CheckWorker>().setConstraints(network).addTag(ONE_TIME_TAG).build()
        workManager.enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val PERIODIC_WORK = "checks"
        const val ONE_TIME_WORK = "check-now"
    }
}
