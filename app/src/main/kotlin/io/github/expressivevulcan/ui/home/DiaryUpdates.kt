package io.github.expressivevulcan.ui.home

import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.SchoolInfoEntity
import io.github.expressivevulcan.ui.calendar.DayMarks
import java.time.LocalDate

data class DiaryUpdates(
    val tests: Set<String> = emptySet(),
    val timetable: Set<String> = emptySet(),
    val attendance: Set<String> = emptySet(),
    val behaviour: Set<String> = emptySet(),
    val schoolInfo: Set<String> = emptySet(),
    val grades: Set<Int> = emptySet(),
) {
    val keys get() = tests + timetable + attendance + behaviour + schoolInfo
    val any get() = grades.isNotEmpty() || keys.isNotEmpty()

    operator fun plus(other: DiaryUpdates) = DiaryUpdates(
        tests + other.tests, timetable + other.timetable, attendance + other.attendance,
        behaviour + other.behaviour, schoolInfo + other.schoolInfo, grades + other.grades,
    )

    /** Without everything in [seen], whichever of its sets a key is in: each key names its own kind. */
    operator fun minus(seen: DiaryUpdates): DiaryUpdates {
        val gone = seen.keys
        return DiaryUpdates(tests - gone, timetable - gone, attendance - gone, behaviour - gone, schoolInfo - gone, grades - seen.grades)
    }
}

internal fun AttendanceEntity.reviewKey() = "attendance:$id:$date:${toString().hashCode()}"
internal fun ExamEntity.reviewKey() = "test:$id:${toString().hashCode()}"
internal fun LessonEntity.reviewKey() = "lesson:$id:$date:${toString().hashCode()}"
internal fun BehaviourGradeEntity.reviewKey() = "behaviour:$id:${toString().hashCode()}"
internal fun SchoolInfoEntity.reviewKey() = "school:$id:${toString().hashCode()}"

internal fun Map<LocalDate, DayMarks>.withUnread(dates: Set<LocalDate>): Map<LocalDate, DayMarks> =
    this + dates.associateWith { date -> (get(date) ?: DayMarks()).copy(hasUnread = true) }
