package io.github.expressivevulcan.data

import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.TeacherEntity
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.ConstituentUnit
import io.github.expressivevulcan.hebe.Educator
import io.github.expressivevulcan.hebe.Journal
import io.github.expressivevulcan.hebe.Login
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteChange
import io.github.expressivevulcan.hebe.RemoteDistribution
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemoteNoteCategory
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteVacation
import io.github.expressivevulcan.hebe.SchoolUnit
import io.github.expressivevulcan.hebe.RemoteEmployee
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteRoom
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteSubject
import io.github.expressivevulcan.hebe.RemoteSubstitution
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemoteTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class RemoteMappersTest {

    private val date = LocalDate.of(2026, 10, 30)
    private val terms = listOf(
        Period(id = 41, start = LocalDate.of(2026, 9, 1), end = LocalDate.of(2027, 1, 31)),
        Period(id = 42, start = LocalDate.of(2027, 2, 1), end = LocalDate.of(2027, 6, 30)),
    )
    private val slot = RemoteTimeSlot(LocalTime.of(8, 0), LocalTime.of(8, 45), position = 1)
    private val maths = RemoteSubject(5, "Matematyka")
    private val plannedLesson = RemoteLesson(
        id = 100,
        date = date,
        room = RemoteRoom("12"),
        timeSlot = slot,
        subject = maths,
        teacherPrimary = RemoteEmployee(1, "Anna Nowak"),
    )

    @Test
    fun `a planned lesson is kept as it is`() {
        val lesson = listOf(plannedLesson).toLessonEntities().single()

        assertEquals(LessonStatus.Planned, lesson.status)
        assertEquals("Matematyka", lesson.subjectName)
        assertEquals("12", lesson.room)
        assertEquals("Anna Nowak", lesson.teacherName)
        assertEquals(LocalTime.of(8, 0), lesson.startTime)
        assertNull(lesson.note)
    }

    @Test
    fun `a substitution overrides only what it changes`() {
        val lesson = listOf(
            plannedLesson.copy(
                substitution = RemoteSubstitution(subject = RemoteSubject(6, "Fizyka"), pupilNote = "Zastępstwo"),
            ),
        ).toLessonEntities().single()

        assertEquals(LessonStatus.Changed, lesson.status)
        assertEquals("Fizyka", lesson.subjectName)
        assertEquals("12", lesson.room)
        assertEquals("Anna Nowak", lesson.teacherName)
        assertEquals("Zastępstwo", lesson.note)
    }

    @Test
    fun `a class absence cancels the lesson and keeps the reason`() {
        val lesson = listOf(
            plannedLesson.copy(substitution = RemoteSubstitution(classAbsence = true, reason = "Wycieczka")),
        ).toLessonEntities().single()

        assertEquals(LessonStatus.Cancelled, lesson.status)
        assertEquals("Matematyka", lesson.subjectName)
        assertEquals("Wycieczka", lesson.note)
    }

    private fun absence(type: Int, reason: String?) = listOf(
        plannedLesson.copy(
            change = RemoteChange(type = type),
            substitution = RemoteSubstitution(reason = reason),
        ),
    ).toLessonEntities().single()

    @Test
    fun `a substituted lesson keeps its planned subject`() {
        val lesson = listOf(
            plannedLesson.copy(
                subject = RemoteSubject(7, "Geografia"),
                change = RemoteChange(type = 2, id = 9),
            ),
        ).toLessonEntities(changes = listOf(RemoteScheduleChange(id = 9, subject = maths))).single()

        assertEquals("Matematyka", lesson.subjectName)
        assertEquals("Geografia", lesson.plannedSubject)
    }

    @Test
    fun `a plain lesson has no planned subject`() {
        assertNull(listOf(plannedLesson).toLessonEntities().single().plannedSubject)
    }

    @Test
    fun `a class absence with a reason is a trip`() {
        val lesson = absence(type = 4, reason = "Wycieczka")

        assertEquals("Wycieczka", lesson.tripName)
        assertEquals(LessonStatus.Cancelled, lesson.status)
    }

    @Test
    fun `a class absence without a reason has no trip`() {
        assertNull(absence(type = 4, reason = null).tripName)
    }

    @Test
    fun `an exempted lesson with a reason has no trip`() {
        assertNull(absence(type = 1, reason = "Wycieczka").tripName)
    }

    @Test
    fun `an event stands in for the subject of a lesson without one`() {
        val lesson = listOf(plannedLesson.copy(subject = null, event = "Apel")).toLessonEntities().single()

        assertEquals("Apel", lesson.subjectName)
    }

    @Test
    fun `lessons the server hides from this pupil are dropped`() {
        assertTrue(listOf(plannedLesson.copy(visible = false)).toLessonEntities().isEmpty())
    }

    private fun attendance(presence: RemotePresenceType?) =
        listOf(RemoteAttendance(id = 1, date = date, presenceType = presence)).toAttendanceEntities().single().status

    @Test
    fun `attendance status follows the flags the server sets`() {
        assertEquals(AttendanceStatus.Present, attendance(RemotePresenceType(presence = true)))
        assertEquals(AttendanceStatus.Absent, attendance(RemotePresenceType(absence = true)))
        assertEquals(AttendanceStatus.Excused, attendance(RemotePresenceType(absence = true, absenceJustified = true)))
        assertEquals(AttendanceStatus.Late, attendance(RemotePresenceType(presence = true, late = true)))
    }

    @Test
    fun `an unmarked lesson is not reported as attended`() {
        assertEquals(AttendanceStatus.Unmarked, attendance(null))
    }

    @Test
    fun `a presence type with no known flag stays other rather than present`() {
        assertEquals(AttendanceStatus.Other, attendance(RemotePresenceType(name = "Cokolwiek")))
    }

    @Test
    fun `a grade flattens its column for the list`() {
        val grade = listOf(
            RemoteGrade(
                id = 9,
                content = "5+",
                value = 5.5,
                comment = "Kartkówka",
                createdAt = date,
                creator = RemoteEmployee(1, "Anna Nowak"),
                column = RemoteGradeColumn(id = 3, periodId = 41, name = "K1", weight = 2.0, subject = maths),
            ),
        ).toGradeEntities().single()

        assertEquals(41, grade.periodId)
        assertEquals("Matematyka", grade.subjectName)
        assertEquals(5, grade.subjectId)
        assertEquals("K1", grade.columnName)
        assertEquals(2.0, grade.weight, 0.0)
        assertEquals("Anna Nowak", grade.teacherName)
    }

    private fun status(type: Int?, nested: Int? = null) = listOf(
        plannedLesson.copy(
            change = RemoteChange(type = type),
            substitution = RemoteSubstitution(change = RemoteChange(type = nested)),
        ),
    ).toLessonEntities().first().status

    @Test
    fun `exempted and class absent lessons are cancelled`() {
        assertEquals(LessonStatus.Cancelled, status(1))
        assertEquals(LessonStatus.Cancelled, status(4))
    }

    @Test
    fun `the top level change type wins over the nested one`() {
        assertEquals(LessonStatus.Substituted, status(2, nested = 1))
    }

    @Test
    fun `the nested change type is used when the top level has none`() {
        val lesson = plannedLesson.copy(substitution = RemoteSubstitution(change = RemoteChange(type = 2)))

        assertEquals(LessonStatus.Substituted, listOf(lesson).toLessonEntities().single().status)
    }

    @Test
    fun `a change type this client does not know stays changed`() {
        assertEquals(LessonStatus.Changed, status(9))
    }

    @Test
    fun `a split lesson keeps both rows with their group`() {
        val group = RemoteDistribution("Grupa 1")
        val rows = listOf(
            plannedLesson.copy(
                id = 1,
                distribution = RemoteDistribution("Angielski 2"),
                change = RemoteChange(type = 1, separation = true),
                substitution = RemoteSubstitution(distribution = group, effect = "Uczniowie przychodzą później"),
            ),
            plannedLesson.copy(
                id = 2,
                change = RemoteChange(type = 2, separation = true),
                substitution = RemoteSubstitution(distribution = group),
            ),
        ).toLessonEntities()

        assertEquals(listOf(LessonStatus.Cancelled, LessonStatus.Substituted), rows.map { it.status })
        assertEquals(listOf("Grupa 1", "Grupa 1"), rows.map { it.changeGroup })
        assertEquals("Angielski 2", rows[0].groupName)
        assertEquals("Uczniowie przychodzą później", rows[0].note)
    }

    private val laterSlot = RemoteTimeSlot(LocalTime.of(10, 5), LocalTime.of(10, 50), position = 4)

    @Test
    fun `a moved lesson appears on both dates`() {
        val newDate = date.plusDays(3)
        val (old, moved) = listOf(
            plannedLesson.copy(
                change = RemoteChange(type = 3),
                substitution = RemoteSubstitution(changeDate = newDate, timeSlot = laterSlot),
            ),
        ).toLessonEntities()

        assertEquals(LessonStatus.Moved, old.status)
        assertEquals(date, old.date)
        assertEquals(1, old.position)
        assertEquals(newDate, old.movedTo)
        assertEquals(LessonStatus.MovedHere, moved.status)
        assertEquals(newDate, moved.date)
        assertEquals(4, moved.position)
        assertEquals(LocalTime.of(10, 5), moved.startTime)
        assertEquals(date, moved.movedFrom)
    }

    @Test
    fun `a lesson moved within one day keeps both rows`() {
        val rows = listOf(
            plannedLesson.copy(change = RemoteChange(type = 3), substitution = RemoteSubstitution(timeSlot = laterSlot)),
        ).toLessonEntities()

        assertEquals(2, rows.distinctBy { Triple(it.id, it.date, it.position) }.size)
    }

    @Test
    fun `a moved lesson with no destination stays one row`() {
        val row = listOf(
            plannedLesson.copy(change = RemoteChange(type = 3), substitution = RemoteSubstitution()),
        ).toLessonEntities().single()

        assertEquals(LessonStatus.Moved, row.status)
        assertNull(row.movedTo)
    }

    private fun note(pupilNote: String?, effect: String?, reason: String?) = listOf(
        plannedLesson.copy(substitution = RemoteSubstitution(pupilNote = pupilNote, effect = effect, reason = reason)),
    ).toLessonEntities().single().note

    @Test
    fun `the note prefers what the pupil is told`() {
        assertEquals("a", note("a", "b", "c"))
        assertEquals("b", note("", "b", "c"))
        assertEquals("c", note(null, " ", "c"))
    }

    @Test
    fun `each presence type maps to its status`() {
        assertEquals(AttendanceStatus.SchoolReason, attendance(RemotePresenceType(absence = true, legalAbsence = true)))
        assertEquals(AttendanceStatus.Exempt, attendance(RemotePresenceType(name = "zwolnienie", absence = true)))
        assertEquals(AttendanceStatus.Exempt, attendance(RemotePresenceType(name = "Zwolniony")))
        assertEquals(AttendanceStatus.ExcusedLate, attendance(RemotePresenceType(late = true, absenceJustified = true)))
    }

    @Test
    fun `attendance uses the slot position`() {
        val row = listOf(
            RemoteAttendance(
                id = 1,
                date = date,
                lessonNumber = 412,
                timeSlot = laterSlot,
                distribution = RemoteDistribution("Grupa 1"),
            ),
        ).toAttendanceEntities().single()

        assertEquals(4, row.position)
        assertEquals(LocalTime.of(10, 5), row.startTime)
        assertEquals(LocalTime.of(10, 50), row.endTime)
        assertEquals("Grupa 1", row.groupName)
    }

    private fun remoteGrade(id: Int, content: String, value: Double?, corrected: RemoteGrade? = null) = RemoteGrade(
        id = id,
        content = content,
        value = value,
        createdAt = date.plusDays(id.toLong()),
        modifiedAt = date.plusDays(id + 1L),
        column = RemoteGradeColumn(id = id, periodId = 41, name = "K$id", weight = id.toDouble(), subject = maths, color = id),
        correctedGrade = corrected,
    )

    @Test
    fun `a correction replaces the grade but keeps its id`() {
        val grade = listOf(remoteGrade(1, "2", 2.0, corrected = remoteGrade(2, "4", 4.0))).toGradeEntities().single()

        assertEquals(1, grade.id)
        assertEquals("4", grade.content)
        assertEquals(4.0, grade.value!!, 0.0)
        assertEquals(2.0, grade.weight, 0.0)
        assertEquals("K2", grade.columnName)
        assertEquals(date.plusDays(2), grade.createdAt)
        assertEquals(date.plusDays(3), grade.modifiedAt)
        assertEquals("2", grade.replacedContent)
    }

    @Test
    fun `a chain of corrections ends at the last`() {
        val chain = remoteGrade(1, "1", 1.0, corrected = remoteGrade(2, "2", 2.0, corrected = remoteGrade(3, "3", 3.0)))

        val grade = listOf(chain).toGradeEntities().single()

        assertEquals("3", grade.content)
        assertEquals("1", grade.replacedContent)
    }

    @Test
    fun `a correction to nb has a null value`() {
        val grade = listOf(remoteGrade(1, "2", 2.0, corrected = remoteGrade(2, "nb", null))).toGradeEntities().single()

        assertEquals("nb", grade.content)
        assertNull(grade.value)
    }

    @Test
    fun `a percent the teacher entered is kept`() {
        val column = RemoteGradeColumn(id = 1, periodId = 41, weight = 1.0, subject = maths)
        val grade = RemoteGrade(id = 1, content = "5", contentRaw = "5 (87%)", column = column)

        assertEquals("87%", listOf(grade).toGradeEntities().single().percent)
    }

    @Test
    fun `a grade without a percent has none`() {
        val column = RemoteGradeColumn(id = 1, periodId = 41, weight = 1.0, subject = maths)

        assertNull(listOf(RemoteGrade(id = 1, content = "5", contentRaw = "5", column = column)).toGradeEntities().single().percent)
        assertNull(listOf(RemoteGrade(id = 1, content = "5", column = column)).toGradeEntities().single().percent)
    }

    @Test
    fun `a percent can have decimals`() = assertEquals("87,5%", gradePercent("4+ (87,5 %)"))

    @Test
    fun `a percent sign elsewhere is not a percent`() = assertNull(gradePercent("100%"))

    @Test
    fun `an uncorrected grade replaces nothing`() {
        assertNull(listOf(remoteGrade(1, "2", 2.0)).toGradeEntities().single().replacedContent)
    }

    @Test
    fun `colour 0 means none`() {
        val column = RemoteGradeColumn(id = 1, periodId = 41, weight = 1.0, subject = maths, color = 0)
        val grade = RemoteGrade(id = 1, content = "5", column = column)

        assertNull(listOf(grade).toGradeEntities().single().color)
        assertEquals(1, listOf(remoteGrade(1, "5", 5.0)).toGradeEntities().single().color)
    }

    @Test
    fun `cleanSchoolName collapses the doubled patron prefix`() {
        assertEquals("Szkoła im. Jana", cleanSchoolName("Szkoła im. im. Jana"))
        assertEquals("Szkoła im. Jana", cleanSchoolName("Szkoła im.im. Jana"))
        assertEquals("Szkoła IM. Jana", cleanSchoolName("Szkoła IM. im. Jana"))
        assertEquals("Technikum 1", cleanSchoolName("Technikum 1"))
        assertNull(cleanSchoolName(null))
    }

    @Test
    fun `the constituent name is cleaned like the school name`() {
        val doubled = remoteAccount.copy(constituentUnit = ConstituentUnit(99, name = "ZS im. im. Jana"))

        assertEquals("ZS im. Jana", doubled.toEntity("t").constituentName)
    }

    @Test
    fun `term summaries join both endpoints`() {
        val physics = RemoteSubject(6, "Fizyka", position = 2)
        val history = RemoteSubject(7, "Historia", position = 3)
        val rows = toTermSummaryEntities(
            periodId = 41,
            summaries = listOf(
                RemoteTermSummary(1, 41, maths, entry1 = "4", entry2 = "5"),
                RemoteTermSummary(2, 41, physics, entry1 = "", entry2 = null),
            ),
            averages = listOf(
                RemoteSubjectAverage(3, 41, maths, "4,50"),
                RemoteSubjectAverage(4, 41, history, " "),
            ),
        ).associateBy { it.subjectId }

        assertEquals("4", rows.getValue(5).proposed)
        assertEquals("5", rows.getValue(5).final)
        assertEquals(4.5, rows.getValue(5).average!!, 0.0)
        assertNull(rows.getValue(6).proposed)
        assertNull(rows.getValue(6).average)
        assertEquals(2, rows.getValue(6).position)
        assertEquals("Historia", rows.getValue(7).subjectName)
        assertNull(rows.getValue(7).average)
    }

    @Test
    fun `a note becomes points with its category`() {
        val note = RemoteNote(
            id = 1,
            validAt = LocalDate.of(2026, 10, 2),
            points = 10,
            content = "pomoc",
            category = RemoteNoteCategory(name = "Inne"),
            creator = RemoteEmployee(displayName = "Anna Nowak"),
        )

        val row = listOf(note).toBehaviourEntities(terms, terms.first()).single()

        assertEquals("10p", row.content)
        assertEquals("Inne", row.columnName)
        assertEquals("pomoc", row.comment)
        assertEquals("Anna Nowak", row.teacherName)
        assertEquals(LocalDate.of(2026, 10, 2), row.createdAt)
    }

    @Test
    fun `a note takes the term its date falls in`() {
        val note = RemoteNote(id = 1, validAt = LocalDate.of(2027, 3, 1))

        assertEquals(42, listOf(note).toBehaviourEntities(terms, terms.first()).single().periodId)
    }

    @Test
    fun `a note outside every term takes the current term`() {
        val note = RemoteNote(id = 1, validAt = LocalDate.of(2026, 7, 1))

        assertEquals(41, listOf(note).toBehaviourEntities(terms, terms.first()).single().periodId)
    }

    @Test
    fun `a note without points stays and shows none`() {
        val row = listOf(RemoteNote(id = 1)).toBehaviourEntities(terms, terms.first()).single()

        assertEquals(41, row.periodId)
        assertEquals("", row.content)
    }

    @Test
    fun `an exam flattens for the list`() {
        val exam = listOf(
            RemoteExam(
                id = 1,
                type = "Sprawdzian",
                content = "Ułamki",
                deadline = date,
                createdAt = date.minusDays(7),
                modifiedAt = date.minusDays(6),
                creator = RemoteEmployee(1, "Anna Nowak"),
                subject = maths,
            ),
        ).toExamEntities().single()

        assertEquals("Matematyka", exam.subjectName)
        assertEquals("Sprawdzian", exam.type)
        assertEquals("Ułamki", exam.description)
        assertEquals(date, exam.deadline)
        assertEquals(date.minusDays(7), exam.createdAt)
        assertEquals("Anna Nowak", exam.teacherName)
    }

    @Test
    fun `no lucky number maps to no rows`() {
        val none: RemoteLuckyNumber? = null

        assertTrue(none.toLuckyEntities().isEmpty())
        assertEquals(8, RemoteLuckyNumber(date, 8).toLuckyEntities().single().number)
    }

    @Test
    fun `holidays and presence months map across`() {
        val holiday = listOf(RemoteVacation(1, "Święto", date, date.plusDays(1))).toDayOffEntities().single()
        val month = listOf(RemotePresenceMonth(41, 10, percentage = 96.5, exemptions = 2)).toPresenceMonthEntities().single()

        assertEquals("Święto", holiday.name)
        assertEquals(date.plusDays(1), holiday.end)
        assertEquals(96.5, month.percentage!!, 0.0)
        assertEquals(2, month.exemptions)
    }

    private val remoteAccount = Account(
        unit = SchoolUnit(id = 12, symbol = "s", restUrl = "u", displayName = "SP im. im. Jana", short = "SP", address = "A", patron = "Jana", schoolTopic = "Temat"),
        pupil = Pupil(id = 777, firstName = "Jan"),
        periods = listOf(Period(id = 41, current = true, level = 3)),
        constituentUnit = ConstituentUnit(99, name = "SP 1", address = "Długa 1", patron = "Jana"),
        login = Login(id = 5, loginRole = "Uczen"),
        journal = Journal(date, date.plusDays(300), pupilNumber = 12),
        educators = listOf(Educator("Anna Nowak"), Educator(null)),
    )

    @Test
    fun `an account keeps its school details`() {
        val entity: AccountEntity = remoteAccount.toEntity("t")

        assertEquals("SP im. Jana", entity.schoolName)
        assertEquals(99, entity.constituentId)
        assertEquals("SP", entity.schoolShort)
        assertEquals("A", entity.schoolAddress)
        assertEquals("Jana", entity.schoolPatron)
        assertEquals(12, entity.pupilNumber)
        assertEquals(date, entity.journalStart)
        assertEquals(listOf("Anna Nowak"), entity.educators)
        assertEquals(3, remoteAccount.toPeriodEntities().single().level)
    }

    @Test
    fun `an account keeps its login and constituent school`() {
        val entity = remoteAccount.toEntity("t")

        assertEquals(5, entity.loginId)
        assertEquals("Uczen", entity.loginRole)
        assertEquals("Temat", entity.schoolTopic)
        assertEquals("SP 1", entity.constituentName)
        assertEquals("Długa 1", entity.constituentAddress)
        assertEquals("Jana", entity.constituentPatron)
    }

    @Test
    fun `an account without a login or constituent leaves those null`() {
        val bare = Account(unit = SchoolUnit(id = 1, symbol = "s", restUrl = "u"), pupil = Pupil(id = 2)).toEntity("t")

        assertNull(bare.loginId)
        assertNull(bare.loginRole)
        assertNull(bare.schoolTopic)
        assertNull(bare.constituentName)
        assertNull(bare.constituentAddress)
        assertNull(bare.constituentPatron)
    }

    @Test
    fun `a cached account still has what a sync needs`() {
        val account = remoteAccount.toEntity("t").toRemote(remoteAccount.toPeriodEntities())

        assertEquals(99, account.constituentUnit?.id)
        assertEquals(date, account.journal?.start)
        assertEquals(3, account.periods.single().level)
    }

    private val sharedSubstitution = RemoteSubstitution(
        id = 7,
        distribution = RemoteDistribution("Grupa 1"),
        effect = "Uczniowie przychodzą później",
        change = RemoteChange(id = 1, type = 1),
    )

    private fun split() = listOf(
        plannedLesson.copy(change = RemoteChange(id = 1, type = 1, separation = true), substitution = sharedSubstitution),
        plannedLesson.copy(change = RemoteChange(id = 2, type = 2, separation = true), substitution = sharedSubstitution),
    )

    private val changes = listOf(
        RemoteScheduleChange(id = 1, distribution = RemoteDistribution("Grupa 1"), effect = "Uczniowie przychodzą później"),
        RemoteScheduleChange(
            id = 2,
            subject = RemoteSubject(6, "Fizyka"),
            teacherPrimary = RemoteEmployee(2, "Jan Kowalski"),
            room = RemoteRoom("7"),
            distribution = RemoteDistribution("Grupa 2"),
            effect = "Zastępstwo",
        ),
    )

    @Test
    fun `a substitute takes its details from its own change row`() {
        val (cancelled, substitute) = split().toLessonEntities(changes)

        assertEquals(LessonStatus.Cancelled, cancelled.status)
        assertEquals("Matematyka", cancelled.subjectName)
        assertEquals("Anna Nowak", cancelled.teacherName)
        assertEquals("Grupa 1", cancelled.changeGroup)
        assertEquals("Uczniowie przychodzą później", cancelled.note)
        assertEquals(LessonStatus.Substituted, substitute.status)
        assertEquals("Fizyka", substitute.subjectName)
        assertEquals("Jan Kowalski", substitute.teacherName)
        assertEquals("7", substitute.room)
        assertEquals("Grupa 2", substitute.changeGroup)
        assertEquals("Zastępstwo", substitute.note)
    }

    @Test
    fun `rows of a split lesson have different keys`() {
        val rows = split().toLessonEntities(changes)

        assertEquals(2, rows.distinctBy { listOf(it.id, it.date, it.position, it.changeId) }.size)
    }

    @Test
    fun `a change row with no details leaves the substitution's alone`() {
        val lesson = plannedLesson.copy(
            change = RemoteChange(id = 3, type = 2),
            substitution = RemoteSubstitution(subject = RemoteSubject(6, "Fizyka"), reason = "Choroba"),
        )

        val row = listOf(lesson).toLessonEntities(listOf(RemoteScheduleChange(id = 3))).single()

        assertEquals("Fizyka", row.subjectName)
        assertEquals("Choroba", row.note)
    }

    @Test
    fun `a shared class absence does not cancel a substitute`() {
        val lesson = plannedLesson.copy(
            change = RemoteChange(id = 2, type = 2),
            substitution = RemoteSubstitution(classAbsence = true),
        )

        assertEquals(LessonStatus.Substituted, listOf(lesson).toLessonEntities().single().status)
    }

    private val ownGroup = setOf("Grupa 1")

    @Test
    fun `only your group's row of a split lesson stays`() {
        val row = split().toLessonEntities(changes, ownGroup).single()

        assertEquals(LessonStatus.Cancelled, row.status)
        assertEquals("Matematyka", row.subjectName)
        assertEquals("Grupa 1", row.changeGroup)
    }

    @Test
    fun `a change for another group leaves your lesson as planned`() {
        val lesson = plannedLesson.copy(change = RemoteChange(id = 2, type = 2))

        val row = listOf(lesson).toLessonEntities(changes, ownGroup).single()

        assertEquals(LessonStatus.Planned, row.status)
        assertEquals("Matematyka", row.subjectName)
        assertEquals("Anna Nowak", row.teacherName)
        assertEquals("12", row.room)
        assertNull(row.changeGroup)
        assertNull(row.note)
    }

    @Test
    fun `a split with no row for you is one planned lesson`() {
        val row = split().toLessonEntities(changes, setOf("Grupa 3")).single()

        assertEquals(LessonStatus.Planned, row.status)
        assertEquals(0, row.changeId)
    }

    @Test
    fun `a move for another group does not move your lesson`() {
        val moved = RemoteSubstitution(id = 8, changeDate = date.plusDays(3), timeSlot = laterSlot)
        val lesson = plannedLesson.copy(change = RemoteChange(id = 2, type = 3), substitution = moved)

        val row = listOf(lesson).toLessonEntities(changes, ownGroup).single()

        assertEquals(LessonStatus.Planned, row.status)
        assertEquals(date, row.date)
        assertNull(row.movedTo)
    }

    @Test
    fun `a change with no group applies to everyone`() {
        val lesson = plannedLesson.copy(change = RemoteChange(id = 3, type = 1))

        val row = listOf(lesson).toLessonEntities(listOf(RemoteScheduleChange(id = 3)), ownGroup).single()

        assertEquals(LessonStatus.Cancelled, row.status)
    }

    @Test
    fun `with no groups known nothing is hidden`() {
        assertEquals(2, split().toLessonEntities(changes, emptySet()).size)
    }

    @Test
    fun `rows of different lessons in one slot are kept`() {
        val other = plannedLesson.copy(id = 101, change = RemoteChange(id = 2, type = 2))

        assertEquals(2, listOf(plannedLesson, other).toLessonEntities(changes, ownGroup).size)
    }

    @Test
    fun `school information keeps its text and reads its times as Polish wall time`() {
        val row = listOf(
            RemoteSchoolInfo(
                id = 5,
                topic = "Zebranie",
                content = "W piątek",
                date = LocalDate.of(2026, 10, 20),
                modifiedAt = LocalDateTime.of(2026, 10, 21, 8, 30),
            ),
        ).toSchoolInfoEntities().single()

        assertEquals(5, row.id)
        assertEquals("Zebranie", row.topic)
        assertEquals("W piątek", row.content)
        assertEquals(LocalDate.of(2026, 10, 20), row.date)
        assertEquals(Instant.parse("2026-10-21T06:30:00Z"), row.modifiedAt)
    }

    @Test
    fun `school information with no dates leaves them null`() {
        val row = listOf(RemoteSchoolInfo(id = 1)).toSchoolInfoEntities().single()

        assertNull(row.date)
        assertNull(row.modifiedAt)
    }

    @Test
    fun `teachers keep their names and leave the missing ones null`() {
        val rows = listOf(
            RemoteTeacher(id = 3, name = "Anna", surname = "Nowak", displayName = "Nowak Anna [AN]", description = "matematyka"),
            RemoteTeacher(id = 4),
        ).toTeacherEntities()

        assertEquals(TeacherEntity(3, "Anna", "Nowak", "Nowak Anna [AN]", "matematyka"), rows[0])
        assertEquals(TeacherEntity(4, null, null, null, null), rows[1])
    }
}
