package io.github.expressivevulcan.data.db

import androidx.room.Dao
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

    @Upsert
    suspend fun upsertAccount(account: AccountEntity)

    @Upsert
    suspend fun upsertPeriods(periods: List<PeriodEntity>)

    @Query("DELETE FROM account")
    suspend fun deleteAccount()

    @Query("DELETE FROM period")
    suspend fun deletePeriods()

    @Transaction
    suspend fun replace(account: AccountEntity, periods: List<PeriodEntity>) {
        deleteAccount()
        deletePeriods()
        upsertAccount(account)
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

    @Query("SELECT * FROM attendance ORDER BY date DESC, lessonNumber DESC")
    fun observeAll(): Flow<List<AttendanceEntity>>

    @Upsert
    suspend fun upsert(rows: List<AttendanceEntity>)

    @Query("DELETE FROM attendance WHERE date BETWEEN :from AND :to")
    suspend fun deleteBetween(from: LocalDate, to: LocalDate)

    @Query("DELETE FROM attendance")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceBetween(from: LocalDate, to: LocalDate, rows: List<AttendanceEntity>) {
        deleteBetween(from, to)
        upsert(rows)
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
