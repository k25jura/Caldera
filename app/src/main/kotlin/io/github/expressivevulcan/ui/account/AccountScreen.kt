package io.github.expressivevulcan.ui.account

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.ui.components.GlyphTone
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.format.syncTime
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeUiState
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.syncFailureText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun AccountScreen(
    state: HomeUiState,
    deviceModel: String,
    onEvent: (HomeEvent) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onAddAccount: () -> Unit = {},
    pictureFailures: Flow<Unit> = emptyFlow(),
) {
    val shell = state.shell
    // Keyed on the account so a dialog for one never answers for another, whatever restores the state.
    var confirmingSignOut by rememberSaveable(shell.activeAccountId) { mutableStateOf(false) }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onEvent(HomeEvent.ChoosePicture(uri))
    }
    LaunchedEffect(pictureFailures) {
        pictureFailures.collect { Toast.makeText(context, R.string.account_picture_failed, Toast.LENGTH_SHORT).show() }
    }

    SubPageScaffold(stringResource(R.string.account_title), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                PupilHeader(
                    shell,
                    onSwitch = { onEvent(HomeEvent.SwitchAccount(it)) },
                    onAddAccount = onAddAccount,
                    onChoosePicture = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onRemovePicture = { onEvent(HomeEvent.RemovePicture) },
                )
            }
            item { SchoolGroup(state.term, shell.pupilNumber) }
            // Sample data has nothing to sync and no paired device.
            if (!shell.isSample) {
                item { DeviceGroup(shell, deviceModel, onSync = { onEvent(HomeEvent.Refresh) }) }
            }
            item {
                RowGroup {
                    GroupRow(
                        position = RowPosition.First,
                        onClick = onOpenSettings,
                        title = stringResource(R.string.settings_title),
                        leading = { RowIcon(R.drawable.ic_tune) },
                    )
                    GroupRow(
                        position = RowPosition.Last,
                        onClick = onOpenAbout,
                        title = stringResource(R.string.about_title),
                        leading = { RowIcon(R.drawable.ic_info) },
                    )
                }
            }
            item {
                GroupRow(
                    position = RowPosition.Only,
                    onClick = { if (shell.isSample) onEvent(HomeEvent.SignOut) else confirmingSignOut = true },
                    title = stringResource(if (shell.isSample) R.string.action_leave_sample else R.string.action_sign_out),
                    leading = { RowIcon(R.drawable.ic_logout, tone = GlyphTone.Error) },
                    indicator = RowIndicator.None,
                )
            }
        }
    }

    if (confirmingSignOut) {
        AlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            title = { Text(stringResource(R.string.sign_out_title)) },
            text = { Text(stringResource(R.string.sign_out_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingSignOut = false
                        onEvent(HomeEvent.SignOut)
                    },
                ) { Text(stringResource(R.string.action_sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingSignOut = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun PupilHeader(
    shell: ShellUiState,
    onSwitch: (String) -> Unit,
    onAddAccount: () -> Unit,
    onChoosePicture: () -> Unit,
    onRemovePicture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalContext.current.resources
    val roleLine = shell.roleLine(
        pupil = stringResource(R.string.account_role_pupil),
        parentOf = { resources.getString(R.string.account_role_parent_of, it) },
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    ) {
        AccountRow(
            accounts = shell.accounts,
            activeId = shell.activeAccountId,
            fallbackInitials = shell.initials,
            canAdd = !shell.isSample,
            onSwitch = onSwitch,
            onAdd = onAddAccount,
            // Sample data has no row to keep a picture in.
            canEditPicture = !shell.isSample && shell.accounts.any { it.id == shell.activeAccountId },
            hasPicture = shell.accounts.firstOrNull { it.id == shell.activeAccountId }?.picturePath != null,
            onChoosePicture = onChoosePicture,
            onRemovePicture = onRemovePicture,
        )
        Text(shell.pupilName, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        (roleLine ?: shell.subtitle)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The role line carries the class, so the school is all that is left of the subtitle.
        shell.schoolName?.takeIf { roleLine != null }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SchoolGroup(term: PeriodEntity?, pupilNumber: Int?) {
    if (term == null && pupilNumber == null) return
    RowGroup {
        term?.let { TermRow(it, if (pupilNumber == null) RowPosition.Only else RowPosition.First) }
        pupilNumber?.let { JournalRow(it, if (term == null) RowPosition.Only else RowPosition.Last) }
    }
}

@Composable
private fun JournalRow(number: Int, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(R.string.account_journal_number),
        subtitle = number.toString(),
        leading = { RowIcon(R.drawable.ic_tag) },
    )
}

@Composable
private fun DeviceGroup(shell: ShellUiState, deviceModel: String, onSync: () -> Unit) {
    RowGroup {
        SyncRow(shell, RowPosition.First, onSync)
        DeviceRow(deviceModel, RowPosition.Last)
    }
}

@Composable
private fun TermRow(term: PeriodEntity, position: RowPosition) {
    val number = term.number ?: 1
    val end = term.end
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(R.string.account_term),
        subtitle = if (end != null) {
            stringResource(R.string.account_term_ends, number, shortDate(end))
        } else {
            stringResource(R.string.account_term_value, number)
        },
        leading = { RowIcon(R.drawable.ic_school) },
    )
}

@Composable
private fun SyncRow(shell: ShellUiState, position: RowPosition, onSync: () -> Unit) {
    GroupRow(
        position = position,
        onClick = onSync,
        title = stringResource(R.string.account_sync_now),
        subtitle = shell.lastSyncedAt?.let { stringResource(R.string.last_synced, syncTime(it)) }
            ?: stringResource(R.string.never_synced),
        statusLine = syncFailureText(shell),
        leading = { RowIcon(R.drawable.ic_sync) },
        indicator = RowIndicator.None,
        trailing = if (shell.isSyncing) ({ LoadingIndicator(Modifier.size(36.dp)) }) else null,
    )
}

@Composable
private fun DeviceRow(deviceModel: String, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = stringResource(R.string.account_device),
        subtitle = deviceModel,
        leading = { RowIcon(R.drawable.ic_smartphone) },
    )
}
