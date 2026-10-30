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
 * asked for it. Call from the main thread.
 */
class SyncCoordinator(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val sync: suspend () -> Unit,
    private val signOut: suspend () -> Unit,
) {

    private var running: Job? = null
    private var lastRequest: Instant? = null

    fun requestSync() {
        if (running?.isActive == true) return
        lastRequest = clock.instant()
        running = scope.launch { sync() }
    }

    /** For opening the app, which also fires on a language change and every return from another app. */
    fun requestSyncIfDue() {
        val last = lastRequest
        if (last == null || Duration.between(last, clock.instant()) >= MIN_GAP) requestSync()
    }

    /**
     * Stops a running sync first. A sync can take minutes against a stalled server, and the
     * repository's sign-out would wait all that time while the pupil sees nothing happen.
     */
    fun signOut() {
        val toStop = running
        scope.launch {
            toStop?.cancelAndJoin()
            signOut.invoke()
        }
    }

    private companion object {
        val MIN_GAP: Duration = Duration.ofMinutes(15)
    }
}
