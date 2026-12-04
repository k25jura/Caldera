package io.github.expressivevulcan.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface AccountDao {

    @Query("SELECT * FROM account LIMIT 1")
    fun observeAccount(): Flow<AccountEntity?>

    @Query("SELECT * FROM account LIMIT 1")
    suspend fun account(): AccountEntity?

    @Query("SELECT * FROM period WHERE isCurrent = 1 LIMIT 1")
    fun observeCurrentPeriod(): Flow<PeriodEntity?>

    @Query("SELECT * FROM period ORDER BY id")
    suspend fun periods(): List<PeriodEntity>

    @Query("SELECT * FROM period ORDER BY id")
    fun observePeriods(): Flow<List<PeriodEntity>>

    @Upsert
    suspend fun upsertAccount(account: AccountEntity)

    @Upsert
    suspend fun upsertPeriods(periods: List<PeriodEntity>)

    @Query("DELETE FROM account")
    suspend fun deleteAccount()

    @Query("DELETE FROM period")
    suspend fun deletePeriods()

    @Query("UPDATE period SET isCurrent = 0")
    suspend fun clearCurrentPeriod()

    /**
     * Keeps terms VULCAN no longer lists: it may list only the current one, and their grades must
     * stay. An answer listing none leaves the current term alone, or every kept grade would hide.
     */
    @Transaction
    suspend fun update(account: AccountEntity, periods: List<PeriodEntity>) {
        deleteAccount()
        upsertAccount(account)
        if (periods.isNotEmpty()) clearCurrentPeriod()
        upsertPeriods(periods)
    }
}

@Dao
interface GradeDao {

    @Query(
        """
        SELECT grade.* FROM grade
        INNER JOIN period ON period.id = grade.periodId
        WHERE period.isCurrent = 1
        ORDER BY grade.subjectName, grade.createdAt DESC, grade.id DESC
        """,
    )
    fun observeCurrentPeriod(): Flow<List<GradeEntity>>

    @Query("SELECT * FROM grade WHERE periodId = :periodId ORDER BY subjectName, createdAt DESC, id DESC")
    fun observeForPeriod(periodId: Int): Flow<List<GradeEntity>>

    @Query("SELECT * FROM grade ORDER BY subjectName, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<GradeEntity>>

    @Query("SELECT * FROM grade ORDER BY id")
    suspend fun all(): List<GradeEntity>

    @Upsert
    suspend fun upsert(grades: List<GradeEntity>)

    @Query("DELETE FROM grade WHERE periodId = :periodId")
    suspend fun deleteForPeriod(periodId: Int)

    @Query("DELETE FROM grade")
    suspend fun deleteAll()

    /** Atomic, so a grade removed on the server disappears and the list never reads half-written. */
    @Transaction
    suspend fun replaceForPeriod(periodId: Int, grades: List<GradeEntity>) {
        deleteForPeriod(periodId)
        upsert(grades)
    }
}

@Dao
interface LessonDao {

    @Query("SELECT * FROM lesson WHERE date BETWEEN :from AND :to ORDER BY date, position, startTime")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lesson WHERE date >= :day ORDER BY date, position, startTime")
    suspend fun from(day: LocalDate): List<LessonEntity>

    @Query("SELECT DISTINCT groupName FROM lesson WHERE groupName IS NOT NULL")
    suspend fun groupNames(): List<String>

    @Upsert
    suspend fun upsert(lessons: List<LessonEntity>)

    @Query("DELETE FROM lesson WHERE date BETWEEN :from AND :to")
    suspend fun deleteBetween(from: LocalDate, to: LocalDate)

    @Query("DELETE FROM lesson")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceBetween(from: LocalDate, to: LocalDate, lessons: List<LessonEntity>) {
        deleteBetween(from, to)
        upsert(lessons)
    }
}

@Dao
interface AttendanceDao {

    @Query("SELECT * FROM attendance ORDER BY date DESC, position DESC")
    fun observeAll(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance ORDER BY date, position")
    suspend fun all(): List<AttendanceEntity>

    @Query("SELECT * FROM attendance WHERE date BETWEEN :from AND :to")
    suspend fun between(from: LocalDate, to: LocalDate): List<AttendanceEntity>

    @Upsert
    suspend fun upsert(rows: List<AttendanceEntity>)

    @Query("DELETE FROM attendance WHERE date BETWEEN :from AND :to")
    suspend fun deleteBetween(from: LocalDate, to: LocalDate)

    @Query("DELETE FROM attendance")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceBetween(
        from: LocalDate,
        to: LocalDate,
        rows: List<AttendanceEntity>,
        observedOn: LocalDate? = null,
        markNewRows: Boolean = false,
    ) {
        val previous = between(from, to).associateBy { it.id to it.date }
        val updated = rows.map { row ->
            val before = previous[row.id to row.date]
            val changedOn = when {
                before?.copy(observedChangeOn = null) == row -> before.observedChangeOn
                before != null || markNewRows -> observedOn
                else -> null
            }
            row.copy(observedChangeOn = changedOn)
        }
        deleteBetween(from, to)
        upsert(updated)
    }
}

@Dao
interface SyncStatusDao {

    @Query("SELECT * FROM sync_status ORDER BY domain")
    fun observeAll(): Flow<List<SyncStatusEntity>>

    @Query("SELECT * FROM sync_status WHERE domain = :domain")
    suspend fun get(domain: SyncDomain): SyncStatusEntity?

    @Upsert
    suspend fun upsert(status: SyncStatusEntity)

    @Query("DELETE FROM sync_status")
    suspend fun deleteAll()

