package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.ChangeItem
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.SyncOutcome
import io.github.expressivevulcan.data.registry.StoredAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class CheckRunTest {

    private val grades = Changes(ChangeKind.Grades, listOf(ChangeItem("Matematyka")))
    private val on = NotificationSettings(enabled = true)
    private val calls = mutableListOf<String>()
    private val posted = mutableListOf<Triple<String, Changes, Boolean>>()
    private val collected = mutableListOf<Set<ChangeKind>>()

    private fun stored(id: String) = StoredAccount(
        id = id,
        pupilId = 1,
        unitId = 1,
        tenantUrl = "https://rest.example/powiat",
        loginId = null,
        pupilName = "Jan",
        classDisplay = null,
        databaseName = "$id.db",
        keyAlias = "key",
        isParent = null,
        picturePath = null,
        position = 0,
    )

    private fun target(
        id: String,
        outcome: suspend () -> SyncOutcome = { SyncOutcome.Finished },
        changes: List<Changes> = listOf(grades),
        afterSync: () -> Unit = {},
    ) = CheckTarget(
        account = stored(id),
        sync = {
            calls += "sync $id"
            outcome().also { afterSync() }
        },
        collect = { enabled ->
            calls += "collect $id"
            collected += enabled
            if (enabled.isEmpty()) emptyList() else changes
        },
    )

    private fun run(
        vararg targets: CheckTarget,
        time: LocalTime = LocalTime.NOON,
        settings: () -> NotificationSettings = { on },
    ) = CheckRun(
        time = { time },
        settings = settings,
        targets = { targets.toList() },
        post = { account, changes, showPupil -> posted += Triple(account.id, changes, showPupil) },
    )

    @Test
    fun `one failure does not stop the next`() = runTest {
        val result = run(target("a", { SyncOutcome.Failed }, emptyList()), target("b")).run()

        assertEquals(CheckResult.Done, result)
        assertEquals(listOf("sync a", "collect a", "sync b", "collect b"), calls)
        assertEquals(listOf("b"), posted.map { it.first })
    }

    @Test
    fun `an unexpected exception does not stop the next`() = runTest {
        val result = run(target("a", { error("boom") }), target("b")).run()

        assertEquals(CheckResult.Done, result)
        assertEquals(listOf("b"), posted.map { it.first })
    }

    @Test
    fun `a failed sync sends nothing`() = runTest {
        run(target("a", { SyncOutcome.Failed }, emptyList())).run()

        assertTrue(posted.isEmpty())
    }

    @Test
    fun `what collect returned posts whatever the outcome, as it is already stored`() = runTest {
        run(target("a", { SyncOutcome.NotPaired }), target("b", { SyncOutcome.Failed })).run()

        assertEquals(listOf("a", "b"), posted.map { it.first })
    }

    @Test
    fun `every account failed retries`() = runTest {
        assertEquals(
            CheckResult.Retry,
            run(target("a", { SyncOutcome.Failed }), target("b", { SyncOutcome.Failed })).run(),
        )
    }

    @Test
    fun `an unpaired account stays quiet and leaves the others working`() = runTest {
        val result = run(target("a", { SyncOutcome.NotPaired }, emptyList()), target("b")).run()

        assertEquals(CheckResult.Done, result)
        assertEquals(listOf("b"), posted.map { it.first })
    }

    @Test
    fun `an unpaired account alone does not retry, as waiting cannot pair it`() = runTest {
        assertEquals(CheckResult.Done, run(target("a", { SyncOutcome.NotPaired }, emptyList())).run())
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `an unpaired account beside a failed one still retries the failed one`() = runTest {
        assertEquals(
            CheckResult.Retry,
            run(target("a", { SyncOutcome.NotPaired }), target("b", { SyncOutcome.Failed })).run(),
        )
    }

    @Test
    fun `a dropped sync is not a failure, and its news is still collected`() = runTest {
        val result = run(target("a", { SyncOutcome.Dropped })).run()

        assertEquals(CheckResult.Done, result)
        assertEquals(listOf("a"), posted.map { it.first })
    }

    @Test
    fun `a dropped sync beside a failed one does not retry`() = runTest {
        assertEquals(
            CheckResult.Done,
            run(target("a", { SyncOutcome.Failed }), target("b", { SyncOutcome.Dropped })).run(),
        )
    }

    @Test
    fun `quiet hours skip the sync`() = runTest {
        val result = run(target("a"), time = LocalTime.of(23, 0)).run()

        assertEquals(CheckResult.Done, result)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `a watch run honours quiet hours too`() = runTest {
        val watching = NotificationSettings(watchVulcan = true)
        run(target("a"), time = LocalTime.of(5, 0), settings = { watching }).run()

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `a skipped account, such as sample or signed out, is neither collected nor posted`() = runTest {
        val result = run(target("a", { SyncOutcome.Skipped })).run()

        assertEquals(CheckResult.Done, result)
        assertEquals(listOf("sync a"), calls)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `an account signed out mid run does not stop the next`() = runTest {
        // A closed Room database cancels from its own scope, which is not this run being stopped.
        val closed = target("a", { throw CancellationException("closed") })

        run(closed, target("b")).run()

        assertEquals(listOf("b"), posted.map { it.first })
    }

    @Test
    fun `stopping the worker is not swallowed`() = runTest {
        val stopping = target("a", {
            currentCoroutineContext()[Job]!!.cancel()
            throw CancellationException("stopped")
        })
        val running = launch { run(stopping, target("b")).run() }
        running.join()

        assertTrue(running.isCancelled)
        assertFalse("sync b" in calls)
    }

    @Test
    fun `master off with watch on syncs and forgets, posting nothing`() = runTest {
        run(target("a"), settings = { NotificationSettings(watchVulcan = true) }).run()

        assertEquals(listOf("sync a", "collect a"), calls)
        assertEquals(listOf(emptySet<ChangeKind>()), collected)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `master off with watch off does nothing`() = runTest {
        run(target("a"), settings = { NotificationSettings() }).run()

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `a category that is off is left out of the enabled set`() = runTest {
        run(target("a"), settings = { on.copy(tests = false) }).run()

        assertEquals(listOf(setOf(ChangeKind.Grades, ChangeKind.Absences, ChangeKind.Timetable)), collected)
    }

    @Test
    fun `turning the master off during a sync posts nothing`() = runTest {
        var current = on
        run(target("a", afterSync = { current = NotificationSettings() }), settings = { current }).run()

        assertEquals(listOf(emptySet<ChangeKind>()), collected)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `the pupil is named only with more than one account`() = runTest {
        run(target("a")).run()
        run(target("a"), target("b")).run()

        assertEquals(listOf(false, true, true), posted.map { it.third })
    }

    @Test
    fun `a periodic run retries and a one-time run does not`() {
        assertTrue(shouldRetry(CheckResult.Retry, setOf("other")))
        assertFalse(shouldRetry(CheckResult.Retry, setOf(ONE_TIME_TAG)))
        assertFalse(shouldRetry(CheckResult.Done, emptySet()))
    }

    @Test
    fun `one account that cannot forget leaves the next to forget`() = runTest {
        val broken = CheckTarget(stored("a"), { SyncOutcome.Finished }, { error("disk") })

        forgetAll { listOf(broken, target("b")) }

        assertEquals(listOf("collect b"), calls)
    }

    @Test
    fun `no accounts is done`() = runTest {
        assertEquals(CheckResult.Done, run().run())
    }
}
