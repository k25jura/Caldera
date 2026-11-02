package io.github.expressivevulcan.ui.shell

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import java.time.Instant

data class ShellUiState(
    val pupilName: String,
    val initials: String,
    val subtitle: String?,
    val isSample: Boolean,
    val isSyncing: Boolean,
    val lastSyncedAt: Instant?,
    val failure: SyncFailure?,
    val failureDetail: String?,
    val pupilNumber: Int? = null,
)

// Most urgent first: what the pupil must act on outranks what will pass by itself.
private val FAILURE_PRIORITY = listOf(
    SyncFailure.DeviceNotPaired,
    SyncFailure.AppUnsupported,
    SyncFailure.BadResponse,
    SyncFailure.Rejected,
    SyncFailure.ServerBusy,
    SyncFailure.Network,
)

// Only these have screens, so a failure elsewhere must not put a banner over tabs that work.
private val SHOWN_DOMAINS = setOf(
    SyncDomain.Grades,
    SyncDomain.TermGrades,
    SyncDomain.Behaviour,
    SyncDomain.Timetable,
    SyncDomain.Attendance,
    SyncDomain.AttendanceStats,
    SyncDomain.Exams,
    SyncDomain.LuckyNumber,
)

fun shellUiState(account: AccountEntity, statuses: List<SyncStatusEntity>, isSyncing: Boolean): ShellUiState {
    val shown = statuses.filter { it.domain in SHOWN_DOMAINS }
    val worst = shown.filter { it.failure != null }.minByOrNull { FAILURE_PRIORITY.indexOf(it.failure) }
    return ShellUiState(
        pupilName = account.pupilName,
        initials = initialsOf(account.pupilName),
        subtitle = listOfNotNull(account.classDisplay, account.schoolName).joinToString(" · ").ifEmpty { null },
        isSample = account.isSample,
        isSyncing = isSyncing,
        pupilNumber = account.pupilNumber,
        lastSyncedAt = oldestSync(shown),
        failure = worst?.failure,
        failureDetail = worst?.failureDetail,
    )
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when (parts.size) {
        0 -> "?"
        1 -> parts[0].take(1)
        else -> parts.first().take(1) + parts.last().take(1)
    }
}

/** The oldest domain, so a label reading "updated 08:00" is true of everything on screen. */
private fun oldestSync(statuses: List<SyncStatusEntity>): Instant? {
    if (statuses.isEmpty() || statuses.any { it.lastSuccessAt == null }) return null
    return statuses.mapNotNull { it.lastSuccessAt }.min()
}
