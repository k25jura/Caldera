package io.github.expressivevulcan.ui.shell

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.SyncFailure

/** Whether the phone itself reaches the internet, in which case a failed sync is the school server's doing. */
@Composable
private fun isOnline(shell: ShellUiState): Boolean {
    val context = LocalContext.current
    // Looked up again after each sync, which is when the answer can matter.
    return remember(context, shell.isSyncing, shell.failure) {
        val network = context.getSystemService(ConnectivityManager::class.java)
        network?.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}

/** What went wrong with the last sync, in words a pupil can act on. */
@Composable
fun syncFailureText(shell: ShellUiState): String? {
    val detail = shell.failureDetail.orEmpty()
    return when (shell.failure) {
        SyncFailure.Network -> stringResource(if (isOnline(shell)) R.string.failure_server_down else R.string.failure_network)
        SyncFailure.ServerBusy -> stringResource(R.string.failure_server_busy)
        SyncFailure.BadResponse -> stringResource(R.string.failure_bad_response, detail)
        SyncFailure.DeviceNotPaired -> stringResource(R.string.failure_not_paired)
        SyncFailure.AppUnsupported -> stringResource(R.string.failure_unsupported)
        SyncFailure.Rejected -> stringResource(R.string.failure_rejected, detail)
        null -> null
    }
}
