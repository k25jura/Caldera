package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.takesPlace
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface TodayHero {
    data class Current(val lesson: LessonEntity) : TodayHero
    data class Next(val lesson: LessonEntity) : TodayHero
    data class Finished(val next: LessonEntity?) : TodayHero
    data class NoLessons(val next: LessonEntity?) : TodayHero
    data class Holiday(val name: String, val next: LessonEntity?) : TodayHero
    data object Empty : TodayHero
}

enum class TodayChip { Lessons, Tests, NewGrades, Attendance, Changes }

data class TodayUiState(
    val date: LocalDate,
    val hero: TodayHero,
    val luckyNumber: Int?,
    val lessons: List<LessonEntity>,
    val tests: List<ExamEntity>,
    val newGrades: List<GradeEntity>,
    val attendance: List<AttendanceEntity>,
    val changes: List<LessonEntity>,
    val lessonIndex: Map<Pair<LocalDate, Int>, LessonEntity> = emptyMap(),
) {
    val chips: List<TodayChip>
        get() = TodayChip.entries.filter { count(it) > 0 }

    fun count(chip: TodayChip): Int = when (chip) {
        TodayChip.Lessons -> lessons.size
        TodayChip.Tests -> tests.size
        TodayChip.NewGrades -> newGrades.size
        TodayChip.Attendance -> attendance.size
        TodayChip.Changes -> changes.size
    }

    fun lessonFor(row: AttendanceEntity): LessonEntity? = row.position?.let { lessonIndex[row.date to it] }
}

// Grade dates have no time of day, so "new" means recent rather than since the last visit.
private const val RECENT_DAYS = 7L
private const val UPCOMING_DAYS = 14L

fun todayUiState(
    lessons: List<LessonEntity>,
    grades: List<GradeEntity>,
    exams: List<ExamEntity>,
    attendance: List<AttendanceEntity>,
    daysOff: List<DayOffEntity>,
    luckyNumber: Int?,
    now: LocalDateTime,
): TodayUiState {
    val today = now.toLocalDate()
    val upcoming = lessons.filterNot { it.isOver(now) }.sortedWith(compareBy({ it.date }, { it.position }))
    val hero = hero(lessons, upcoming, daysOff, now)
    val heroLesson = (hero as? TodayHero.Current)?.lesson ?: (hero as? TodayHero.Next)?.lesson
    val oldestRecent = today.minusDays(RECENT_DAYS)
    val lastUpcoming = today.plusDays(UPCOMING_DAYS - 1)

    return TodayUiState(
        date = today,
        hero = hero,
        luckyNumber = luckyNumber,
        lessons = upcoming.filter { it.date == today && it != heroLesson },
        tests = exams.filter { it.deadline in today..lastUpcoming }.sortedWith(compareBy({ it.deadline }, { it.id })),
        newGrades = grades
            .filter { grade -> grade.createdAt?.let { it >= oldestRecent } == true }
            .sortedWith(compareByDescending<GradeEntity> { it.createdAt }.thenByDescending { it.id }),
        attendance = attendance
            .filter { it.date >= oldestRecent && it.status != AttendanceStatus.Present && it.status != AttendanceStatus.Unmarked }
            .sortedWith(compareByDescending<AttendanceEntity> { it.date }.thenBy { it.position }),
        changes = lessons
            .filter { it.date in today..lastUpcoming && it.status != LessonStatus.Planned }
            .sortedWith(compareBy({ it.date }, { it.position })),
        lessonIndex = lessons.associateBy { it.date to it.position },
    )
}

private fun hero(
    lessons: List<LessonEntity>,
    upcoming: List<LessonEntity>,
    daysOff: List<DayOffEntity>,
    now: LocalDateTime,
): TodayHero {
    val today = now.toLocalDate()
    val next = upcoming.firstOrNull { it.takesPlace }
    val hadLessons = lessons.any { it.date == today && it.takesPlace }
    val holiday = daysOff.firstOrNull { today in it.start..it.end }
    return when {
        holiday != null && !hadLessons -> TodayHero.Holiday(holiday.name, next)
        next?.date == today && next.startTime?.let { it <= now.toLocalTime() } == true -> TodayHero.Current(next)
        next?.date == today -> TodayHero.Next(next)
        hadLessons -> TodayHero.Finished(next)
        lessons.isEmpty() -> TodayHero.Empty
        else -> TodayHero.NoLessons(next)
    }
}

fun shownChip(saved: TodayChip?, chips: List<TodayChip>): TodayChip? = saved?.takeIf { it in chips } ?: chips.firstOrNull()

/** A lesson with no end time has no moment to finish at, so it lasts its whole day. */
private fun LessonEntity.isOver(now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    return when {
        date != today -> date < today
        else -> endTime?.let { it <= now.toLocalTime() } == true
    }
}
