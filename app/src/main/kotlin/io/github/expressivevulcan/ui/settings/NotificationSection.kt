package io.github.expressivevulcan.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.isInputValid
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.data.NOTIFICATION_INTERVALS
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.DropdownRow
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class QuietTime { Start, End }

/** Only Android 13 and later make the app ask before it may post. */
fun needsNotificationPermission(sdk: Int, granted: Boolean): Boolean =
    sdk >= Build.VERSION_CODES.TIRAMISU && !granted

/** A stored "on" does not count while Android blocks posting; the stored value is left for a later re-grant. */
fun effectiveNotificationsEnabled(enabled: Boolean, permissionMissing: Boolean): Boolean =
    enabled && !permissionMissing

fun Context.needsNotificationPermission(): Boolean =
    needsNotificationPermission(
        Build.VERSION.SDK_INT,
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    )

/** Whether the permission is missing now, read again whenever the user comes back from system settings. */
@Composable
fun rememberNotificationPermissionMissing(): Boolean {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(context.needsNotificationPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { missing = context.needsNotificationPermission() }
    return missing
}

/** The page asks for the system permission when the user turns notifications on. */
@Composable
fun NotificationsSettings(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    accounts: List<StoredAccount> = emptyList(),
    activeAccountId: String? = null,
) {
    val settings = state.settings
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = accounts.firstOrNull { it.id == selectedId }
        ?: accounts.firstOrNull { it.id == activeAccountId }
        ?: accounts.firstOrNull()
    val notifications = settings.notificationsFor(selected?.id)
    var permissionAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    fun changeAccount(id: String?, transform: (NotificationSettings) -> NotificationSettings) {
        onEvent(if (id == null) SettingsEvent.SetNotifications(transform) else SettingsEvent.SetAccountNotifications(id, transform))
    }
    val context = LocalContext.current
    val permissionMissing = rememberNotificationPermissionMissing()
    var permissionRefused by rememberSaveable { mutableStateOf(false) }
    var editingTime by rememberSaveable { mutableStateOf<QuietTime?>(null) }
    // A refusal that was fixed in system settings is no longer true once the user comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!context.needsNotificationPermission()) permissionRefused = false
    }
    // Remembered: the launcher registers again whenever the contract instance changes.
    val permissionContract = remember { ActivityResultContracts.RequestPermission() }
    val permissionLauncher = rememberLauncherForActivityResult(permissionContract) { granted ->
        permissionRefused = !granted
        if (granted) changeAccount(permissionAccountId) { it.copy(enabled = true) }
    }
    SubPageScaffold(stringResource(R.string.settings_notifications), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (selected != null) {
                item {
                    DropdownRow(
                        title = stringResource(R.string.account_title),
                        selected = selected.id,
                        options = accounts.map { account ->
                            val name = if (account.isParent == true) {
                                stringResource(R.string.account_role_parent_of, account.pupilName)
                            } else account.pupilName
                            DropdownOption(account.id, listOfNotNull(name, account.classDisplay).joinToString(" · "))
                        },
                        onSelect = { selectedId = it },
                        position = RowPosition.Only,
                        enabled = accounts.size > 1,
                    )
                }
            }
            notificationSection(
                settings = notifications.copy(
                    enabled = effectiveNotificationsEnabled(notifications.enabled, permissionMissing),
                ),
                permissionRefused = permissionRefused || (notifications.enabled && permissionMissing),
                onMasterChange = { on ->
                    permissionRefused = false
                    if (on && context.needsNotificationPermission()) {
                        permissionAccountId = selected?.id
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        changeAccount(selected?.id) { it.copy(enabled = on) }
                    }
                },
                onChange = { transform -> changeAccount(selected?.id, transform) },
                onEditQuietStart = { editingTime = QuietTime.Start },
                onEditQuietEnd = { editingTime = QuietTime.End },
                onGlobalChange = { onEvent(SettingsEvent.SetNotifications(it)) },
                globalEnabled = selected != null || notifications.enabled && !permissionMissing,
            )
        }
    }
    editingTime?.let { field ->
        val start = field == QuietTime.Start
        val quiet = settings.notifications
        QuietTimeDialog(
            title = stringResource(if (start) R.string.notify_quiet_start else R.string.notify_quiet_end),
            initial = if (start) quiet.quietStartsAt else quiet.quietEndsAt,
            other = if (start) quiet.quietEndsAt else quiet.quietStartsAt,
            onDismiss = { editingTime = null },
            onSave = { time ->
                editingTime = null
                onEvent(SettingsEvent.SetNotifications {
                    if (start) it.copy(quietStartsAt = time) else it.copy(quietEndsAt = time)
                })
            },
        )
    }
}

/**
 * The master switch only reports what the user chose; whether Android lets it turn on is decided by
 * the caller, which sets [permissionRefused] when it did not.
 */
