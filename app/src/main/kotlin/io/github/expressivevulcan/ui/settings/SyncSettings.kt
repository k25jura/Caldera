package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding

@Composable
fun SyncSettings(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubPageScaffold(stringResource(R.string.settings_sync_data), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                SwitchRow(
                    icon = R.drawable.ic_sync,
                    title = R.string.settings_sync_open,
                    subtitle = R.string.settings_sync_open_desc,
                    checked = state.settings.syncOnOpen,
                    position = RowPosition.Only,
                ) { onEvent(SettingsEvent.SetSyncOnOpen(it)) }
            }
        }
    }
}
