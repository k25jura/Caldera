package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.testTag
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.AccentColor
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.DropdownRow
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.rowShape
import io.github.expressivevulcan.ui.components.LocalGlassTransparency
import io.github.expressivevulcan.ui.theme.seed

@Composable
fun AppearanceSettings(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    // Let the header show the result while dragging. Only persist a finished gesture.
    val transparency = remember(settings.glassTransparency) {
        SliderState(value = settings.glassTransparency.toFloat(), trackRange = 0f..100f)
    }
    CompositionLocalProvider(LocalGlassTransparency provides transparency.value / 100f) {
        SubPageScaffold(stringResource(R.string.settings_appearance), onBack, modifier) {
            LazyColumn(
                contentPadding = pageContentPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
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
                            AnimatedVisibility(settings.frostedGlass) {
                                val label = stringResource(R.string.glass_transparency)
                                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh,
                                    rowShape(rowPosition(2, count))).padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text("$label · ${transparency.value.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
                                    Slider(
                                        state = transparency,
                                        onValueChange = { transparency.value = it },
                                        onValueChangeFinished = { onEvent(SettingsEvent.SetGlassTransparency(transparency.value.roundToInt())) },
                                        modifier = Modifier.testTag("glass_transparency").semantics { contentDescription = label },
                                    )
                                }
                            }
                        }
                        AccentRow(
                            selected = settings.accentColor,
                            enabled = !(state.supportsGlassAndWallpaper && settings.wallpaperColors),
                            position = rowPosition(count - 1, count),
                        ) { onEvent(SettingsEvent.SetAccent(it)) }
                    }
                }
                item {
                    SwitchRow(
                        icon = R.drawable.ic_done_all,
                        title = R.string.settings_toolbar_read,
                        subtitle = R.string.settings_toolbar_read_desc,
                        checked = settings.markAllReadInToolbar,
                        position = RowPosition.Only,
                    ) { onEvent(SettingsEvent.SetMarkAllReadInToolbar(it)) }
                }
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
internal fun SwitchRow(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentRow(
    selected: AccentColor,
    enabled: Boolean,
    position: RowPosition,
    onSelect: (AccentColor) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape(position))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .alpha(if (enabled) 1f else INACTIVE_ALPHA)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.settings_accent),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(if (enabled) R.string.settings_accent_desc else R.string.settings_accent_inactive),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            AccentColor.entries.forEach { accent ->
                AccentSwatch(accent, accent == selected, enabled) { onSelect(accent) }
            }
        }
    }
}

@Composable
private fun AccentSwatch(accent: AccentColor, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val name = stringResource(accent.label)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(accent.seed)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = if (accent.seed.luminance() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private const val INACTIVE_ALPHA = 0.6f

private val AccentColor.label: Int
    get() = when (this) {
        AccentColor.VulcanBlue -> R.string.accent_vulcan_blue
        AccentColor.Violet -> R.string.accent_violet
        AccentColor.Red -> R.string.accent_red
        AccentColor.Orange -> R.string.accent_orange
        AccentColor.Gold -> R.string.accent_gold
        AccentColor.Green -> R.string.accent_green
        AccentColor.Teal -> R.string.accent_teal
        AccentColor.Pink -> R.string.accent_pink
    }
