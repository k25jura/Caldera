package io.github.expressivevulcan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.HebeHttpException
import io.github.expressivevulcan.hebe.HebeMalformedResponseException
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteSubject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class VulcanRepositoryTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val now = Instant.parse("2026-10-29T06:30:00Z") // a Thursday morning in Poland
    private val today = LocalDate.of(2026, 10, 29)

    private lateinit var db: VulcanDatabase
    private lateinit var remote: FakeRemote
    private lateinit var repository: VulcanRepository
    private var waited = emptyList<Long>()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), VulcanDatabase::class.java)
            .build()
        remote = FakeRemote()
        waited = emptyList()
        repository = VulcanRepository(
            database = db,
            remote = remote,
            clock = Clock.fixed(now, warsaw),
            backoff = listOf(10L, 20L),
            wait = { waited = waited + it },
        )
    }

    @After
    fun tearDown() = db.close()

    private fun grade(id: Int, periodId: Int = 41) = RemoteGrade(
        id = id,
        content = "5",
        createdAt = today,
        column = RemoteGradeColumn(id = 3, periodId = periodId, name = "K1", weight = 1.0, subject = RemoteSubject(5, "Matematyka")),
    )

    private fun lesson(id: Int, date: LocalDate = today) =
        RemoteLesson(id = id, date = date, subject = RemoteSubject(5, "Matematyka"))

    private fun presence(id: Int, date: LocalDate = today) =
        RemoteAttendance(id = id, date = date, presenceType = RemotePresenceType(absence = true))

    private suspend fun paired() {
        repository.pair("3S1ABCD", "123456", "powiat")
    }

    private suspend fun status(domain: SyncDomain) =
        repository.syncStatus.first().single { it.domain == domain }

    private suspend fun gradeIds() = repository.grades.first().map { it.id }

    @Test
    fun pairingStoresTheFirstAccountAndItsCurrentPeriod() = runBlocking {
        assertNull(repository.account.first())

        paired()

        val account = repository.account.first()!!
        assertEquals(777, account.pupilId)
        assertEquals("Jan Kowalski", account.pupilName)
        assertEquals("SP 1", account.schoolName)
        assertEquals("https://rest.example/powiat", account.tenantUrl)
        assertFalse(account.isSample)
        assertEquals(41, repository.currentPeriod.first()?.id)
    }

    @Test
    fun syncWritesEachDomainIntoRoomAndTheFlowsEmitIt() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        remote.timetableAnswer = { _, _ -> listOf(lesson(10)) }
        remote.attendanceAnswer = { _, _ -> listOf(presence(20)) }
        paired()

        repository.sync()

        assertEquals(setOf(1, 2), gradeIds().toSet())
        assertEquals(listOf(10), repository.lessons(today, today).first().map { it.id })
        assertEquals(AttendanceStatus.Absent, repository.attendance.first().single().status)
        assertEquals(now, status(SyncDomain.Grades).lastSuccessAt)
        assertNull(status(SyncDomain.Grades).failure)
    }

    @Test
    fun aFailedSyncKeepsCachedRowsAndRecordsWhy() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        paired()
        repository.sync()

        remote.gradesAnswer = { throw SocketTimeoutException("morning surge") }
        repository.sync()

        assertEquals(listOf(1), gradeIds())
        val grades = status(SyncDomain.Grades)
        assertEquals(SyncFailure.Network, grades.failure)
        assertEquals("The last good sync stays on record", now, grades.lastSuccessAt)
    }

    @Test
    fun aMalformedResponseIsRecordedWithItsDetailAndDoesNotWipeTheCache() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        paired()
        repository.sync()

        remote.gradesAnswer = { throw HebeMalformedResponseException("Field 'Id' is required") }
        repository.sync()

        assertEquals(listOf(1), gradeIds())
        assertEquals(SyncFailure.BadResponse, status(SyncDomain.Grades).failure)
        assertEquals("Field 'Id' is required", status(SyncDomain.Grades).failureDetail)
        assertEquals("Malformed data is not worth retrying", emptyList<Long>(), waited)
    }

    @Test
    fun oneFailingDomainDoesNotBlockTheOthers() = runBlocking {
        remote.gradesAnswer = { throw HebeHttpException(503) }
        remote.timetableAnswer = { _, _ -> listOf(lesson(10)) }
        remote.attendanceAnswer = { _, _ -> listOf(presence(20)) }
        paired()

        repository.sync()

        assertEquals(SyncFailure.ServerBusy, status(SyncDomain.Grades).failure)
        assertNull(status(SyncDomain.Timetable).failure)
        assertEquals(1, repository.lessons(today, today).first().size)
        assertEquals(1, repository.attendance.first().size)
    }

    @Test
    fun aServerSideDeletionDisappearsButOtherPeriodsAreLeftAlone() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        paired()
        db.gradeDao().replaceForPeriod(40, listOf(grade(99, periodId = 40)).toGradeEntities())
        repository.sync()

        remote.gradesAnswer = { listOf(grade(1)) }
        repository.sync()

        assertEquals(listOf(1), gradeIds())
        assertEquals(listOf(99), db.gradeDao().observeForPeriod(40).first().map { it.id })
    }

    @Test
    fun timetableReplacesOnlyTheRequestedWindowFromMondayForTwoWeeks() = runBlocking {
        val before = LocalDate.of(2026, 10, 20)
        remote.timetableAnswer = { _, _ -> listOf(lesson(10)) }
        paired()
        db.lessonDao().replaceBetween(before, before, listOf(lesson(1, before)).toLessonEntities())

        repository.sync()

        assertEquals(LocalDate.of(2026, 10, 26) to LocalDate.of(2026, 11, 8), remote.lastTimetableRange)
        assertEquals(listOf(1), repository.lessons(before, before).first().map { it.id })
        assertEquals(listOf(10), repository.lessons(today, today).first().map { it.id })
    }

    @Test
    fun attendanceCoversThePeriodSoFar() = runBlocking {
        paired()

        repository.sync()

        assertEquals(LocalDate.of(2026, 9, 1) to today, remote.lastAttendanceRange)
    }

    @Test
    fun transientFailuresBackOffAndThenSucceed() = runBlocking {
        var attempts = 0
        remote.gradesAnswer = {
            attempts++
            if (attempts < 3) throw HebeHttpException(503)
            listOf(grade(1))
        }
        paired()

        repository.sync()

        assertEquals(3, attempts)
        assertEquals(listOf(10L, 20L), waited)
        assertEquals(listOf(1), gradeIds())
        assertNull(status(SyncDomain.Grades).failure)
    }

    @Test
    fun retriesStopAtTheCapAndReportTheFailure() = runBlocking {
        var attempts = 0
        remote.gradesAnswer = {
            attempts++
            throw IOException("offline")
        }
        paired()

        repository.sync()

        assertEquals(3, attempts)
        assertEquals(SyncFailure.Network, status(SyncDomain.Grades).failure)
    }

    @Test
    fun anUnregisteredDeviceIsNotRetriedAndStopsTheSync() = runBlocking {
        paired()
        remote.accountsAnswer = { throw HebeApiException(108, "Nie odnaleziono certyfikatu") }
        val gradesBefore = remote.gradesCalls

        repository.sync()

        assertEquals(emptyList<Long>(), waited)
        assertEquals(gradesBefore, remote.gradesCalls)
        SyncDomain.entries.forEach { assertEquals(it.name, SyncFailure.DeviceNotPaired, status(it).failure) }
    }

    @Test
    fun aFailedAccountRefreshFallsBackToTheCachedPeriod() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        paired()
        remote.accountsAnswer = { throw IOException("blip") }

        repository.sync()

        assertEquals(listOf(1), gradeIds())
        assertEquals(41, remote.lastAccountForGrades?.currentPeriod?.id)
    }

    @Test
    fun aRefreshedCurrentPeriodMovesTheGradesFlowToTheNewTerm() = runBlocking {
        remote.gradesAnswer = { period -> listOf(grade(period.id * 10, periodId = period.id)) }
        paired()
        repository.sync()
        assertEquals(listOf(410), gradeIds())

        remote.account = remote.account.copy(
            periods = remote.account.periods.map { it.copy(current = it.id == 40) },
        )
        repository.sync()

        assertEquals(listOf(400), gradeIds())
    }

    @Test
    fun overlappingSyncsRunOnce() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        remote.gradesAnswer = {
            entered.complete(Unit)
            gate.await()
            emptyList()
        }
        paired()

        val first = async { repository.sync() }
        entered.await()
        assertTrue(repository.isSyncing.value)
        repository.sync()
        gate.complete(Unit)
        first.await()

        assertEquals(1, remote.gradesCalls)
        assertFalse(repository.isSyncing.value)
    }

    @Test
    fun signingOutWipesEveryTableAndForgetsTheDeviceKey() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        remote.timetableAnswer = { _, _ -> listOf(lesson(10)) }
        remote.attendanceAnswer = { _, _ -> listOf(presence(20)) }
        paired()
        repository.sync()

        repository.signOut()

        assertNull(repository.account.first())
        assertTrue(gradeIds().isEmpty())
        assertTrue(repository.lessons(today, today).first().isEmpty())
        assertTrue(repository.attendance.first().isEmpty())
        assertTrue(repository.syncStatus.first().isEmpty())
        assertEquals(1, remote.forgetCalls)
    }

    @Test
    fun signingOutDuringASyncLeavesNoRows() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        remote.gradesAnswer = {
            entered.complete(Unit)
            gate.await()
            listOf(grade(1))
        }
        paired()

        val syncing = async { repository.sync() }
        entered.await()
        val signingOut = async { repository.signOut() }
        gate.complete(Unit)
        syncing.await()
        signingOut.await()

        assertTrue(gradeIds().isEmpty())
        assertTrue(repository.syncStatus.first().isEmpty())
        assertNull(repository.account.first())
    }

    @Test
    fun pairingAgainReplacesThePreviousAccountsData() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        paired()
        repository.sync()

        paired()

        assertTrue("Grades must not leak across pairings", gradeIds().isEmpty())
        assertEquals(1, db.accountDao().observeAccount().firstOrNull()?.let { 1 })
    }

    @Test
    fun aFailedPairingStoresNothing() = runBlocking {
        remote.accountsAnswer = { emptyList() }

        val error = runCatching { paired() }.exceptionOrNull()

        assertTrue(error is NoAccountsException)
        assertNull(repository.account.first())
    }

    @Test
    fun sampleDataFillsEveryDomainWithoutTouchingTheNetwork() = runBlocking {
        repository.loadSampleData()
        repository.sync()

        val account = repository.account.first()
        assertNotNull(account)
        assertTrue(account!!.isSample)
        assertFalse(repository.grades.first().isEmpty())
        assertFalse(repository.lessons(today, today).first().isEmpty())
        assertFalse(repository.attendance.first().isEmpty())
        assertEquals(0, remote.accountsCalls + remote.gradesCalls + remote.timetableCalls + remote.attendanceCalls)
    }

    @Test
    fun leavingSampleDataDoesNotTouchTheDeviceKey() = runBlocking {
        repository.loadSampleData()

        repository.signOut()

        assertNull(repository.account.first())
        assertEquals(0, remote.forgetCalls)
    }
}
