package io.github.expressivevulcan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
        )
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WALLPAPER_COLORS = booleanPreferencesKey("wallpaper_colors")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val FROSTED_GLASS = booleanPreferencesKey("frosted_glass")
        val SYNC_ON_OPEN = booleanPreferencesKey("sync_on_open")
    }
}
