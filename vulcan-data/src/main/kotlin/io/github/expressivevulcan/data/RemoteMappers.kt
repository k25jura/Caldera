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
import io.github.expressivevulcan.data.db.SchoolInfoEntity
import io.github.expressivevulcan.data.db.TeacherEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.ConstituentUnit
import io.github.expressivevulcan.hebe.Journal
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteNote
import io.github.expressivevulcan.hebe.RemoteSchoolInfo
import io.github.expressivevulcan.hebe.RemoteTeacher
import io.github.expressivevulcan.hebe.RemoteExam
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.hebe.RemoteLuckyNumber
import io.github.expressivevulcan.hebe.RemotePresenceMonth
import io.github.expressivevulcan.hebe.RemotePresenceType
import io.github.expressivevulcan.hebe.RemoteScheduleChange
import io.github.expressivevulcan.hebe.RemoteSubjectAverage
import io.github.expressivevulcan.hebe.RemoteTermSummary
import io.github.expressivevulcan.hebe.RemoteTimeSlot
import io.github.expressivevulcan.hebe.RemoteVacation
import io.github.expressivevulcan.hebe.SchoolUnit
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.hebe.Login
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Change.Type as recorded on a real account, 2026-10-30. See docs/hebe-protocol.md.
private const val CHANGE_EXEMPTED = 1
private const val CHANGE_SUBSTITUTED = 2
private const val CHANGE_MOVED = 3
private const val CHANGE_CLASS_ABSENT = 4

private val DOUBLED_PATRON_PREFIX = Regex("""(?i)\b(im\.)\s*im\.""")

/** VULCAN's `DisplayName` can repeat the prefix its `Name` and `Patron` each carry once. */
internal fun cleanSchoolName(name: String?): String? = name?.replace(DOUBLED_PATRON_PREFIX, "$1")

internal fun Account.fullName() = listOfNotNull(pupil.firstName, pupil.surname).joinToString(" ")

internal fun Account.toEntity(tenantUrl: String) = AccountEntity(
    pupilId = pupil.id,
    pupilName = fullName(),
    schoolName = cleanSchoolName(unit.displayName),
    classDisplay = classDisplay,
    unitId = unit.id,
    unitSymbol = unit.symbol,
    restUrl = unit.restUrl,
    tenantUrl = tenantUrl,
    isSample = false,
    constituentId = constituentUnit?.id,
    schoolShort = unit.short,
    schoolAddress = unit.address,
    schoolPatron = unit.patron,
    pupilNumber = journal?.pupilNumber,
    journalStart = journal?.start,
    journalEnd = journal?.end,
    educators = educators.mapNotNull { it.name },
    loginId = login?.id,
    loginRole = login?.loginRole,
    schoolTopic = unit.schoolTopic,
    constituentName = cleanSchoolName(constituentUnit?.name),
    constituentAddress = constituentUnit?.address,
    constituentPatron = constituentUnit?.patron,
    boxKey = mailbox?.key,
    boxName = mailbox?.name,
    pupilLoginId = pupil.loginId,
    questionnaireRoot = links?.questionnaires,
)

internal fun Account.toPeriodEntities(): List<PeriodEntity> {
    val currentId = currentPeriod?.id
    return periods.map { PeriodEntity(it.id, it.number, isCurrent = it.id == currentId, it.start, it.end, it.level) }
}

internal fun AccountEntity.toRemote(periods: List<PeriodEntity>) = Account(
    unit = SchoolUnit(id = unitId, symbol = unitSymbol, restUrl = restUrl),
    pupil = Pupil(id = pupilId, loginId = pupilLoginId),
    login = Login(loginId, loginRole),
    mailbox = if (boxKey != null && boxName != null) MailAddress(boxKey, boxName) else null,
    periods = periods.map { it.toRemote() },
    constituentUnit = constituentId?.let { ConstituentUnit(it) },
    journal = Journal(journalStart, journalEnd, pupilNumber),
)

internal fun PeriodEntity.toRemote() = Period(id, number, isCurrent, start, end, level)

internal fun List<RemoteGrade>.toGradeEntities() = map { original ->
    val latest = generateSequence(original) { it.correctedGrade }.last()
    GradeEntity(
        id = original.id,
        periodId = latest.column.periodId,
        subjectId = latest.column.subject.id,
        subjectName = latest.column.subject.name,
        content = latest.content,
        value = latest.value,
        weight = latest.column.weight,
        columnName = latest.column.name,
        categoryName = latest.column.category?.name,
        comment = latest.comment,
        teacherName = latest.creator?.displayName,
        createdAt = latest.createdAt,
        color = latest.column.color.takeIf { it != 0 },
        categoryCode = latest.column.category?.code,
        modifiedAt = latest.modifiedAt,
        replacedContent = original.content.takeIf { latest !== original },
        percent = latest.contentRaw?.let(::gradePercent),
    )
}

