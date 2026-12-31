package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Bulletin
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.hebe.MailFolder
import io.github.expressivevulcan.hebe.RemoteBulletin
import io.github.expressivevulcan.hebe.RemoteMail
import io.github.expressivevulcan.hebe.ConstituentUnit
import io.github.expressivevulcan.hebe.Journal
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.Registration
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteVacation
import io.github.expressivevulcan.hebe.SchoolUnit
import java.time.LocalDate

/** Scripted server. Each domain answers from a lambda, so a test can fail any one of them. */
internal class FakeRemote : VulcanRemote {

    var account = Account(
        unit = SchoolUnit(id = 12, symbol = "000123", restUrl = "https://rest.example/powiat/000123/api", displayName = "SP 1"),
        pupil = Pupil(id = 777, firstName = "Jan", surname = "Kowalski"),
        classDisplay = "3A",
        periods = listOf(
            Period(id = 40, number = 1, start = LocalDate.of(2026, 2, 1), end = LocalDate.of(2026, 6, 26)),
            Period(id = 41, number = 2, current = true, start = LocalDate.of(2026, 9, 1), end = LocalDate.of(2027, 1, 31)),
        ),
        constituentUnit = ConstituentUnit(99),
        journal = Journal(LocalDate.of(2026, 9, 1), LocalDate.of(2027, 8, 31), pupilNumber = 12),
    )

    var registerAnswer: suspend () -> Registration = { Registration("https://rest.example/powiat") }
    var accountsAnswer: suspend () -> List<Account> = { listOf(account) }
    var gradesAnswer: suspend (Period) -> List<RemoteGrade> = { emptyList() }
    var timetableAnswer: suspend (LocalDate, LocalDate) -> List<RemoteLesson> = { _, _ -> emptyList() }
    var timetableChangesAnswer: suspend () -> List<RemoteScheduleChange> = { emptyList() }
    var attendanceAnswer: suspend (LocalDate, LocalDate) -> List<RemoteAttendance> = { _, _ -> emptyList() }
    var termSummariesAnswer: suspend (Period) -> List<RemoteTermSummary> = { emptyList() }
    var subjectAveragesAnswer: suspend (Period) -> List<RemoteSubjectAverage> = { emptyList() }
    var notesAnswer: suspend () -> List<RemoteNote> = { emptyList() }
    var schoolInfoAnswer: suspend () -> List<RemoteSchoolInfo> = { emptyList() }
    var teachersAnswer: suspend (Period) -> List<RemoteTeacher> = { emptyList() }
    var examsAnswer: suspend () -> List<RemoteExam> = { emptyList() }
    var vacationsAnswer: suspend () -> List<RemoteVacation> = { emptyList() }
    var luckyNumberAnswer: suspend (LocalDate) -> RemoteLuckyNumber? = { null }
    var presenceMonthsAnswer: suspend (Period) -> List<RemotePresenceMonth> = { emptyList() }

    var registerCalls = 0
    var accountsCalls = 0
    var gradesCalls = 0
    var timetableCalls = 0
    var attendanceCalls = 0
    var forgetCalls = 0
    var luckyNumberCalls = 0
    var vacationsCalls = 0
    var lastAccountForGrades: Account? = null
    var lastTimetableRange: Pair<LocalDate, LocalDate>? = null
    var lastAttendanceRange: Pair<LocalDate, LocalDate>? = null
    var lastExamRange: Pair<LocalDate, LocalDate>? = null
    var lastVacationRange: Pair<LocalDate, LocalDate>? = null
    val gradeTerms = mutableListOf<Int>()

    override suspend fun register(token: String, pin: String, symbol: String): Registration {
        registerCalls++
        return registerAnswer()
    }

    override suspend fun accounts(tenantUrl: String): List<Account> {
        accountsCalls++
        return accountsAnswer()
    }

    override suspend fun grades(account: Account, period: Period): List<RemoteGrade> {
        gradesCalls++
        lastAccountForGrades = account
        gradeTerms += period.id
        return gradesAnswer(period)
    }

    override suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson> {
        timetableCalls++
        lastTimetableRange = from to to
        return timetableAnswer(from, to)
    }

    override suspend fun timetableChanges(account: Account, from: LocalDate, to: LocalDate) = timetableChangesAnswer()

    override suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance> {
        attendanceCalls++
        lastAttendanceRange = from to to
        return attendanceAnswer(from, to)
    }

    override suspend fun termSummaries(account: Account, period: Period) = termSummariesAnswer(period)

    override suspend fun subjectAverages(account: Account, period: Period) = subjectAveragesAnswer(period)

    override suspend fun notes(account: Account) = notesAnswer()

    override suspend fun schoolInfo(account: Account) = schoolInfoAnswer()

    override suspend fun teachers(account: Account, period: Period) = teachersAnswer(period)

    override suspend fun exams(account: Account, from: LocalDate, to: LocalDate): List<RemoteExam> {
        lastExamRange = from to to
        return examsAnswer()
    }

    override suspend fun vacations(account: Account, from: LocalDate, to: LocalDate): List<RemoteVacation> {
        vacationsCalls++
        lastVacationRange = from to to
        return vacationsAnswer()
    }

    override suspend fun luckyNumber(account: Account, day: LocalDate): RemoteLuckyNumber? {
        luckyNumberCalls++
        return luckyNumberAnswer(day)
    }

    override suspend fun presenceMonths(account: Account, period: Period) = presenceMonthsAnswer(period)

    var inbox: suspend () -> List<RemoteMail> = { emptyList() }
    var justifyAnswer: suspend (Int, String) -> Unit = { _, _ -> }
    var sendAnswer: suspend () -> Unit = {}
    override suspend fun messages(account: Account, folder: MailFolder): List<RemoteMail> = inbox()
    override suspend fun contacts(account: Account): List<MailAddress> = emptyList()
    var bulletinsAnswer: (Bulletin) -> List<RemoteBulletin> = { emptyList() }
    override suspend fun bulletins(account: Account, kind: Bulletin, from: LocalDate, to: LocalDate): List<RemoteBulletin> = bulletinsAnswer(kind)
    override suspend fun send(account: Account, to: List<MailAddress>, subject: String, body: String, thread: String?) = sendAnswer()
    var onRead: (String) -> Unit = {}
    override suspend fun read(account: Account, key: String) = onRead(key)
    var onTrash: (String) -> Unit = {}
    override suspend fun trash(account: Account, key: String) = onTrash(key)
    override suspend fun justify(account: Account, lesson: Int, reason: String) = justifyAnswer(lesson, reason)
    override suspend fun forgetDevice() {
        forgetCalls++
    }
}
