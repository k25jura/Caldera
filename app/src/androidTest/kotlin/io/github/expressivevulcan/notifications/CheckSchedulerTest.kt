package io.github.expressivevulcan.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.expressivevulcan.data.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CheckSchedulerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val on = NotificationSettings(enabled = true, intervalMinutes = 30)

    private lateinit var manager: WorkManager
    private lateinit var scheduler: CheckScheduler

    private fun enqueued(name: String) =
        manager.getWorkInfosForUniqueWork(name).get().filter { it.state != WorkInfo.State.CANCELLED }

    @Before
    fun setUp() {
        check(context.packageName != "io.github.expressivevulcan") { "Refusing to run against the real package" }
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        manager = WorkManager.getInstance(context)
        scheduler = CheckScheduler(manager)
    }

    @Test
    fun onWithAnAccountSchedulesOnePeriodicJobNeedingNetwork() {
        scheduler.apply(on, hasAccounts = true)
        scheduler.apply(on.copy(intervalMinutes = 15), hasAccounts = true)

        val work = enqueued("checks").single()
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(TimeUnit.MINUTES.toMillis(15), work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun repeatingTheSameSettingsLeavesTheNextRunAlone() {
        scheduler.apply(on, hasAccounts = true)
        val next = enqueued("checks").single().nextScheduleTimeMillis

        scheduler.apply(on, hasAccounts = true)

        assertEquals(next, enqueued("checks").single().nextScheduleTimeMillis)
    }

    @Test
    fun masterOffCancels() {
        scheduler.apply(on, hasAccounts = true)
        scheduler.apply(on.copy(enabled = false), hasAccounts = true)

        assertTrue(enqueued("checks").isEmpty())
    }

    @Test
    fun theLastAccountLeavingCancels() {
        scheduler.apply(on, hasAccounts = true)
        scheduler.apply(on, hasAccounts = false)

        assertTrue(enqueued("checks").isEmpty())
    }

    @Test
    fun aBurstOfRequestsIsOneRun() {
        scheduler.runNow()
        val first = enqueued("check-now").single().id
        scheduler.runNow()

        assertEquals(first, enqueued("check-now").single().id)
        assertTrue(ONE_TIME_TAG in enqueued("check-now").single().tags)
    }
}
