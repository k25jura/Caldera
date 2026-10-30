package io.github.expressivevulcan.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger

class SyncCoordinatorTest {

    private class MovableClock(var current: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
    }

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val clock = MovableClock(Instant.parse("2026-10-29T06:30:00Z"))
    private val syncs = AtomicInteger()
    private val signedOut = CompletableDeferred<Unit>()

    private var syncBody: suspend () -> Unit = {}

    private val coordinator = SyncCoordinator(
        scope = scope,
        clock = clock,
        sync = {
            syncs.incrementAndGet()
            syncBody()
        },
        signOut = { signedOut.complete(Unit) },
    )

    @After
    fun tearDown() = scope.cancel()

    private suspend fun settle() {
        kotlinx.coroutines.delay(SETTLE_MILLIS)
    }

    @Test
    fun `signing out stops a stalled sync instead of waiting for it`() = runBlocking {
        val cancelled = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        syncBody = {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        coordinator.requestSync()
        started.await()

        coordinator.signOut()

        withTimeout(TIMEOUT_MILLIS) {
            cancelled.await()
            signedOut.await()
        }
    }

    @Test
    fun `a request while one is running does not lose track of the running sync`() = runBlocking {
        val cancelled = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        syncBody = {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        coordinator.requestSync()
        started.await()
        coordinator.requestSync()

        coordinator.signOut()

        withTimeout(TIMEOUT_MILLIS) { cancelled.await() }
        assertEquals(1, syncs.get())
    }

    @Test
    fun `signing out with nothing running still signs out`() = runBlocking {
        coordinator.signOut()

        withTimeout(TIMEOUT_MILLIS) { signedOut.await() }
        assertTrue(signedOut.isCompleted)
    }

    @Test
    fun `opening the app syncs the first time`() = runBlocking {
        coordinator.requestSyncIfDue()
        settle()

        assertEquals(1, syncs.get())
    }

    @Test
    fun `reopening soon after does not sync again`() = runBlocking {
        coordinator.requestSyncIfDue()
        settle()
        clock.current = clock.current.plus(Duration.ofMinutes(14))

        coordinator.requestSyncIfDue()
        settle()

        assertEquals(1, syncs.get())
    }

    @Test
    fun `reopening the next morning syncs again`() = runBlocking {
        coordinator.requestSyncIfDue()
        settle()
        clock.current = clock.current.plus(Duration.ofMinutes(15))

        coordinator.requestSyncIfDue()
        settle()

        assertEquals(2, syncs.get())
    }

    @Test
    fun `a manual refresh always runs and counts as recent`() = runBlocking {
        coordinator.requestSync()
        settle()
        coordinator.requestSync()
        settle()
        coordinator.requestSyncIfDue()
        settle()

        assertEquals(2, syncs.get())
    }

    private companion object {
        const val SETTLE_MILLIS = 100L
        const val TIMEOUT_MILLIS = 2_000L
    }
}
