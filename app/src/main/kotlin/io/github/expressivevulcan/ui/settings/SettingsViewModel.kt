package io.github.expressivevulcan.ui.settings

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.data.AccentColor
import io.github.expressivevulcan.data.AppSettings
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.SettingsRepository
import io.github.expressivevulcan.data.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings,
    val language: AppLanguage,
    val supportsGlassAndWallpaper: Boolean,
)

sealed interface SettingsEvent {
    data class SetTheme(val mode: ThemeMode) : SettingsEvent
    data class SetWallpaperColors(val on: Boolean) : SettingsEvent
    data class SetAccent(val accent: AccentColor) : SettingsEvent
    data class SetFrostedGlass(val on: Boolean) : SettingsEvent
    data class SetGlassTransparency(val percent: Int) : SettingsEvent
    data class SetLanguage(val language: AppLanguage) : SettingsEvent
    data class SetSyncOnOpen(val on: Boolean) : SettingsEvent
    data class SetMarkAllReadInToolbar(val on: Boolean) : SettingsEvent
    data class SetNotifications(val transform: (NotificationSettings) -> NotificationSettings) : SettingsEvent
    data class SetAccountNotifications(val id: String, val transform: (NotificationSettings) -> NotificationSettings) : SettingsEvent
}

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    private val language = MutableStateFlow(currentAppLanguage())
    private val supportsEffects = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val state: StateFlow<SettingsUiState> = combine(repository.settings, language) { settings, language ->
        SettingsUiState(settings, language, supportsEffects)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SettingsUiState(AppSettings(), language.value, supportsEffects),
    )

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetTheme -> update { it.copy(themeMode = event.mode) }
            is SettingsEvent.SetWallpaperColors -> update { it.copy(wallpaperColors = event.on) }
            is SettingsEvent.SetAccent -> update { it.copy(accentColor = event.accent) }
            is SettingsEvent.SetFrostedGlass -> update { it.copy(frostedGlass = event.on) }
            is SettingsEvent.SetGlassTransparency -> update { it.copy(glassTransparency = event.percent) }
            is SettingsEvent.SetSyncOnOpen -> update { it.copy(syncOnOpen = event.on) }
            is SettingsEvent.SetMarkAllReadInToolbar -> update { it.copy(markAllReadInToolbar = event.on) }
            is SettingsEvent.SetNotifications -> update { it.copy(notifications = event.transform(it.notifications)) }
            is SettingsEvent.SetAccountNotifications -> {
                viewModelScope.launch { repository.updateAccountNotifications(event.id, event.transform) }
            }
            is SettingsEvent.SetLanguage -> {
                language.value = event.language
                event.language.apply()
            }
        }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }
}
