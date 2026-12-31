package io.github.expressivevulcan.data.db

import androidx.room.ColumnInfo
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
    val constituentId: Int? = null,
    val schoolShort: String? = null,
    val schoolAddress: String? = null,
    val schoolPatron: String? = null,
    val pupilNumber: Int? = null,
    val journalStart: LocalDate? = null,
    val journalEnd: LocalDate? = null,
    @ColumnInfo(defaultValue = "") val educators: List<String> = emptyList(),
    val loginId: Int? = null,
    val loginRole: String? = null,
    val schoolTopic: String? = null,
    val constituentName: String? = null,
    val constituentAddress: String? = null,
    val constituentPatron: String? = null,
    val boxKey: String? = null,
    val boxName: String? = null,
    val pupilLoginId: Int? = null,
    val questionnaireRoot: String? = null,
)

@Entity(tableName = "period")
data class PeriodEntity(
    @PrimaryKey val id: Int,
    val number: Int?,
    val isCurrent: Boolean,
    val start: LocalDate?,
    val end: LocalDate?,
    val level: Int? = null,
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
    /** Null when the teacher set no colour. */
    val color: Int? = null,
    val categoryCode: String? = null,
    val modifiedAt: LocalDate? = null,
    /** What this grade was before a correction. The row's other fields are the correction's. */
    val replacedContent: String? = null,
    /** The percent the teacher entered with the grade, as `87%`, or null when there was none. */
    val percent: String? = null,
)

/** [Changed] is only for a change type this client does not know. */
enum class LessonStatus { Planned, Cancelled, Substituted, Moved, MovedHere, Changed }

/**
 * Keyed with the slot because a lesson moved within one day has a row in each, and with the change
 * because a split lesson is two rows of one lesson, differing in nothing else.
 */
@Entity(tableName = "lesson", primaryKeys = ["id", "date", "position", "changeId"], indices = [Index("date")])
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
    /** The group a change applies to, which can differ from [groupName]. */
    val changeGroup: String? = null,
    val movedTo: LocalDate? = null,
    val movedFrom: LocalDate? = null,
    /** 0 for a lesson with no change. */
    @ColumnInfo(defaultValue = "0") val changeId: Int = 0,
    /** The subject on the plan, kept only when a substitute replaces it. */
    val plannedSubject: String? = null,
    /** The name of a school trip, from the reason a class is absent. */
    val tripName: String? = null,
)

/** Grade ids the pupil has seen. Survives syncs, which replace the grades themselves. */
@Entity(tableName = "grade_read")
data class GradeReadEntity(@PrimaryKey val gradeId: Int)

/** A school announcement. [id] is the server's, so a sync replaces the table. */
@Entity(tableName = "school_info")
data class SchoolInfoEntity(
    @PrimaryKey val id: Int,
    val topic: String,
    val content: String,
    val date: LocalDate?,
    val modifiedAt: Instant?,
)

/** School-wide, not only this pupil's teachers. [id] is the server's. */
@Entity(tableName = "teacher")
data class TeacherEntity(
    @PrimaryKey val id: Int,
    val name: String?,
    val surname: String?,
    val displayName: String?,
    val description: String?,
)

/** What a notification has already announced, so a sync that sees it again stays quiet. */
@Entity(tableName = "notified", primaryKeys = ["domain", "key"])
data class NotifiedEntity(val domain: String, val key: String, val snapshot: String? = null)

/** False when the pupil should not expect this lesson in this slot. */
val LessonEntity.takesPlace: Boolean
    get() = status != LessonStatus.Cancelled && status != LessonStatus.Moved

/** What a row calls the lesson: the trip's name when it is one, else the subject. */
val LessonEntity.title: String?
    get() = tripName ?: subjectName

/** A trip is sent as a cancelled lesson, so only a lesson that is neither a trip nor taking place is struck out. */
val LessonEntity.isStruckOut: Boolean
    get() = !takesPlace && tripName == null

enum class AttendanceStatus { Present, Absent, Excused, Late, ExcusedLate, Exempt, SchoolReason, Other, Unmarked }

/** Excused or not. VULCAN counts an exemption and a school reason apart from absences, and so does the app. */
val AttendanceStatus.isAbsence: Boolean
    get() = this == AttendanceStatus.Absent || this == AttendanceStatus.Excused

@Entity(tableName = "attendance", primaryKeys = ["id", "date"], indices = [Index("date")])
data class AttendanceEntity(
    val id: Int,
    val date: LocalDate,
    val position: Int?,
    val subjectName: String?,
    val topic: String?,
    val teacherName: String?,
    val presenceName: String?,
    val presenceSymbol: String?,
    val status: AttendanceStatus,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val groupName: String? = null,
    val observedChangeOn: LocalDate? = null,
    val lessonClassId: Int? = null,
    val justificationStatus: Int? = null,
)

/** A subject's result for a term, joined from VULCAN's summary and average endpoints. */
@Entity(tableName = "term_summary", primaryKeys = ["periodId", "subjectId"])
data class TermSummaryEntity(
    val periodId: Int,
    val subjectId: Int,
    val subjectName: String,
    val position: Int,
    val proposed: String?,
    val final: String?,
    val average: Double?,
)

@Entity(tableName = "behaviour_grade", indices = [Index("periodId")])
data class BehaviourGradeEntity(
    @PrimaryKey val id: Int,
    val periodId: Int,
    val content: String,
    val columnName: String?,
    val comment: String?,
    val teacherName: String?,
    val createdAt: LocalDate?,
    val positive: Boolean? = null,
)

@Entity(tableName = "exam", indices = [Index("deadline")])
data class ExamEntity(
    @PrimaryKey val id: Int,
    val subjectName: String,
    val type: String,
    val description: String,
    val deadline: LocalDate,
    val createdAt: LocalDate?,
    val modifiedAt: LocalDate?,
    val teacherName: String?,
)

@Entity(tableName = "lucky_number")
data class LuckyNumberEntity(
    @PrimaryKey val day: LocalDate,
    val number: Int,
)

@Entity(tableName = "day_off")
data class DayOffEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val start: LocalDate,
    val end: LocalDate,
)

@Entity(tableName = "presence_month", primaryKeys = ["periodId", "month"])
data class PresenceMonthEntity(
    val periodId: Int,
    val month: Int,
    val percentage: Double?,
    val absences: Int,
    val absencesJustified: Int,
    val lateArrivals: Int,
    val lateArrivalsJustified: Int,
    val exemptions: Int,
    val absencesDueToSchool: Int,
)

enum class SyncDomain {
    Grades,
    TermGrades,
    Behaviour,
    Timetable,
    Attendance,
    AttendanceStats,
    Exams,
    LuckyNumber,
    DaysOff,
    SchoolInfo,
    Teachers,
}

enum class SyncFailure { Network, ServerBusy, BadResponse, DeviceNotPaired, AppUnsupported, Rejected }

/** Kept in Room so "last updated" and the reason for a failure survive restarts and show offline. */
@Entity(tableName = "sync_status")
data class SyncStatusEntity(
    @PrimaryKey val domain: SyncDomain,
    val lastSuccessAt: Instant?,
    val failure: SyncFailure?,
    val failureDetail: String?,
)

/** An assembly or a school event is marked as a lesson with no subject, and the register calls it by its topic. */
val AttendanceEntity.title: String?
    get() = subjectName?.takeIf { it.isNotBlank() } ?: topic?.trim()?.removeSuffix(".")?.takeIf { it.isNotBlank() }

/** The topic, unless [title] already says it. */
val AttendanceEntity.lessonTopic: String?
    get() = topic?.takeUnless { subjectName.isNullOrBlank() }
