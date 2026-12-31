package io.github.expressivevulcan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DataStore's file storage cannot overwrite on a Windows JVM, and the file format is not ours to test. */
private class InMemoryDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}

class SettingsRepositoryTest {

    private val dataStore = InMemoryDataStore()
    private val repository = SettingsRepository(dataStore)

    @Test
    fun `mark all read toolbar preference survives reload`() = runBlocking {
        assertFalse(repository.settings.first().markAllReadInToolbar)
        repository.update { it.copy(markAllReadInToolbar = true) }
        assertTrue(SettingsRepository(dataStore).settings.first().markAllReadInToolbar)
    }

    @Test
    fun `existing settings are inherited and editing one account leaves the other alone`() = runBlocking {
        repository.update { it.copy(notifications = it.notifications.copy(enabled = true, grades = false)) }
        repository.updateAccountNotifications("first") { it.copy(enabled = false, grades = true) }
        repository.update { it.copy(notifications = it.notifications.copy(intervalMinutes = 15)) }

        val settings = repository.settings.first()
        assertFalse(settings.notificationsFor("first").enabled)
        assertTrue(settings.notificationsFor("first").grades)
        assertTrue(settings.notificationsFor("second").enabled)
        assertFalse(settings.notificationsFor("second").grades)
        assertEquals(15, settings.notificationsFor("first").intervalMinutes)
    }

    @Test
    fun `flags saved before mail alerts existed leave them on, and turning one off sticks`() = runBlocking {
        dataStore.edit { it[stringSetPreferencesKey("notify_account_first")] = setOf("enabled", "grades") }
        val old = repository.settings.first().notificationsFor("first")
        assertTrue(old.mail && old.homework && old.meetings && old.announcements)
        assertFalse(old.tests)

        repository.updateAccountNotifications("first") { it.copy(mail = false) }

        val changed = repository.settings.first().notificationsFor("first")
        assertFalse(changed.mail)
        assertTrue(changed.homework)
    }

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
        repository.update { it.copy(frostedGlass = false, glassTransparency = 73) }
        repository.update { it.copy(syncOnOpen = false) }

        val settings = repository.settings.first()

        assertEquals(ThemeMode.Dark, settings.themeMode)
        assertFalse(settings.wallpaperColors)
        assertFalse(settings.frostedGlass)
        assertEquals(73, settings.glassTransparency)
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

    @Test
    fun `the accent persists and defaults to VULCAN blue`() = runBlocking {
        assertEquals(AccentColor.VulcanBlue, repository.settings.first().accentColor)

        repository.update { it.copy(accentColor = AccentColor.Teal) }

        assertEquals(AccentColor.Teal, repository.settings.first().accentColor)
    }

    @Test
    fun `unknownStoredValueFallsBackToBlue`() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("accent_color")] = "Chartreuse" }

        assertEquals(AccentColor.VulcanBlue, repository.settings.first().accentColor)
    }

    @Test
    fun `notifications are off by default and check hourly`() = runBlocking {
        val notifications = repository.settings.first().notifications

        assertEquals(NotificationSettings(), notifications)
        assertFalse(notifications.enabled)
        assertEquals(60, notifications.intervalMinutes)
        assertTrue(notifications.grades && notifications.tests && notifications.absences && notifications.timetable)
        assertTrue(notifications.behaviour && notifications.luckyNumber && notifications.schoolInfo)
        assertTrue(notifications.quietHours)
    }

    @Test
    fun `each notification setting persists`() = runBlocking {
        val changed = NotificationSettings(
            enabled = true, intervalMinutes = 15, grades = false, tests = false, absences = false, timetable = false,
            behaviour = false, luckyNumber = false, schoolInfo = false, quietHours = false,
            quietStartsAt = LocalTime.of(23, 40), quietEndsAt = LocalTime.of(7, 15),
        )

        repository.update { it.copy(notifications = changed) }

        assertEquals(changed, repository.settings.first().notifications)
    }

    @Test
    fun `intervalsOffered`() {
        assertEquals(listOf(15, 30, 60), NOTIFICATION_INTERVALS)
    }

    @Test
    fun `an unoffered stored interval falls back to hourly`() = runBlocking {
        dataStore.edit { it[intPreferencesKey("notify_interval")] = 7 }

        assertEquals(60, repository.settings.first().notifications.intervalMinutes)
    }
}
