package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import java.time.LocalDateTime

data class NextLesson(
    val lesson: LessonEntity,
    val isInProgress: Boolean,
    val isToday: Boolean,
)

data class TodayUiState(
    val next: NextLesson?,
    val newGrades: List<GradeEntity>,
    val restOfToday: List<LessonEntity>,
)

// Grade dates have no time of day, so "new" means recent rather than since the last visit.
private const val NEW_GRADE_DAYS = 7L
private const val MAX_NEW_GRADES = 3

fun todayUiState(lessons: List<LessonEntity>, grades: List<GradeEntity>, now: LocalDateTime): TodayUiState {
    val today = now.toLocalDate()
    val upcoming = lessons
        .filterNot { it.isOver(now) }
        .sortedWith(compareBy({ it.date }, { it.position }))
    val next = upcoming.firstOrNull { it.status != LessonStatus.Cancelled }
    val oldestNew = today.minusDays(NEW_GRADE_DAYS)

    return TodayUiState(
        next = next?.let {
            NextLesson(
                lesson = it,
                isInProgress = it.date == today && it.startTime?.let { start -> start <= now.toLocalTime() } == true,
                isToday = it.date == today,
            )
        },
        newGrades = grades
            .filter { grade -> grade.createdAt?.let { it >= oldestNew } == true }
            .sortedWith(compareByDescending<GradeEntity> { it.createdAt }.thenByDescending { it.id })
            .take(MAX_NEW_GRADES),
        restOfToday = upcoming.filter { it.date == today && it != next },
    )
}

/** A lesson with no end time has no moment to finish at, so it lasts its whole day. */
private fun LessonEntity.isOver(now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    return when {
        date != today -> date < today
        else -> endTime?.let { it <= now.toLocalTime() } == true
    }
}
