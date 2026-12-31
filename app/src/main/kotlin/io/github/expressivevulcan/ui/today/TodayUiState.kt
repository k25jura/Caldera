package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.grades.isUnread
import io.github.expressivevulcan.ui.timetable.isOver
import io.github.expressivevulcan.ui.timetable.withEvents
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

sealed interface TodayHero {
    data class Current(val lesson: LessonEntity) : TodayHero
    data class Next(val lesson: LessonEntity) : TodayHero
    data class Finished(val next: LessonEntity?) : TodayHero
    data class NoLessons(val next: LessonEntity?) : TodayHero
    data class Holiday(val next: LessonEntity?) : TodayHero
    data object Empty : TodayHero
}

enum class TodayChip { Lessons, Tests, NewGrades, Attendance, Changes }

data class TodayUiState(
    val date: LocalDate,
    val now: LocalDateTime,
    val hero: TodayHero,
    val luckyNumber: Int?,
    val lessons: List<LessonEntity>,
    val tests: List<ExamEntity>,
    val newGrades: List<GradeEntity>,
    val attendance: List<AttendanceEntity>,
    val changes: List<LessonEntity>,
    val lessonIndex: Map<Pair<LocalDate, Int>, LessonEntity> = emptyMap(),
    /** The name of a day off covering today, for the top bar. */
    val holiday: String? = null,
    val pupilNumber: Int? = null,
    val unreadTests: Set<String> = emptySet(),
    val unreadChanges: Set<String> = emptySet(),
    val unreadAttendance: Set<String> = emptySet(),
) {
    /** Whether today's lucky number is this pupil's own. */
    val isLucky: Boolean
        get() = luckyNumber != null && luckyNumber == pupilNumber

    val chips: List<TodayChip>
        get() = TodayChip.entries.filter { count(it) > 0 }

    fun count(chip: TodayChip): Int = when (chip) {
        TodayChip.Lessons -> lessons.size
        TodayChip.Tests -> tests.size
        TodayChip.NewGrades -> newGrades.size
        TodayChip.Attendance -> attendance.size
        TodayChip.Changes -> changes.size
    }

    // VULCAN gives a test a date and no time, so within a day tests keep the order they were added in.
    val testDays: List<DayGroup<ExamEntity>> = groupByDay(tests, { it.deadline }, compareBy { it.id })

    /** Newest day first, as grades look back rather than ahead. A grade with no date is never new, so it has no day. */
    val gradeDays: List<DayGroup<GradeEntity>> = groupByDay(newGrades, { it.createdAt }, NEWEST_FIRST).asReversed()

    val changeDays: List<DayGroup<LessonEntity>> = groupByDay(changes, { it.date }, compareBy { it.position })
    val attendanceDays: List<DayGroup<AttendanceEntity>> =
        groupByDay(attendance, { it.date }, compareBy(nullsLast()) { it.position }).asReversed()

    fun lessonFor(row: AttendanceEntity): LessonEntity? = row.position?.let { lessonIndex[row.date to it] }
}

private val NEWEST_FIRST = compareByDescending<GradeEntity> { it.createdAt }.thenByDescending { it.id }


/** Today to this Sunday, or the coming Monday to Sunday over a weekend, so past tests stay out. */
fun todayWindow(today: LocalDate): ClosedRange<LocalDate> {
    val start = if (today.dayOfWeek >= DayOfWeek.SATURDAY) today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) else today
    return start..start.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
}

fun todayUiState(
    timetable: List<LessonEntity>,
    grades: List<GradeEntity>,
    exams: List<ExamEntity>,
    attendance: List<AttendanceEntity>,
    daysOff: List<DayOffEntity>,
    luckyNumber: Int?,
    now: LocalDateTime,
    read: Set<Int>,
    pupilNumber: Int? = null,
): TodayUiState {
    val today = now.toLocalDate()
    val lessons = timetable.withEvents(attendance)
    val upcoming = lessons.filterNot { it.isOver(now) }.sortedWith(compareBy({ it.date }, { it.position }))
    val hero = hero(lessons, upcoming, daysOff, now)
    val window = todayWindow(today)
    // Keep a useful timetable after the bell, including on holidays and at the end of term.
    val schedule = upcoming.filter { it.date == today }.ifEmpty {
        val next = upcoming.firstOrNull { it.takesPlace }?.date
        if (next != null) upcoming.filter { it.date == next }
        else lessons.filter { it.date == today }.sortedBy { it.position }
    }

    return TodayUiState(
        date = today,
        now = now,
        hero = hero,
        luckyNumber = luckyNumber,
        lessons = schedule,
        tests = exams.filter { it.deadline in window }.sortedWith(compareBy({ it.deadline }, { it.id })),
        newGrades = grades
            .filter { it.isUnread(read, today) }
            .sortedWith(NEWEST_FIRST),
        attendance = attendance
            .filter { (it.date == today || it.date < today && it.observedChangeOn == today) &&
                it.status != AttendanceStatus.Present && it.status != AttendanceStatus.Unmarked }
            .sortedWith(compareByDescending<AttendanceEntity> { it.date }.thenBy(nullsLast()) { it.position }),
        // Yesterday too, so a change running past midnight stays until it ends, under yesterday's header.
        changes = upcomingChanges(
            lessons.filter { (it.date in window || it.date == today.minusDays(1)) && it.status != LessonStatus.Planned },
            now,
        )
            // A move is two rows: the one on the day it moves to speaks for it, unless that day is past the window.
            .filterNot { it.status == LessonStatus.Moved && it.movedTo?.let { to -> to <= window.endInclusive } == true }
            .sortedWith(compareBy({ it.date }, { it.position })),
        lessonIndex = lessons.associateBy { it.date to it.position },
        holiday = daysOff.firstOrNull { today in it.start..it.end }?.name,
        pupilNumber = pupilNumber,
    )
}

/**
 * Leaves out a change once its lesson has ended, or once its day has passed when it has no end time.
 * An end before the start is past midnight, so a late change stays until then.
 */
fun upcomingChanges(changes: List<LessonEntity>, now: LocalDateTime): List<LessonEntity> =
    changes.filter { lesson -> lesson.changeEnd()?.let { it > now } ?: (lesson.date >= now.toLocalDate()) }

private fun LessonEntity.changeEnd(): LocalDateTime? {
    val end = endTime ?: return null
    val ends = date.atTime(end)
    return if (startTime != null && end < startTime) ends.plusDays(1) else ends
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
        holiday != null && !hadLessons -> TodayHero.Holiday(next)
        next?.date == today && next.startTime?.let { it <= now.toLocalTime() } == true -> TodayHero.Current(next)
        next?.date == today -> TodayHero.Next(next)
        hadLessons -> TodayHero.Finished(next)
        lessons.isEmpty() -> TodayHero.Empty
        else -> TodayHero.NoLessons(next)
    }
}

fun shownChip(saved: TodayChip?, chips: List<TodayChip>): TodayChip? = saved?.takeIf { it in chips } ?: chips.firstOrNull()
