package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SyncOutcomeTest {

    private val good = SyncStatusEntity(SyncDomain.Grades, Instant.EPOCH, null, null)
    private val bad = SyncStatusEntity(SyncDomain.Exams, Instant.EPOCH, SyncFailure.Network, null)
    private val unpaired = SyncStatusEntity(SyncDomain.Grades, null, SyncFailure.DeviceNotPaired, null)

    @Test
    fun `every checked domain failing is a failed sync`() {
        assertEquals(SyncOutcome.Failed, finishedOutcome(listOf(bad, bad, bad, bad)))
    }

    @Test
    fun `one domain that worked leaves the sync finished`() {
        assertEquals(SyncOutcome.Finished, finishedOutcome(listOf(bad, good, bad, bad)))
    }

    @Test
    fun `a domain never synced is no failure`() {
        assertEquals(SyncOutcome.Finished, finishedOutcome(listOf(bad, null, bad, bad)))
    }

    @Test
    fun `unpaired outranks a plain failure`() {
        assertEquals(SyncOutcome.NotPaired, finishedOutcome(listOf(bad, unpaired, bad, bad)))
    }
}
