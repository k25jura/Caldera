package io.github.expressivevulcan

import android.app.Application
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.expressivevulcan.data.HebeRemote
import io.github.expressivevulcan.data.SettingsRepository
import io.github.expressivevulcan.data.VulcanRepository
import io.github.expressivevulcan.data.db.VulcanDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

class ExpressiveVulcanApp : Application() {

    val container: AppContainer by lazy { AppContainer(this) }
}

/** Hand-wired dependencies, shared by every screen for the life of the process. */
class AppContainer(application: Application) {

    val clock: Clock = Clock.systemDefaultZone()

    val repository = VulcanRepository(
        database = VulcanDatabase.create(application),
        remote = HebeRemote(deviceModel = Build.MODEL),
        clock = clock,
    )

    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create { application.preferencesDataStoreFile("settings") },
    )

    // Syncs outlive the screen that asked for them: leaving a tab must not abandon a slow morning fetch.
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun requestSync() {
        applicationScope.launch { repository.sync() }
    }
}
