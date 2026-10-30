package io.github.expressivevulcan.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.SyncFailure

/** What went wrong with the last sync, in words a pupil can act on. */
@Composable
fun syncFailureText(shell: ShellUiState): String? {
    val detail = shell.failureDetail.orEmpty()
    return when (shell.failure) {
        SyncFailure.Network -> stringResource(R.string.failure_network)
        SyncFailure.ServerBusy -> stringResource(R.string.failure_server_busy)
        SyncFailure.BadResponse -> stringResource(R.string.failure_bad_response, detail)
        SyncFailure.DeviceNotPaired -> stringResource(R.string.failure_not_paired)
        SyncFailure.AppUnsupported -> stringResource(R.string.failure_unsupported)
        SyncFailure.Rejected -> stringResource(R.string.failure_rejected, detail)
        null -> null
    }
}
