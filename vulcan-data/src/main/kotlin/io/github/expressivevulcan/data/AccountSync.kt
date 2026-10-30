package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.HebeException
import io.github.expressivevulcan.hebe.HebeHttpException
import io.github.expressivevulcan.hebe.HebeMalformedResponseException
import io.github.expressivevulcan.hebe.Period
import java.io.IOException
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * Fetches each domain on its own, so one failing leaves the others and its own cached rows alone.
 * The caller holds the repository's sync lock.
 */
internal class AccountSync(
    database: VulcanDatabase,
    private val remote: VulcanRemote,
    private val clock: Clock,
    private val backoff: List<Long>,
    private val wait: suspend (Long) -> Unit,
) {

    private val accountDao = database.accountDao()
    private val gradeDao = database.gradeDao()
    private val lessonDao = database.lessonDao()
    private val attendanceDao = database.attendanceDao()
    private val syncStatusDao = database.syncStatusDao()
    private val termSummaryDao = database.termSummaryDao()
    private val behaviourGradeDao = database.behaviourGradeDao()
    private val examDao = database.examDao()
    private val luckyNumberDao = database.luckyNumberDao()
    private val dayOffDao = database.dayOffDao()
    private val presenceMonthDao = database.presenceMonthDao()

    suspend fun run(cached: AccountEntity) {
        val account = refreshedAccount(cached) ?: return
        val today = LocalDate.now(clock)
        val terms = accountDao.periods().map { it.toRemote() }
        val (startOfYear, endOfYear) = schoolYear(account, terms, today)

        suspend fun everyTerm(block: suspend (Period) -> Unit) {
            terms.firstOrNull { it.current }?.let { block(it) }
            terms.filterNot { it.current }.forEach { term -> keepingCacheOnFailure { block(term) } }
        }

        syncDomain(SyncDomain.Grades) {
            everyTerm { gradeDao.replaceForPeriod(it.id, remote.grades(account, it).toGradeEntities()) }
        }
        syncDomain(SyncDomain.TermGrades) {
            everyTerm { term ->
                val rows = toTermSummaryEntities(term.id, remote.termSummaries(account, term), remote.subjectAverages(account, term))
                termSummaryDao.replaceForPeriod(term.id, rows)
            }
        }
        syncDomain(SyncDomain.Behaviour) {
            everyTerm { behaviourGradeDao.replaceForPeriod(it.id, remote.behaviour(account, it).toBehaviourEntities(it.id)) }
        }
        syncDomain(SyncDomain.Timetable) {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(TIMETABLE_DAYS - 1)
            val rows = remote.timetable(account, monday, sunday).toLessonEntities()
            lessonDao.replaceBetween(monday, sunday, rows)
        }
        syncDomain(SyncDomain.Attendance) {
            val start = account.currentPeriod?.start ?: today.minusDays(ATTENDANCE_FALLBACK_DAYS)
            val from = minOf(start, today)
            val rows = remote.attendance(account, from, today).toAttendanceEntities()
            attendanceDao.replaceBetween(from, today, rows)
        }
        syncDomain(SyncDomain.AttendanceStats) {
            everyTerm { presenceMonthDao.replaceForPeriod(it.id, remote.presenceMonths(account, it).toPresenceMonthEntities()) }
        }
        syncDomain(SyncDomain.Exams) {
            examDao.replaceAll(remote.exams(account, startOfYear, endOfYear).toExamEntities())
        }
        // Only missing when the first account refresh after an upgrade failed; the next one fills it.
        if (account.constituentUnit != null) {
            syncDomain(SyncDomain.LuckyNumber) {
                luckyNumberDao.replaceAll(remote.luckyNumber(account, today).toLuckyEntities())
            }
            syncDomain(SyncDomain.DaysOff) {
                dayOffDao.replaceAll(remote.vacations(account, startOfYear, endOfYear).toDayOffEntities())
            }
        }
    }

    /** Fills a month a calendar asked for. Each half fails alone and leaves its cached rows. */
    suspend fun loadMonth(cached: AccountEntity, month: YearMonth) {
        val account = cached.toRemote(accountDao.periods())
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        keepingCacheOnFailure {
            retrying { lessonDao.replaceBetween(first, last, remote.timetable(account, first, last).toLessonEntities()) }
        }
        keepingCacheOnFailure {
            retrying { attendanceDao.replaceBetween(first, last, remote.attendance(account, first, last).toAttendanceEntities()) }
        }
    }

    private fun schoolYear(account: Account, terms: List<Period>, today: LocalDate): Pair<LocalDate, LocalDate> {
        val start = account.journal?.start ?: terms.mapNotNull { it.start }.minOrNull() ?: today.minusMonths(YEAR_FALLBACK_MONTHS)
        val end = account.journal?.end ?: terms.mapNotNull { it.end }.maxOrNull() ?: today.plusMonths(YEAR_FALLBACK_MONTHS)
        return start to end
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

        accountDao.update(fresh.toEntity(cached.tenantUrl), fresh.toPeriodEntities())
        return fresh
    }

    private suspend fun keepingCacheOnFailure(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
            return
        } catch (_: HebeException) {
            return
        }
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

    private companion object {
        const val TIMETABLE_DAYS = 14L
        const val ATTENDANCE_FALLBACK_DAYS = 60L
        const val YEAR_FALLBACK_MONTHS = 6L
        const val HTTP_SERVER_ERROR = 500
        const val HTTP_TOO_MANY = 429
    }
}
