package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.Registration
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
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
    )

    var accountsAnswer: suspend () -> List<Account> = { listOf(account) }
    var gradesAnswer: suspend (Period) -> List<RemoteGrade> = { emptyList() }
    var timetableAnswer: suspend (LocalDate, LocalDate) -> List<RemoteLesson> = { _, _ -> emptyList() }
    var attendanceAnswer: suspend (LocalDate, LocalDate) -> List<RemoteAttendance> = { _, _ -> emptyList() }

    var registerCalls = 0
    var accountsCalls = 0
    var gradesCalls = 0
    var timetableCalls = 0
    var attendanceCalls = 0
    var forgetCalls = 0
    var lastAccountForGrades: Account? = null
    var lastTimetableRange: Pair<LocalDate, LocalDate>? = null
    var lastAttendanceRange: Pair<LocalDate, LocalDate>? = null

    override suspend fun register(token: String, pin: String, symbol: String): Registration {
        registerCalls++
        return Registration("https://rest.example/powiat")
    }

    override suspend fun accounts(tenantUrl: String): List<Account> {
        accountsCalls++
        return accountsAnswer()
    }

    override suspend fun grades(account: Account, period: Period): List<RemoteGrade> {
        gradesCalls++
        lastAccountForGrades = account
        return gradesAnswer(period)
    }

    override suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson> {
        timetableCalls++
        lastTimetableRange = from to to
        return timetableAnswer(from, to)
    }

    override suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance> {
        attendanceCalls++
        lastAttendanceRange = from to to
        return attendanceAnswer(from, to)
    }

    override suspend fun forgetDevice() {
        forgetCalls++
    }
}
