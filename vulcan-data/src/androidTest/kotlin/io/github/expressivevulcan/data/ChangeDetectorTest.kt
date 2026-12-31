package io.github.expressivevulcan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.Bulletin
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteBulletin
import io.github.expressivevulcan.hebe.RemoteChange
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemoteMail
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteSubject
import java.net.SocketTimeoutException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChangeDetectorTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val now = Instant.parse("2026-10-29T06:30:00Z") // a Thursday morning in Poland
    private val today = LocalDate.of(2026, 10, 29)
    private val maths = RemoteSubject(5, "Matematyka")
    private val history = RemoteSubject(6, "Historia")
    private val all = ChangeKind.entries.toSet()

    private lateinit var db: VulcanDatabase
    private lateinit var remote: FakeRemote
    private lateinit var repository: VulcanRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), VulcanDatabase::class.java)
            .build()
        remote = FakeRemote()
        repository = VulcanRepository(
            database = db,
            remote = remote,
            clock = Clock.fixed(now, warsaw),
            backoff = emptyList(),
            wait = {},
        )
        runBlocking { repository.pairedWith(remote.account, "https://rest.example/powiat") }
    }

    @After
    fun tearDown() = db.close()

    private fun grade(id: Int, subject: RemoteSubject = maths, periodId: Int = 41) = RemoteGrade(
        id = id,
        content = "5",
        createdAt = today,
        column = RemoteGradeColumn(id = 3, periodId = periodId, name = "K1", weight = 1.0, subject = subject),
    )

    private fun exam(id: Int, subject: RemoteSubject = maths) = RemoteExam(id = id, deadline = today.plusDays(7), subject = subject)

    private fun presence(id: Int, type: RemotePresenceType?, date: LocalDate = today, subject: RemoteSubject? = maths) =
        RemoteAttendance(id = id, date = date, subject = subject, presenceType = type)

    private fun absence(id: Int, date: LocalDate = today) = presence(id, RemotePresenceType(absence = true), date)

    private fun planned(id: Int, date: LocalDate = today) = RemoteLesson(id = id, date = date, subject = maths)

    private fun changed(id: Int, date: LocalDate = today, changeId: Int = 90) =
        planned(id, date).copy(change = RemoteChange(type = SUBSTITUTED, id = changeId))

    private suspend fun syncAndCollect(enabled: Set<ChangeKind> = all): List<Changes> {
        repository.sync()
        return repository.collectChanges(enabled)
    }

    private suspend fun stored(kind: ChangeKind) = db.notifiedDao().keys(kind.name).filter { it.isNotEmpty() }.toSet()

    @Test
    fun firstRunReportsNothing() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        remote.examsAnswer = { listOf(exam(2)) }
        remote.attendanceAnswer = { _, _ -> listOf(absence(3)) }
        remote.timetableAnswer = { _, _ -> listOf(changed(4)) }

        assertEquals(emptyList<Changes>(), syncAndCollect())

        assertEquals(setOf("1"), stored(ChangeKind.Grades))
        assertEquals(setOf("2"), stored(ChangeKind.Tests))
        assertEquals(1, stored(ChangeKind.Absences).size)
        assertEquals(1, stored(ChangeKind.Timetable).size)
    }

    @Test
    fun aFirstRunWithNoRowsStillCounts() = runBlocking {
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.examsAnswer = { listOf(exam(1)) }

        assertEquals(listOf(ChangeKind.Tests to listOf("Matematyka")), syncAndCollect().summary())
    }

    private fun mail(id: String, read: String? = null) =
        RemoteMail(id, id, sender = MailAddress("t", "Nowak Anna [AN] - P - (SP1)"), subject = "Subject $id", read = read)

    @Test
    fun newMailIsReportedUnlessItWasAlreadyRead() = runBlocking {
        remote.account = remote.account.copy(mailbox = MailAddress("own", "Jan"))
        remote.inbox = { listOf(mail("old")) }
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.inbox = { listOf(mail("old"), mail("new"), mail("seen", read = "2026-10-28")) }
        val item = syncAndCollect().single { it.kind == ChangeKind.Mail }.items.single()

        assertEquals("Anna Nowak", item.subject)
        assertEquals("Subject new", item.detail)
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun aShelfThatNeverLoadedHasNoFirstRunYet() = runBlocking {
        remote.bulletinsAnswer = { throw java.net.SocketTimeoutException() }
        assertEquals(emptyList<Changes>(), syncAndCollect())

        // What was there all along is not news just because the first try failed.
        val homework = RemoteBulletin(id = 1, content = "Page 12", subject = maths, deadline = today.plusDays(2))
        remote.bulletinsAnswer = { if (it == Bulletin.Homework) listOf(homework) else emptyList() }
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.bulletinsAnswer = { if (it == Bulletin.Homework) listOf(homework, homework.copy(id = 2, content = "Page 13")) else emptyList() }
        assertEquals(listOf(ChangeKind.Homework to listOf("Matematyka")), syncAndCollect().summary())
    }

    @Test
    fun newBehaviourLuckyNumberAndSchoolInfoReportOnce() = runBlocking {
        remote.notesAnswer = { listOf(RemoteNote(id = 1, points = 10)) }
        remote.schoolInfoAnswer = { listOf(RemoteSchoolInfo(id = 1, topic = "Old notice", content = "Details")) }
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.notesAnswer = { listOf(RemoteNote(id = 1, points = 10), RemoteNote(id = 2, points = 5)) }
        remote.luckyNumberAnswer = { RemoteLuckyNumber(it, 8) }
        remote.schoolInfoAnswer = { listOf(RemoteSchoolInfo(id = 2, topic = "New notice", content = "Details")) }
        val changes = syncAndCollect().associateBy { it.kind }

        assertEquals(setOf(ChangeKind.Behaviour, ChangeKind.LuckyNumber, ChangeKind.SchoolInfo), changes.keys)
        assertEquals("8", changes.getValue(ChangeKind.LuckyNumber).items.single().detail)
        assertEquals(listOf("New notice"), changes.getValue(ChangeKind.SchoolInfo).titles)
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun newGradeIsReported() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }

        assertEquals(listOf(ChangeKind.Grades to listOf("Matematyka")), syncAndCollect().summary())
    }

    @Test
    fun gradeAlreadyReadIsQuiet() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        repository.sync()
        repository.markGradesRead(listOf(2))

        assertEquals(emptyList<Changes>(), repository.collectChanges(all))
        assertEquals(setOf("1", "2"), stored(ChangeKind.Grades))
    }

    @Test
    fun sameRowTwiceReportsOnce() = runBlocking {
        syncAndCollect()
        remote.gradesAnswer = { listOf(grade(1)) }

        assertEquals(1, syncAndCollect().size)
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun onlyAbsencesCount() = runBlocking {
        syncAndCollect()

        remote.attendanceAnswer = { _, _ ->
            listOf(
                presence(1, RemotePresenceType(presence = true)),
                presence(2, RemotePresenceType(presence = true, late = true)),
                presence(3, RemotePresenceType(late = true, absenceJustified = true)),
                presence(4, RemotePresenceType(name = "zwolnienie", absence = true)),
                presence(5, RemotePresenceType(absence = true, legalAbsence = true)),
                presence(6, RemotePresenceType(name = "Cokolwiek")),
                presence(7, null),
                presence(8, RemotePresenceType(absence = true), subject = history),
                presence(9, RemotePresenceType(absence = true, absenceJustified = true)),
            )
        }

        assertEquals(listOf(ChangeKind.Absences to listOf("Historia", "Matematyka")), syncAndCollect().sortedTitles())
        assertEquals(setOf("8|$today", "9|$today"), stored(ChangeKind.Absences))
    }

    @Test
    fun anAbsenceExcusedLaterIsNotRepeated() = runBlocking {
        syncAndCollect()
        remote.attendanceAnswer = { _, _ -> listOf(absence(1)) }
        assertEquals(1, syncAndCollect().size)

        remote.attendanceAnswer = { _, _ -> listOf(presence(1, RemotePresenceType(absence = true, absenceJustified = true))) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun aPresentRowCorrectedToAnAbsenceIsReported() = runBlocking {
        remote.attendanceAnswer = { _, _ -> listOf(presence(1, RemotePresenceType(presence = true))) }
        syncAndCollect()

        remote.attendanceAnswer = { _, _ -> listOf(absence(1)) }

        assertEquals(ChangeKind.Absences, syncAndCollect().single().kind)
    }

    @Test
    fun oldAbsencesLoadedByTheCalendarStayQuiet() = runBlocking {
        val march = today.withMonth(3)
        remote.attendanceAnswer = { from, to -> listOf(absence(1, march)).filter { it.date in from..to } }
        syncAndCollect()

        repository.ensureMonth(YearMonth.from(march))

        assertEquals(emptyList<Changes>(), repository.collectChanges(all))
        assertEquals(1, stored(ChangeKind.Absences).size)
    }

    @Test
    fun aTermWithNoStartFallsBackToTheSyncWindow() = runBlocking {
        remote.account = remote.account.copy(periods = remote.account.periods.map { if (it.current) it.copy(start = null) else it })
        val longAgo = today.minusDays(90)
        var rows = listOf(absence(1, longAgo))
        remote.attendanceAnswer = { from, to -> rows.filter { it.date in from..to } }
        syncAndCollect()

        repository.ensureMonth(YearMonth.from(longAgo))
        assertEquals(emptyList<Changes>(), repository.collectChanges(all))
        assertEquals(setOf("1|$longAgo"), stored(ChangeKind.Absences))

        rows = rows + absence(2, today.minusDays(30))
        assertEquals(ChangeKind.Absences, syncAndCollect().single().kind)
    }

    @Test
    fun aTimetableChangeSeenAgainStaysQuiet() = runBlocking {
        syncAndCollect()
        remote.timetableAnswer = { _, _ -> listOf(changed(1)) }

        assertEquals(1, syncAndCollect().size)
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun aTimetableChangeCanBeWithdrawnAndReinstated() = runBlocking {
        syncAndCollect()
        remote.timetableAnswer = { _, _ -> listOf(changed(1)) }
        assertEquals(1, syncAndCollect().size)

        remote.timetableAnswer = { _, _ -> listOf(planned(1)) }
        val withdrawal = syncAndCollect().single().items.single()
        assertEquals(ChangeRevision.Withdrawn, withdrawal.revision)
        assertEquals("Matematyka", withdrawal.subject)
        assertEquals(today, withdrawal.date)
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.timetableAnswer = { _, _ -> listOf(changed(1)) }
        assertEquals(LessonStatus.Substituted, syncAndCollect().single().items.single().lessonStatus)
    }

    @Test
    fun aNewGradeCarriesItsMarkAndColumn() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()
        remote.gradesAnswer = { listOf(grade(1), grade(2)) }

        assertEquals(ChangeItem("Matematyka", detail = "5", note = "K1"), syncAndCollect().single().items.single())
    }

    @Test
    fun anAlreadyReadGradeNotifiesWhenItsMarkChanges() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()
        repository.markGradesRead(listOf(1))
        remote.gradesAnswer = { listOf(grade(1).copy(content = "4")) }

        val edited = syncAndCollect().single().items.single()
        assertEquals(ChangeRevision.Edited, edited.revision)
        assertEquals("5", edited.previousDetail)
        assertEquals("4", edited.detail)
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun aTimetableChangeCarriesItsDayAndStatus() = runBlocking {
        remote.timetableAnswer = { _, _ -> listOf(planned(1)) }
        syncAndCollect()
        remote.timetableAnswer = { _, _ -> listOf(changed(1, today.plusDays(1))) }

        val item = syncAndCollect().single().items.single()
        assertEquals(today.plusDays(1), item.date)
        assertEquals(LessonStatus.Substituted, item.lessonStatus)
    }

    @Test
    fun aGradeThatReturnsStaysQuiet() = runBlocking {
        syncAndCollect()
        remote.gradesAnswer = { listOf(grade(1)) }
        assertEquals(1, syncAndCollect().size)

        remote.gradesAnswer = { emptyList() }
        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.gradesAnswer = { listOf(grade(1)) }
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun timetableChangesFromTodayAreReported() = runBlocking {
        remote.timetableAnswer = { _, _ -> listOf(planned(1)) }
        syncAndCollect()

        remote.timetableAnswer = { _, _ -> listOf(changed(1), changed(2, today.plusDays(1))) }

        assertEquals(listOf(ChangeKind.Timetable to listOf("Matematyka", "Matematyka")), syncAndCollect().summary())
    }

    @Test
    fun aSecondChangeToALessonIsReported() = runBlocking {
        remote.timetableAnswer = { _, _ -> listOf(changed(1, changeId = 90)) }
        syncAndCollect()

        remote.timetableAnswer = { _, _ -> listOf(changed(1, changeId = 91)) }

        assertEquals(ChangeKind.Timetable, syncAndCollect().single().kind)
    }

    @Test
    fun plannedLessonsAreIgnored() = runBlocking {
        syncAndCollect()

        remote.timetableAnswer = { _, _ -> listOf(planned(1), planned(2, today.plusDays(1))) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
        assertEquals(emptySet<String>(), stored(ChangeKind.Timetable))
    }

    @Test
    fun pastTimetableChangesIgnored() = runBlocking {
        syncAndCollect()

        remote.timetableAnswer = { _, _ -> listOf(changed(1, today.minusDays(1))) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun categoryTurnedOnLaterIsQuiet() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        assertEquals(emptyList<Changes>(), syncAndCollect(all - ChangeKind.Grades))
        assertEquals(emptySet<String>(), stored(ChangeKind.Grades))

        assertEquals(emptyList<Changes>(), syncAndCollect())

        remote.gradesAnswer = { listOf(grade(1), grade(2), grade(3)) }
        assertEquals(ChangeKind.Grades, syncAndCollect().single().kind)
    }

    @Test
    fun aKindTurnedOffLeavesTheOthersWatched() = runBlocking {
        syncAndCollect()
        remote.gradesAnswer = { listOf(grade(1)) }
        remote.examsAnswer = { listOf(exam(2)) }

        assertEquals(listOf(ChangeKind.Tests), syncAndCollect(setOf(ChangeKind.Tests)).map { it.kind })
    }

    @Test
    fun everythingOffForgetsEverything() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        remote.examsAnswer = { listOf(exam(2)) }
        syncAndCollect()

        syncAndCollect(emptySet())

        ChangeKind.entries.forEach { assertEquals(emptyList<String>(), db.notifiedDao().keys(it.name)) }
        remote.gradesAnswer = { listOf(grade(1), grade(3)) }
        remote.examsAnswer = { listOf(exam(2), exam(4)) }
        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun titlesHoldSubjectNames() = runBlocking {
        syncAndCollect()

        remote.gradesAnswer = { listOf(grade(1, maths), grade(2, history)) }
        remote.examsAnswer = { listOf(exam(3, history)) }

        assertEquals(
            listOf(
                ChangeKind.Grades to listOf("Historia", "Matematyka"),
                ChangeKind.Tests to listOf("Historia"),
            ),
            syncAndCollect().sortedTitles(),
        )
    }

    @Test
    fun aFailedDomainReportsAndStoresNothingUntilItRecovers() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        repository.sync()
        remote.gradesAnswer = { throw SocketTimeoutException("morning surge") }

        assertEquals(emptyList<Changes>(), syncAndCollect())
        assertEquals(setOf("1"), stored(ChangeKind.Grades))

        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        assertEquals(ChangeKind.Grades, syncAndCollect().single().kind)
    }

    @Test
    fun aFailedFirstRunIsStillAFirstRun() = runBlocking {
        remote.gradesAnswer = { throw SocketTimeoutException("morning surge") }
        syncAndCollect()
        assertEquals(emptyList<String>(), db.notifiedDao().keys(ChangeKind.Grades.name))

        remote.gradesAnswer = { listOf(grade(1)) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    @Test
    fun aFailedDomainLeavesTheOthersWatched() = runBlocking {
        syncAndCollect()
        remote.gradesAnswer = { throw SocketTimeoutException("morning surge") }
        remote.examsAnswer = { listOf(exam(1)) }

        assertEquals(listOf(ChangeKind.Tests), syncAndCollect().map { it.kind })
    }

    @Test
    fun anOlderTermThatLoadsLateStaysQuiet() = runBlocking {
        remote.gradesAnswer = { term -> if (term.id == 40) throw SocketTimeoutException("morning surge") else listOf(grade(1)) }
        syncAndCollect()

        remote.gradesAnswer = { term -> if (term.id == 40) listOf(grade(2, periodId = 40), grade(3, periodId = 40)) else listOf(grade(1)) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
        assertEquals(setOf("1", "2", "3"), stored(ChangeKind.Grades))
    }

    @Test
    fun aClosedRepositoryWritesNothing() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()
        remote.gradesAnswer = { listOf(grade(1), grade(2)) }
        repository.sync()
        repository.close()

        assertEquals(emptyList<Changes>(), repository.collectChanges(all))
        assertEquals(emptyList<Changes>(), repository.collectChanges(emptySet()))

        assertEquals(setOf("1"), stored(ChangeKind.Grades))
    }

    @Test
    fun forgettingWithNothingStoredStoresNothing() = runBlocking {
        assertEquals(emptyList<Changes>(), repository.collectChanges(emptySet()))

        assertFalse(db.notifiedDao().hasAny())
    }

    @Test
    fun signingOutForgetsWhatWasNotified() = runBlocking {
        remote.gradesAnswer = { listOf(grade(1)) }
        syncAndCollect()

        repository.signOut()

        assertTrue(db.notifiedDao().keys(ChangeKind.Grades.name).isEmpty())
    }

    @Test
    fun pairingAgainStartsWithAFirstRun() = runBlocking {
        syncAndCollect()

        repository.pairedWith(remote.account, "https://rest.example/powiat")
        remote.gradesAnswer = { listOf(grade(1)) }

        assertEquals(emptyList<Changes>(), syncAndCollect())
    }

    private fun List<Changes>.sortedTitles() = map { it.kind to it.titles.sorted() }

    private fun List<Changes>.summary() = map { it.kind to it.titles }

    private companion object {
        const val SUBSTITUTED = 2
    }
}
