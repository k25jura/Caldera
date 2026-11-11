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
import io.github.expressivevulcan.notifications.forgetAll
import io.github.expressivevulcan.notifications.keepScheduled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Clock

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

    val checks = CheckScheduler(WorkManager.getInstance(application))

    private val ready = MutableStateFlow(false)

    /** Nothing may read [AccountManager.activeRepository] until this turns true. */
    val accountsReady: StateFlow<Boolean> = ready.asStateFlow()

    fun start() {
        applicationScope.launch(Dispatchers.IO) {
            accounts.start()
            ready.value = true
            keepScheduled(
                state = combine(settings.settings.map { it.notifications }, accounts.accounts.map { it.isNotEmpty() }, ::Pair),
                forget = { forgetAll(::checkTargets) },
                apply = checks::apply,
            )
        }
    }
}
