package io.github.expressivevulcan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

enum class AccentColor { VulcanBlue, Violet, Red, Orange, Gold, Green, Teal, Pink }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val wallpaperColors: Boolean = true,
    val accentColor: AccentColor = AccentColor.VulcanBlue,
    val frostedGlass: Boolean = true,
    val syncOnOpen: Boolean = true,
    val notifications: NotificationSettings = NotificationSettings(),
)

/** The minutes between background checks that Settings offers. */
val NOTIFICATION_INTERVALS = listOf(15, 30, 60)

/**
 * Watching VULCAN's notifications is independent of [enabled]: with the master switch off the app
 * syncs and posts nothing, however the rest is set. [dismissVulcan] only means something with
 * [watchVulcan] on.
 */
data class NotificationSettings(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val grades: Boolean = true,
    val tests: Boolean = true,
    val absences: Boolean = true,
    val timetable: Boolean = true,
    val watchVulcan: Boolean = false,
    val dismissVulcan: Boolean = false,
)

/**
 * App preferences. These live outside Room because they are not pupil data and must survive
 * signing out. The language is stored separately, by AppCompat.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { preferences ->
            val updated = transform(preferences.toSettings())
            preferences[THEME_MODE] = updated.themeMode.name
            preferences[WALLPAPER_COLORS] = updated.wallpaperColors
            preferences[ACCENT_COLOR] = updated.accentColor.name
            preferences[FROSTED_GLASS] = updated.frostedGlass
            preferences[SYNC_ON_OPEN] = updated.syncOnOpen
            val notifications = updated.notifications
            preferences[NOTIFY_ENABLED] = notifications.enabled
            preferences[NOTIFY_INTERVAL] = notifications.intervalMinutes
            preferences[NOTIFY_GRADES] = notifications.grades
            preferences[NOTIFY_TESTS] = notifications.tests
            preferences[NOTIFY_ABSENCES] = notifications.absences
            preferences[NOTIFY_TIMETABLE] = notifications.timetable
            preferences[NOTIFY_WATCH_VULCAN] = notifications.watchVulcan
            preferences[NOTIFY_DISMISS_VULCAN] = notifications.dismissVulcan
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.name == this[THEME_MODE] } ?: defaults.themeMode,
            wallpaperColors = this[WALLPAPER_COLORS] ?: defaults.wallpaperColors,
            accentColor = AccentColor.entries.firstOrNull { it.name == this[ACCENT_COLOR] } ?: defaults.accentColor,
            frostedGlass = this[FROSTED_GLASS] ?: defaults.frostedGlass,
            syncOnOpen = this[SYNC_ON_OPEN] ?: defaults.syncOnOpen,
            notifications = notificationSettings(),
        )
    }

    private fun Preferences.notificationSettings(): NotificationSettings {
        val defaults = NotificationSettings()
        return NotificationSettings(
            enabled = this[NOTIFY_ENABLED] ?: defaults.enabled,
            intervalMinutes = this[NOTIFY_INTERVAL]?.takeIf { it in NOTIFICATION_INTERVALS } ?: defaults.intervalMinutes,
            grades = this[NOTIFY_GRADES] ?: defaults.grades,
            tests = this[NOTIFY_TESTS] ?: defaults.tests,
            absences = this[NOTIFY_ABSENCES] ?: defaults.absences,
            timetable = this[NOTIFY_TIMETABLE] ?: defaults.timetable,
            watchVulcan = this[NOTIFY_WATCH_VULCAN] ?: defaults.watchVulcan,
            dismissVulcan = this[NOTIFY_DISMISS_VULCAN] ?: defaults.dismissVulcan,
        )
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WALLPAPER_COLORS = booleanPreferencesKey("wallpaper_colors")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val FROSTED_GLASS = booleanPreferencesKey("frosted_glass")
        val SYNC_ON_OPEN = booleanPreferencesKey("sync_on_open")
        val NOTIFY_ENABLED = booleanPreferencesKey("notify_enabled")
        val NOTIFY_INTERVAL = intPreferencesKey("notify_interval")
        val NOTIFY_GRADES = booleanPreferencesKey("notify_grades")
        val NOTIFY_TESTS = booleanPreferencesKey("notify_tests")
        val NOTIFY_ABSENCES = booleanPreferencesKey("notify_absences")
        val NOTIFY_TIMETABLE = booleanPreferencesKey("notify_timetable")
        val NOTIFY_WATCH_VULCAN = booleanPreferencesKey("notify_watch_vulcan")
        val NOTIFY_DISMISS_VULCAN = booleanPreferencesKey("notify_dismiss_vulcan")
    }
}
