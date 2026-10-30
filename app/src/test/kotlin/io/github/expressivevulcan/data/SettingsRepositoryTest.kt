package io.github.expressivevulcan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val dataStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } }
    }
    private val repository by lazy { SettingsRepository(dataStore) }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `defaults match the spec`() = runBlocking {
        assertEquals(
            AppSettings(ThemeMode.System, wallpaperColors = true, frostedGlass = true, syncOnOpen = true),
            repository.settings.first(),
        )
    }

    @Test
    fun `each setting persists`() = runBlocking {
        repository.update { it.copy(themeMode = ThemeMode.Dark) }
        repository.update { it.copy(wallpaperColors = false) }
        repository.update { it.copy(frostedGlass = false) }
        repository.update { it.copy(syncOnOpen = false) }

        val settings = repository.settings.first()

        assertEquals(ThemeMode.Dark, settings.themeMode)
        assertFalse(settings.wallpaperColors)
        assertFalse(settings.frostedGlass)
        assertFalse(settings.syncOnOpen)
    }

    @Test
    fun `an update keeps the settings it does not touch`() = runBlocking {
        repository.update { it.copy(frostedGlass = false) }

        repository.update { it.copy(themeMode = ThemeMode.Light) }

        assertFalse(repository.settings.first().frostedGlass)
    }

    @Test
    fun `an unknown stored theme falls back to system`() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "Sepia" }

        assertEquals(ThemeMode.System, repository.settings.first().themeMode)
    }
}
