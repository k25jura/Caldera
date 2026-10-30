package io.github.expressivevulcan.data

import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.HebeException
import io.github.expressivevulcan.hebe.HebeHttpException
import io.github.expressivevulcan.hebe.HebeMalformedResponseException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The server accepted the pairing but returned no pupil to show. */
class NoAccountsException : Exception("VULCAN returned no accounts for this login")

/**
 * The only door to the app's data. Screens read Room through the flows here and never wait on the
 * network: [sync] fetches in the background, and what it writes reaches them through those flows.
 * A failed sync changes no rows, so cached data survives server trouble and being offline.
 */
class VulcanRepository(
    private val database: VulcanDatabase,
    private val remote: VulcanRemote,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val backoff: List<Long> = listOf(2_000L, 5_000L),
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {

    private val accountDao = database.accountDao()
    private val gradeDao = database.gradeDao()
    private val lessonDao = database.lessonDao()
    private val attendanceDao = database.attendanceDao()
    private val syncStatusDao = database.syncStatusDao()

    private val syncLock = Mutex()
    private val syncing = MutableStateFlow(false)

    val isSyncing: StateFlow<Boolean> = syncing.asStateFlow()
    val account: Flow<AccountEntity?> = accountDao.observeAccount()
    val currentPeriod: Flow<PeriodEntity?> = accountDao.observeCurrentPeriod()
    val grades: Flow<List<GradeEntity>> = gradeDao.observeCurrentPeriod()
    val attendance: Flow<List<AttendanceEntity>> = attendanceDao.observeAll()
    val syncStatus: Flow<List<SyncStatusEntity>> = syncStatusDao.observeAll()

    fun lessons(from: LocalDate, to: LocalDate): Flow<List<LessonEntity>> = lessonDao.observeBetween(from, to)

    /**
     * Enrolls this device and stores the pupil. Failures reach the caller as they are, because the
     * pairing form has to tell a wrong PIN from a used token. Nothing is written until it succeeds.
     * With several pupils on one login, only the first is kept.
     */
    suspend fun pair(token: String, pin: String, symbol: String) {
        val registration = remote.register(token, pin, symbol)
        val account = remote.accounts(registration.tenantUrl).firstOrNull() ?: throw NoAccountsException()
        syncLock.withLock {
            database.withTransaction {
                clearTables()
                accountDao.replace(account.toEntity(registration.tenantUrl), account.toPeriodEntities())
            }
        }
    }

    suspend fun loadSampleData() {
        val sample = SampleData(LocalDate.now(clock))
        database.withTransaction {
            clearTables()
            accountDao.replace(sample.account, sample.periods)
            gradeDao.upsert(sample.grades)
            lessonDao.upsert(sample.lessons)
            attendanceDao.upsert(sample.attendance)
            SyncDomain.entries.forEach { syncStatusDao.recordSuccess(it, clock.instant()) }
        }
    }

    /** Waits for a running sync, which would otherwise write its rows back after the wipe. */
    suspend fun signOut() = syncLock.withLock {
        val wasSample = accountDao.account()?.isSample ?: true
        database.withTransaction { clearTables() }
        if (!wasSample) remote.forgetDevice()
    }

    /** Refreshes every domain. A call made while one is already running returns straight away. */
    suspend fun sync() {
        if (!syncLock.tryLock()) return
        syncing.value = true
        try {
            val cached = accountDao.account()
            if (cached != null && !cached.isSample) syncAccount(cached)
        } finally {
            syncing.value = false
            syncLock.unlock()
        }
    }

    private suspend fun syncAccount(cached: AccountEntity) {
        val account = refreshedAccount(cached) ?: return
        val today = LocalDate.now(clock)
        val period = account.currentPeriod

        syncDomain(SyncDomain.Grades) {
            if (period != null) {
                val rows = remote.grades(account, period).toGradeEntities()
                gradeDao.replaceForPeriod(period.id, rows)
            }
        }
        syncDomain(SyncDomain.Timetable) {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(TIMETABLE_DAYS - 1)
            val rows = remote.timetable(account, monday, sunday).toLessonEntities()
            lessonDao.replaceBetween(monday, sunday, rows)
        }
        syncDomain(SyncDomain.Attendance) {
            val from = minOf(period?.start ?: today.minusDays(ATTENDANCE_FALLBACK_DAYS), today)
            val rows = remote.attendance(account, from, today).toAttendanceEntities()
            attendanceDao.replaceBetween(from, today, rows)
        }
    }

    /**
     * Returns the account to sync with, preferring the server's copy so a new term is picked up.
     * Being unable to refresh is no reason to skip a sync, except when the device is no longer paired.
     */
    private suspend fun refreshedAccount(cached: AccountEntity): Account? {
        val fresh = try {
            retrying { remote.accounts(cached.tenantUrl) }.firstOrNull { it.pupil.id == cached.pupilId }
        } catch (_: IOException) {
            null
        } catch (e: HebeException) {
            if (e.toSyncFailure() == SyncFailure.DeviceNotPaired) {
                SyncDomain.entries.forEach { syncStatusDao.recordFailure(it, SyncFailure.DeviceNotPaired, e.detail()) }
                return null
            }
            null
        }
        if (fresh == null) return cached.toRemote(accountDao.periods())

        accountDao.replace(fresh.toEntity(cached.tenantUrl), fresh.toPeriodEntities())
        return fresh
    }

    private suspend fun syncDomain(domain: SyncDomain, block: suspend () -> Unit) {
        try {
            retrying(block)
            syncStatusDao.recordSuccess(domain, clock.instant())
        } catch (e: IOException) {
            syncStatusDao.recordFailure(domain, e.toSyncFailure(), e.detail())
        } catch (e: HebeException) {
            syncStatusDao.recordFailure(domain, e.toSyncFailure(), e.detail())
        }
    }

    private suspend fun <T> retrying(block: suspend () -> T): T {
        backoff.forEach { delayMillis ->
            try {
                return block()
            } catch (e: IOException) {
                wait(delayMillis)
            } catch (e: HebeException) {
                if (!e.isTransient()) throw e
                wait(delayMillis)
            }
        }
        return block()
    }

    private fun HebeException.isTransient(): Boolean = toSyncFailure() == SyncFailure.ServerBusy

    private fun Exception.toSyncFailure(): SyncFailure = when (this) {
        is IOException -> SyncFailure.Network
        is HebeMalformedResponseException -> SyncFailure.BadResponse
        is HebeHttpException -> if (code >= HTTP_SERVER_ERROR || code == HTTP_TOO_MANY) {
            SyncFailure.ServerBusy
        } else {
            SyncFailure.Rejected
        }
        is HebeApiException -> when (reason) {
            HebeApiException.Reason.InternalServerError -> SyncFailure.ServerBusy
            HebeApiException.Reason.CertificateNotFound -> SyncFailure.DeviceNotPaired
            HebeApiException.Reason.AppUnsupported -> SyncFailure.AppUnsupported
            else -> SyncFailure.Rejected
        }
        else -> SyncFailure.Rejected
    }

    private fun Exception.detail(): String? = when (this) {
        is HebeMalformedResponseException -> detail
        is HebeException -> message
        else -> null
    }

    private suspend fun clearTables() {
        accountDao.deleteAccount()
        accountDao.deletePeriods()
        gradeDao.deleteAll()
        lessonDao.deleteAll()
        attendanceDao.deleteAll()
        syncStatusDao.deleteAll()
    }

    private companion object {
        const val TIMETABLE_DAYS = 14L
        const val ATTENDANCE_FALLBACK_DAYS = 60L
        const val HTTP_SERVER_ERROR = 500
        const val HTTP_TOO_MANY = 429
    }
}
