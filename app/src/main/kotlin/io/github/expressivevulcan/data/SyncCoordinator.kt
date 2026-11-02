package io.github.expressivevulcan.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Runs syncs and sign-out in the app's own scope, so a slow morning fetch outlives the screen that
 * asked for it. Each account keeps its own running job and last request, so a switch neither cancels
 * a sync nor spends the new account's turn. Call from the main thread.
 */
class SyncCoordinator(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val active: () -> Target,
    private val signOut: suspend (String) -> Unit,
) {

    /** What a request acts on, read when it is made. Sample data has no [id]. */
    class Target(val id: String?, val sync: suspend () -> Unit)

    private val running = mutableMapOf<String?, Job>()
    private val lastRequest = mutableMapOf<String?, Instant>()

    // Ids are never reused, so these stay. A job started now would escape the cancel in signOut.
    private val leaving = mutableSetOf<String>()

    fun requestSync() = request(active())

    /** For opening the app, which also fires on a language change and every return from another app. */
    fun requestSyncIfDue() {
        val target = active()
        val last = lastRequest[target.id]
        if (last == null || Duration.between(last, clock.instant()) >= MIN_GAP) request(target)
    }

    /**
     * Stops that account's running sync first. A sync can take minutes against a stalled server, and
     * the sign-out would wait all that time, holding up every other account while it does.
     */
    fun signOut(id: String) {
        if (!leaving.add(id)) return
        val toStop = running.remove(id)
        lastRequest.remove(id)
        scope.launch {
            toStop?.cancelAndJoin()
            signOut.invoke(id)
        }
    }

    private fun request(target: Target) {
        if (target.id in leaving || running[target.id]?.isActive == true) return
        lastRequest[target.id] = clock.instant()
        running[target.id] = scope.launch { target.sync() }
    }

    private companion object {
        val MIN_GAP: Duration = Duration.ofMinutes(15)
    }
}
