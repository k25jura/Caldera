@file:OptIn(ExperimentalSerializationApi::class)

package io.github.expressivevulcan.hebe

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * Field names are VULCAN's and must stay exact. @SerialName is the spelling in iris's 2025 models;
 * @JsonNames carries the older spelling from wulkanowy/sdk. Only what the app shows or keys on is
 * required: everything else is optional so a new or dropped field cannot fail a whole sync.
 */

@Serializable
data class RemoteSubject(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String,
    @SerialName("Position") val position: Int = 0,
)

@Serializable
data class RemoteEmployee(
    @SerialName("Id") val id: Int? = null,
    @SerialName("DisplayName") val displayName: String? = null,
)

@Serializable
data class RemoteGradeCategory(
    @SerialName("Id") val id: Int? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("Code") val code: String? = null,
)

@Serializable
data class RemoteGradeColumn(
    @SerialName("Id") val id: Int,
    @SerialName("PeriodId") val periodId: Int,
    @SerialName("Name") val name: String = "",
    @SerialName("Weight") val weight: Double,
    @SerialName("Subject") val subject: RemoteSubject,
    @SerialName("Category") val category: RemoteGradeCategory? = null,
    @SerialName("Color") val color: Int = 0,
)

@Serializable
data class RemoteGrade(
    @SerialName("Id") val id: Int,
    @SerialName("Content") val content: String,
    /** The grade as the teacher typed it, which can add a percent: `5 (87%)`. */
    @SerialName("ContentRaw") val contentRaw: String? = null,
    @SerialName("Value") val value: Double? = null,
    @SerialName("Comment") val comment: String? = null,
    @SerialName("CreatedAt")
    @JsonNames("DateCreated")
    @Serializable(with = HebeDateSerializer::class)
    val createdAt: LocalDate? = null,
    @SerialName("Creator") val creator: RemoteEmployee? = null,
    @SerialName("Column") val column: RemoteGradeColumn,
    @SerialName("ModifiedAt")
    @JsonNames("DateModify")
    @Serializable(with = HebeOptionalDateSerializer::class)
    val modifiedAt: LocalDate? = null,
    @SerialName("CorrectedGrade") val correctedGrade: RemoteGrade? = null,
)

@Serializable
data class RemoteTimeSlot(
    @SerialName("Start") @Serializable(with = HebeTimeSerializer::class) val start: LocalTime,
    @SerialName("End") @Serializable(with = HebeTimeSerializer::class) val end: LocalTime,
    @SerialName("Position") val position: Int = 0,
)

@Serializable
data class RemoteRoom(
    @SerialName("Code") val code: String? = null,
)

@Serializable
data class RemoteDistribution(
    @SerialName("Name") val name: String? = null,
)

@Serializable
data class RemoteChange(
    @SerialName("Type") val type: Int? = null,
    @SerialName("Separation") val separation: Boolean = false,
    @SerialName("Id") val id: Int? = null,
)

@Serializable
data class RemoteSubstitution(
    @SerialName("PupilNote") val pupilNote: String? = null,
    @SerialName("Reason") val reason: String? = null,
    @SerialName("Room") val room: RemoteRoom? = null,
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("ClassAbsence") val classAbsence: Boolean = false,
    @SerialName("Change") val change: RemoteChange? = null,
    @SerialName("Distribution") val distribution: RemoteDistribution? = null,
    @SerialName("TimeSlot") val timeSlot: RemoteTimeSlot? = null,
    @SerialName("ChangeDateAt")
    @Serializable(with = HebeOptionalDateSerializer::class)
    val changeDate: LocalDate? = null,
    @SerialName("TeacherAbsenceEffectName") val effect: String? = null,
    @SerialName("Id") val id: Int? = null,
)

@Serializable
data class RemoteLesson(
    @SerialName("Id") val id: Int,
    @SerialName("DateAt")
    @JsonNames("Date")
    @Serializable(with = HebeDateSerializer::class)
    val date: LocalDate,
    @SerialName("Event") val event: String? = null,
    @SerialName("Room") val room: RemoteRoom? = null,
    @SerialName("TimeSlot") val timeSlot: RemoteTimeSlot? = null,
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("Distribution") val distribution: RemoteDistribution? = null,
    @SerialName("Substitution") val substitution: RemoteSubstitution? = null,
    @SerialName("Visible") val visible: Boolean = true,
    @SerialName("Change") val change: RemoteChange? = null,
)

@Serializable
data class RemotePresenceType(
    @SerialName("Symbol") val symbol: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("Presence") val presence: Boolean = false,
    @SerialName("Absence") val absence: Boolean = false,
    @SerialName("Late") val late: Boolean = false,
    @SerialName("AbsenceJustified") val absenceJustified: Boolean = false,
    @SerialName("LegalAbsence") val legalAbsence: Boolean = false,
)

