package io.github.expressivevulcan.notifications

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.VulcanRemote
import io.github.expressivevulcan.data.VulcanRepository
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Bulletin
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.hebe.MailFolder
import io.github.expressivevulcan.hebe.RemoteBulletin
import io.github.expressivevulcan.hebe.RemoteMail
import io.github.expressivevulcan.hebe.ConstituentUnit
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.Journal
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.Registration
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteSubject
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteVacation
import io.github.expressivevulcan.hebe.SchoolUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Real repositories over in-memory databases, in the `qa` package, with no network. */
@RunWith(AndroidJUnit4::class)
class CheckWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 10, 29)
    private val clock = Clock.fixed(Instant.parse("2026-10-29T06:30:00Z"), ZoneId.of("Europe/Warsaw"))
    private val databases = mutableListOf<VulcanDatabase>()
    private val posted = mutableListOf<Pair<String, Changes>>()

    private var settings = NotificationSettings(enabled = true)
    private var time = LocalTime.NOON

    /** One pupil. Sets [failure] to fail every call, as a server or the network would. */
    private class Pupils(val pupilId: Int) : VulcanRemote {
        var failure: Exception? = null
        var grades = emptyList<RemoteGrade>()
        var accountCalls = 0

        private fun answer() = failure?.let { throw it }

        private val account = Account(
            unit = SchoolUnit(id = 12, symbol = "000123", restUrl = "https://rest.example/powiat/000123/api", displayName = "SP 1"),
            pupil = Pupil(id = pupilId, firstName = "Jan", surname = "Kowalski"),
            classDisplay = "3A",
            periods = listOf(Period(id = 41, number = 1, current = true, start = LocalDate.of(2026, 9, 1), end = LocalDate.of(2027, 1, 31))),
            constituentUnit = ConstituentUnit(99),
            journal = Journal(LocalDate.of(2026, 9, 1), LocalDate.of(2027, 8, 31), pupilNumber = 12),
        )

        override suspend fun register(token: String, pin: String, symbol: String) = Registration("https://rest.example/powiat")
        override suspend fun accounts(tenantUrl: String): List<Account> {
            accountCalls++
            answer()
            return listOf(account)
        }
        override suspend fun grades(account: Account, period: Period): List<RemoteGrade> = grades.also { answer() }
        override suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson> = emptyList<RemoteLesson>().also { answer() }
        override suspend fun timetableChanges(account: Account, from: LocalDate, to: LocalDate): List<RemoteScheduleChange> = emptyList<RemoteScheduleChange>().also { answer() }
        override suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance> = emptyList<RemoteAttendance>().also { answer() }
        override suspend fun termSummaries(account: Account, period: Period): List<RemoteTermSummary> = emptyList<RemoteTermSummary>().also { answer() }
        override suspend fun subjectAverages(account: Account, period: Period): List<RemoteSubjectAverage> = emptyList<RemoteSubjectAverage>().also { answer() }
        override suspend fun notes(account: Account): List<RemoteNote> = emptyList<RemoteNote>().also { answer() }
        override suspend fun schoolInfo(account: Account): List<RemoteSchoolInfo> = emptyList<RemoteSchoolInfo>().also { answer() }
        override suspend fun exams(account: Account, from: LocalDate, to: LocalDate): List<RemoteExam> = emptyList<RemoteExam>().also { answer() }
        override suspend fun vacations(account: Account, from: LocalDate, to: LocalDate): List<RemoteVacation> = emptyList<RemoteVacation>().also { answer() }
        override suspend fun luckyNumber(account: Account, day: LocalDate): RemoteLuckyNumber? = null.also { answer() }
        override suspend fun presenceMonths(account: Account, period: Period): List<RemotePresenceMonth> = emptyList<RemotePresenceMonth>().also { answer() }
        override suspend fun teachers(account: Account, period: Period): List<RemoteTeacher> = emptyList<RemoteTeacher>().also { answer() }
        override suspend fun messages(account: Account, folder: MailFolder): List<RemoteMail> = emptyList()
        override suspend fun contacts(account: Account): List<MailAddress> = emptyList()
        override suspend fun bulletins(account: Account, kind: Bulletin, from: LocalDate, to: LocalDate): List<RemoteBulletin> = emptyList()
        override suspend fun send(account: Account, to: List<MailAddress>, subject: String, body: String, thread: String?) = Unit
        override suspend fun read(account: Account, key: String) = Unit
        override suspend fun trash(account: Account, key: String) = Unit
        override suspend fun justify(account: Account, lesson: Int, reason: String) = Unit
        override suspend fun forgetDevice() = Unit
    }

    private inner class Pupil(id: String, pupilId: Int) {
        val remote = Pupils(pupilId)
        val repository = VulcanRepository(database(), remote, clock, backoff = emptyList(), wait = {})
        val row = stored(id, pupilId)
        val target = CheckTarget(row, repository::syncWithOutcome, repository::collectChanges)
    }

    private fun database() = Room.inMemoryDatabaseBuilder(context, VulcanDatabase::class.java).build().also { databases += it }

    private fun stored(id: String, pupilId: Int) = StoredAccount(
        id = id,
        pupilId = pupilId,
        unitId = 12,
        tenantUrl = "https://rest.example/powiat",
        loginId = null,
        pupilName = "Jan Kowalski",
        classDisplay = "3A",
        databaseName = "$id.db",
        keyAlias = "key",
        isParent = null,
        picturePath = null,
        position = pupilId,
    )

    private fun grade(id: Int) = RemoteGrade(
        id = id,
        content = "5",
        createdAt = today,
        column = RemoteGradeColumn(id = 3, periodId = 41, name = "K1", weight = 1.0, subject = RemoteSubject(5, "Matematyka")),
    )

    /** A paired pupil past the first run, so the next new grade is news. */
    private fun pupil(id: String, pupilId: Int) = Pupil(id, pupilId).also {
        runBlocking {
            val tenant = "https://rest.example/powiat"
            it.repository.pairedWith(it.remote.accounts(tenant).single(), tenant)
            it.repository.syncWithOutcome()
            it.repository.collectChanges(ChangeKind.entries.toSet())
        }
        it.remote.grades = listOf(grade(1))
    }

    private fun work(vararg pupils: Pupil): ListenableWorker.Result {
        val run = CheckRun(
            time = { time },
            settings = { settings },
            targets = { pupils.map { it.target } },
            post = { account, changes, _ -> posted += account.id to changes },
        )
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                CheckWorker(appContext, workerParameters, run)
        }
        val worker = TestListenableWorkerBuilder.from(context, CheckWorker::class.java).setWorkerFactory(factory).build()
        return worker.startWork().get()
    }

    @Before
    fun setUp() {
        check(context.packageName != "io.github.expressivevulcan") { "Refusing to run against the real package" }
    }

    @After
    fun tearDown() = databases.forEach { it.close() }

    @Test
    fun oneFailureDoesNotStopTheNext() {
        val failing = pupil("a", 1).apply { remote.failure = IOException("down") }
        val working = pupil("b", 2)

        assertEquals(ListenableWorker.Result.success(), work(failing, working))
        assertEquals(listOf("b" to (ChangeKind.Grades to listOf("Matematyka"))), posted.map { (id, changes) -> id to (changes.kind to changes.titles) })
    }

    @Test
    fun failedSyncSendsNothing() {
        val failing = pupil("a", 1).apply { remote.failure = IOException("down") }
        val working = pupil("b", 2).apply { remote.grades = emptyList() }

        work(failing, working)

        assertTrue(posted.isEmpty())
    }

    @Test
    fun allFailedRetries() {
        val first = pupil("a", 1).apply { remote.failure = IOException("down") }
        val second = pupil("b", 2).apply { remote.failure = HebeApiException(-1, "busy") }

        assertEquals(ListenableWorker.Result.retry(), work(first, second))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun unpairedAccountStaysQuiet() {
        val unpaired = pupil("a", 1).apply { remote.failure = certificateNotFound() }
        val working = pupil("b", 2)

        assertEquals(ListenableWorker.Result.success(), work(unpaired, working))
        assertEquals(listOf("b"), posted.map { it.first })
    }

    @Test
    fun unpairedAccountAloneDoesNotRetry() {
        val unpaired = pupil("a", 1).apply { remote.failure = certificateNotFound() }

        assertEquals(ListenableWorker.Result.success(), work(unpaired))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun quietHoursSkipSync() {
        val pupil = pupil("a", 1)
        val before = pupil.remote.accountCalls
        time = LocalTime.of(22, 0)

        assertEquals(ListenableWorker.Result.success(), work(pupil))
        assertEquals(before, pupil.remote.accountCalls)
    }

    @Test
    fun sampleIsSkipped() {
        val sample = Pupil("a", 1)
        runBlocking { sample.repository.loadSampleData() }

        assertEquals(ListenableWorker.Result.success(), work(sample))
        assertEquals(0, sample.remote.accountCalls)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun masterOffDoesNotSyncOrPost() {
        val pupil = pupil("a", 1)
        val before = pupil.remote.accountCalls
        settings = NotificationSettings()

        assertEquals(ListenableWorker.Result.success(), work(pupil))
        assertEquals(before, pupil.remote.accountCalls)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun accountSignedOutMidRunIsPassedOver() {
        val leaving = pupil("a", 1)
        val working = pupil("b", 2)
        runBlocking { leaving.repository.close() }

        assertEquals(ListenableWorker.Result.success(), work(leaving, working))
        assertEquals(listOf("b"), posted.map { it.first })
    }

    private fun certificateNotFound() = HebeApiException(HebeApiException.Reason.CertificateNotFound.codes.first(), "gone")
}
