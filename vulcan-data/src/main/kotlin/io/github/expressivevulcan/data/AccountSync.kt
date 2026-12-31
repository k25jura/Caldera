package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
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

private const val ATTENDANCE_FALLBACK_DAYS = 60L

/** The term a sync treats as this one: VULCAN's choice, else the latest it listed. */
internal fun List<PeriodEntity>.current(): PeriodEntity? = firstOrNull { it.isCurrent } ?: lastOrNull()

/** The first day a sync loads attendance for. */
internal fun attendanceStart(term: PeriodEntity?, today: LocalDate): LocalDate =
    minOf(term?.start ?: today.minusDays(ATTENDANCE_FALLBACK_DAYS), today)

internal fun timetableWindow(day: LocalDate): ClosedRange<LocalDate> {
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return monday..monday.plusDays(27)
}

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
    private val onAccountRefreshed: suspend (AccountEntity) -> Unit,
    private val journal: JournalRepository,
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
    private val schoolInfoDao = database.schoolInfoDao()
    private val teacherDao = database.teacherDao()

    /**
     * Calls in a row that never reached the server. After the first, which had every retry, the next gets a
     * single try. After [GIVE_UP_AFTER] the rest of the run fails without calling: a server that is down
     * takes each call to its timeout, which kept a refresh going for minutes.
     */
    private var unreachable = 0
    private val networkDown get() = unreachable > 0

    suspend fun run(cached: AccountEntity) {
        unreachable = 0
        val account = refreshedAccount(cached) ?: return
        val today = LocalDate.now(clock)
        val periods = accountDao.periods()
        val terms = periods.map { it.toRemote() }
        val currentPeriod = periods.current()
        val current = currentPeriod?.toRemote()
        val older = terms.filter { it != current }
        val (startOfYear, endOfYear) = schoolYear(account, terms, today)

        // An older term keeps its rows on any failure, and on an empty answer too: VULCAN may have
        // stopped serving it, and nothing could fetch those rows again.
        suspend fun <T> syncTerms(
            domain: SyncDomain,
            fetch: suspend (Period) -> List<T>,
            store: suspend (Int, List<T>) -> Unit,
        ) {
            if (current == null) return
            syncDomain(domain) {
                store(current.id, fetch(current))
                older.forEach { term ->
                    keepingCacheOnFailure { fetch(term).takeIf { it.isNotEmpty() }?.let { store(term.id, it) } }
                }
            }
        }

        syncTerms(SyncDomain.Grades, { remote.grades(account, it).toGradeEntities() }, gradeDao::replaceForPeriod)
        syncTerms(
            SyncDomain.TermGrades,
            { toTermSummaryEntities(it.id, remote.termSummaries(account, it), remote.subjectAverages(account, it)) },
            termSummaryDao::replaceForPeriod,
        )
        if (current != null) {
            syncDomain(SyncDomain.Behaviour) {
                behaviourGradeDao.replaceAll(remote.notes(account).toBehaviourEntities(terms, current))
            }
        }
        syncDomain(SyncDomain.Timetable) {
            val window = timetableWindow(today)
            lessonDao.replaceBetween(window.start, window.endInclusive, lessons(account, window.start, window.endInclusive))
        }
        syncDomain(SyncDomain.Attendance) {
            val from = attendanceStart(currentPeriod, today)
            val rows = remote.attendance(account, from, today).toAttendanceEntities()
            attendanceDao.replaceBetween(
                from, today, rows, observedOn = today,
                markNewRows = syncStatusDao.get(SyncDomain.Attendance)?.lastSuccessAt != null,
            )
        }
        syncTerms(
            SyncDomain.AttendanceStats,
            { remote.presenceMonths(account, it).toPresenceMonthEntities() },
            presenceMonthDao::replaceForPeriod,
        )
        syncDomain(SyncDomain.Exams) {
            examDao.replaceAll(remote.exams(account, startOfYear, endOfYear).toExamEntities())
        }
        // School-wide text, so a successful answer with no rows really does mean none.
        syncDomain(SyncDomain.SchoolInfo) {
            schoolInfoDao.replaceAll(remote.schoolInfo(account).toSchoolInfoEntities())
        }
        // School-wide names. An empty answer replaces the cache, as with school information.
        if (current != null) {
            syncDomain(SyncDomain.Teachers) {
                teacherDao.replaceAll(remote.teachers(account, current).toTeacherEntities())
            }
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
        // Mail is optional. A school may refuse access while the rest of the register works.
        if (!networkDown && account.mailbox != null) {
            keepingCacheOnFailure { journal.refresh(io.github.expressivevulcan.data.db.Shelf.Inbox) }
        }
    }

    /**
     * Fills a month a calendar asked for. Each half fails alone and leaves its cached rows, and the
     * answer is whether the lessons loaded, because that is what tells an empty month from an unknown one.
     */
    suspend fun loadMonth(cached: AccountEntity, month: YearMonth): Boolean {
        unreachable = 0
        val account = cached.toRemote(accountDao.periods())
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        val lessonsLoaded = keepingCacheOnFailure {
            retrying { lessonDao.replaceBetween(first, last, lessons(account, first, last)) }
        }
        keepingCacheOnFailure {
            retrying {
                attendanceDao.replaceBetween(
                    first, last, remote.attendance(account, first, last).toAttendanceEntities(),
                    observedOn = LocalDate.now(clock),
                )
            }
        }
        return lessonsLoaded
    }

    /**
     * A pupil's groups are the ones VULCAN puts on their planned lessons, kept from earlier syncs for
     * a range that has none. Attendance mislabels combined lessons, so it is no use here.
     */
    private suspend fun lessons(account: Account, from: LocalDate, to: LocalDate): List<LessonEntity> {
        val rows = remote.timetable(account, from, to)
        val ownGroups = lessonDao.groupNames().toSet() + rows.mapNotNull { it.distribution?.name }
        return rows.toLessonEntities(remote.timetableChanges(account, from, to), ownGroups)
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
            retrying { remote.accounts(cached.tenantUrl) }.firstOrNull {
                it.pupil.id == cached.pupilId && it.unit.id == cached.unitId &&
                    it.login.matchesLogin(cached.loginId, isParent(cached.loginRole))
            }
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

        val entity = fresh.toEntity(cached.tenantUrl)
        accountDao.update(entity, fresh.toPeriodEntities())
        onAccountRefreshed(entity)
        return fresh
    }

    private suspend fun keepingCacheOnFailure(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (_: IOException) {
        false
    } catch (_: HebeException) {
        false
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
        if (unreachable >= GIVE_UP_AFTER) throw IOException("The server could not be reached")
        if (!networkDown) {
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
        }
        return try {
            block().also { unreachable = 0 }
        } catch (e: IOException) {
            unreachable++
            throw e
        }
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
        const val GIVE_UP_AFTER = 2

        // Four weeks, so Today can still find the next lesson from inside a two-week break.
        const val YEAR_FALLBACK_MONTHS = 6L
        const val HTTP_SERVER_ERROR = 500
        const val HTTP_TOO_MANY = 429
    }
}
