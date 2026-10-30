package io.github.expressivevulcan.ui.home

import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class OpenSyncTest {

    private val synced = SyncStatusEntity(SyncDomain.Grades, Instant.EPOCH, failure = null, failureDetail = null)
    private val failed = SyncStatusEntity(SyncDomain.Grades, null, SyncFailure.Network, null)

    @Test
    fun `a new pairing syncs even with sync when opened off`() {
        assertEquals(OpenSync.Now, openSync(syncOnOpen = false, statuses = emptyList()))
    }

    @Test
    fun `an account that has only ever failed keeps trying`() {
        assertEquals(OpenSync.Now, openSync(syncOnOpen = false, statuses = listOf(failed)))
    }

    @Test
    fun `sync when opened waits for its gap once data exists`() {
        assertEquals(OpenSync.IfDue, openSync(syncOnOpen = true, statuses = listOf(synced)))
    }

    @Test
    fun `turning the setting off stops it once data exists`() {
        assertEquals(OpenSync.None, openSync(syncOnOpen = false, statuses = listOf(synced)))
    }
}
