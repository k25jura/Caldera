package io.github.expressivevulcan.ui

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import java.time.LocalDate
import java.time.LocalTime

val TODAY: LocalDate = LocalDate.of(2026, 10, 29)

fun account(name: String = "Jan Kowalski", isSample: Boolean = false) = AccountEntity(
    pupilId = 1,
    pupilName = name,
    schoolName = "SP 1",
    classDisplay = "3A",
    unitId = 1,
    unitSymbol = "1",
    restUrl = "",
    tenantUrl = "",
    isSample = isSample,
)

fun grade(
    id: Int,
    subject: String = "Matematyka",
    value: Double? = 5.0,
    weight: Double = 1.0,
    createdAt: LocalDate? = TODAY,
) = GradeEntity(
    id = id,
    periodId = 1,
    subjectId = 1,
    subjectName = subject,
    content = "5",
    value = value,
    weight = weight,
    columnName = "K",
    categoryName = null,
    comment = null,
    teacherName = null,
    createdAt = createdAt,
)

fun lesson(
    id: Int,
    date: LocalDate = TODAY,
    start: LocalTime? = LocalTime.of(8, 0),
    end: LocalTime? = LocalTime.of(8, 45),
    status: LessonStatus = LessonStatus.Planned,
    plannedSubject: String? = null,
    tripName: String? = null,
) = LessonEntity(
    id = id,
    date = date,
    startTime = start,
    endTime = end,
    position = id,
    subjectName = "Matematyka",
    teacherName = null,
    room = null,
    groupName = null,
    status = status,
    note = null,
    plannedSubject = plannedSubject,
    tripName = tripName,
)

fun presence(id: Int, status: AttendanceStatus, date: LocalDate = TODAY) = AttendanceEntity(
    id = id,
    date = date,
    position = id,
    subjectName = "Matematyka",
    topic = null,
    teacherName = null,
    presenceName = null,
    presenceSymbol = null,
    status = status,
)
