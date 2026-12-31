package io.github.expressivevulcan

import android.app.Application
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.work.WorkManager
import io.github.expressivevulcan.data.AccountManager
import io.github.expressivevulcan.data.AvatarStore
import io.github.expressivevulcan.data.HebeRemote
import io.github.expressivevulcan.data.SettingsRepository
import io.github.expressivevulcan.data.SyncCoordinator
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.notifications.CheckScheduler
import io.github.expressivevulcan.notifications.Notifier
import io.github.expressivevulcan.notifications.checkTargets
import io.github.expressivevulcan.notifications.contained
import io.github.expressivevulcan.notifications.forgetAll
import io.github.expressivevulcan.notifications.keepScheduled
import io.github.expressivevulcan.updates.AppUpdates
import io.github.expressivevulcan.widget.LessonWidgets
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ExpressiveVulcanApp : Application() {

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.start()
    }
}

/** Hand-wired dependencies, shared by every screen for the life of the process. */
class AppContainer(application: Application) {

    val clock: Clock = Clock.systemDefaultZone()

    internal val registry = AccountsDatabase.create(application)

    val accounts = AccountManager(
        context = application,
        registry = registry,
        remoteFor = { HebeRemote(Build.MODEL, it) },
        clock = clock,
    )

    val avatars = AvatarStore(application, Dispatchers.IO)

    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create { application.preferencesDataStoreFile("settings") },
    )

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal val updates = AppUpdates(application)

    private val notifier = Notifier(application)

    val sync = SyncCoordinator(
        scope = applicationScope,
        clock = clock,
        active = { accounts.activeAccount.let { SyncCoordinator.Target(it.id, it.repository::sync) } },
        signOut = {
            accounts.signOut(it)
            // After the row is gone, so a failed sign-out leaves its notifications. Failing here is no failure to sign out.
            try {
                notifier.cancelFor(it)
            } catch (_: Exception) {
            }
        },
    )

    private val workManager = WorkManager.getInstance(application)
    val checks = CheckScheduler(workManager)

    private val ready = MutableStateFlow(false)

    /** Nothing may read [AccountManager.activeRepository] until this turns true. */
    val accountsReady: StateFlow<Boolean> = ready.asStateFlow()

    val widgets = LessonWidgets(application, clock, applicationScope, accounts, accountsReady)

    fun start() {
        AppUpdates.schedule(workManager)
        applicationScope.launch(Dispatchers.IO) {
            accounts.start()
            contained { settings.inheritAccountNotifications(accounts.accounts.first().map { it.id }) }
            ready.value = true
            contained { widgets.start() }
            keepScheduled(
                state = combine(settings.settings, accounts.accounts) { preferences, stored ->
                    preferences.notifications.copy(enabled = stored.any { preferences.notificationsFor(it.id).enabled }) to stored.isNotEmpty()
                },
                forget = { forgetAll(::checkTargets) },
                apply = checks::apply,
            )
        }
    }
}
