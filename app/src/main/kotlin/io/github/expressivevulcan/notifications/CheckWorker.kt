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
    if (behaviour) add(ChangeKind.Behaviour)
    if (luckyNumber) add(ChangeKind.LuckyNumber)
    if (schoolInfo) add(ChangeKind.SchoolInfo)
    if (mail) add(ChangeKind.Mail)
    if (homework) add(ChangeKind.Homework)
    if (meetings) add(ChangeKind.Meetings)
    if (announcements) add(ChangeKind.Announcements)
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
    private val accountSettings: (suspend (String) -> NotificationSettings)? = null,
) {

    suspend fun run(): CheckResult {
        val start = settings()
        if (!start.enabled || start.isQuiet(time())) return CheckResult.Done
        val snapshot = targets()
        val outcomes = snapshot.map { check(it, showPupil = snapshot.size > 1) }
        val nothingWorked = outcomes.none { it == SyncOutcome.Finished || it == SyncOutcome.Dropped }
        return if (SyncOutcome.Failed in outcomes && nothingWorked) CheckResult.Retry else CheckResult.Done
    }

    private suspend fun check(target: CheckTarget, showPupil: Boolean): SyncOutcome = try {
        val outcome = if (accountSettings?.invoke(target.account.id)?.enabled == false) {
            target.collect(emptySet())
            SyncOutcome.Skipped
        } else target.sync()
        if (outcome != SyncOutcome.Skipped) {
            // Read again because the account's switches or quiet hours may change during sync.
            val current = accountSettings?.invoke(target.account.id) ?: settings()
            if (!current.isQuiet(time())) {
                target.collect(current.enabledKinds()).forEach { post(target.account, it, showPupil) }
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

/** Trouble in [block] stops only [block]. A closed Room database cancels from its own scope, so only our own cancellation goes on. */
internal suspend inline fun contained(block: () -> Unit) {
    try {
        block()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
    } catch (_: Exception) {
    }
}

/** Turning on later is then a first run. One account that can't forget doesn't hold up the next. */
internal suspend fun forgetAll(targets: suspend () -> List<CheckTarget>) {
    targets().forEach { contained { it.collect(emptySet()) } }
}

/** Every account now, for a check or for forgetting. One signing out as this runs is left out. */
internal suspend fun AppContainer.checkTargets(): List<CheckTarget> = accounts.accounts.first().mapNotNull { row ->
    try {
        accounts.repository(row.id).let { CheckTarget(row, it::syncWithOutcome, it::collectChanges) }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** A periodic check for new diary entries. */
class CheckWorker internal constructor(
    context: Context,
    params: WorkerParameters,
    private val testRun: CheckRun?,
) : CoroutineWorker(context, params) {

    constructor(context: Context, params: WorkerParameters) : this(context, params, null)

    override suspend fun doWork(): Result =
        if ((testRun ?: appRun()).run() == CheckResult.Retry) Result.retry() else Result.success()

    private suspend fun appRun(): CheckRun {
        val container = (applicationContext as ExpressiveVulcanApp).container
        // A cold start can reach here first, and nothing may read the accounts until they're open.
        container.accountsReady.first { it }
        val notifier = Notifier(applicationContext)
        return CheckRun(
            time = { LocalTime.now(container.clock) },
            settings = {
                val settings = container.settings.settings.first()
                settings.notifications.copy(enabled = container.accounts.accounts.first().any { settings.notificationsFor(it.id).enabled })
            },
            targets = container::checkTargets,
            post = notifier::post,
            accountSettings = { id -> container.settings.settings.first().notificationsFor(id) },
        )
    }
}
