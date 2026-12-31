package io.github.expressivevulcan.updates

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.BuildConfig
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GlassActionButton
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.Prompt
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.pageSides
import io.github.expressivevulcan.ui.components.rowShape
import io.github.expressivevulcan.ui.settings.needsNotificationPermission
import io.github.expressivevulcan.ui.settings.rememberNotificationPermissionMissing
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Past its badge's edges at the foot, while the smoke stays inside. */
private const val MARK_SCALE = 1.7f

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
        Prompt(
            title = stringResource(R.string.update_version_label, release.version),
            action = stringResource(R.string.update_view),
            cancel = stringResource(R.string.update_later),
            onCancel = later,
            onConfirm = { later(); onOpen() },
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
    val checking = state.phase == UpdatePhase.Checking
    // A reply can come back within a frame or two, and a wave that short only flickers.
    var checkShown by remember { mutableStateOf(checking) }
    LaunchedEffect(checking) {
        if (!checking) delay(CHECK_SHOWN_MILLIS)
        checkShown = checking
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
                modifier = Modifier.padding(pageSides(top = 12.dp, bottom = 12.dp)).fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(stringResource(action), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(pageContentPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val status = when (state.phase) {
                UpdatePhase.Downloading -> state.progress?.let { stringResource(R.string.update_percent, (it * 100).roundToInt()) }
                    ?: stringResource(R.string.update_downloading)
                UpdatePhase.Verifying -> stringResource(R.string.update_verifying)
                UpdatePhase.Ready -> stringResource(R.string.update_ready)
                UpdatePhase.CheckFailed -> stringResource(R.string.update_check_failed)
                UpdatePhase.DownloadFailed -> stringResource(R.string.update_download_failed)
                UpdatePhase.InvalidApk -> stringResource(R.string.update_invalid)
                UpdatePhase.InstallUnavailable -> stringResource(R.string.update_install_unavailable)
                UpdatePhase.Checking, UpdatePhase.Idle -> when {
                    checkShown -> stringResource(R.string.update_checking)
                    release != null -> stringResource(R.string.update_version_label, release.version)
                    state.lastChecked > 0 -> stringResource(R.string.update_up_to_date)
                    else -> stringResource(R.string.update_not_checked)
                }
            }
            val failed = state.phase in FAILED_PHASES
            val wave = checkShown || state.phase == UpdatePhase.Downloading || state.phase == UpdatePhase.Verifying
            RowGroup {
                StatusCard(status, failed, wave, state.progress.takeIf { state.phase == UpdatePhase.Downloading })
                val checked = state.lastChecked.takeIf { it > 0 }?.let { at ->
                    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(at))
                }
                FactRow(stringResource(R.string.update_installed), BuildConfig.VERSION_NAME, R.drawable.ic_smartphone,
                    if (checked == null) RowPosition.Last else RowPosition.Middle)
                if (checked != null) FactRow(stringResource(R.string.update_last_checked), checked, R.drawable.ic_schedule, RowPosition.Last)
            }
            if (release != null && release.notes.isNotBlank()) {
                SectionLabel(stringResource(R.string.update_notes))
                Surface(
                    shape = rowShape(RowPosition.Only),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(release.notes, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) }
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
                leading = { RowIcon(R.drawable.ic_notifications) },
                trailing = {
                    Switch(checked = state.alerts && !permissionMissing, onCheckedChange = changeAlerts)
                },
                indicator = RowIndicator.None,
            )
        }
    }
}

private const val CHECK_SHOWN_MILLIS = 700L
private val FAILED_PHASES = setOf(UpdatePhase.CheckFailed, UpdatePhase.DownloadFailed, UpdatePhase.InvalidApk, UpdatePhase.InstallUnavailable)

/** The state of the app itself, with the wave under it for as long as something is going on. */
@Composable
private fun StatusCard(status: String, failed: Boolean, wave: Boolean, progress: Float?) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    Surface(shape = rowShape(RowPosition.First), color = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The mountain fills its badge, which crops its foot like a picture's edge.
            Box(
                Modifier.size(104.dp).clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(if (failed) colors.errorContainer else colors.secondaryContainer),
            ) {
                Icon(painterResource(R.drawable.logo_mark), null,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = MARK_SCALE
                        scaleY = MARK_SCALE
                        transformOrigin = TransformOrigin(0.5f, 0.276f)
                    },
                    if (failed) colors.onErrorContainer else colors.onSecondaryContainer)
            }
            AnimatedContent(
                status, Modifier.padding(top = 18.dp),
                // The percentage changes many times a second, so only a change of state animates.
                contentKey = { it.filterNot(Char::isDigit) },
                transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                contentAlignment = Alignment.Center,
                label = "status",
            ) { Text(it, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
            AnimatedVisibility(
                wave,
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            ) {
                val line = Modifier.padding(top = 20.dp, bottom = 4.dp).fillMaxWidth()
                if (progress == null) LinearWavyProgressIndicator(line)
                else LinearWavyProgressIndicator(progress = { progress }, modifier = line)
            }
        }
    }
}

@Composable
private fun FactRow(title: String, value: String, icon: Int, position: RowPosition) {
    GroupRow(
        position = position,
        onClick = null,
        title = title,
        leading = { RowIcon(icon) },
        trailing = { Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) },
    )
}