// Only in brackets at the end, where VULCAN puts it: `ContentRaw` is `Content` plus ` (87%)` when one was entered.
private val PERCENT = Regex("""\(\s*(\d+(?:[.,]\d+)?)\s*%\s*\)\s*$""")

/** The percent at the end of a grade as the teacher typed it, as `87%`, or null when there is none. */
internal fun gradePercent(raw: String): String? = PERCENT.find(raw)?.groupValues?.get(1)?.let { "$it%" }

// A change's fields override the plan one by one, as in wulkanowy/sdk mergeTimetable. Its own row in
// [changes] comes first, because a split lesson's rows all share one substitution.
//
// The timetable holds every group's changes for the pupil's lessons, so a change for a group outside
// [ownGroups] is dropped and that lesson reads as planned. With no groups known nothing is dropped,
// because hiding a real change is worse than showing another group's.
internal fun List<RemoteLesson>.toLessonEntities(
    changes: List<RemoteScheduleChange> = emptyList(),
    ownGroups: Set<String> = emptySet(),
): List<LessonEntity> {
    val changesById = changes.associateBy { it.id }
    fun RemoteLesson.detail() = changesById[change?.id]
    fun RemoteLesson.isForAnotherGroup(): Boolean {
        val group = (detail()?.distribution ?: substitution?.distribution)?.name
        return ownGroups.isNotEmpty() && group != null && group !in ownGroups
    }

    return filter { it.visible }.groupBy { Triple(it.id, it.date, it.timeSlot?.position) }.values.flatMap { rows ->
        val (others, mine) = rows.partition { it.isForAnotherGroup() }
        mine.flatMap { it.toEntities(it.detail()) }
            .ifEmpty { others.first().copy(change = null, substitution = null).toEntities(detail = null) }
    }
}

private fun RemoteLesson.toEntities(detail: RemoteScheduleChange?): List<LessonEntity> {
    val lesson = this
    val change = lesson.substitution
    val status = lesson.status()
    val row = LessonEntity(
        id = lesson.id,
        date = lesson.date,
        startTime = lesson.timeSlot?.start,
        endTime = lesson.timeSlot?.end,
        position = lesson.timeSlot?.position ?: 0,
        subjectName = (detail?.subject ?: change?.subject ?: lesson.subject)?.name ?: lesson.event,
        teacherName = (detail?.teacherPrimary ?: change?.teacherPrimary ?: lesson.teacherPrimary)?.displayName,
        room = (detail?.room ?: change?.room ?: lesson.room)?.code,
        groupName = lesson.distribution?.name,
        status = status,
        note = listOf(
            detail?.pupilNote,
            change?.pupilNote,
            detail?.effect,
            change?.effect,
            detail?.reason,
            change?.reason,
        ).firstOrNull { !it.isNullOrBlank() },
        changeGroup = (detail?.distribution ?: change?.distribution)?.name,
        changeId = lesson.change?.id ?: change?.id ?: 0,
        // `withchanges` holds the plan and `schedule/changes` the replacement.
        plannedSubject = lesson.subject?.name?.takeIf {
            status == LessonStatus.Substituted && detail?.subject?.name.let { replacement -> replacement != null && replacement != it }
        },
        // The trip's name travels only in the reason of a class absence.
        tripName = change?.reason?.takeIf { lesson.isClassAbsence() && it.isNotBlank() },
    )
    val hasDestination = change?.changeDate != null || change?.timeSlot != null
    return if (status == LessonStatus.Moved && hasDestination) {
        val newDate = change.changeDate ?: lesson.date
        listOf(
            row.copy(movedTo = newDate),
            row.movedTo(newDate, change.timeSlot ?: lesson.timeSlot).copy(movedFrom = lesson.date),
        )
    } else {
        listOf(row)
    }
}

private fun LessonEntity.movedTo(newDate: LocalDate, slot: RemoteTimeSlot?) = copy(
    date = newDate,
    startTime = slot?.start,
    endTime = slot?.end,
    position = slot?.position ?: 0,
    status = LessonStatus.MovedHere,
)

private fun RemoteLesson.isClassAbsence() = (change?.type ?: substitution?.change?.type) == CHANGE_CLASS_ABSENT

// The top level is read first, and the type before ClassAbsence: a split lesson's rows share one
// substitution, so its flags can belong to the other row.
private fun RemoteLesson.status(): LessonStatus {
    val type = change?.type ?: substitution?.change?.type
    return when {
        change == null && substitution == null -> LessonStatus.Planned
        type == CHANGE_EXEMPTED || type == CHANGE_CLASS_ABSENT -> LessonStatus.Cancelled
        type == CHANGE_SUBSTITUTED -> LessonStatus.Substituted
        type == CHANGE_MOVED -> LessonStatus.Moved
        substitution?.classAbsence == true -> LessonStatus.Cancelled
        else -> LessonStatus.Changed
    }
}

