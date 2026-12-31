package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.DropdownRow
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.pickedInk
import io.github.expressivevulcan.ui.components.rowFill
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.navigation.Route

/** A category opens its own page; a setting that would be alone on its page sits here instead. */
@Composable
fun SettingsHome(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onOpen: (Route) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The page open beside this one. */
    open: Route? = null,
) {
    // The page shows a stored "on" as off while Android blocks posting, so the row says the same.
    val notificationsOn = effectiveNotificationsEnabled(
        state.settings.notifications.enabled,
        rememberNotificationPermissionMissing(),
    )
    SubPageScaffold(stringResource(R.string.settings_title), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                RowGroup {
                    CategoryRow(
                        icon = R.drawable.ic_palette,
                        title = R.string.settings_appearance,
                        subtitle = stringResource(R.string.settings_appearance_summary),
                        position = rowPosition(0, 4),
                        picked = open == Route.SettingsAppearance,
                    ) { onOpen(Route.SettingsAppearance) }
                    CategoryRow(
                        icon = R.drawable.ic_notifications,
                        title = R.string.settings_notifications,
                        subtitle = stringResource(if (notificationsOn) R.string.settings_on else R.string.settings_off),
                        position = rowPosition(1, 4),
                        picked = open == Route.SettingsNotifications,
                    ) { onOpen(Route.SettingsNotifications) }
                    SwitchRow(
                        icon = R.drawable.ic_sync,
                        title = R.string.settings_sync_open,
                        subtitle = R.string.settings_sync_open_desc,
                        checked = state.settings.syncOnOpen,
                        position = rowPosition(2, 4),
                    ) { onEvent(SettingsEvent.SetSyncOnOpen(it)) }
                    DropdownRow(
                        title = stringResource(R.string.settings_language),
                        selected = state.language,
                        options = AppLanguage.entries.map { DropdownOption(it, stringResource(it.label)) },
                        onSelect = { onEvent(SettingsEvent.SetLanguage(it)) },
                        position = rowPosition(3, 4),
                        icon = R.drawable.ic_language,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    icon: Int,
    title: Int,
    subtitle: String,
    position: RowPosition,
    picked: Boolean,
    onClick: () -> Unit,
) {
    GroupRow(
        position = position,
        onClick = onClick,
        title = stringResource(title),
        subtitle = subtitle,
        leading = { RowIcon(icon) },
        containerColor = rowFill(picked),
        titleColor = pickedInk(picked),
    )
}

private val AppLanguage.label: Int
    get() = when (this) {
        AppLanguage.System -> R.string.language_system
        AppLanguage.English -> R.string.language_en
        AppLanguage.Polish -> R.string.language_pl
        AppLanguage.Ukrainian -> R.string.language_uk
    }
