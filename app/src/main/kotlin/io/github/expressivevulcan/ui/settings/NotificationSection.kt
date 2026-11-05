package io.github.expressivevulcan.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.expressivevulcan.R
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

/** Only Android 13 and later make the app ask before it may post. */
fun needsNotificationPermission(sdk: Int, granted: Boolean): Boolean =
    sdk >= Build.VERSION_CODES.TIRAMISU && !granted

/** A stored "on" does not count while Android blocks posting; the stored value is left for a later re-grant. */
fun effectiveNotificationsEnabled(enabled: Boolean, permissionMissing: Boolean): Boolean =
    enabled && !permissionMissing

/** Which greyed-out rows are live: the interval and categories follow the master switch, dismiss follows watching. */
data class RowsEnabled(val interval: Boolean, val categories: Boolean, val dismiss: Boolean)

fun notificationRowsEnabled(settings: NotificationSettings): RowsEnabled =
    RowsEnabled(interval = settings.enabled, categories = settings.enabled, dismiss = settings.watchVulcan)

/** Watching only counts while Android grants the access; the stored value is left for a later grant. */
fun watchSwitchOn(stored: Boolean, accessGranted: Boolean): Boolean = stored && accessGranted

/** Where an attempt to turn watching on without access stands: sent to Android's page, back without it, or none. */
enum class WatchRequest { None, Left, Missing }

data class WatchResume(val request: WatchRequest, val enableWatching: Boolean)

/**
 * What coming back to the page does to a [WatchRequest]. Only a return straight from the access page
 * turns watching on; a later grant never does, so an abandoned attempt cannot enable it silently.
 */
fun watchRequestOnResume(request: WatchRequest, accessGranted: Boolean): WatchResume = when (request) {
    WatchRequest.None -> WatchResume(WatchRequest.None, false)
    WatchRequest.Left -> if (accessGranted) WatchResume(WatchRequest.None, true) else WatchResume(WatchRequest.Missing, false)
    WatchRequest.Missing -> WatchResume(if (accessGranted) WatchRequest.None else WatchRequest.Missing, false)
}

fun Context.needsNotificationPermission(): Boolean =
    needsNotificationPermission(
        Build.VERSION.SDK_INT,
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    )

/** Whether the user has granted this app notification access. Only the user can; the app never does. */
fun Context.hasNotificationAccess(): Boolean =
    packageName in NotificationManagerCompat.getEnabledListenerPackages(this)

/** Reads the grant again whenever the user comes back from Android's page. */
@Composable
fun rememberNotificationAccess(): Boolean {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasNotificationAccess()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = context.hasNotificationAccess() }
    return granted
}

/** Whether the permission is missing now, read again whenever the user comes back from system settings. */
@Composable
fun rememberNotificationPermissionMissing(): Boolean {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(context.needsNotificationPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { missing = context.needsNotificationPermission() }
    return missing
}

/** Opens Android's own page, where the user grants or revokes the access. */
fun openNotificationAccessSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** The permission launcher and the access checks live here, so the page decides what Android allows. */
@Composable
fun NotificationsSettings(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    val context = LocalContext.current
    val accessGranted = rememberNotificationAccess()
    val permissionMissing = rememberNotificationPermissionMissing()
    var permissionRefused by rememberSaveable { mutableStateOf(false) }
    var watchRequest by rememberSaveable { mutableStateOf(WatchRequest.None) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val resumed = watchRequestOnResume(watchRequest, context.hasNotificationAccess())
        watchRequest = resumed.request
        if (resumed.enableWatching) onEvent(SettingsEvent.SetNotifications { it.copy(watchVulcan = true) })
    }
    // A refusal that was fixed in system settings is no longer true once the user comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!context.needsNotificationPermission()) permissionRefused = false
    }
    // Remembered: the launcher registers again whenever the contract instance changes.
    val permissionContract = remember { ActivityResultContracts.RequestPermission() }
    val permissionLauncher = rememberLauncherForActivityResult(permissionContract) { granted ->
        permissionRefused = !granted
        if (granted) onEvent(SettingsEvent.SetNotifications { it.copy(enabled = true) })
    }
    SubPageScaffold(stringResource(R.string.settings_notifications), onBack, modifier) {
        LazyColumn(
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            notificationSection(
                settings = settings.notifications.copy(
                    enabled = effectiveNotificationsEnabled(settings.notifications.enabled, permissionMissing),
                ),
                accessGranted = accessGranted,
                permissionRefused = permissionRefused || (settings.notifications.enabled && permissionMissing),
                onMasterChange = { on ->
                    permissionRefused = false
                    if (on && context.needsNotificationPermission()) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onEvent(SettingsEvent.SetNotifications { it.copy(enabled = on) })
                    }
                },
                onChange = { transform -> onEvent(SettingsEvent.SetNotifications(transform)) },
                onOpenAccess = { openNotificationAccessSettings(context) },
                accessNeeded = watchRequest == WatchRequest.Missing && !accessGranted,
                onWatchWithoutAccess = {
                    watchRequest = WatchRequest.Left
                    openNotificationAccessSettings(context)
                },
            )
        }
    }
}

