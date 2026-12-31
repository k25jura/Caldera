package io.github.expressivevulcan.data

import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.GradeReadEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.NotifiedEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.data.db.SchoolInfoEntity
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.data.db.TeacherEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeException
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The server accepted the pairing but returned no pupil to show. */
class NoAccountsException : Exception("VULCAN returned no accounts for this login")

/** How a call to [VulcanRepository.syncWithOutcome] ended. */
enum class SyncOutcome {
    /** Ran, and at least one domain that can change was refreshed. Other domains may have failed. */
    Finished,

    /** Ran, and nothing that can change could be refreshed. */
    Failed,

    /** The server no longer knows this device. Only pairing again helps. */
    NotPaired,

    /** Another sync was already running, so this call did nothing and says nothing about the server. */
    Dropped,

    /** Nothing to sync: the repository is closed, or holds sample data or no account. */
    Skipped,
}

/** For a sync that ran, from the statuses of the domains change detection reads. Null is a domain never synced. */
internal fun finishedOutcome(statuses: List<SyncStatusEntity?>): SyncOutcome = when {
    statuses.any { it?.failure == SyncFailure.DeviceNotPaired } -> SyncOutcome.NotPaired
    statuses.all { it?.failure != null } -> SyncOutcome.Failed
    else -> SyncOutcome.Finished
}

/**
 * The only door to the app's data. Screens read Room through the flows here and never wait on the
 * network: [sync] fetches in the background, and what it writes reaches them through those flows.
 * A failed sync changes no rows, so cached data survives server trouble and being offline.
 */