internal fun List<RemoteAttendance>.toAttendanceEntities() = map {
    AttendanceEntity(
        id = it.id,
        date = it.date,
        position = it.timeSlot?.position,
        subjectName = it.subject?.name,
        topic = it.topic,
        teacherName = it.teacherPrimary?.displayName,
        lessonClassId = it.lessonClassId,
        justificationStatus = it.justificationStatus,
        presenceName = it.presenceType?.name,
        presenceSymbol = it.presenceType?.symbol,
        status = it.presenceType.toStatus(),
        startTime = it.timeSlot?.start,
        endTime = it.timeSlot?.end,
        groupName = it.distribution?.name,
    )
}

// Absence is checked before presence: the flags are independent, and a null type means the teacher
// has not marked the lesson yet, which must not read as attended. Only plain presence has been seen
// live, so "zwolni" and the school-reason flag follow the official legend and need real entries.
private fun RemotePresenceType?.toStatus(): AttendanceStatus = when {
    this == null -> AttendanceStatus.Unmarked
    legalAbsence -> AttendanceStatus.SchoolReason
    name.orEmpty().lowercase(Locale.ROOT).startsWith("zwolni") -> AttendanceStatus.Exempt
    absence && absenceJustified -> AttendanceStatus.Excused
    absence -> AttendanceStatus.Absent
    late && absenceJustified -> AttendanceStatus.ExcusedLate
    late -> AttendanceStatus.Late
    presence -> AttendanceStatus.Present
    else -> AttendanceStatus.Other
}

internal fun toTermSummaryEntities(
    periodId: Int,
    summaries: List<RemoteTermSummary>,
    averages: List<RemoteSubjectAverage>,
): List<TermSummaryEntity> {
    val summaryBySubject = summaries.associateBy { it.subject.id }
    val averageBySubject = averages.associateBy { it.subject.id }
    return (summaries.map { it.subject } + averages.map { it.subject }).distinctBy { it.id }.map { subject ->
        val summary = summaryBySubject[subject.id]
        TermSummaryEntity(
            periodId = periodId,
            subjectId = subject.id,
            subjectName = subject.name,
            position = subject.position,
            proposed = summary?.entry1?.ifBlank { null },
            final = summary?.entry2?.ifBlank { null },
            average = averageBySubject[subject.id]?.average?.replace(',', '.')?.toDoubleOrNull(),
        )
    }
}

/** Notes have no term of their own, so each takes the one its date falls in, or [current] if none. */
internal fun List<RemoteNote>.toBehaviourEntities(terms: List<Period>, current: Period) = map { note ->
    val date = note.validAt
    val term = terms.firstOrNull { term ->
        date != null && term.start?.let { date >= it } == true && term.end?.let { date <= it } == true
    } ?: current
    BehaviourGradeEntity(
        id = note.id,
        periodId = term.id,
        content = note.points?.let { "${it}p" }.orEmpty(),
        columnName = note.category?.name,
        comment = note.content,
        teacherName = note.creator?.displayName,
        createdAt = date,
        positive = note.points?.takeIf { it != 0 }?.let { it > 0 } ?: note.positive,
    )
}

/** VULCAN gives these times with no zone; its schools are Polish, so they are read as Polish wall time. */
internal fun List<RemoteSchoolInfo>.toSchoolInfoEntities() = map {
    SchoolInfoEntity(
        id = it.id,
        topic = it.topic,
        content = it.content,
        date = it.date,
        modifiedAt = it.modifiedAt?.atZone(SCHOOL_ZONE)?.toInstant(),
    )
}

private val SCHOOL_ZONE: ZoneId = ZoneId.of("Europe/Warsaw")

internal fun List<RemoteTeacher>.toTeacherEntities() = map {
    TeacherEntity(
        id = it.id,
        name = it.name,
        surname = it.surname,
        displayName = it.displayName,
        description = it.description,
    )
}

internal fun List<RemoteExam>.toExamEntities() = map {
    ExamEntity(
        id = it.id,
        subjectName = it.subject.name,
        type = it.type,
        description = it.content,
        deadline = it.deadline,
        createdAt = it.createdAt,
        modifiedAt = it.modifiedAt,
        teacherName = it.creator?.displayName,
    )
}

internal fun RemoteLuckyNumber?.toLuckyEntities() = listOfNotNull(this?.let { LuckyNumberEntity(it.day, it.number) })

internal fun List<RemoteVacation>.toDayOffEntities() = map { DayOffEntity(it.id, it.name, it.from, it.to) }

internal fun List<RemotePresenceMonth>.toPresenceMonthEntities() = map {
    PresenceMonthEntity(
        periodId = it.periodId,
        month = it.month,
        percentage = it.percentage,
        absences = it.absences,
        absencesJustified = it.absencesJustified,
        lateArrivals = it.lateArrivals,
        lateArrivalsJustified = it.lateArrivalsJustified,
        exemptions = it.exemptions,
        absencesDueToSchool = it.absencesDueToSchool,
    )
}
