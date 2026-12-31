package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.LuckyNumberEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.hebe.MailAddress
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
        constituentId = 1,
        schoolShort = "SP",
        schoolAddress = "ul. Przykładowa 1, Warszawa",
        schoolPatron = "Jana Przykładowego",
        pupilNumber = 12,
        journalStart = today.minusDays(60),
        journalEnd = today.plusDays(240),
        educators = listOf("Anna Nowak"),
    )

    private val teacher = MailAddress("sample-teacher", "Anna Nowak")
    private val librarian = MailAddress("sample-library", "Maria Lis", "Biblioteka")
    private val tutor = MailAddress("sample-tutor", "Marek Zieliński", "Fizyka")
    val journal = listOf(
        teacher.entry(), librarian.entry(), tutor.entry(),
        MailAddress("sample-coach", "Karolina Maj", "Wychowanie fizyczne").entry(),
        MailAddress("sample-office", "Sekretariat").entry(),
        JournalEntry(Shelf.Inbox, "welcome", "Wycieczka klasowa",
            "<p>Dzień dobry!</p><p>Zbiórka o <b>8:15</b> przed szkołą. Zabierzcie legitymacje.</p>" +
                "<p>Do zobaczenia!<br><i>Anna Nowak</i></p>",
            today, "12:30", people = listOf(teacher), unread = true),
        JournalEntry(Shelf.Inbox, "books", "Kiermasz książek w bibliotece szkolnej",
            "Zapraszamy na dużej przerwie.", today.minusDays(1), "14:05", people = listOf(librarian)),
        JournalEntry(Shelf.Inbox, "lab", "Zajęcia w pracowni",
            "Spotykamy się w sali 12.", today.minusDays(2), "08:40", people = listOf(tutor)),
        JournalEntry(Shelf.Inbox, "club", "Koło matematyczne",
            "W środę zaczynamy o godzinie 15:00.", today.minusDays(4), "15:50", people = listOf(teacher)),
        JournalEntry(Shelf.Homework, "1", "Matematyka", "Rozwiąż zadania 3–5 ze strony 42.", today.plusDays(1), detail = teacher.name,
            homework = io.github.expressivevulcan.data.db.HomeworkInfo("Matematyka", today, today.atTime(7, 36), deadline = today.plusDays(1))),
        JournalEntry(Shelf.Homework, "2", "Fizyka", "Przygotuj wykres ruchu wahadła.", today.plusDays(3), detail = teacher.name,
            answerRequired = true,
            homework = io.github.expressivevulcan.data.db.HomeworkInfo("Fizyka", today, today.atTime(10, 15), deadline = today.plusDays(3))),
        JournalEntry(Shelf.Meetings, "1", "Zebranie klasy 3A", "Plan wycieczki i konsultacje.", today.plusDays(5), "17:00", "Sala 12"),
        JournalEntry(Shelf.Announcements, "1", "Kiermasz książek", "Zapraszamy do biblioteki na dużej przerwie.", today),
        JournalEntry(Shelf.Planned, "1", "Fizyka", "Ruch drgający", today.plusDays(2), "10:00–10:45", teacher.name),
        JournalEntry(Shelf.Extra, "1", "Koło matematyczne", "Zadania konkursowe", today.plusDays(1), "15:00–15:45", "Sala 6"),
    )

    val periods = listOf(
        PeriodEntity(periodId, number = 1, isCurrent = true, start = today.minusDays(60), end = today.plusDays(60), level = 3),
        PeriodEntity(periodId + 1, number = 2, isCurrent = false, start = today.plusDays(61), end = today.plusDays(240), level = 3),
    )

    val grades: List<GradeEntity> = listOf(
        SampleGrade("Matematyka", "5", 5.0, 3.0, "Sprawdzian", 2, color = 0xF04C4C),
        SampleGrade("Matematyka", "4+", 4.5, 2.0, "Kartkówka", 9, color = 0x20A4F7),
        SampleGrade("Matematyka", "4", 4.0, 1.0, "Praca domowa", 20),
        SampleGrade("Język polski", "3+", 3.5, 3.0, "Wypracowanie", 5),
        SampleGrade("Język polski", "5", 5.0, 2.0, "Recytacja", 16),
        SampleGrade("Język angielski", "6", 6.0, 3.0, "Sprawdzian", 7),
        SampleGrade("Język angielski", "5-", 4.75, 2.0, "Kartkówka", 23),
        SampleGrade("Fizyka", "4", 4.0, 3.0, "Sprawdzian", 11, color = 0xF04C4C, replaced = "2"),
        SampleGrade("Fizyka", "4", 4.0, 2.0, "Odpowiedź ustna", 26),
        SampleGrade("Historia", "4", 4.0, 2.0, "Kartkówka", 13),
        SampleGrade("Biologia", "5", 5.0, 1.0, "Projekt", 30, color = 0x6ECD07),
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
            color = grade.color,
            categoryCode = grade.column.take(1),
            modifiedAt = today.minusDays(grade.daysAgo),
            replacedContent = grade.replaced,
        )
    }

    val termSummaries: List<TermSummaryEntity> = grades.distinctBy { it.subjectId }.mapIndexed { index, grade ->
        TermSummaryEntity(
            periodId = periodId,
            subjectId = grade.subjectId,
            subjectName = grade.subjectName,
            position = index,
            proposed = if (index == 0) "5" else null,
            final = if (index == 1) "4" else null,
            average = grades.filter { it.subjectId == grade.subjectId }.mapNotNull { it.value }.average(),
        )
    }

    val behaviour = listOf(
        BehaviourGradeEntity(1, periodId, "230p", "Inne", "Punkty na początek semestru", "Anna Nowak", today.minusDays(3)),
        BehaviourGradeEntity(2, periodId, "10p", "Inne", "Pomoc nauczycielowi", "Anna Nowak", today.minusDays(12)),
        BehaviourGradeEntity(3, periodId, "10p", "Zaangażowanie społeczne", "Pomoc w organizacji", "Anna Nowak", today.minusDays(30)),
    )

    val exams: List<ExamEntity> = listOf(
        ExamEntity(1, "Fizyka", "Sprawdzian", "Ruch drgający", today.plusDays(3), today.minusDays(7), today.minusDays(7), "Anna Nowak"),
        ExamEntity(2, "Język polski", "Kartkówka", "", today.plusDays(4), today.minusDays(2), today.minusDays(2), "Anna Nowak"),
        ExamEntity(3, "Matematyka", "Praca klasowa", "Ułamki", today.minusDays(5), today.minusDays(20), today.minusDays(20), "Anna Nowak"),
    )

    val luckyNumbers = listOf(LuckyNumberEntity(today, 8))

    val daysOff = listOf(
        DayOffEntity(1, "Dzień Edukacji Narodowej", monday.plusDays(12), monday.plusDays(12)),
        DayOffEntity(2, "Przerwa świąteczna", today.plusDays(30), today.plusDays(36)),
    )

    val presenceMonths = listOf(
        PresenceMonthEntity(periodId, 0, 94.2, 3, 3, 1, 1, 0, 0),
        PresenceMonthEntity(periodId, today.monthValue, 96.5, 2, 1, 1, 0, 0, 0),
        PresenceMonthEntity(periodId, today.minusMonths(1).monthValue, 91.8, 1, 2, 0, 1, 0, 0),
    )

    val lessons: List<LessonEntity> = buildList {
        repeat(SCHOOL_WEEKS * DAYS_IN_WEEK) { dayOffset ->
            val date = monday.plusDays(dayOffset.toLong())
            if (date.dayOfWeek !in SCHOOL_DAYS) return@repeat
            val subjects = TIMETABLE[date.dayOfWeek.value - 1]
            subjects.forEachIndexed { index, subject ->
                val start = FIRST_LESSON.plusMinutes(index * LESSON_SLOT_MINUTES)
                // VULCAN sends a trip as a cancelled slot, with the trip's name as the reason.
                val trip = dayOffset == 0 && index == SAMPLE_TRIP_SLOT
                val status = when (date.dayOfWeek to index) {
                    DayOfWeek.TUESDAY to 1 -> LessonStatus.Substituted
                    DayOfWeek.WEDNESDAY to 3 -> LessonStatus.Cancelled
                    DayOfWeek.THURSDAY to 2 -> LessonStatus.Moved
                    DayOfWeek.FRIDAY to 1 -> LessonStatus.MovedHere
                    else -> if (trip) LessonStatus.Cancelled else LessonStatus.Planned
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
                            LessonStatus.Substituted -> "Zastępstwo"
                            LessonStatus.Cancelled -> "Nauczyciel nieobecny"
                            else -> null
                        },
                        changeGroup = if (status == LessonStatus.Cancelled) "Grupa 1" else null,
                        movedTo = date.plusDays(1).takeIf { status == LessonStatus.Moved },
                        movedFrom = date.minusDays(1).takeIf { status == LessonStatus.MovedHere },
                        tripName = "Wycieczka do Krakowa".takeIf { trip },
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
                            position = index + 1,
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
        AttendanceStatus.ExcusedLate -> "spóźnienie usprawiedliwione"
        AttendanceStatus.Exempt -> "zwolnienie"
        AttendanceStatus.SchoolReason -> "nieobecność z przyczyn szkolnych"
        AttendanceStatus.Other, AttendanceStatus.Unmarked -> null
    }

    private data class SampleGrade(
        val subject: String,
        val content: String,
        val value: Double,
        val weight: Double,
        val column: String,
        val daysAgo: Long,
        val color: Int? = null,
        val replaced: String? = null,
    )

    private companion object {
        const val SCHOOL_WEEKS = 2
        const val DAYS_IN_WEEK = 7
        const val LESSONS_PER_DAY_LIMIT = 100
        const val LESSON_MINUTES = 45L
        const val LESSON_SLOT_MINUTES = 55L
        const val ATTENDANCE_DAYS_BACK = 14
        const val ATTENDANCE_LESSONS_PER_DAY = 4
        /** After the lessons that have attendance, so the trip shows without a real row. */
        const val SAMPLE_TRIP_SLOT = 4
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
