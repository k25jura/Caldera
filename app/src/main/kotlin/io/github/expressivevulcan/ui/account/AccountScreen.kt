package io.github.expressivevulcan.ui.account

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.ui.components.GlyphTone
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.bottomCorner
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowShape
import io.github.expressivevulcan.ui.components.topCorner
import io.github.expressivevulcan.ui.format.shortDayMonth
import io.github.expressivevulcan.ui.format.syncTime
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeUiState
import io.github.expressivevulcan.ui.shell.SchoolDetails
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
    onCropPicture: (accountId: String, uri: String) -> Unit = { _, _ -> },
    onOpenUpdates: (() -> Unit)? = null,
) {
    val shell = state.shell
    // Keyed on the account so a dialog for one never answers for another, whatever restores the state.
    var confirmingSignOut by rememberSaveable(shell.activeAccountId) { mutableStateOf(false) }
    val context = LocalContext.current
    // The answer can come after the process was rebuilt, so the crop page gets the Uri as text and reads it again.
    // Sample data has no account to keep a picture for.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = shell.activeAccountId
        if (uri != null && id != null) onCropPicture(id, uri.toString())
    }
    LaunchedEffect(pictureFailures) {
        pictureFailures.collect { Toast.makeText(context, R.string.account_picture_failed, Toast.LENGTH_SHORT).show() }
    }

    SubPageScaffold(stringResource(R.string.account_title), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            item {
                AccountDetails(state, { it.shell.activeAccountId }) { shown ->
                    SchoolSection(shown.shell.school, shown.term, shown.shell.pupilNumber)
                }
            }
            // Sample data has nothing to sync and no paired device.
            if (!shell.isSample) {
                item { SectionLabel(stringResource(R.string.account_device)) }
                item {
                    AccountDetails(shell, { it.activeAccountId }) { shown ->
                        DeviceGroup(shown, deviceModel, onSync = { onEvent(HomeEvent.Refresh) })
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.account_app)) }
            item {
                RowGroup {
                    GroupRow(
                        position = RowPosition.First,
                        onClick = onOpenSettings,
                        title = stringResource(R.string.settings_title),
                        leading = { RowIcon(R.drawable.ic_tune) },
                    )
                    if (onOpenUpdates != null) {
                        GroupRow(
                            position = RowPosition.Middle,
                            onClick = onOpenUpdates,
                            title = stringResource(R.string.update_title),
                            leading = { RowIcon(R.drawable.ic_sync) },
                        )
                    }
                    GroupRow(
                        position = RowPosition.Last,
                        onClick = onOpenAbout,
                        title = stringResource(R.string.about_title),
                        leading = { RowIcon(R.drawable.ic_info) },
                    )
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                GroupRow(
                    position = RowPosition.Only,
                    onClick = { if (shell.isSample) onEvent(HomeEvent.SignOut(shell.activeAccountId)) else confirmingSignOut = true },
                    title = stringResource(if (shell.isSample) R.string.action_leave_sample else R.string.action_sign_out_account),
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
            text = { Text(stringResource(R.string.sign_out_body, shell.pupilName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingSignOut = false
                        onEvent(HomeEvent.SignOut(shell.activeAccountId))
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
    val resources = LocalResources.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    ) {
        AccountRow(
            accounts = shell.accounts,
            activeId = shell.activeAccountId,
            fallbackInitials = shell.initials,
            fallbackLabel = shell.pupilName,
            canAdd = !shell.isSample,
            onSwitch = onSwitch,
            onAdd = onAddAccount,
            // Sample data has no row to keep a picture in.
            canEditPicture = !shell.isSample && shell.accounts.any { it.id == shell.activeAccountId },
            hasPicture = shell.accounts.firstOrNull { it.id == shell.activeAccountId }?.picturePath != null,
            onChoosePicture = onChoosePicture,
            onRemovePicture = onRemovePicture,
        )
        AccountDetails(shell, { it.activeAccountId }) { shown ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val roleLine = shown.roleLine(
                    pupil = stringResource(R.string.account_role_pupil),
                    parentOf = { resources.getString(R.string.account_role_parent_of, it) },
                )
                Text(shown.pupilName, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                (roleLine ?: shown.subtitle)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun <T> AccountDetails(state: T, accountId: (T) -> String?, content: @Composable (T) -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = state,
        contentKey = accountId,
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
        label = "account details",
    ) { content(it) }
}

@Composable
private fun SchoolSection(school: SchoolDetails, term: PeriodEntity?, pupilNumber: Int?) {
    val hasName = school.name != null || school.address != null
    if (!hasName && term == null && pupilNumber == null) return
    val hasTiles = term != null || pupilNumber != null
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.account_school))
        // One group: the tiles on top and the school below, with only the corners of the whole group large.
        RowGroup {
            if (hasTiles) {
                val position = if (hasName) RowPosition.First else RowPosition.Only
                val top = topCorner(position)
                val bottom = bottomCorner(position)
                val inner = bottomCorner(RowPosition.First)
                val both = term != null && pupilNumber != null
                val startShape = if (both) RoundedCornerShape(top, inner, inner, bottom) else rowShape(position)
                val endShape = if (both) RoundedCornerShape(inner, top, bottom, inner) else rowShape(position)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                ) {
                    pupilNumber?.let {
                        InfoTile(stringResource(R.string.account_journal_number), it.toString(), "journal_tile", startShape, Modifier.weight(1f).fillMaxHeight())
                    }
                    term?.let {
                        InfoTile(stringResource(R.string.account_term), termText(it), "term_tile", endShape, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            if (hasName) SchoolNameRow(school, if (hasTiles) RowPosition.Last else RowPosition.Only)
        }
    }
}

/** "1 · to 31 Jan", or only the number when the term has no end. */
@Composable
private fun termText(term: PeriodEntity): String {
    val number = term.number ?: 1
    val end = term.end ?: return number.toString()
    return stringResource(R.string.account_term_tile, number, shortDayMonth(end))
}

@Composable
private fun InfoTile(label: String, value: String, tag: String, shape: Shape, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        // Tagged outside the padding, so a test measures the tile itself.
        modifier = modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {}
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SchoolNameRow(school: SchoolDetails, position: RowPosition) {
    val title = school.nameWithPatron ?: school.address.orEmpty()
    GroupRow(
        position = position,
        modifier = Modifier.testTag("school_row"),
        onClick = null,
        title = title,
        titleMaxLines = 3,
        subtitle = school.address.takeIf { school.nameWithPatron != null },
        leading = { RowIcon(R.drawable.ic_home) },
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
        title = stringResource(R.string.account_device_model),
        subtitle = deviceModel,
        leading = { RowIcon(R.drawable.ic_smartphone) },
    )
}
