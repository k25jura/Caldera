package io.github.expressivevulcan.ui.pairing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.rowPosition

private val ClearOfBackButton = 56.dp

/** With [onBack] this is the "Add account" page: a back arrow, and no way to sample data. */
@Composable
fun PairingScreen(
    state: PairingUiState,
    onEvent: (PairingEvent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val choosing = state.choices.isNotEmpty()
    BackHandler(enabled = choosing) { onEvent(PairingEvent.Cancel) }

    if (onBack == null) {
        PageScaffold(rememberHazeState(), modifier) { PairingContent(state, onEvent, adding = false) }
    } else {
        SubPageScaffold(
            title = stringResource(R.string.add_account_title),
            onBack = { if (choosing) onEvent(PairingEvent.Cancel) else onBack() },
            modifier = modifier,
        ) {
            PairingContent(state, onEvent, adding = true)
        }
    }
}

@Composable
private fun PairingContent(state: PairingUiState, onEvent: (PairingEvent) -> Unit, adding: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = if (adding) ClearOfBackButton else 0.dp)
            .padding(24.dp),
    ) {
        if (!adding) {
            Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(104.dp))
        }
        if (state.choices.isNotEmpty()) {
            PupilChooser(state, onEvent)
        } else {
            PairingForm(state, onEvent, adding)
        }
    }
}

@Composable
private fun PupilChooser(state: PairingUiState, onEvent: (PairingEvent) -> Unit) {
    Text(
        text = stringResource(R.string.pairing_choose_pupil),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
    )
    RowGroup {
        state.choices.forEachIndexed { index, choice ->
            GroupRow(
                position = rowPosition(index, state.choices.size),
                onClick = { onEvent(PairingEvent.PickPupil(choice.pupilId)) }.takeUnless { state.isBusy },
                title = choice.name,
                subtitle = choice.classDisplay,
            )
        }
    }
}

@Composable
private fun PairingForm(state: PairingUiState, onEvent: (PairingEvent) -> Unit, adding: Boolean) {
    if (!adding) {
        Text(
            text = stringResource(R.string.pairing_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
    }
    Text(
        stringResource(R.string.pairing_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PairingField(
        value = state.token,
        label = R.string.pairing_token,
        enabled = !state.isBusy,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        onValueChange = { onEvent(PairingEvent.TokenChanged(it)) },
    )
    PairingField(
        value = state.symbol,
        label = R.string.pairing_symbol,
        enabled = !state.isBusy,
        keyboard = KeyboardOptions(autoCorrectEnabled = false),
        onValueChange = { onEvent(PairingEvent.SymbolChanged(it)) },
    )
    PairingField(
        value = state.pin,
        label = R.string.pairing_pin,
        enabled = !state.isBusy,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        onValueChange = { onEvent(PairingEvent.PinChanged(it)) },
    )
    state.error?.let { error ->
        Text(
            pairingErrorText(error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Button(
        onClick = { onEvent(PairingEvent.Connect) },
        enabled = state.canConnect,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        if (state.isBusy) {
            ContainedLoadingIndicator(Modifier.size(32.dp))
        } else {
            Text(stringResource(R.string.pairing_connect))
        }
    }
    if (!adding) {
        OutlinedButton(
            onClick = { onEvent(PairingEvent.UseSampleData) },
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.pairing_sample))
        }
        Text(
            stringResource(R.string.pairing_sample_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PairingField(
    value: String,
    label: Int,
    enabled: Boolean,
    keyboard: KeyboardOptions,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = keyboard,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun pairingErrorText(error: PairingError): String = when (error) {
    PairingError.WrongPin -> stringResource(R.string.pairing_error_wrong_pin)
    PairingError.WrongToken -> stringResource(R.string.pairing_error_wrong_token)
    PairingError.UsedToken -> stringResource(R.string.pairing_error_used_token)
    PairingError.ExpiredToken -> stringResource(R.string.pairing_error_expired_token)
    PairingError.UnknownSymbol -> stringResource(R.string.pairing_error_unknown_symbol)
    PairingError.UnknownTokenPrefix -> stringResource(R.string.pairing_error_unknown_prefix)
    PairingError.AppUnsupported -> stringResource(R.string.pairing_error_unsupported)
    PairingError.NoAccounts -> stringResource(R.string.pairing_error_no_accounts)
    PairingError.AlreadyAdded -> stringResource(R.string.pairing_error_already_added)
    PairingError.NotAdded -> stringResource(R.string.pairing_error_not_added)
    PairingError.Network -> stringResource(R.string.pairing_error_network)
    is PairingError.Other -> stringResource(R.string.pairing_error_generic, error.detail)
}
