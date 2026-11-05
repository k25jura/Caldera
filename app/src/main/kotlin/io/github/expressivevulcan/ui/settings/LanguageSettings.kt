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
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding

@Composable
fun LanguageSettings(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubPageScaffold(stringResource(R.string.settings_language), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                RowGroup {
                    LanguageRow(state.language, RowPosition.Only) { onEvent(SettingsEvent.SetLanguage(it)) }
                }
            }
        }
    }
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

internal val AppLanguage.label: Int
    get() = when (this) {
        AppLanguage.System -> R.string.language_system
        AppLanguage.English -> R.string.language_en
        AppLanguage.Polish -> R.string.language_pl
        AppLanguage.Ukrainian -> R.string.language_uk
    }