    suspend fun recordSuccess(domain: SyncDomain, at: Instant) =
        upsert(SyncStatusEntity(domain, lastSuccessAt = at, failure = null, failureDetail = null))

    /** Keeps [SyncStatusEntity.lastSuccessAt], which is what tells the UI how stale the cache is. */
    @Transaction
    suspend fun recordFailure(domain: SyncDomain, failure: SyncFailure, detail: String?) =
        upsert(SyncStatusEntity(domain, get(domain)?.lastSuccessAt, failure, detail))
}

@Dao
interface TermSummaryDao {

    @Query("SELECT * FROM term_summary WHERE periodId = :periodId ORDER BY position, subjectName")
    fun observeForPeriod(periodId: Int): Flow<List<TermSummaryEntity>>

    @Upsert
    suspend fun upsert(rows: List<TermSummaryEntity>)

    @Query("DELETE FROM term_summary WHERE periodId = :periodId")
    suspend fun deleteForPeriod(periodId: Int)

    @Query("DELETE FROM term_summary")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceForPeriod(periodId: Int, rows: List<TermSummaryEntity>) {
        deleteForPeriod(periodId)
        upsert(rows)
    }
}

@Dao
interface BehaviourGradeDao {

    @Query("SELECT * FROM behaviour_grade WHERE periodId = :periodId ORDER BY createdAt DESC, id DESC")
    fun observeForPeriod(periodId: Int): Flow<List<BehaviourGradeEntity>>

    @Upsert
    suspend fun upsert(rows: List<BehaviourGradeEntity>)

    @Query("DELETE FROM behaviour_grade")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<BehaviourGradeEntity>) {
        deleteAll()
        upsert(rows)
    }
}

@Dao
interface PresenceMonthDao {

    @Query("SELECT * FROM presence_month WHERE periodId = :periodId ORDER BY month")
    fun observeForPeriod(periodId: Int): Flow<List<PresenceMonthEntity>>

    @Query("SELECT * FROM presence_month ORDER BY periodId, month")
    fun observeAll(): Flow<List<PresenceMonthEntity>>

    @Upsert
    suspend fun upsert(rows: List<PresenceMonthEntity>)

    @Query("DELETE FROM presence_month WHERE periodId = :periodId")
    suspend fun deleteForPeriod(periodId: Int)

    @Query("DELETE FROM presence_month")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceForPeriod(periodId: Int, rows: List<PresenceMonthEntity>) {
        deleteForPeriod(periodId)
        upsert(rows)
    }
}

@Dao
interface ExamDao {

    @Query("SELECT * FROM exam ORDER BY deadline, id")
    fun observeAll(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exam ORDER BY id")
    suspend fun all(): List<ExamEntity>

    @Upsert
    suspend fun upsert(rows: List<ExamEntity>)

    @Query("DELETE FROM exam")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<ExamEntity>) {
        deleteAll()
        upsert(rows)
    }
}

@Dao
interface DayOffDao {

    @Query("SELECT * FROM day_off ORDER BY start, id")
    fun observeAll(): Flow<List<DayOffEntity>>

    @Upsert
    suspend fun upsert(rows: List<DayOffEntity>)

    @Query("DELETE FROM day_off")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<DayOffEntity>) {
        deleteAll()
        upsert(rows)
    }
}

@Dao
interface GradeReadDao {

    @Query("SELECT gradeId FROM grade_read")
    fun observeAll(): Flow<List<Int>>

    @Query("SELECT gradeId FROM grade_read")
    suspend fun ids(): List<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<GradeReadEntity>)

    @Query("DELETE FROM grade_read")
    suspend fun deleteAll()
}

@Dao
interface SchoolInfoDao {

    @Query("SELECT * FROM school_info ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<SchoolInfoEntity>>

    @Upsert
    suspend fun upsert(rows: List<SchoolInfoEntity>)

    @Query("DELETE FROM school_info")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<SchoolInfoEntity>) {
        deleteAll()
        upsert(rows)
    }
}

@Dao
interface TeacherDao {

    @Query("SELECT * FROM teacher ORDER BY surname, name, id")
    fun observeAll(): Flow<List<TeacherEntity>>

    @Upsert
    suspend fun upsert(rows: List<TeacherEntity>)

    @Query("DELETE FROM teacher")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<TeacherEntity>) {
        deleteAll()
        upsert(rows)
    }
}

@Dao
interface NotifiedDao {

    @Query("SELECT `key` FROM notified WHERE domain = :domain")
    fun observeKeys(domain: String): Flow<List<String>>

    @Query("SELECT `key` FROM notified WHERE domain = :domain")
    suspend fun keys(domain: String): List<String>

    @Query("SELECT * FROM notified WHERE domain = :domain")
    suspend fun records(domain: String): List<NotifiedEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM notified)")
    suspend fun hasAny(): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<NotifiedEntity>)

    @Upsert
    suspend fun upsert(rows: List<NotifiedEntity>)

    @Query("DELETE FROM notified WHERE domain = :domain AND `key` IN (:keys)")
    suspend fun deleteKeys(domain: String, keys: List<String>)

    @Query("DELETE FROM notified WHERE domain = :domain")
    suspend fun deleteDomain(domain: String)

    @Query("DELETE FROM notified")
    suspend fun deleteAll()
}

@Dao
interface LuckyNumberDao {

    @Query("SELECT number FROM lucky_number WHERE day = :day")
    fun observe(day: LocalDate): Flow<Int?>

    @Upsert
    suspend fun upsert(rows: List<LuckyNumberEntity>)

    @Query("DELETE FROM lucky_number")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rows: List<LuckyNumberEntity>) {
        deleteAll()
        upsert(rows)
    }
}