@Serializable
data class RemoteAttendance(
    @SerialName("Id") val id: Int,
    @SerialName("DayAt")
    @JsonNames("Day")
    @Serializable(with = HebeDateSerializer::class)
    val date: LocalDate,
    @SerialName("LessonNumber") val lessonNumber: Int? = null,
    @SerialName("Topic") val topic: String? = null,
    @SerialName("TimeSlot") val timeSlot: RemoteTimeSlot? = null,
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("LessonClassId") val lessonClassId: Int? = null,
    @SerialName("JustificationStatus") val justificationStatus: Int? = null,
    @SerialName("PresenceType") val presenceType: RemotePresenceType? = null,
    @SerialName("Distribution") val distribution: RemoteDistribution? = null,
)

/**
 * One change to the timetable, linked by [id] to a lesson's `Change.Id`. It is the only place a
 * substitute's subject, teacher and group appear: a split lesson's rows all carry the same
 * `Substitution`, so the lesson itself cannot describe them.
 */
@Serializable
data class RemoteScheduleChange(
    @SerialName("Id") val id: Int,
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("Room") val room: RemoteRoom? = null,
    @SerialName("Distribution") val distribution: RemoteDistribution? = null,
    @SerialName("PupilNote") val pupilNote: String? = null,
    @SerialName("Reason") val reason: String? = null,
    @SerialName("TeacherAbsenceEffectName") val effect: String? = null,
)

@Serializable
data class RemoteTermSummary(
    @SerialName("Id") val id: Int,
    @SerialName("PeriodId") val periodId: Int,
    @SerialName("Subject") val subject: RemoteSubject,
    @SerialName("Entry_1") val entry1: String? = null,
    @SerialName("Entry_2") val entry2: String? = null,
)

@Serializable
data class RemoteSubjectAverage(
    @SerialName("Id") val id: Int,
    @SerialName("PeriodId") val periodId: Int,
    @SerialName("Subject") val subject: RemoteSubject,
    @SerialName("Average") val average: String? = null,
)

@Serializable
data class RemoteNoteCategory(
    @SerialName("Name") val name: String? = null,
)

/** Some schools return Positive=false even on awards. Prefer the sign of nonzero points. */
@Serializable
data class RemoteNote(
    @SerialName("Id") val id: Int,
    @SerialName("ValidAt")
    @Serializable(with = HebeDateSerializer::class)
    val validAt: LocalDate? = null,
    @SerialName("Points") val points: Int? = null,
    @SerialName("Content") val content: String? = null,
    @SerialName("Positive") val positive: Boolean? = null,
    @SerialName("Category") val category: RemoteNoteCategory? = null,
    @SerialName("Creator") val creator: RemoteEmployee? = null,
)

/** `Availability` and `UnitId` are left out: nothing here filters on them. */
@Serializable
data class RemoteSchoolInfo(
    @SerialName("Id") val id: Int,
    @SerialName("Topic") val topic: String = "",
    @SerialName("Content") val content: String = "",
    @SerialName("DateAt") @Serializable(with = HebeOptionalDateSerializer::class) val date: LocalDate? = null,
    @SerialName("ModifiedAt")
    @Serializable(with = HebeOptionalDateTimeSerializer::class)
    val modifiedAt: LocalDateTime? = null,
)

/** `Position` and `BoxId` are left out: nothing here shows or keys on them. */
@Serializable
data class RemoteTeacher(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String? = null,
    @SerialName("Surname") val surname: String? = null,
    @SerialName("DisplayName") val displayName: String? = null,
    @SerialName("Description") val description: String? = null,
)

@Serializable
data class RemoteExam(
    @SerialName("Id") val id: Int,
    @SerialName("Type") val type: String = "",
    @SerialName("Content") val content: String = "",
    @SerialName("DeadlineAt")
    @JsonNames("Deadline")
    @Serializable(with = HebeDateSerializer::class)
    val deadline: LocalDate,
    @SerialName("CreatedAt")
    @JsonNames("DateCreated")
    @Serializable(with = HebeOptionalDateSerializer::class)
    val createdAt: LocalDate? = null,
    @SerialName("ModifiedAt")
    @JsonNames("DateModify")
    @Serializable(with = HebeOptionalDateSerializer::class)
    val modifiedAt: LocalDate? = null,
    @SerialName("Creator") val creator: RemoteEmployee? = null,
    @SerialName("Subject") val subject: RemoteSubject,
)

@Serializable
data class RemoteLuckyNumber(
    @SerialName("Day") @Serializable(with = HebeDateSerializer::class) val day: LocalDate,
    @SerialName("Number") val number: Int,
)

@Serializable
data class RemoteVacation(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String,
    @SerialName("From") @Serializable(with = HebeDateSerializer::class) val from: LocalDate,
    @SerialName("To") @Serializable(with = HebeDateSerializer::class) val to: LocalDate,
)

@Serializable
data class RemotePresenceMonth(
    @SerialName("PeriodId") val periodId: Int,
    @SerialName("Month") val month: Int,
    @SerialName("PresencePercentage") val percentage: Double? = null,
    @SerialName("Absences") val absences: Int = 0,
    @SerialName("AbsencesJustified") val absencesJustified: Int = 0,
    @SerialName("LateArrivals") val lateArrivals: Int = 0,
    @SerialName("LateArrivalsJustified") val lateArrivalsJustified: Int = 0,
    @SerialName("Exemptions") val exemptions: Int = 0,
    @SerialName("AbsencesDueToSchool") val absencesDueToSchool: Int = 0,
)
