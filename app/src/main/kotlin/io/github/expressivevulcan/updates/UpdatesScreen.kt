package io.github.expressivevulcan.updates

import android.Manifest
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.github.expressivevulcan.ui.components.GlassActionButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.BuildConfig
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.settings.needsNotificationPermission
import io.github.expressivevulcan.ui.settings.rememberNotificationPermissionMissing
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun UpdateAnnouncement(
    container: AppContainer,
    suppressed: Boolean,
    onOpen: () -> Unit,
) {
    val updates = container.updates
    val state by updates.state.collectAsStateWithLifecycle()
    val release = state.release
    if (!suppressed && release != null && state.prompted != release.version) {
        val later = { updates.markPrompted(release.version) }
        AlertDialog(
            onDismissRequest = later,
            title = { Text(stringResource(R.string.update_available)) },
            text = { Text(stringResource(R.string.update_version_label, release.version)) },
            confirmButton = {
                TextButton(onClick = { later(); onOpen() }) { Text(stringResource(R.string.update_view)) }
            },
            dismissButton = { TextButton(onClick = later) { Text(stringResource(R.string.update_later)) } },
        )
    }
}

@Composable
internal fun UpdatesScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val permissionMissing = rememberNotificationPermissionMissing()
    val scope = rememberCoroutineScope()
    val updates = container.updates
    val state by updates.state.collectAsStateWithLifecycle()
    val release = state.release
    LaunchedEffect(updates) { container.applicationScope.launch { updates.check() } }
    LaunchedEffect(release?.version) {
        if (release != null && state.prompted != release.version) updates.markPrompted(release.version)
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        updates.setAlerts(allowed)
        if (allowed) container.applicationScope.launch { updates.check(force = true) }
    }
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { updates.finishInstalling() }
    val checkNow: () -> Unit = {
        if (!updates.state.value.busy) container.applicationScope.launch { updates.check(force = true) }
    }
    // Finish the current turn even when the network reply is faster than the animation.
    val rotation = remember { Animatable(0f) }
    val checking = state.phase == UpdatePhase.Checking
    LaunchedEffect(checking) {
        if (checking || rotation.value != 0f) {
            do {
                rotation.animateTo(360f, tween(((360f - rotation.value) * 2).toInt().coerceAtLeast(1), easing = LinearEasing))
                rotation.snapTo(0f)
            } while (checking)
        }
    }
    val install: () -> Unit = {
        scope.launch {
            val intent = updates.installIntent() ?: return@launch
            try {
                installer.launch(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                updates.installUnavailable()
            } catch (_: SecurityException) {
                updates.installUnavailable()
            }
        }
    }
    val action = when {
        state.phase == UpdatePhase.Downloading -> R.string.update_downloading
        state.phase == UpdatePhase.Verifying -> R.string.update_verifying
        state.readyToInstall -> R.string.update_install
        release != null -> R.string.update_download
        else -> R.string.update_check_now
    }
    SubPageScaffold(
        title = stringResource(R.string.update_title),
        onBack = onBack,
        onRefresh = checkNow.takeIf { release != null },
        bottomBar = {
            GlassActionButton(
                enabled = !state.busy || (release == null && checking),
                onClick = {
                    when {
                        state.readyToInstall -> install()
                        release != null -> container.applicationScope.launch { updates.download() }
                        else -> checkNow()
                    }
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = 56.dp),
            ) {
                if (release == null) {
                    Icon(painterResource(R.drawable.ic_refresh),
                        if (checking) stringResource(R.string.update_checking) else null,
                        Modifier.padding(end = 10.dp).size(20.dp).graphicsLayer { rotationZ = rotation.value })
                }
                Text(stringResource(action), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(pageContentPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = when (state.phase) {
                    UpdatePhase.Downloading -> state.progress?.let { stringResource(R.string.update_percent, (it * 100).roundToInt()) }
                        ?: stringResource(R.string.update_downloading)
                    UpdatePhase.Verifying -> stringResource(R.string.update_verifying)
                    UpdatePhase.Ready -> stringResource(R.string.update_ready)
                    UpdatePhase.CheckFailed -> stringResource(R.string.update_check_failed)
                    UpdatePhase.DownloadFailed -> stringResource(R.string.update_download_failed)
                    UpdatePhase.InvalidApk -> stringResource(R.string.update_invalid)
                    UpdatePhase.InstallUnavailable -> stringResource(R.string.update_install_unavailable)
                    // Retain the last result during a recheck. The button communicates progress.
                    UpdatePhase.Checking, UpdatePhase.Idle -> when {
                        release != null -> stringResource(R.string.update_version_label, release.version)
                        state.lastChecked > 0 -> stringResource(R.string.update_up_to_date)
                        state.phase == UpdatePhase.Checking -> stringResource(R.string.update_checking)
                        else -> stringResource(R.string.update_not_checked)
                    }
                },
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (state.phase == UpdatePhase.Downloading || state.phase == UpdatePhase.Verifying) {
                val progress = state.progress.takeIf { state.phase == UpdatePhase.Downloading }
                if (progress == null) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.logo_mark),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.update_installed, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
                        if (state.lastChecked > 0) {
                            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                            val checked = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale)
                                .format(Date(state.lastChecked))
                            Text(
                                stringResource(R.string.update_last_checked, checked),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (release != null && release.notes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(R.string.update_notes), style = MaterialTheme.typography.titleMedium)
                    Text(release.notes, style = MaterialTheme.typography.bodyMedium)
                }
            }
            val changeAlerts: (Boolean) -> Unit = { on ->
                if (on && Build.VERSION.SDK_INT >= 33 && context.needsNotificationPermission()) {
                    permissions.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    updates.setAlerts(on)
                    if (on) container.applicationScope.launch { updates.check(force = true) }
                }
            }
            GroupRow(
                RowPosition.Only,
                onClick = { changeAlerts(!state.alerts || permissionMissing) },
                title = stringResource(R.string.update_alerts),
                trailing = {
                    Switch(checked = state.alerts && !permissionMissing, onCheckedChange = changeAlerts)
                },
                indicator = RowIndicator.None,
            )
        }
    }
}
