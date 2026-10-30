package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.IconTile
import io.github.expressivevulcan.ui.components.RowGroup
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
            item { ThemePicker(settings.themeMode, onSelect = { onEvent(SettingsEvent.SetTheme(it)) }) }
            item {
                val count = if (state.supportsGlassAndWallpaper) 3 else 1
                RowGroup {
                    if (state.supportsGlassAndWallpaper) {
                        SwitchRow(
                            icon = R.drawable.ic_palette,
                            title = R.string.settings_wallpaper,
                            subtitle = R.string.settings_wallpaper_desc,
                            checked = settings.wallpaperColors,
                            position = rowPosition(0, count),
                        ) { onEvent(SettingsEvent.SetWallpaperColors(it)) }
                        SwitchRow(
                            icon = R.drawable.ic_blur_on,
                            title = R.string.settings_glass,
                            subtitle = R.string.settings_glass_desc,
                            checked = settings.frostedGlass,
                            position = rowPosition(1, count),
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
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
    val modes = ThemeMode.entries
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = modifier.fillMaxWidth(),
    ) {
        modes.forEachIndexed { index, mode ->
            ToggleButton(
                checked = mode == selected,
                onCheckedChange = { onSelect(mode) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(stringResource(mode.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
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
        leading = { IconTile(icon) },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun LanguageRow(selected: AppLanguage, position: RowPosition, onSelect: (AppLanguage) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GroupRow(
            position = position,
            onClick = { open = true },
            title = stringResource(R.string.settings_language),
            leading = { IconTile(R.drawable.ic_language) },
            trailing = {
                Text(
                    text = stringResource(selected.label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppLanguage.entries.forEach { language ->
                DropdownMenuItem(
                    text = { Text(stringResource(language.label)) },
                    onClick = {
                        open = false
                        onSelect(language)
                    },
                )
            }
        }
    }
}

private val AppLanguage.label: Int
    get() = when (this) {
        AppLanguage.System -> R.string.language_system
        AppLanguage.English -> R.string.language_en
        AppLanguage.Polish -> R.string.language_pl
        AppLanguage.Ukrainian -> R.string.language_uk
    }
