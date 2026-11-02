package io.github.expressivevulcan.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.SyncOutcome
import io.github.expressivevulcan.data.registry.StoredAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import java.time.LocalTime

/** One account as a check sees it. Both calls are safe on an account signed out since the snapshot. */
internal class CheckTarget(
    val account: StoredAccount,
    val sync: suspend () -> SyncOutcome,
    val collect: suspend (Set<ChangeKind>) -> List<Changes>,
)

internal enum class CheckResult { Done, Retry }

/** The kinds a check reports. With the master switch off that is none, so every kind forgets. */
internal fun NotificationSettings.enabledKinds(): Set<ChangeKind> = buildSet {
    if (!enabled) return@buildSet
    if (grades) add(ChangeKind.Grades)
    if (tests) add(ChangeKind.Tests)
    if (absences) add(ChangeKind.Absences)
    if (timetable) add(ChangeKind.Timetable)
}

/**
 * One pass over every account, in order, on each account's own repository. One account's trouble
 * doesn't reach the next, and only a run where nothing worked asks to be retried. An unpaired account
 * doesn't count towards that, as waiting can't pair it.
 */
internal class CheckRun(
    private val time: () -> LocalTime,
    private val settings: suspend () -> NotificationSettings,
    private val targets: suspend () -> List<CheckTarget>,
    private val post: (StoredAccount, Changes, Boolean) -> Unit,
) {

    suspend fun run(): CheckResult {
        if (isQuiet(time())) return CheckResult.Done
        val start = settings()
        if (!start.enabled && !start.watchVulcan) return CheckResult.Done
        val snapshot = targets()
        val outcomes = snapshot.map { check(it, showPupil = snapshot.size > 1) }
        val nothingWorked = outcomes.none { it == SyncOutcome.Finished || it == SyncOutcome.Dropped }
        return if (SyncOutcome.Failed in outcomes && nothingWorked) CheckResult.Retry else CheckResult.Done
    }

    private suspend fun check(target: CheckTarget, showPupil: Boolean): SyncOutcome = try {
        val outcome = target.sync()
        if (outcome != SyncOutcome.Skipped) {
            // Read after the sync, which can take minutes, so a switch turned off meanwhile counts.
            // After a dropped sync this waits for the running one, whose results are as good as ours.
            val changes = target.collect(settings().enabledKinds())
            if (outcome == SyncOutcome.Finished || outcome == SyncOutcome.Dropped) {
                changes.forEach { post(target.account, it, showPupil) }
            }
        }
        outcome
    } catch (_: CancellationException) {
        // A closed Room database throws this from its own scope; only our own cancellation may stop the run.
        currentCoroutineContext().ensureActive()
        SyncOutcome.Skipped
    } catch (_: Exception) {
        SyncOutcome.Failed
    }
}

/** Every account now, for a check or for forgetting. One signing out as this runs is left out. */
internal suspend fun AppContainer.checkTargets(): List<CheckTarget> = accounts.accounts.first().mapNotNull { row ->
    try {
        accounts.repository(row.id).let { CheckTarget(row, it::syncWithOutcome, it::collectChanges) }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** A periodic check, or a one-time one after VULCAN's own notification. Logs nothing about anyone. */
class CheckWorker internal constructor(
    context: Context,
    params: WorkerParameters,
    private val testRun: CheckRun?,
) : CoroutineWorker(context, params) {

    constructor(context: Context, params: WorkerParameters) : this(context, params, null)

    override suspend fun doWork(): Result = when ((testRun ?: appRun()).run()) {
        CheckResult.Done -> Result.success()
        CheckResult.Retry -> Result.retry()
    }

    private suspend fun appRun(): CheckRun {
        val container = (applicationContext as ExpressiveVulcanApp).container
        // A cold start can reach here first, and nothing may read the accounts until they're open.
        container.accountsReady.first { it }
        val notifier = Notifier(applicationContext)
        return CheckRun(
            time = { LocalTime.now(container.clock) },
            settings = { container.settings.settings.first().notifications },
            targets = container::checkTargets,
            post = notifier::post,
        )
    }
}
