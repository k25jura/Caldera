package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.PeriodEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** A made-up pupil for previewing the app with no VULCAN account. Dates follow [today]. */
internal class SampleData(private val today: LocalDate) {

    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val periodId = 1

    val account = AccountEntity(
        pupilId = 1,
        pupilName = "Jan Przykładowy",
        schoolName = "Szkoła Przykładowa",
        classDisplay = "3A",
        unitId = 1,
        unitSymbol = "sample",
        restUrl = "",
        tenantUrl = "",
        isSample = true,
    )

    val periods = listOf(
        PeriodEntity(periodId, number = 1, isCurrent = true, start = today.minusDays(60), end = today.plusDays(60)),
    )

    val grades: List<GradeEntity> = listOf(
        SampleGrade("Matematyka", "5", 5.0, 3.0, "Sprawdzian", 2),
        SampleGrade("Matematyka", "4+", 4.5, 2.0, "Kartkówka", 9),
        SampleGrade("Matematyka", "4", 4.0, 1.0, "Praca domowa", 20),
        SampleGrade("Język polski", "3+", 3.5, 3.0, "Wypracowanie", 5),
        SampleGrade("Język polski", "5", 5.0, 2.0, "Recytacja", 16),
        SampleGrade("Język angielski", "6", 6.0, 3.0, "Sprawdzian", 7),
        SampleGrade("Język angielski", "5-", 4.75, 2.0, "Kartkówka", 23),
        SampleGrade("Fizyka", "2", 2.0, 3.0, "Sprawdzian", 11),
        SampleGrade("Fizyka", "4", 4.0, 2.0, "Odpowiedź ustna", 26),
        SampleGrade("Historia", "4", 4.0, 2.0, "Kartkówka", 13),
        SampleGrade("Biologia", "5", 5.0, 1.0, "Projekt", 30),
    ).mapIndexed { index, grade ->
        GradeEntity(
            id = index + 1,
            periodId = periodId,
            subjectId = grade.subject.hashCode(),
            subjectName = grade.subject,
            content = grade.content,
            value = grade.value,
            weight = grade.weight,
            columnName = grade.column,
            categoryName = grade.column,
            comment = null,
            teacherName = "Anna Nowak",
            createdAt = today.minusDays(grade.daysAgo),
        )
    }

    val lessons: List<LessonEntity> = buildList {
        repeat(SCHOOL_WEEKS * DAYS_IN_WEEK) { dayOffset ->
            val date = monday.plusDays(dayOffset.toLong())
            if (date.dayOfWeek !in SCHOOL_DAYS) return@repeat
            val subjects = TIMETABLE[date.dayOfWeek.value - 1]
            subjects.forEachIndexed { index, subject ->
                val start = FIRST_LESSON.plusMinutes(index * LESSON_SLOT_MINUTES)
                val status = when (date.dayOfWeek to index) {
                    DayOfWeek.TUESDAY to 1 -> LessonStatus.Changed
                    DayOfWeek.WEDNESDAY to 3 -> LessonStatus.Cancelled
                    else -> LessonStatus.Planned
                }
                add(
                    LessonEntity(
                        id = dayOffset * LESSONS_PER_DAY_LIMIT + index,
                        date = date,
                        startTime = start,
                        endTime = start.plusMinutes(LESSON_MINUTES),
                        position = index + 1,
                        subjectName = subject,
                        teacherName = "Anna Nowak",
                        room = (index + 11).toString(),
                        groupName = null,
                        status = status,
                        note = when (status) {
                            LessonStatus.Changed -> "Zastępstwo"
                            LessonStatus.Cancelled -> "Nauczyciel nieobecny"
                            LessonStatus.Planned -> null
                        },
                    ),
                )
            }
        }
    }

    val attendance: List<AttendanceEntity> = buildList {
        var date = today
        var id = 1
        repeat(ATTENDANCE_DAYS_BACK) { daysBack ->
            if (date.dayOfWeek in SCHOOL_DAYS) {
                TIMETABLE[date.dayOfWeek.value - 1].take(ATTENDANCE_LESSONS_PER_DAY).forEachIndexed { index, subject ->
                    val status = when {
                        daysBack == 3 && index == 0 -> AttendanceStatus.Late
                        daysBack == 4 -> AttendanceStatus.Excused
                        daysBack == 8 && index == 1 -> AttendanceStatus.Absent
                        else -> AttendanceStatus.Present
                    }
                    add(
                        AttendanceEntity(
                            id = id++,
                            date = date,
                            lessonNumber = index + 1,
                            subjectName = subject,
                            topic = "Temat lekcji",
                            teacherName = "Anna Nowak",
                            presenceName = status.polishName(),
                            presenceSymbol = null,
                            status = status,
                        ),
                    )
                }
            }
            date = date.minusDays(1)
        }
    }

    private fun AttendanceStatus.polishName() = when (this) {
        AttendanceStatus.Present -> "obecność"
        AttendanceStatus.Absent -> "nieobecność"
        AttendanceStatus.Excused -> "nieobecność usprawiedliwiona"
        AttendanceStatus.Late -> "spóźnienie"
        AttendanceStatus.Other, AttendanceStatus.Unmarked -> null
    }

    private data class SampleGrade(
        val subject: String,
        val content: String,
        val value: Double,
        val weight: Double,
        val column: String,
        val daysAgo: Long,
    )

    private companion object {
        const val SCHOOL_WEEKS = 2
        const val DAYS_IN_WEEK = 7
        const val LESSONS_PER_DAY_LIMIT = 100
        const val LESSON_MINUTES = 45L
        const val LESSON_SLOT_MINUTES = 55L
        const val ATTENDANCE_DAYS_BACK = 14
        const val ATTENDANCE_LESSONS_PER_DAY = 4
        val FIRST_LESSON: LocalTime = LocalTime.of(8, 0)
        val SCHOOL_DAYS = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        )
        val TIMETABLE = listOf(
            listOf("Matematyka", "Język polski", "Historia", "Fizyka", "Język angielski"),
            listOf("Biologia", "Matematyka", "Język angielski", "Wychowanie fizyczne", "Język polski"),
            listOf("Fizyka", "Historia", "Matematyka", "Język polski", "Informatyka"),
            listOf("Język angielski", "Biologia", "Język polski", "Matematyka"),
            listOf("Historia", "Fizyka", "Wychowanie fizyczne", "Język angielski", "Matematyka"),
        )
    }
}
