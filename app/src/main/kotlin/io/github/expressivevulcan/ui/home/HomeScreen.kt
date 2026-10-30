package io.github.expressivevulcan.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.SyncFailure
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class HomeTab(val titleRes: Int, val icon: ImageVector) {
    Grades(R.string.tab_grades, Icons.Filled.Star),
    Timetable(R.string.tab_timetable, Icons.Filled.DateRange),
    Attendance(R.string.tab_attendance, Icons.Filled.CheckCircle),
}

@Composable
fun HomeRoute(state: HomeUiState, onEvent: (HomeEvent) -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Grades) }
    var confirmingSignOut by rememberSaveable { mutableStateOf(false) }

    HomeScreen(
        state = state,
        tab = tab,
        onTabSelected = { tab = it },
        onEvent = onEvent,
        onSignOut = { if (state.isSample) onEvent(HomeEvent.SignOut) else confirmingSignOut = true },
        modifier = modifier,
    )

    if (confirmingSignOut) {
        SignOutDialog(
            onConfirm = {
                confirmingSignOut = false
                onEvent(HomeEvent.SignOut)
            },
            onDismiss = { confirmingSignOut = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    tab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
    onEvent: (HomeEvent) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.pupilName, style = MaterialTheme.typography.titleMedium)
                        state.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                },
                actions = {
                    IconButton(onClick = { onEvent(HomeEvent.Refresh) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(
                            Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = stringResource(
                                if (state.isSample) R.string.action_leave_sample else R.string.action_sign_out,
                            ),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                HomeTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = item == tab,
                        onClick = { onTabSelected(item) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.titleRes)) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            StatusBanner(state)
            PullToRefreshBox(
                isRefreshing = state.isSyncing,
                onRefresh = { onEvent(HomeEvent.Refresh) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when (tab) {
                    HomeTab.Grades -> GradesTab(state.subjects)
                    HomeTab.Timetable -> TimetableTab(
                        days = state.days,
                        selectedDay = state.selectedDay,
                        onSelectDay = { onEvent(HomeEvent.SelectDay(it)) },
                    )
                    HomeTab.Attendance -> AttendanceTab(state.attendance)
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(state: HomeUiState, modifier: Modifier = Modifier) {
    val failure = state.failure?.let { failureText(it, state.failureDetail.orEmpty()) }
    Surface(
        color = when {
            failure != null -> MaterialTheme.colorScheme.errorContainer
            state.isSample -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = failure ?: when {
                state.isSample -> stringResource(R.string.sample_banner)
                state.lastSyncedAt != null -> stringResource(R.string.last_synced, formatSyncTime(state.lastSyncedAt))
                else -> stringResource(R.string.never_synced)
            },
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun failureText(failure: SyncFailure, detail: String): String = when (failure) {
    SyncFailure.Network -> stringResource(R.string.failure_network)
    SyncFailure.ServerBusy -> stringResource(R.string.failure_server_busy)
    SyncFailure.BadResponse -> stringResource(R.string.failure_bad_response, detail)
    SyncFailure.DeviceNotPaired -> stringResource(R.string.failure_not_paired)
    SyncFailure.AppUnsupported -> stringResource(R.string.failure_unsupported)
    SyncFailure.Rejected -> stringResource(R.string.failure_rejected, detail)
}

private fun formatSyncTime(instant: Instant): String =
    DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(ZoneId.systemDefault()).format(instant)

@Composable
private fun SignOutDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sign_out_title)) },
        text = { Text(stringResource(R.string.sign_out_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_sign_out)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
