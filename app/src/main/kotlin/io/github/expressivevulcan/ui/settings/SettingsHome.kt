package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.navigation.Route

/** The list of categories; every row opens its own page. */
@Composable
fun SettingsHome(
    state: SettingsUiState,
    onOpen: (Route) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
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
                    ) { onOpen(Route.SettingsAppearance) }
                    CategoryRow(
                        icon = R.drawable.ic_notifications,
                        title = R.string.settings_notifications,
                        subtitle = stringResource(if (notificationsOn) R.string.settings_on else R.string.settings_off),
                        position = rowPosition(1, 4),
                    ) { onOpen(Route.SettingsNotifications) }
                    CategoryRow(
                        icon = R.drawable.ic_sync,
                        title = R.string.settings_sync_data,
                        subtitle = stringResource(if (state.settings.syncOnOpen) R.string.settings_sync_summary else R.string.settings_off),
                        position = rowPosition(2, 4),
                    ) { onOpen(Route.SettingsSync) }
                    CategoryRow(
                        icon = R.drawable.ic_language,
                        title = R.string.settings_language,
                        subtitle = stringResource(state.language.label),
                        position = rowPosition(3, 4),
                    ) { onOpen(Route.SettingsLanguage) }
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
    onClick: () -> Unit,
) {
    GroupRow(
        position = position,
        onClick = onClick,
        title = stringResource(title),
        subtitle = subtitle,
        leading = { RowIcon(icon) },
    )
}
