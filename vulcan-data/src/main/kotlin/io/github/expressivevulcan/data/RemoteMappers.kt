package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.SchoolUnit

internal fun Account.toEntity(tenantUrl: String) = AccountEntity(
    pupilId = pupil.id,
    pupilName = listOfNotNull(pupil.firstName, pupil.surname).joinToString(" "),
    schoolName = unit.displayName,
    classDisplay = classDisplay,
    unitId = unit.id,
    unitSymbol = unit.symbol,
    restUrl = unit.restUrl,
    tenantUrl = tenantUrl,
    isSample = false,
)

internal fun Account.toPeriodEntities(): List<PeriodEntity> {
    val currentId = currentPeriod?.id
    return periods.map { PeriodEntity(it.id, it.number, isCurrent = it.id == currentId, it.start, it.end) }
}

internal fun AccountEntity.toRemote(periods: List<PeriodEntity>) = Account(
    unit = SchoolUnit(id = unitId, symbol = unitSymbol, restUrl = restUrl),
    pupil = Pupil(id = pupilId),
    periods = periods.map { Period(it.id, it.number, it.isCurrent, it.start, it.end) },
)

internal fun List<RemoteGrade>.toGradeEntities() = map {
    GradeEntity(
        id = it.id,
        periodId = it.column.periodId,
        subjectId = it.column.subject.id,
        subjectName = it.column.subject.name,
        content = it.content,
        value = it.value,
        weight = it.column.weight,
        columnName = it.column.name,
        categoryName = it.column.category?.name,
        comment = it.comment,
        teacherName = it.creator?.displayName,
        createdAt = it.createdAt,
    )
}

// A substitution's fields override the plan one by one, as in wulkanowy/sdk mergeTimetable.
internal fun List<RemoteLesson>.toLessonEntities() = filter { it.visible }.map { lesson ->
    val change = lesson.substitution
    LessonEntity(
        id = lesson.id,
        date = lesson.date,
        startTime = lesson.timeSlot?.start,
        endTime = lesson.timeSlot?.end,
        position = lesson.timeSlot?.position ?: 0,
        subjectName = (change?.subject ?: lesson.subject)?.name ?: lesson.event,
        teacherName = (change?.teacherPrimary ?: lesson.teacherPrimary)?.displayName,
        room = (change?.room ?: lesson.room)?.code,
        groupName = lesson.distribution?.name,
        status = when {
            change == null -> LessonStatus.Planned
            change.classAbsence -> LessonStatus.Cancelled
            else -> LessonStatus.Changed
        },
        note = change?.pupilNote?.ifBlank { null } ?: change?.reason?.ifBlank { null },
    )
}

internal fun List<RemoteAttendance>.toAttendanceEntities() = map {
    AttendanceEntity(
        id = it.id,
        date = it.date,
        lessonNumber = it.lessonNumber,
        subjectName = it.subject?.name,
        topic = it.topic,
        teacherName = it.teacherPrimary?.displayName,
        presenceName = it.presenceType?.name,
        presenceSymbol = it.presenceType?.symbol,
        status = it.presenceType.toStatus(),
    )
}

// Absence is checked before presence: the flags are independent, and a null type means the teacher
// has not marked the lesson yet, which must not read as attended.
private fun RemotePresenceType?.toStatus(): AttendanceStatus = when {
    this == null -> AttendanceStatus.Unmarked
    absence && absenceJustified -> AttendanceStatus.Excused
    absence -> AttendanceStatus.Absent
    late -> AttendanceStatus.Late
    presence -> AttendanceStatus.Present
    else -> AttendanceStatus.Other
}
