package io.github.expressivevulcan.ui.home

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

data class SubjectGrades(val name: String, val grades: List<GradeEntity>)

data class TimetableDay(val date: LocalDate, val lessons: List<LessonEntity>)

data class AttendanceDay(val date: LocalDate, val rows: List<AttendanceEntity>)

data class AttendanceSummary(
    /** Null until a lesson is marked: nothing recorded is not the same as 0% attendance. */
    val percent: Double?,
    val present: Int,
    val late: Int,
    val absent: Int,
    val excused: Int,
    val days: List<AttendanceDay>,
)

data class HomeUiState(
    val pupilName: String,
    val subtitle: String?,
    val isSample: Boolean,
    val isSyncing: Boolean,
    val lastSyncedAt: Instant?,
    val failure: SyncFailure?,
    val failureDetail: String?,
    val subjects: List<SubjectGrades>,
    val days: List<TimetableDay>,
    val selectedDay: TimetableDay?,
    val attendance: AttendanceSummary,
)

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data object SignOut : HomeEvent
    data class SelectDay(val date: LocalDate) : HomeEvent
}

// Most urgent first: what the pupil must act on outranks what will pass by itself.
private val FAILURE_PRIORITY = listOf(
    SyncFailure.DeviceNotPaired,
    SyncFailure.AppUnsupported,
    SyncFailure.BadResponse,
    SyncFailure.Rejected,
    SyncFailure.ServerBusy,
    SyncFailure.Network,
)

fun homeUiState(
    account: AccountEntity,
    grades: List<GradeEntity>,
    lessons: List<LessonEntity>,
    attendance: List<AttendanceEntity>,
    statuses: List<SyncStatusEntity>,
    isSyncing: Boolean,
    selectedDate: LocalDate?,
    today: LocalDate,
): HomeUiState {
    val days = lessons.groupBy { it.date }.map { (date, rows) -> TimetableDay(date, rows) }
    val worstFailure = statuses.filter { it.failure != null }.minByOrNull { FAILURE_PRIORITY.indexOf(it.failure) }

    return HomeUiState(
        pupilName = account.pupilName,
        subtitle = listOfNotNull(account.classDisplay, account.schoolName).joinToString(" · ").ifEmpty { null },
        isSample = account.isSample,
        isSyncing = isSyncing,
        lastSyncedAt = oldestSync(statuses),
        failure = worstFailure?.failure,
        failureDetail = worstFailure?.failureDetail,
        subjects = grades.toSubjects(),
        days = days,
        selectedDay = days.firstOrNull { it.date == selectedDate }
            ?: days.firstOrNull { it.date >= today }
            ?: days.lastOrNull(),
        attendance = attendance.toSummary(),
    )
}

private fun List<GradeEntity>.toSubjects(): List<SubjectGrades> {
    val polish = Collator.getInstance(Locale.forLanguageTag("pl"))
    return groupBy { it.subjectName }
        .map { (name, rows) -> SubjectGrades(name, rows) }
        .sortedWith(compareBy(polish) { it.name })
}

/** The oldest domain, so a label reading "updated 08:00" is true of everything on screen. */
private fun oldestSync(statuses: List<SyncStatusEntity>): Instant? {
    if (statuses.isEmpty() || statuses.any { it.lastSuccessAt == null }) return null
    return statuses.mapNotNull { it.lastSuccessAt }.min()
}

private fun List<AttendanceEntity>.toSummary(): AttendanceSummary {
    val counts = groupingBy { it.status }.eachCount()
    val present = counts[AttendanceStatus.Present] ?: 0
    val late = counts[AttendanceStatus.Late] ?: 0
    val absent = counts[AttendanceStatus.Absent] ?: 0
    val excused = counts[AttendanceStatus.Excused] ?: 0
    val marked = present + late + absent + excused

    return AttendanceSummary(
        percent = if (marked > 0) (present + late) * PERCENT / marked else null,
        present = present,
        late = late,
        absent = absent,
        excused = excused,
        days = groupBy { it.date }.map { (date, rows) -> AttendanceDay(date, rows) },
    )
}

private const val PERCENT = 100.0