fun LazyListScope.notificationSection(
    settings: NotificationSettings,
    permissionRefused: Boolean,
    onMasterChange: (Boolean) -> Unit,
    onChange: ((NotificationSettings) -> NotificationSettings) -> Unit,
    onEditQuietStart: () -> Unit,
    onEditQuietEnd: () -> Unit,
    onGlobalChange: ((NotificationSettings) -> NotificationSettings) -> Unit = onChange,
    globalEnabled: Boolean = settings.enabled,
) {
    val enabled = settings.enabled
    item {
        RowGroup {
            NotificationSwitchRow(R.string.notify_master, R.string.notify_master_desc, enabled, rowPosition(0, 2), icon = R.drawable.ic_notifications, onChange = onMasterChange)
            DropdownRow(
                title = stringResource(R.string.notify_interval),
                selected = settings.intervalMinutes,
                options = NOTIFICATION_INTERVALS.map { DropdownOption(it, stringResource(R.string.notify_interval_minutes, it)) },
                onSelect = { minutes -> onGlobalChange { it.copy(intervalMinutes = minutes) } },
                position = rowPosition(1, 2),
                icon = R.drawable.ic_schedule,
                enabled = globalEnabled,
                modifier = Modifier.dimmed(globalEnabled),
            )
        }
    }
    item {
        RowGroup {
            NotificationSwitchRow(R.string.notify_quiet_hours, null, settings.quietHours, RowPosition.First, globalEnabled, R.drawable.ic_do_not_disturb_on) { on ->
                onGlobalChange { it.copy(quietHours = on) }
            }
            QuietTimeRow(R.string.notify_quiet_start, settings.quietStartsAt, RowPosition.Middle, globalEnabled && settings.quietHours, onEditQuietStart)
            QuietTimeRow(R.string.notify_quiet_end, settings.quietEndsAt, RowPosition.Last, globalEnabled && settings.quietHours, onEditQuietEnd)
        }
    }
    if (permissionRefused) {
        item {
            Text(
                stringResource(R.string.notify_permission_refused),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
    }
    item { SectionLabel(stringResource(R.string.notify_what)) }
    item {
        RowGroup {
            NotificationSwitchRow(R.string.notify_grades, null, settings.grades, rowPosition(0, 7), enabled, R.drawable.ic_star) { on -> onChange { it.copy(grades = on) } }
            NotificationSwitchRow(R.string.notify_behaviour, null, settings.behaviour, rowPosition(1, 7), enabled, R.drawable.ic_person) { on -> onChange { it.copy(behaviour = on) } }
            NotificationSwitchRow(R.string.notify_tests, null, settings.tests, rowPosition(2, 7), enabled, R.drawable.ic_assignment) { on -> onChange { it.copy(tests = on) } }
            NotificationSwitchRow(R.string.notify_absences, null, settings.absences, rowPosition(3, 7), enabled, R.drawable.ic_event_busy) { on -> onChange { it.copy(absences = on) } }
            NotificationSwitchRow(R.string.notify_timetable, null, settings.timetable, rowPosition(4, 7), enabled, R.drawable.ic_calendar_month) { on -> onChange { it.copy(timetable = on) } }
            NotificationSwitchRow(R.string.notify_lucky_number, null, settings.luckyNumber, rowPosition(5, 7), enabled, R.drawable.ic_tag) { on -> onChange { it.copy(luckyNumber = on) } }
            NotificationSwitchRow(R.string.notify_school_info, null, settings.schoolInfo, rowPosition(6, 7), enabled, R.drawable.ic_info) { on -> onChange { it.copy(schoolInfo = on) } }
        }
    }
}

@Composable
private fun QuietTimeRow(title: Int, time: LocalTime, position: RowPosition, enabled: Boolean, edit: () -> Unit) {
    val context = LocalContext.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    val label = remember(time, locale, pattern) { time.format(DateTimeFormatter.ofPattern(pattern, locale)) }
    GroupRow(
        position = position,
        title = stringResource(title),
        onClick = edit.takeIf { enabled },
        trailing = { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.dimmed(enabled),
    )
}

@Composable
private fun QuietTimeDialog(title: String, initial: LocalTime, other: LocalTime, onDismiss: () -> Unit, onSave: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = DateFormat.is24HourFormat(LocalContext.current))
    val time = LocalTime.of(state.hour, state.minute)
    val matchesOther = state.isInputValid && time == other
    val haptics = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeInput(state = state)
                if (matchesOther) Text(stringResource(R.string.notify_quiet_different_times), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(time)
                },
                enabled = state.isInputValid && !matchesOther,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun NotificationSwitchRow(
    title: Int,
    subtitle: Int?,
    checked: Boolean,
    position: RowPosition,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    onChange: (Boolean) -> Unit,
) {
    GroupRow(
        position = position,
        onClick = if (enabled) ({ onChange(!checked) }) else null,
        title = stringResource(title),
        subtitle = subtitle?.let { stringResource(it) },
        leading = icon?.let { { RowIcon(it) } },
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        indicator = RowIndicator.None,
        modifier = Modifier
            .dimmed(enabled)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
    )
}

/** Draws a row at reduced alpha while [enabled] is false, and has TalkBack read it as disabled. */
@Composable
private fun Modifier.dimmed(enabled: Boolean): Modifier {
    val alpha by animateFloatAsState(if (enabled) 1f else DISABLED_ALPHA, MaterialTheme.motionScheme.defaultEffectsSpec())
    // A row that is not clickable is not merged by itself, so the disabled flag needs a node that holds its text.
    return alpha(alpha).semantics(mergeDescendants = !enabled) { if (!enabled) disabled() }
}

private const val DISABLED_ALPHA = 0.6f
