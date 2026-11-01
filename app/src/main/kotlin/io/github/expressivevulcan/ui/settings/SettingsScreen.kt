package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.DropdownRow
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    SubPageScaffold(stringResource(R.string.settings_title), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { SectionLabel(stringResource(R.string.settings_appearance)) }
            item {
                val count = if (state.supportsGlassAndWallpaper) 4 else 2
                RowGroup {
                    ThemeRow(settings.themeMode, rowPosition(0, count)) { onEvent(SettingsEvent.SetTheme(it)) }
                    if (state.supportsGlassAndWallpaper) {
                        SwitchRow(
                            icon = R.drawable.ic_tune,
                            title = R.string.settings_wallpaper,
                            subtitle = R.string.settings_wallpaper_desc,
                            checked = settings.wallpaperColors,
                            position = rowPosition(1, count),
                        ) { onEvent(SettingsEvent.SetWallpaperColors(it)) }
                        SwitchRow(
                            icon = R.drawable.ic_blur_on,
                            title = R.string.settings_glass,
                            subtitle = R.string.settings_glass_desc,
                            checked = settings.frostedGlass,
                            position = rowPosition(2, count),
                        ) { onEvent(SettingsEvent.SetFrostedGlass(it)) }
                    }
                    LanguageRow(state.language, rowPosition(count - 1, count)) { onEvent(SettingsEvent.SetLanguage(it)) }
                }
            }
            item { SectionLabel(stringResource(R.string.settings_data)) }
            item {
                SwitchRow(
                    icon = R.drawable.ic_sync,
                    title = R.string.settings_sync_open,
                    subtitle = R.string.settings_sync_open_desc,
                    checked = settings.syncOnOpen,
                    position = RowPosition.Only,
                ) { onEvent(SettingsEvent.SetSyncOnOpen(it)) }
            }
        }
    }
}

@Composable
private fun ThemeRow(selected: ThemeMode, position: RowPosition, onSelect: (ThemeMode) -> Unit) {
    DropdownRow(
        title = stringResource(R.string.settings_theme),
        selected = selected,
        options = ThemeMode.entries.map { DropdownOption(it, stringResource(it.label)) },
        onSelect = onSelect,
        position = position,
        icon = R.drawable.ic_palette,
    )
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }

@Composable
private fun SwitchRow(
    icon: Int,
    title: Int,
    subtitle: Int,
    checked: Boolean,
    position: RowPosition,
    onChange: (Boolean) -> Unit,
) {
    GroupRow(
        position = position,
        onClick = { onChange(!checked) },
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        leading = { RowIcon(icon) },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        indicator = RowIndicator.None,
    )
}

@Composable
private fun LanguageRow(selected: AppLanguage, position: RowPosition, onSelect: (AppLanguage) -> Unit) {
    DropdownRow(
        title = stringResource(R.string.settings_language),
        selected = selected,
        options = AppLanguage.entries.map { DropdownOption(it, stringResource(it.label)) },
        onSelect = onSelect,
        position = position,
        icon = R.drawable.ic_language,
    )
}

private val AppLanguage.label: Int
    get() = when (this) {
        AppLanguage.System -> R.string.language_system
        AppLanguage.English -> R.string.language_en
        AppLanguage.Polish -> R.string.language_pl
        AppLanguage.Ukrainian -> R.string.language_uk
    }
