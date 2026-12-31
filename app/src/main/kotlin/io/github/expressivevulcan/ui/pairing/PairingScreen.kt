package io.github.expressivevulcan.ui.pairing

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ReadingWidth
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.ViewSwitch
import io.github.expressivevulcan.ui.components.rowPosition

private val ClearOfBackButton = 56.dp
private val GuideSize = 200.dp

// Square, so this is also its height, which keeps it on screen in landscape.
private val CameraMaxSide = 280.dp

/** Whether the camera may be used. Unknown is before the system has answered. */
enum class CameraAccess { Unknown, Granted, Refused }

/**
 * With [onBack] this is the "Add account" page: a back arrow, and no way to sample data. [cameraAccess] is
 * for tests; left null, the page asks Android the first time QR code is selected.
 */
@Composable
fun PairingScreen(
    state: PairingUiState,
    onEvent: (PairingEvent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    cameraAccess: CameraAccess? = null,
) {
    val choosing = state.choices.isNotEmpty()
    BackHandler(enabled = choosing) { onEvent(PairingEvent.Cancel) }

    if (onBack == null) {
        PageScaffold(rememberHazeState(), modifier) { PairingContent(state, onEvent, adding = false, cameraAccess) }
    } else {
        SubPageScaffold(
            title = stringResource(R.string.add_account_title),
            onBack = { if (choosing) onEvent(PairingEvent.Cancel) else onBack() },
            modifier = modifier,
        ) {
            PairingContent(state, onEvent, adding = true, cameraAccess)
        }
    }
}

@Composable
private fun PairingContent(state: PairingUiState, onEvent: (PairingEvent) -> Unit, adding: Boolean, cameraAccess: CameraAccess?) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = if (adding) ClearOfBackButton else 0.dp)
            .wrapContentWidth()
            .widthIn(max = ReadingWidth)
            .padding(24.dp),
    ) {
        if (!adding) {
            Icon(
                painterResource(R.drawable.logo_mark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(104.dp),
            )
        }
        if (state.choices.isNotEmpty()) {
            PupilChooser(state, onEvent)
        } else {
            PairingForm(state, onEvent, adding, cameraAccess)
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
private fun PairingForm(state: PairingUiState, onEvent: (PairingEvent) -> Unit, adding: Boolean, cameraAccess: CameraAccess?) {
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
    ViewSwitch(
        options = listOf(stringResource(R.string.pairing_mode_text), stringResource(R.string.pairing_mode_qr)),
        selected = state.mode.ordinal,
        onSelect = { onEvent(PairingEvent.SelectMode(PairingMode.entries[it])) },
    )
    val reading = state.mode == PairingMode.Qr
    // Here rather than in the panel, so leaving QR code and coming back does not ask again.
    val camera = rememberCameraState()
    if (!reading) {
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
    } else {
        QrPanel(state, onEvent, cameraAccess, camera)
    }
    // While the camera is looking there is no PIN field: the code comes first, then the keyboard.
    if (!reading || state.qrFilled) {
        val pinFocus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(reading) {
            if (reading) {
                pinFocus.requestFocus()
                keyboard?.show()
            }
        }
        PairingField(
            value = state.pin,
            label = R.string.pairing_pin,
            enabled = !state.isBusy,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            onValueChange = { onEvent(PairingEvent.PinChanged(it)) },
            modifier = Modifier.focusRequester(pinFocus),
        )
    }
    if (reading && state.qrFilled) {
        Text(
            stringResource(R.string.pairing_qr_pin_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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

private class CameraState(asked: Boolean, granted: Boolean, failed: Boolean) {
    var asked by mutableStateOf(asked)
    var granted by mutableStateOf(granted)

    /** The camera was allowed but would not start. */
    var failed by mutableStateOf(failed)
}

@Composable
private fun rememberCameraState(): CameraState {
    val context = LocalContext.current
    return rememberSaveable(
        saver = listSaver(
            save = { listOf(it.asked, it.granted, it.failed) },
            restore = { CameraState(it[0], it[1], it[2]) },
        ),
    ) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        CameraState(asked = false, granted = granted, failed = false)
    }
}

/** Once the system has been asked and says it won't again, a request shows nothing, so Android's own page is the way. */
internal fun opensAppSettings(asked: Boolean, canAskAgain: Boolean): Boolean = asked && !canAskAgain

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** This app's details page, where the user allows the camera themselves. */
private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** The camera and what it says, or the confirmation once a code is read. The token is never shown. */
@Composable
private fun QrPanel(state: PairingUiState, onEvent: (PairingEvent) -> Unit, cameraAccess: CameraAccess?, camera: CameraState) {
    if (state.qrFilled) {
        Text(
            stringResource(R.string.pairing_qr_done),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        return
    }

    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camera.granted = it }
    // Allowed on Android's page, the camera is there when the user comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera.granted = true
    }
    // Asked once, on entering QR code. After a refusal only the retry button asks again.
    LaunchedEffect(Unit) {
        if (cameraAccess == null && !camera.granted && !camera.asked) {
            camera.asked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
    val access = cameraAccess ?: when {
        camera.failed -> CameraAccess.Refused
        camera.granted -> CameraAccess.Granted
        camera.asked -> CameraAccess.Refused
        else -> CameraAccess.Unknown
    }

    if (access == CameraAccess.Refused) {
        Text(
            stringResource(R.string.pairing_qr_camera_off),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = {
                camera.failed = false
                if (!camera.granted) {
                    val activity = context.findActivity()
                    val canAskAgain = activity == null || ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                    if (opensAppSettings(camera.asked, canAskAgain)) openAppSettings(context) else launcher.launch(Manifest.permission.CAMERA)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.pairing_qr_allow))
        }
        TextButton(onClick = { onEvent(PairingEvent.SelectMode(PairingMode.Text)) }) {
            Text(stringResource(R.string.pairing_qr_use_text))
        }
        return
    }

    val description = stringResource(R.string.pairing_qr_camera_description)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(max = CameraMaxSide)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.extraLarge)
            .semantics { contentDescription = description },
    ) {
        if (access == CameraAccess.Granted) {
            QrScanner(onCode = { onEvent(PairingEvent.QrRead(it)) }, modifier = Modifier.fillMaxSize(), onFailed = { camera.failed = true })
        }
        Box(Modifier.size(GuideSize).border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), MaterialTheme.shapes.large))
    }
    Text(
        stringResource(R.string.pairing_qr_prompt),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    if (state.qrError) {
        Text(
            stringResource(R.string.pairing_qr_invalid),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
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