class VulcanRepository(
    private val database: VulcanDatabase,
    private val remote: VulcanRemote,
    private val clock: Clock = Clock.systemDefaultZone(),
    backoff: List<Long> = listOf(2_000L, 5_000L),
    wait: suspend (Long) -> Unit = { delay(it) },
    onAccountRefreshed: suspend (AccountEntity) -> Unit = {},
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
    private val gradeReadDao = database.gradeReadDao()
    private val schoolInfoDao = database.schoolInfoDao()
    private val teacherDao = database.teacherDao()

    private val notifiedDao = database.notifiedDao()

    private val changeDetector = ChangeDetector(database, clock)
    private val syncLock = Mutex()
    // Diary marks and drafts must not queue behind a whole network refresh.
    private val localLock = Mutex()
    val journal = JournalRepository(database, remote, clock, localLock) { closed }

    private val accountSync = AccountSync(database, remote, clock, backoff, wait, onAccountRefreshed, journal)

    private suspend fun exclusive(block: suspend () -> Unit) = syncLock.withLock {
        journal.network.withLock { localLock.withLock { block() } }
    }

    // Written only under syncLock, so a holder never sees it change mid-run.
    @Volatile
    private var closed = false

    @Volatile
    private var loadingMonth = false
    private val syncing = MutableStateFlow(false)

    val isSyncing: StateFlow<Boolean> = syncing.asStateFlow()
    val account: Flow<AccountEntity?> = accountDao.observeAccount()
    val currentPeriod: Flow<PeriodEntity?> = accountDao.observeCurrentPeriod()
    val grades: Flow<List<GradeEntity>> = gradeDao.observeCurrentPeriod()
    val allGrades: Flow<List<GradeEntity>> = gradeDao.observeAll()
    val readGrades: Flow<Set<Int>> = gradeReadDao.observeAll().map { it.toSet() }
    val readUpdates: Flow<Set<String>> = notifiedDao.observeKeys(REVIEWED_UPDATES).map { it.toSet() }
    val attendance: Flow<List<AttendanceEntity>> = attendanceDao.observeAll()
    val syncStatus: Flow<List<SyncStatusEntity>> = syncStatusDao.observeAll()
    val periods: Flow<List<PeriodEntity>> = accountDao.observePeriods()
    val exams: Flow<List<ExamEntity>> = examDao.observeAll()
    val daysOff: Flow<List<DayOffEntity>> = dayOffDao.observeAll()
    val schoolInfo: Flow<List<SchoolInfoEntity>> = schoolInfoDao.observeAll()
    val teachers: Flow<List<TeacherEntity>> = teacherDao.observeAll()
    val allPresenceMonths: Flow<List<PresenceMonthEntity>> = presenceMonthDao.observeAll()

    fun lessons(from: LocalDate, to: LocalDate): Flow<List<LessonEntity>> = lessonDao.observeBetween(from, to)

    fun gradesFor(periodId: Int): Flow<List<GradeEntity>> = gradeDao.observeForPeriod(periodId)

    fun termSummaries(periodId: Int): Flow<List<TermSummaryEntity>> = termSummaryDao.observeForPeriod(periodId)

    fun behaviour(periodId: Int): Flow<List<BehaviourGradeEntity>> = behaviourGradeDao.observeForPeriod(periodId)

    fun presenceMonths(periodId: Int): Flow<List<PresenceMonthEntity>> = presenceMonthDao.observeForPeriod(periodId)

    fun luckyNumber(day: LocalDate): Flow<Int?> = luckyNumberDao.observe(day)

    /**
     * Stores an account that [AccountManager] registered. It clears the tables first, so replacing
     * sample data stays in one path; on a new empty file that is harmless.
     */
    suspend fun pairedWith(account: Account, tenantUrl: String) {
        exclusive {
            check(!closed) { "The repository is closed" }
            database.withTransaction {
                clearTables()
                accountDao.update(account.toEntity(tenantUrl), account.toPeriodEntities())
            }
        }
    }

    suspend fun loadSampleData() = exclusive {
        if (closed) return@exclusive
        val sample = SampleData(LocalDate.now(clock))
        database.withTransaction {
            clearTables()
            accountDao.update(sample.account, sample.periods)
            database.journalDao().save(sample.journal)
            gradeDao.upsert(sample.grades)
            lessonDao.upsert(sample.lessons)
            attendanceDao.upsert(sample.attendance)
            termSummaryDao.upsert(sample.termSummaries)
            behaviourGradeDao.upsert(sample.behaviour)
            examDao.upsert(sample.exams)
            luckyNumberDao.upsert(sample.luckyNumbers)
            dayOffDao.upsert(sample.daysOff)
            presenceMonthDao.upsert(sample.presenceMonths)
            SyncDomain.entries.forEach { syncStatusDao.recordSuccess(it, clock.instant()) }
        }
    }

    /** Read marks sit in their own table, so a sync that replaces a period's grades leaves them. */
    suspend fun markGradesRead(ids: Collection<Int>) = localLock.withLock {
        if (!closed) gradeReadDao.insert(ids.map(::GradeReadEntity))
    }

    /**
     * Waits for a running sync, which would otherwise write its rows back after the wipe. A caller
     * that keeps the key (an account being removed, not the device) passes [forgetKey] false.
     */
    suspend fun signOut(forgetKey: Boolean = true) = exclusive {
        if (closed) return@exclusive
        val wasSample = accountDao.account()?.isSample ?: true
        database.withTransaction { clearTables() }
        if (!wasSample && forgetKey) remote.forgetDevice()
    }

    /**
     * Waits for a running sync or month load, then turns every later write into a no-op (pairedWith
     * throws), so the database can be deleted without a late write reopening it.
     */
    suspend fun close() = exclusive { closed = true }

    /** Refreshes every domain. A call made while one is already running returns straight away. */
    suspend fun sync() {
        syncWithOutcome()
    }

    /** The same as [sync], for a caller that has to tell a sync that failed from one that never ran. */
    suspend fun syncWithOutcome(): SyncOutcome {
        if (closed) return SyncOutcome.Skipped
        // Only a sync may drop a sync. A month load is short, and a dropped refresh would never rerun.
        if (loadingMonth) syncLock.lock() else if (!syncLock.tryLock()) return SyncOutcome.Dropped
        // close() may have won the lock while this call waited or raced the tryLock.
        if (closed) {
            syncLock.unlock()
            return SyncOutcome.Skipped
        }
        syncing.value = true
        try {
            val cached = accountDao.account()
            if (cached == null || cached.isSample) return SyncOutcome.Skipped
            accountSync.run(cached)
            return finishedOutcome(ChangeKind.entries.mapNotNull { it.domain }.map { syncStatusDao.get(it) })
        } finally {
            syncing.value = false
            syncLock.unlock()
        }
    }

    /**
     * What is new since the last call, for the [enabled] kinds. Run it after a [sync]. A kind left out
     * forgets what it knew. No check runs while notifications are off, so whoever turns them off must
     * call this with nothing enabled for every account, or turning them on again would flood.
     */
    suspend fun markUpdatesRead(keys: Collection<String>) = localLock.withLock {
        if (!closed && keys.isNotEmpty()) notifiedDao.insert(keys.map { NotifiedEntity(REVIEWED_UPDATES, it) })
    }

    suspend fun markDiaryRead(gradeIds: Set<Int>, keys: Set<String>) = localLock.withLock {
        if (!closed && (gradeIds.isNotEmpty() || keys.isNotEmpty())) {
            database.withTransaction {
                if (gradeIds.isNotEmpty()) gradeReadDao.insert(gradeIds.map(::GradeReadEntity))
                if (keys.isNotEmpty()) notifiedDao.insert(keys.map { NotifiedEntity(REVIEWED_UPDATES, it) })
            }
        }
    }

    /** What is new since the last call. Fetches the shelves that only a background check needs, as no sync loads them. */
    suspend fun collectChanges(enabled: Set<ChangeKind>): List<Changes> {
        enabled.mapNotNull { it.shelf }.filter { it != Shelf.Inbox }.forEach { shelf ->
            // Any of these can be closed to an account while the rest of the diary works.
            try {
                journal.refresh(shelf)
            } catch (_: IOException) {
            } catch (_: HebeException) {
            }
        }
        return syncLock.withLock { if (closed) emptyList() else changeDetector.run(enabled) }
    }

    /** Loads a month outside the regular sync. Waits for a running one, so a sign-out cannot race it. */
    suspend fun ensureMonth(month: YearMonth): Boolean {
        if (closed) return true
        return syncLock.withLock { loadMonthLocked(month) }
    }

    private suspend fun loadMonthLocked(month: YearMonth): Boolean {
        if (closed) return true
        loadingMonth = true
        return try {
            val cached = accountDao.account()
            cached == null || cached.isSample || accountSync.loadMonth(cached, month)
        } finally {
            loadingMonth = false
        }
    }

    private suspend fun clearTables() {
        accountDao.deleteAccount()
        accountDao.deletePeriods()
        gradeDao.deleteAll()
        lessonDao.deleteAll()
        attendanceDao.deleteAll()
        syncStatusDao.deleteAll()
        termSummaryDao.deleteAll()
        behaviourGradeDao.deleteAll()
        examDao.deleteAll()
        luckyNumberDao.deleteAll()
        dayOffDao.deleteAll()
        presenceMonthDao.deleteAll()
        schoolInfoDao.deleteAll()
        teacherDao.deleteAll()
        gradeReadDao.deleteAll()
        notifiedDao.deleteAll()
        database.journalDao().deleteAll()
        database.journalDao().clearFlags()
    }
}

private const val REVIEWED_UPDATES = "reviewed_updates"
