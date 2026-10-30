package io.github.expressivevulcan.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** The one signed-in pupil. Pairing replaces every table, so no other row carries a pupil id. */
@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey val pupilId: Int,
    val pupilName: String,
    val schoolName: String?,
    val classDisplay: String?,
    val unitId: Int,
    val unitSymbol: String,
    val restUrl: String,
    val tenantUrl: String,
    val isSample: Boolean,
)

@Entity(tableName = "period")
data class PeriodEntity(
    @PrimaryKey val id: Int,
    val number: Int?,
    val isCurrent: Boolean,
    val start: LocalDate?,
    val end: LocalDate?,
)

@Entity(tableName = "grade", indices = [Index("periodId")])
data class GradeEntity(
    @PrimaryKey val id: Int,
    val periodId: Int,
    val subjectId: Int,
    val subjectName: String,
    val content: String,
    val value: Double?,
    val weight: Double,
    val columnName: String,
    val categoryName: String?,
    val comment: String?,
    val teacherName: String?,
    val createdAt: LocalDate?,
)

enum class LessonStatus { Planned, Changed, Cancelled }

/** Keyed with the date because the references do not promise a schedule id is unique per day. */
@Entity(tableName = "lesson", primaryKeys = ["id", "date"], indices = [Index("date")])
data class LessonEntity(
    val id: Int,
    val date: LocalDate,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val position: Int,
    val subjectName: String?,
    val teacherName: String?,
    val room: String?,
    val groupName: String?,
    val status: LessonStatus,
    val note: String?,
)

enum class AttendanceStatus { Present, Absent, Excused, Late, Other, Unmarked }

@Entity(tableName = "attendance", primaryKeys = ["id", "date"], indices = [Index("date")])
data class AttendanceEntity(
    val id: Int,
    val date: LocalDate,
    val lessonNumber: Int?,
    val subjectName: String?,
    val topic: String?,
    val teacherName: String?,
    val presenceName: String?,
    val presenceSymbol: String?,
    val status: AttendanceStatus,
)

enum class SyncDomain { Grades, Timetable, Attendance }

enum class SyncFailure { Network, ServerBusy, BadResponse, DeviceNotPaired, AppUnsupported, Rejected }

/** Kept in Room so "last updated" and the reason for a failure survive restarts and show offline. */
@Entity(tableName = "sync_status")
data class SyncStatusEntity(
    @PrimaryKey val domain: SyncDomain,
    val lastSuccessAt: Instant?,
    val failure: SyncFailure?,
    val failureDetail: String?,
)
