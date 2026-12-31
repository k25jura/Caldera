package io.github.expressivevulcan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.HebeHttpException
import io.github.expressivevulcan.hebe.HebeMalformedResponseException
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemoteChange
import io.github.expressivevulcan.hebe.RemoteDistribution
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteSubject
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteSubstitution
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteVacation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.hebe.MailAddress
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
import java.time.YearMonth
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
        repository.pairedWith(remote.account, "https://rest.example/powiat")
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
        remote.gradesAnswer = { if (it.id == 41) listOf(grade(1), grade(2)) else listOf(grade(99, periodId = 40)) }
        paired()
        repository.sync()

        remote.gradesAnswer = { if (it.id == 41) listOf(grade(1)) else listOf(grade(99, periodId = 40)) }
        repository.sync()

        assertEquals(listOf(1), gradeIds())
        assertEquals(listOf(99), db.gradeDao().observeForPeriod(40).first().map { it.id })
    }

    @Test
    fun timetableReplacesOnlyTheRequestedWindowFromMondayForFourWeeks() = runBlocking {
        val before = LocalDate.of(2026, 10, 20)
        remote.timetableAnswer = { _, _ -> listOf(lesson(10)) }
        paired()
        db.lessonDao().replaceBetween(before, before, listOf(lesson(1, before)).toLessonEntities())

        repository.sync()

        assertEquals(LocalDate.of(2026, 10, 26) to LocalDate.of(2026, 11, 22), remote.lastTimetableRange)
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
        remote.gradesAnswer = { term ->
            if (term.id == 41) attempts++
            if (term.id == 41 && attempts < 3) throw HebeHttpException(503)
            if (term.id == 41) listOf(grade(1)) else emptyList()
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
    fun readMarksDoNotWaitForNetworkSync() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        remote.gradesAnswer = {
            entered.complete(Unit)
            gate.await()
            emptyList()
        }
        paired()
        val sync = async { repository.sync() }
        entered.await()
        try {
            kotlinx.coroutines.withTimeout(3_000) {
                repository.markDiaryRead(setOf(7), setOf("lesson"))
                assertEquals(setOf(7), repository.readGrades.first())
                assertEquals(setOf("lesson"), repository.readUpdates.first())
            }
        } finally {
            gate.complete(Unit)
        }
        sync.await()
    }

    @Test
    fun onlyAGuardianCanRequestAnUnexcusedLessonOnce() = runBlocking {
        remote.attendanceAnswer = { _, _ -> listOf(presence(123).copy(lessonClassId = 987)) }
        val attempts = mutableListOf<Pair<Int, String>>()
        remote.justifyAnswer = { id, reason -> attempts.add(id to reason) }
        remote.account = remote.account.copy(login = io.github.expressivevulcan.hebe.Login(5, "Uczen"))
        paired()
        repository.sync()
        val row = repository.attendance.first().single()
        assertTrue(runCatching { repository.journal.justify(row, "Reason") }.isFailure)
        assertTrue(attempts.isEmpty())
        remote.account = remote.account.copy(login = io.github.expressivevulcan.hebe.Login(6, "Opiekun"))
        paired()
        repository.sync()
        repository.journal.justify(row, "Reason")
        assertTrue(runCatching { repository.journal.justify(row, "Reason") }.isFailure)
        assertEquals(listOf(987 to "Reason"), attempts)
        assertEquals(row, repository.attendance.first().single())
    }

    @Test
    fun failedMailRefreshAndSendKeepInboxAndDraft() = runBlocking {
        val address = MailAddress("own", "Jan")
        val sender = MailAddress("teacher", "Anna Nowak")
        remote.account = remote.account.copy(mailbox = address)
        remote.inbox = { listOf(io.github.expressivevulcan.hebe.RemoteMail("1", "key", sender = sender, subject = "Test")) }
        paired()
        repository.sync()
        val inbox = repository.journal.entries(Shelf.Inbox)
        assertTrue(inbox.first().single().unread)
        val draft = JournalEntry(Shelf.Drafts, "local", "Test", "Answer", people = listOf(sender))
        repository.journal.saveDraft(draft)
        remote.inbox = { throw SocketTimeoutException() }
        remote.sendAnswer = { throw SocketTimeoutException() }
        repository.sync()
        assertEquals("key", inbox.first().single().id)
        assertTrue(runCatching { repository.journal.send(draft) }.isFailure)
        assertEquals("Answer", repository.journal.entries(Shelf.Drafts).first().single().body)
        assertTrue(repository.journal.entries(Shelf.Sent).first().isEmpty())
    }

    @Test
    fun bulkMailFlagsAndPartialTrashOnlyChangeAcceptedRows() = runBlocking {
        val sender = MailAddress("teacher", "Anna Nowak")
        remote.account = remote.account.copy(mailbox = MailAddress("own", "Jan"))
        remote.inbox = { listOf("1", "2").map { id ->
            io.github.expressivevulcan.hebe.RemoteMail(id, id, sender = sender, subject = "Test $id")
        } }
        paired()
        repository.sync()
        val journal = repository.journal
        val rows = journal.entries(Shelf.Inbox).first()
        val receipts = mutableListOf<String>()
        remote.onRead = { receipts += it }
        journal.markRead(rows, true)
        journal.star(rows.map { it.id }, true)
        assertTrue(journal.flags.first().containsAll(listOf("read:1", "read:2", "star:1", "star:2")))
        journal.markRead(rows, false)
        assertTrue(journal.flags.first().containsAll(listOf("unread:1", "unread:2")))
        journal.markRead(rows, true)
        assertFalse("unread:1" in journal.flags.first())
        assertEquals(listOf("1", "2"), receipts.sorted())
        remote.onTrash = { if (it == "2") throw SocketTimeoutException() }
        journal.trash(Shelf.Inbox, "1")
        assertTrue(runCatching { journal.trash(Shelf.Inbox, "2") }.isFailure)
        assertEquals("2", journal.entries(Shelf.Inbox).first().single().id)
        assertEquals("1", journal.entries(Shelf.Trash).first().single().id)
        assertTrue(runCatching { journal.trash(Shelf.Trash, "1") }.isFailure)
    }

    @Test
    fun markingMoreThanOneSqliteBatchReadKeepsOtherMailFlags() = runBlocking {
        repository.loadSampleData()
        val journal = repository.journal
        val rows = List(1_100) { JournalEntry(Shelf.Inbox, "batch-$it", "Mail", unread = true) }
        val ids = rows.map { it.id }
        journal.star(ids, true)
        journal.markRead(rows, false)
        journal.flag("star:other", true)
        journal.markRead(rows, true)
        journal.star(ids, false)
        val flags = journal.flags.first()
        assertTrue(ids.all { "read:$it" in flags && "unread:$it" !in flags && "star:$it" !in flags })
        assertTrue("star:other" in flags)
    }

    @Test
    fun draftsAndPrivateFlagsSurviveRefreshAndClearOnSignOut() = runBlocking {
        repository.loadSampleData()
        val journal = repository.journal
        val draft = JournalEntry(Shelf.Drafts, "local", "Test", "First\nSecond",
            people = listOf(MailAddress("teacher", "Anna Nowak")))
        journal.saveDraft(draft)
        journal.flag("done:1", true)
        journal.refresh(Shelf.Inbox)
        val saved = journal.entries(Shelf.Drafts).first().single()
        assertEquals(draft.people, saved.people)
        assertEquals(draft.body, saved.body)
        journal.send(saved)
        assertTrue(journal.entries(Shelf.Drafts).first().isEmpty())
        assertEquals("Test", journal.entries(Shelf.Sent).first().single().title)
        repository.signOut()
        assertTrue(journal.entries(Shelf.Sent).first().isEmpty())
        assertTrue(journal.flags.first().isEmpty())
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

        assertEquals("Each term once", listOf(41, 40), remote.gradeTerms)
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

    private val maths = RemoteSubject(5, "Matematyka")
    private val exam = RemoteExam(id = 1, deadline = today, subject = maths)
    private val holiday = RemoteVacation(1, "Święto", today, today)

    private fun newRepository(server: FakeRemote) = VulcanRepository(
        database = db,
        remote = server,
        clock = Clock.fixed(now, warsaw),
        backoff = emptyList(),
        wait = {},
    )

    private fun tableCount(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun answerEverything() {
        remote.gradesAnswer = { listOf(grade(it.id, it.id)) }
        remote.timetableAnswer = { _, _ -> listOf(lesson(1)) }
        remote.timetableChangesAnswer = { emptyList() }
        remote.attendanceAnswer = { _, _ -> listOf(presence(1)) }
        remote.termSummariesAnswer = { listOf(RemoteTermSummary(it.id, it.id, maths, entry1 = "5")) }
        remote.subjectAveragesAnswer = { listOf(RemoteSubjectAverage(it.id, it.id, maths, "4,50")) }
        remote.notesAnswer = { listOf(RemoteNote(id = 1, points = 10)) }
        remote.schoolInfoAnswer = { listOf(RemoteSchoolInfo(id = 5, topic = "Zebranie", content = "W piątek")) }
        remote.teachersAnswer = { listOf(RemoteTeacher(id = 3, displayName = "Nowak Anna [AN]")) }
        remote.examsAnswer = { listOf(exam) }
        remote.vacationsAnswer = { listOf(holiday) }
        remote.luckyNumberAnswer = { RemoteLuckyNumber(it, 8) }
        remote.presenceMonthsAnswer = { listOf(RemotePresenceMonth(it.id, 10, percentage = 96.5)) }
    }

    private val offline: suspend () -> Nothing = { throw IOException("offline") }

    @Test
    fun everyDomainRecordsSuccess() = runBlocking {
        answerEverything()
        paired()

        repository.sync()

        SyncDomain.entries.forEach { assertEquals(it.name, now, status(it).lastSuccessAt) }
    }

    @Test
    fun aSyncFillsEveryNewTable() = runBlocking {
        answerEverything()
        paired()

        repository.sync()

        val first = repository.termSummaries(41).first().single()
        assertEquals("5", first.proposed)
        assertEquals(4.5, first.average!!, 0.0)
        assertEquals("10p", repository.behaviour(41).first().single().content)
        assertEquals(1, repository.exams.first().size)
        assertEquals("Święto", repository.daysOff.first().single().name)
        assertEquals(8, repository.luckyNumber(today).first())
        assertEquals(96.5, repository.presenceMonths(41).first().single().percentage!!, 0.0)
    }

    @Test
    fun eachNewDomainFailsAlone() = runBlocking {
        answerEverything()
        paired()
        val failures: Map<SyncDomain, Pair<String, FakeRemote.() -> Unit>> = mapOf(
            SyncDomain.TermGrades to ("term_summary" to { termSummariesAnswer = { offline() } }),
            SyncDomain.Behaviour to ("behaviour_grade" to { notesAnswer = { offline() } }),
            SyncDomain.AttendanceStats to ("presence_month" to { presenceMonthsAnswer = { offline() } }),
            SyncDomain.SchoolInfo to ("school_info" to { schoolInfoAnswer = { offline() } }),
            SyncDomain.Teachers to ("teacher" to { teachersAnswer = { offline() } }),
            SyncDomain.Exams to ("exam" to { examsAnswer = { offline() } }),
            SyncDomain.LuckyNumber to ("lucky_number" to { luckyNumberAnswer = { offline() } }),
            SyncDomain.DaysOff to ("day_off" to { vacationsAnswer = { offline() } }),
        )

        failures.forEach { (domain, failure) ->
            val (table, fail) = failure
            repository.sync()

            newRepository(FakeRemote().apply(fail)).sync()

            val failed = repository.syncStatus.first().filter { it.failure != null }.map { it.domain }
            assertEquals(listOf(domain), failed)
            assertTrue(table, tableCount(table) > 0)
        }
    }

    @Test
    fun aFailedExamSyncKeepsTheCachedExams() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.examsAnswer = { offline() }
        repository.sync()

        assertEquals(1, repository.exams.first().size)
        assertEquals(SyncFailure.Network, status(SyncDomain.Exams).failure)
    }

    @Test
    fun failedSchoolInfoKeepsRows() = runBlocking {
        answerEverything()
        paired()
        repository.sync()
        assertEquals(listOf(5), db.schoolInfoDao().observeAll().first().map { it.id })

        remote.schoolInfoAnswer = { offline() }
        repository.sync()

        assertEquals(listOf(5), db.schoolInfoDao().observeAll().first().map { it.id })
        assertEquals(SyncFailure.Network, status(SyncDomain.SchoolInfo).failure)
    }

    @Test
    fun failedTeachersKeepRows() = runBlocking {
        answerEverything()
        paired()
        repository.sync()
        assertEquals(listOf(3), repository.teachers.first().map { it.id })

        remote.teachersAnswer = { offline() }
        repository.sync()

        assertEquals(listOf(3), repository.teachers.first().map { it.id })
        assertEquals(SyncFailure.Network, status(SyncDomain.Teachers).failure)
    }

    @Test
    fun anEmptySchoolInfoAnswerReplacesWithNone() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.schoolInfoAnswer = { emptyList() }
        repository.sync()

        assertEquals(0, repository.schoolInfo.first().size)
        assertNull(status(SyncDomain.SchoolInfo).failure)
    }

    @Test
    fun aMalformedBehaviourResponseStaysInBehaviour() = runBlocking {
        answerEverything()
        paired()
        remote.notesAnswer = { throw HebeMalformedResponseException("Field 'Id' is required") }

        repository.sync()

        assertEquals(SyncFailure.BadResponse, status(SyncDomain.Behaviour).failure)
        assertNull(status(SyncDomain.Grades).failure)
        assertNull(status(SyncDomain.TermGrades).failure)
    }

    @Test
    fun anEmptyLuckyNumberClearsYesterdays() = runBlocking {
        answerEverything()
        paired()
        repository.sync()
        assertEquals(8, repository.luckyNumber(today).first())

        remote.luckyNumberAnswer = { null }
        repository.sync()

        assertNull(repository.luckyNumber(today).first())
        assertNull(status(SyncDomain.LuckyNumber).failure)
    }

    @Test
    fun aTermVulcanStopsListingKeepsItsGradesAndStopsBeingCurrent() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.account = remote.account.copy(periods = listOf(Period(id = 42, number = 1, current = true)))
        remote.gradeTerms.clear()
        repository.sync()

        val terms = db.accountDao().periods()
        assertEquals(listOf(40, 41, 42), terms.map { it.id })
        assertEquals(listOf(42), terms.filter { it.isCurrent }.map { it.id })
        assertEquals(1, repository.gradesFor(40).first().size)
        assertEquals(1, repository.gradesFor(41).first().size)
        assertEquals(listOf(42, 40, 41), remote.gradeTerms)
    }

    @Test
    fun aFailureOnAnOlderTermKeepsItsRowsWithoutFailingTheDomain() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.gradesAnswer = { if (it.id == 40) offline() else listOf(grade(it.id, it.id)) }
        repository.sync()

        assertNull(status(SyncDomain.Grades).failure)
        assertEquals(1, repository.gradesFor(40).first().size)
    }

    @Test
    fun examsAndHolidaysUseTheSchoolYear() = runBlocking {
        paired()

        repository.sync()

        val year = LocalDate.of(2026, 9, 1) to LocalDate.of(2027, 8, 31)
        assertEquals(year, remote.lastExamRange)
        assertEquals(year, remote.lastVacationRange)
    }

    @Test
    fun withoutAConstituentIdItsTwoCallsAreSkipped() = runBlocking {
        remote.account = remote.account.copy(constituentUnit = null)
        paired()

        repository.sync()

        assertEquals(0, remote.luckyNumberCalls + remote.vacationsCalls)
        val domains = repository.syncStatus.first().map { it.domain }
        assertFalse(SyncDomain.LuckyNumber in domains)
        assertFalse(SyncDomain.DaysOff in domains)
    }

    @Test
    fun aFirstSyncOfflineKeepsTheAccountAndRecordsWhy() = runBlocking {
        paired()
        remote.accountsAnswer = { offline() }
        remote.gradesAnswer = { offline() }
        remote.timetableAnswer = { _, _ -> offline() }
        remote.attendanceAnswer = { _, _ -> offline() }

        repository.sync()

        assertNotNull(repository.account.first())
        assertEquals(SyncFailure.Network, status(SyncDomain.Grades).failure)
    }

    @Test
    fun signingOutEmptiesEveryTable() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        repository.signOut()

        ALL_TABLES.forEach { assertEquals(it, 0, tableCount(it)) }
    }

    @Test
    fun pairingAgainEmptiesEveryCache() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        paired()

        (ALL_TABLES - listOf("account", "period")).forEach { assertEquals(it, 0, tableCount(it)) }
    }

    @Test
    fun sampleDataFillsEveryTable() = runBlocking {
        repository.loadSampleData()

        ALL_TABLES.forEach { assertTrue(it, tableCount(it) > 0) }
    }

    @Test
    fun ensureMonthFillsThatMonth() = runBlocking {
        paired()
        val day = LocalDate.of(2026, 9, 15)
        remote.timetableAnswer = { _, _ -> listOf(lesson(1, day)) }
        remote.attendanceAnswer = { _, _ -> listOf(presence(1, day)) }

        repository.ensureMonth(YearMonth.of(2026, 9))

        assertEquals(LocalDate.of(2026, 9, 1) to LocalDate.of(2026, 9, 30), remote.lastTimetableRange)
        assertEquals(LocalDate.of(2026, 9, 1) to LocalDate.of(2026, 9, 30), remote.lastAttendanceRange)
        assertEquals(1, repository.lessons(day, day).first().size)
        assertEquals(1, repository.attendance.first().size)
    }

    @Test
    fun ensureMonthKeepsTheCacheOnFailure() = runBlocking {
        val day = LocalDate.of(2026, 9, 15)
        paired()
        remote.timetableAnswer = { _, _ -> listOf(lesson(1, day)) }
        repository.ensureMonth(YearMonth.of(2026, 9))

        remote.timetableAnswer = { _, _ -> offline() }
        repository.ensureMonth(YearMonth.of(2026, 9))

        assertEquals(1, repository.lessons(day, day).first().size)
    }

    @Test
    fun ensureMonthDoesNothingForSampleData() = runBlocking {
        repository.loadSampleData()

        repository.ensureMonth(YearMonth.of(2026, 9))

        assertEquals(0, remote.timetableCalls + remote.attendanceCalls)
    }

    @Test
    fun ensureMonthReportsWhetherItWorked() = runBlocking {
        paired()

        assertTrue(repository.ensureMonth(YearMonth.of(2026, 9)))

        remote.timetableAnswer = { _, _ -> offline() }
        assertFalse(repository.ensureMonth(YearMonth.of(2026, 9)))
    }

    @Test
    fun ensureMonthCountsAsWorkingForSampleData() = runBlocking {
        repository.loadSampleData()

        assertTrue(repository.ensureMonth(YearMonth.of(2026, 9)))
    }

    @Test
    fun aSyncRequestedDuringAMonthLoadStillRuns() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        paired()
        remote.timetableAnswer = { _, _ ->
            entered.complete(Unit)
            gate.await()
            emptyList()
        }

        val month = async { repository.ensureMonth(YearMonth.of(2026, 9)) }
        entered.await()
        remote.timetableAnswer = { _, _ -> emptyList() }
        val sync = async { repository.sync() }
        gate.complete(Unit)
        month.await()
        sync.await()

        assertTrue("The sync was dropped", remote.gradesCalls > 0)
    }

    private companion object {
        val ALL_TABLES = listOf(
            "account", "period", "grade", "lesson", "attendance", "sync_status",
            "term_summary", "behaviour_grade", "exam", "lucky_number", "day_off", "presence_month",
        )
    }

    @Test
    fun aSplitLessonSharingAnIdKeepsBothRows() = runBlocking {
        val substitution = RemoteSubstitution(id = 10, change = RemoteChange(id = 1, type = 1))
        paired()
        remote.timetableAnswer = { _, _ ->
            listOf(
                lesson(1).copy(change = RemoteChange(id = 1, type = 1), substitution = substitution),
                lesson(1).copy(change = RemoteChange(id = 2, type = 2), substitution = substitution),
            )
        }
        remote.timetableChangesAnswer = { listOf(RemoteScheduleChange(id = 2, subject = RemoteSubject(6, "Fizyka"))) }

        repository.sync()

        val rows = repository.lessons(today, today).first()
        assertEquals(listOf("Matematyka", "Fizyka"), rows.sortedBy { it.changeId }.map { it.subjectName })
    }

    @Test
    fun aFailedChangesFetchFailsTheTimetableAndKeepsItsRows() = runBlocking {
        paired()
        remote.timetableAnswer = { _, _ -> listOf(lesson(1)) }
        repository.sync()

        remote.timetableChangesAnswer = { offline() }
        repository.sync()

        assertEquals(SyncFailure.Network, status(SyncDomain.Timetable).failure)
        assertEquals(1, repository.lessons(today, today).first().size)
    }

    @Test
    fun ensureMonthAppliesChangesToo() = runBlocking {
        val day = LocalDate.of(2026, 9, 15)
        paired()
        remote.timetableAnswer = { _, _ -> listOf(lesson(1, day).copy(change = RemoteChange(id = 2, type = 2))) }
        remote.timetableChangesAnswer = { listOf(RemoteScheduleChange(id = 2, subject = RemoteSubject(6, "Fizyka"))) }

        repository.ensureMonth(YearMonth.of(2026, 9))

        assertEquals("Fizyka", repository.lessons(day, day).first().single().subjectName)
    }

    @Test
    fun anEmptyAnswerForAnOlderTermKeepsItsRows() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.gradesAnswer = { if (it.id == 41) listOf(grade(41, 41)) else emptyList() }
        remote.termSummariesAnswer = { emptyList() }
        remote.subjectAveragesAnswer = { emptyList() }
        remote.presenceMonthsAnswer = { emptyList() }
        repository.sync()

        assertEquals(1, repository.gradesFor(40).first().size)
        assertEquals(1, repository.termSummaries(40).first().size)
        assertEquals(listOf(40), repository.allPresenceMonths.first().map { it.periodId })
        assertEquals(setOf(40, 41), repository.allGrades.first().map { it.periodId }.toSet())
        assertEquals(1, repository.presenceMonths(40).first().size)
    }

    @Test
    fun anEmptyAnswerForTheCurrentTermStillDeletes() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.gradesAnswer = { emptyList() }
        repository.sync()

        assertTrue(repository.gradesFor(41).first().isEmpty())
    }

    @Test
    fun aResponseWithNoTermsKeepsTheCurrentOne() = runBlocking {
        answerEverything()
        paired()
        repository.sync()

        remote.account = remote.account.copy(periods = emptyList())
        repository.sync()

        assertEquals(listOf(41), db.accountDao().periods().filter { it.isCurrent }.map { it.id })
        assertFalse(repository.grades.first().isEmpty())
    }

    @Test
    fun aFailureWithNoTermMarkedCurrentIsStillAFailure() = runBlocking {
        paired()
        db.openHelper.writableDatabase.execSQL("UPDATE period SET isCurrent = 0")
        remote.accountsAnswer = { offline() }
        remote.gradesAnswer = { offline() }

        repository.sync()

        assertEquals(SyncFailure.Network, status(SyncDomain.Grades).failure)
    }

    @Test
    fun aDatabaseWithNoTermsRecordsNoSuccessForTermDomains() = runBlocking {
        remote.account = remote.account.copy(periods = emptyList())
        paired()

        repository.sync()

        assertFalse(SyncDomain.Grades in repository.syncStatus.first().map { it.domain })
    }

    private fun FakeRemote.goOffline() {
        accountsAnswer = { offline() }
        gradesAnswer = { offline() }
        timetableAnswer = { _, _ -> offline() }
        timetableChangesAnswer = { offline() }
        attendanceAnswer = { _, _ -> offline() }
        termSummariesAnswer = { offline() }
        subjectAveragesAnswer = { offline() }
        notesAnswer = { offline() }
        presenceMonthsAnswer = { offline() }
        examsAnswer = { offline() }
        vacationsAnswer = { offline() }
        luckyNumberAnswer = { offline() }
    }

    @Test
    fun anUpgradedAccountOfflineRecoversOnceOnline() = runBlocking {
        paired()
        val upgraded = db.accountDao().account()!!.copy(constituentId = null, journalStart = null, journalEnd = null)
        db.accountDao().update(upgraded, db.accountDao().periods())
        remote.goOffline()

        repository.sync()

        assertNotNull(repository.account.first())
        val offlineDomains = listOf(
            SyncDomain.Grades, SyncDomain.TermGrades, SyncDomain.Behaviour, SyncDomain.Timetable,
            SyncDomain.Attendance, SyncDomain.AttendanceStats, SyncDomain.Exams,
        )
        offlineDomains.forEach { assertEquals(it.name, SyncFailure.Network, status(it).failure) }
        assertEquals(0, remote.luckyNumberCalls + remote.vacationsCalls)

        remote.accountsAnswer = { listOf(remote.account) }
        answerEverything()
        repository.sync()

        SyncDomain.entries.forEach { assertNull(it.name, status(it).failure) }
        assertEquals(99, repository.account.first()?.constituentId)
    }

    @Test
    fun anOfflineSyncBacksOffOnlyOnce() = runBlocking {
        paired()
        remote.goOffline()

        repository.sync()

        assertEquals(listOf(10L, 20L), waited)
    }

    @Test
    fun aServerThatIsDownIsNotCalledForEveryDomain() = runBlocking {
        paired()
        remote.goOffline()

        repository.sync()

        // The account had its three tries and grades one more; nothing after that waits for a timeout.
        assertEquals(3, remote.accountsCalls)
        assertEquals(1, remote.gradesCalls)
        assertEquals(0, remote.timetableCalls)
        assertEquals(0, remote.vacationsCalls)
        SyncDomain.entries.forEach { assertEquals("$it", SyncFailure.Network, status(it).failure) }
    }

    @Test
    fun aServerBackAfterOneFailureIsSyncedInFull() = runBlocking {
        answerEverything()
        paired()
        remote.accountsAnswer = { throw IOException("blip") }

        repository.sync()

        SyncDomain.entries.forEach { assertEquals("$it", null, status(it).failure) }
    }

    private fun groupedLesson(id: Int, date: LocalDate) =
        lesson(id, date).copy(distribution = RemoteDistribution("JA 2"))

    private val otherGroupsChange =
        RemoteScheduleChange(id = 2, subject = RemoteSubject(6, "Fizyka"), distribution = RemoteDistribution("JA 1"))

    @Test
    fun aChangeForAnotherGroupIsHiddenAfterSyncing() = runBlocking {
        paired()
        remote.timetableAnswer = { _, _ ->
            listOf(groupedLesson(1, today), lesson(2).copy(change = RemoteChange(id = 2, type = 2)))
        }
        remote.timetableChangesAnswer = { listOf(otherGroupsChange) }

        repository.sync()

        val second = repository.lessons(today, today).first().single { it.id == 2 }
        assertEquals(LessonStatus.Planned, second.status)
        assertEquals("Matematyka", second.subjectName)
    }

    @Test
    fun aMonthWithNoGroupsStillKnowsYourGroupFromEarlierSyncs() = runBlocking {
        val day = LocalDate.of(2026, 9, 15)
        paired()
        remote.timetableAnswer = { _, _ -> listOf(groupedLesson(1, today)) }
        repository.sync()

        remote.timetableAnswer = { _, _ -> listOf(lesson(2, day).copy(change = RemoteChange(id = 2, type = 2))) }
        remote.timetableChangesAnswer = { listOf(otherGroupsChange) }
        repository.ensureMonth(YearMonth.of(2026, 9))

        assertEquals(LessonStatus.Planned, repository.lessons(day, day).first().single().status)
    }

    @Test
    fun readMarksSurviveAGradeSync() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        paired()
        repository.sync()

        repository.markGradesRead(listOf(1))
        remote.gradesAnswer = { listOf(grade(2)) }
        repository.sync()
        assertEquals(listOf(2), gradeIds())

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        repository.sync()

        assertEquals(setOf(1), repository.readGrades.first())
    }

    @Test
    fun signOutClearsReadMarks() = runBlocking {
        paired()
        repository.markGradesRead(listOf(1, 2))

        repository.signOut()

        assertEquals(emptySet<Int>(), repository.readGrades.first())
    }

    @Test
    fun signOutCanKeepTheKey() = runBlocking {
        paired()

        repository.signOut(forgetKey = false)

        assertNull(repository.account.first())
        assertEquals(0, remote.forgetCalls)
    }

    @Test
    fun closedRepositoryIgnoresSync() = runBlocking {
        paired()
        repository.close()
        val gradesBefore = remote.gradesCalls
        val timetableBefore = remote.timetableCalls

        repository.sync()
        val loaded = repository.ensureMonth(YearMonth.from(today))

        assertTrue(loaded)
        assertEquals(gradesBefore, remote.gradesCalls)
        assertEquals(timetableBefore, remote.timetableCalls)
        assertFalse(repository.isSyncing.value)
    }

    @Test
    fun closeWaitsForARunningSync() = runBlocking {
        paired()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        remote.gradesAnswer = {
            started.complete(Unit)
            release.await()
            emptyList()
        }
        val syncing = async { repository.sync() }
        started.await()

        val closing = async { repository.close() }
        kotlinx.coroutines.yield()
        assertFalse(closing.isCompleted)

        release.complete(Unit)
        closing.await()
        syncing.await()
    }

    @Test
    fun pairedWithWritesAccountAndPeriods() = runBlocking {
        repository.pairedWith(remote.account, "https://rest.example/powiat")

        val account = repository.account.first()!!
        assertEquals(777, account.pupilId)
        assertEquals("https://rest.example/powiat", account.tenantUrl)
        assertFalse(account.isSample)
        assertEquals(41, repository.currentPeriod.first()?.id)
        assertEquals(listOf(40, 41), repository.periods.first().map { it.id }.sorted())
        assertEquals(0, remote.registerCalls)
    }

    @Test
    fun callsQueuedBehindCloseDoNothing() = runBlocking {
        paired()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        remote.gradesAnswer = {
            started.complete(Unit)
            release.await()
            emptyList()
        }
        val running = async { repository.sync() }
        started.await()
        val closing = async { repository.close() }
        kotlinx.coroutines.yield()
        // A month far from today, so only a month load could ask the server for it.
        val month = async { repository.ensureMonth(YearMonth.of(2020, 1)) }
        val signingOut = async { repository.signOut() }
        kotlinx.coroutines.yield()

        release.complete(Unit)
        running.await()
        closing.await()
        month.await()
        signingOut.await()

        // The running sync still finishes its own timetable call; the queued month load must add none.
        assertTrue(remote.lastTimetableRange?.first?.year != 2020)
        assertEquals(0, remote.forgetCalls)
        assertNotNull(repository.account.first())
    }

    @Test
    fun signOutAfterCloseKeepsTheKeyAndTheRows() = runBlocking {
        paired()
        repository.close()

        repository.signOut()

        assertEquals(0, remote.forgetCalls)
        assertNotNull(repository.account.first())
    }

    @Test
    fun markGradesReadAfterCloseWritesNothing() = runBlocking {
        repository.close()

        repository.markGradesRead(listOf(1, 2))

        assertEquals(emptySet<Int>(), repository.readGrades.first())
    }

    @Test
    fun pairedWithAfterCloseThrows() = runBlocking {
        repository.close()

        try {
            repository.pairedWith(remote.account, "https://rest.example/powiat")
            org.junit.Assert.fail("pairedWith on a closed repository must throw")
        } catch (_: IllegalStateException) {
        }

        assertNull(repository.account.first())
    }

    @Test
    fun aSecondCallerIsToldItWasDropped() = runBlocking {
        repository.pairedWith(remote.account, "https://rest.example/powiat")
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        remote.accountsAnswer = {
            entered.complete(Unit)
            gate.await()
            listOf(remote.account)
        }
        val running = async(Dispatchers.IO) { repository.syncWithOutcome() }
        entered.await()

        assertEquals(SyncOutcome.Dropped, repository.syncWithOutcome())

        gate.complete(Unit)
        assertEquals(SyncOutcome.Finished, running.await())
    }

    @Test
    fun aClosedRepositoryIsSkipped() = runBlocking {
        repository.close()

        assertEquals(SyncOutcome.Skipped, repository.syncWithOutcome())
    }

    @Test
    fun sampleDataIsSkipped() = runBlocking {
        repository.loadSampleData()

        assertEquals(SyncOutcome.Skipped, repository.syncWithOutcome())
    }

    @Test
    fun anUnpairedDeviceIsReported() = runBlocking {
        repository.pairedWith(remote.account, "https://rest.example/powiat")
        remote.accountsAnswer = { throw HebeApiException(HebeApiException.Reason.CertificateNotFound.codes.first(), "gone") }

        assertEquals(SyncOutcome.NotPaired, repository.syncWithOutcome())
    }
}