/**
 * The master switch only reports what the user chose; whether Android lets it turn on is decided by
 * the caller, which sets [permissionRefused] when it did not. Turning watching on without
 * [accessGranted] stores nothing and calls [onWatchWithoutAccess]; [accessNeeded] adds the line under it.
 */
fun LazyListScope.notificationSection(
    settings: NotificationSettings,
    accessGranted: Boolean,
    permissionRefused: Boolean,
    onMasterChange: (Boolean) -> Unit,
    onChange: ((NotificationSettings) -> NotificationSettings) -> Unit,
    onOpenAccess: () -> Unit,
    accessNeeded: Boolean = false,
    onWatchWithoutAccess: () -> Unit = onOpenAccess,
) {
    val watching = watchSwitchOn(settings.watchVulcan, accessGranted)
    val live = notificationRowsEnabled(settings.copy(watchVulcan = watching))
    item {
        RowGroup {
            NotificationSwitchRow(R.string.notify_master, R.string.notify_master_desc, settings.enabled, rowPosition(0, 2), icon = R.drawable.ic_notifications, onChange = onMasterChange)
            DropdownRow(
                title = stringResource(R.string.notify_interval),
                selected = settings.intervalMinutes,
                options = NOTIFICATION_INTERVALS.map { DropdownOption(it, stringResource(R.string.notify_interval_minutes, it)) },
                onSelect = { minutes -> onChange { it.copy(intervalMinutes = minutes) } },
                position = rowPosition(1, 2),
                icon = R.drawable.ic_schedule,
                enabled = live.interval,
                modifier = Modifier.dimmed(live.interval),
            )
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
            NotificationSwitchRow(R.string.notify_grades, null, settings.grades, rowPosition(0, 4), live.categories, R.drawable.ic_star) { on -> onChange { it.copy(grades = on) } }
            NotificationSwitchRow(R.string.notify_tests, null, settings.tests, rowPosition(1, 4), live.categories, R.drawable.ic_assignment) { on -> onChange { it.copy(tests = on) } }
            NotificationSwitchRow(R.string.notify_absences, null, settings.absences, rowPosition(2, 4), live.categories, R.drawable.ic_event_busy) { on -> onChange { it.copy(absences = on) } }
            NotificationSwitchRow(R.string.notify_timetable, null, settings.timetable, rowPosition(3, 4), live.categories, R.drawable.ic_calendar_month) { on -> onChange { it.copy(timetable = on) } }
        }
    }
    item { SectionLabel(stringResource(R.string.notify_vulcan_app)) }
    item {
        // Watching is not tied to the master switch: with the switch off, nothing is synced or posted anyway.
        RowGroup {
            NotificationSwitchRow(
                title = R.string.notify_watch,
                subtitle = R.string.notify_watch_desc,
                checked = watching,
                position = rowPosition(0, 3),
                statusLine = if (accessNeeded) R.string.notify_access_needed else null,
            ) { on ->
                if (on && !accessGranted) onWatchWithoutAccess() else onChange { it.copy(watchVulcan = on, dismissVulcan = it.dismissVulcan && on) }
            }
            NotificationSwitchRow(
                title = R.string.notify_dismiss,
                subtitle = if (watching) R.string.notify_dismiss_desc else R.string.notify_dismiss_needs_watch,
                checked = settings.dismissVulcan,
                position = rowPosition(1, 3),
                enabled = live.dismiss,
            ) { on -> onChange { it.copy(dismissVulcan = on) } }
            GroupRow(
                position = rowPosition(2, 3),
                onClick = onOpenAccess,
                title = stringResource(R.string.notify_access),
                subtitle = stringResource(if (accessGranted) R.string.notify_access_granted else R.string.notify_access_missing),
            )
        }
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
    statusLine: Int? = null,
    onChange: (Boolean) -> Unit,
) {
    GroupRow(
        position = position,
        onClick = if (enabled) ({ onChange(!checked) }) else null,
        title = stringResource(title),
        subtitle = subtitle?.let { stringResource(it) },
        statusLine = statusLine?.let { stringResource(it) },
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
