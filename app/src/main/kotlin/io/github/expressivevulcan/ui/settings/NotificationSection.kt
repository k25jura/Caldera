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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.isInputValid
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import io.github.expressivevulcan.data.NOTIFICATION_INTERVALS
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.CardDivider
import io.github.expressivevulcan.ui.components.DropdownOption
import io.github.expressivevulcan.ui.components.DropdownRow
import io.github.expressivevulcan.ui.components.ExpandingCard
import io.github.expressivevulcan.ui.components.GlassMenu
import io.github.expressivevulcan.ui.components.GlassMenuItem
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.Prompt
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.shell.initialsOf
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
            // With one account there is nothing to pick.
            if (selected != null && accounts.size > 1) {
                item { AccountPicker(accounts, selected) { selectedId = it } }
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

/** Whose notifications these are. The whole row opens the list. */
@Composable
private fun AccountPicker(accounts: List<StoredAccount>, selected: StoredAccount, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = RowPosition.Only,
        onClick = { open = true },
        title = shortName(selected.pupilName),
        subtitle = selected.roleAndClass(),
        leading = { AccountAvatar(initialsOf(selected.pupilName), selected.picturePath, 40.dp, Modifier.clearAndSetSemantics {}) },
        indicator = RowIndicator.Expand(open),
        modifier = Modifier.trackBounds(bounds).testTag("notify_account"),
    )
    GlassMenu(
        expanded = open,
        anchor = bounds.value,
        onDismiss = { open = false },
        items = accounts.map { account ->
            GlassMenuItem(
                listOfNotNull(shortName(account.pupilName), account.roleAndClass()).joinToString(" · "),
                selected = account.id == selected.id,
                leading = { AccountAvatar(initialsOf(account.pupilName), account.picturePath, 28.dp, Modifier.clearAndSetSemantics {}) },
                onClick = { onSelect(account.id) },
            )
        },
    )
}

@Composable
private fun StoredAccount.roleAndClass(): String? = listOfNotNull(
    isParent?.let { stringResource(if (it) R.string.account_role_parent else R.string.account_role_pupil) },
    classDisplay?.takeIf { it.isNotBlank() },
).joinToString(", ").ifEmpty { null }

/** "Jan Maria Kowalski" as "Jan K.", which is enough to tell the accounts on one phone apart. */
internal fun shortName(name: String): String {
    val parts = name.trim().split(Regex("\\s+"))
    return if (parts.size < 2) parts.first() else "${parts.first()} ${parts.last().first()}."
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
    item(key = "notify_groups") {
        RowGroup {
            NOTIFICATION_GROUPS.forEachIndexed { index, group ->
                NotificationGroup(group, settings, rowPosition(index, NOTIFICATION_GROUPS.size), onChange)
            }
        }
    }
}

private class NotificationChoice(
    val title: Int,
    val icon: Int,
    val isOn: (NotificationSettings) -> Boolean,
    val set: (NotificationSettings, Boolean) -> NotificationSettings,
)

private class NotificationChoices(val title: Int, val icon: Int, val choices: List<NotificationChoice>)

private val NOTIFICATION_GROUPS = listOf(
    NotificationChoices(R.string.notify_group_learning, R.drawable.ic_star, listOf(
        NotificationChoice(R.string.notify_grades, R.drawable.ic_star, { it.grades }, { all, on -> all.copy(grades = on) }),
        NotificationChoice(R.string.notify_tests, R.drawable.ic_assignment, { it.tests }, { all, on -> all.copy(tests = on) }),
        NotificationChoice(R.string.notify_homework, R.drawable.ic_menu_book, { it.homework }, { all, on -> all.copy(homework = on) }),
        NotificationChoice(R.string.notify_behaviour, R.drawable.ic_person, { it.behaviour }, { all, on -> all.copy(behaviour = on) }),
    )),
    NotificationChoices(R.string.notify_group_day, R.drawable.ic_calendar_month, listOf(
        NotificationChoice(R.string.notify_timetable, R.drawable.ic_calendar_month, { it.timetable }, { all, on -> all.copy(timetable = on) }),
        NotificationChoice(R.string.notify_absences, R.drawable.ic_event_busy, { it.absences }, { all, on -> all.copy(absences = on) }),
        NotificationChoice(R.string.notify_lucky_number, R.drawable.ic_tag, { it.luckyNumber }, { all, on -> all.copy(luckyNumber = on) }),
    )),
    NotificationChoices(R.string.notify_group_school, R.drawable.ic_mail, listOf(
        NotificationChoice(R.string.notify_mail, R.drawable.ic_mail, { it.mail }, { all, on -> all.copy(mail = on) }),
        NotificationChoice(R.string.notify_announcements, R.drawable.ic_campaign, { it.announcements }, { all, on -> all.copy(announcements = on) }),
        NotificationChoice(R.string.notify_school_info, R.drawable.ic_info, { it.schoolInfo }, { all, on -> all.copy(schoolInfo = on) }),
        NotificationChoice(R.string.notify_meetings, R.drawable.ic_groups, { it.meetings }, { all, on -> all.copy(meetings = on) }),
    )),
)

/** One line until it is opened, saying how much of it is on. It can be opened to look even while everything is off. */
@Composable
private fun NotificationGroup(
    group: NotificationChoices,
    settings: NotificationSettings,
    position: RowPosition,
    onChange: ((NotificationSettings) -> NotificationSettings) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    ExpandingCard(
        position = position,
        open = open,
        header = {
            GroupRow(
                position = RowPosition.Only,
                onClick = { open = !open },
                title = stringResource(group.title),
                subtitle = stringResource(R.string.notify_group_count, group.choices.count { it.isOn(settings) }, group.choices.size),
                leading = { RowIcon(group.icon) },
                indicator = RowIndicator.Expand(open),
                containerColor = Color.Transparent,
                modifier = Modifier.dimmed(settings.enabled, disable = false),
            )
        },
    ) {
        group.choices.forEach { choice ->
            CardDivider()
            NotificationSwitchRow(choice.title, null, choice.isOn(settings), RowPosition.Only, settings.enabled, choice.icon, Color.Transparent) { on ->
                onChange { choice.set(it, on) }
            }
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
    Prompt(
        title = title,
        action = stringResource(R.string.action_save),
        enabled = state.isInputValid && !matchesOther,
        onCancel = onDismiss,
        onConfirm = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onSave(time)
        },
    ) {
        TimeInput(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (matchesOther) Text(stringResource(R.string.notify_quiet_different_times), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun NotificationSwitchRow(
    title: Int,
    subtitle: Int?,
    checked: Boolean,
    position: RowPosition,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
        containerColor = containerColor,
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
private fun Modifier.dimmed(enabled: Boolean, disable: Boolean = true): Modifier {
    val alpha by animateFloatAsState(if (enabled) 1f else DISABLED_ALPHA, MaterialTheme.motionScheme.defaultEffectsSpec())
    // A row that is not clickable is not merged by itself, so the disabled flag needs a node that holds its text.
    if (!disable) return alpha(alpha)
    return alpha(alpha).semantics(mergeDescendants = !enabled) { if (!enabled) disabled() }
}

private const val DISABLED_ALPHA = 0.6f
