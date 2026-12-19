package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeClient
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Registration
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteVacation
import io.github.expressivevulcan.hebe.Bulletin
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.hebe.MailFolder
import io.github.expressivevulcan.hebe.RemoteMail
import io.github.expressivevulcan.hebe.RemoteBulletin
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.LocalDate

/** The network as the repository sees it. */
interface VulcanRemote {
    suspend fun register(token: String, pin: String, symbol: String): Registration
    suspend fun accounts(tenantUrl: String): List<Account>
    suspend fun grades(account: Account, period: Period): List<RemoteGrade>
    suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson>
    suspend fun timetableChanges(account: Account, from: LocalDate, to: LocalDate): List<RemoteScheduleChange>
    suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance>
    suspend fun termSummaries(account: Account, period: Period): List<RemoteTermSummary>
    suspend fun subjectAverages(account: Account, period: Period): List<RemoteSubjectAverage>
    suspend fun notes(account: Account): List<RemoteNote>
    suspend fun schoolInfo(account: Account): List<RemoteSchoolInfo>
    suspend fun teachers(account: Account, period: Period): List<RemoteTeacher>
    suspend fun exams(account: Account, from: LocalDate, to: LocalDate): List<RemoteExam>
    suspend fun vacations(account: Account, from: LocalDate, to: LocalDate): List<RemoteVacation>
    suspend fun luckyNumber(account: Account, day: LocalDate): RemoteLuckyNumber?
    suspend fun presenceMonths(account: Account, period: Period): List<RemotePresenceMonth>
    suspend fun messages(account: Account, folder: MailFolder): List<RemoteMail>
    suspend fun contacts(account: Account): List<MailAddress>
    suspend fun bulletins(account: Account, kind: Bulletin, from: LocalDate, to: LocalDate): List<RemoteBulletin>
    suspend fun send(account: Account, to: List<MailAddress>, subject: String, body: String, thread: String?): Unit
    suspend fun read(account: Account, key: String): Unit
    suspend fun trash(account: Account, key: String): Unit
    suspend fun justify(account: Account, lesson: Int, reason: String): Unit
    suspend fun forgetDevice()
}

/** The real server, signing with this device's KeyStore key under [keyAlias], one per login. */
class HebeRemote(
    private val deviceModel: String,
    private val keyAlias: String = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS,
    private val httpClient: OkHttpClient = morningSurgeClient(),
) : VulcanRemote {

    private val clientLock = Mutex()
    private var client: HebeClient? = null

    // Key generation can take seconds, so the client is built on first use and off the main thread.
    private suspend fun client(): HebeClient = clientLock.withLock {
        client ?: withContext(Dispatchers.IO) {
            HebeClient(AndroidKeyStoreDeviceKey.getOrCreate(keyAlias), deviceModel, httpClient)
        }.also { client = it }
    }

    override suspend fun register(token: String, pin: String, symbol: String) = client().register(token, pin, symbol)

    override suspend fun accounts(tenantUrl: String) = client().accounts(tenantUrl)

    override suspend fun grades(account: Account, period: Period) = client().grades(account, period)

    override suspend fun timetable(account: Account, from: LocalDate, to: LocalDate) =
        client().timetable(account, from, to)

    override suspend fun timetableChanges(account: Account, from: LocalDate, to: LocalDate) =
        client().timetableChanges(account, from, to)

    override suspend fun attendance(account: Account, from: LocalDate, to: LocalDate) =
        client().attendance(account, from, to)

    override suspend fun termSummaries(account: Account, period: Period) = client().termSummaries(account, period)

    override suspend fun subjectAverages(account: Account, period: Period) = client().subjectAverages(account, period)

    override suspend fun notes(account: Account) = client().notes(account)

    override suspend fun schoolInfo(account: Account) = client().schoolInfo(account)

    override suspend fun teachers(account: Account, period: Period) = client().teachers(account, period)

    override suspend fun exams(account: Account, from: LocalDate, to: LocalDate) = client().exams(account, from, to)

    override suspend fun vacations(account: Account, from: LocalDate, to: LocalDate) =
        client().vacations(account, from, to)

    override suspend fun luckyNumber(account: Account, day: LocalDate) = client().luckyNumber(account, day)

    override suspend fun presenceMonths(account: Account, period: Period) = client().presenceMonths(account, period)

    override suspend fun messages(account: Account, folder: MailFolder) = client().messages(account, folder)
    override suspend fun contacts(account: Account) = client().addressBook(account)
    override suspend fun bulletins(account: Account, kind: Bulletin, from: LocalDate, to: LocalDate) =
        client().bulletins(account, kind, from, to)
    override suspend fun send(account: Account, to: List<MailAddress>, subject: String, body: String, thread: String?) =
        client().send(account, to, subject, body, thread)
    override suspend fun read(account: Account, key: String) = client().markMessageRead(account, key)
    override suspend fun trash(account: Account, key: String) = client().moveMessageToTrash(account, key)
    override suspend fun justify(account: Account, lesson: Int, reason: String) = client().justify(account, lesson, reason)

    override suspend fun forgetDevice() = clientLock.withLock {
        withContext(Dispatchers.IO) { AndroidKeyStoreDeviceKey.delete(keyAlias) }
        client = null
    }

    private companion object {
        // VULCAN slows right down when a whole country checks grades before first lesson.
        fun morningSurgeClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(15))
            .readTimeout(Duration.ofSeconds(30))
            .build()
    }
}
