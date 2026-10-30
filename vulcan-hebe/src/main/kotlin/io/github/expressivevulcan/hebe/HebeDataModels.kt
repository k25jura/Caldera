@file:OptIn(ExperimentalSerializationApi::class)

package io.github.expressivevulcan.hebe

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.time.LocalDate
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
)

@Serializable
data class RemoteGradeColumn(
    @SerialName("Id") val id: Int,
    @SerialName("PeriodId") val periodId: Int,
    @SerialName("Name") val name: String = "",
    @SerialName("Weight") val weight: Double,
    @SerialName("Subject") val subject: RemoteSubject,
    @SerialName("Category") val category: RemoteGradeCategory? = null,
)

@Serializable
data class RemoteGrade(
    @SerialName("Id") val id: Int,
    @SerialName("Content") val content: String,
    @SerialName("Value") val value: Double? = null,
    @SerialName("Comment") val comment: String? = null,
    @SerialName("CreatedAt")
    @JsonNames("DateCreated")
    @Serializable(with = HebeDateSerializer::class)
    val createdAt: LocalDate? = null,
    @SerialName("Creator") val creator: RemoteEmployee? = null,
    @SerialName("Column") val column: RemoteGradeColumn,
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
data class RemoteSubstitution(
    @SerialName("PupilNote") val pupilNote: String? = null,
    @SerialName("Reason") val reason: String? = null,
    @SerialName("Room") val room: RemoteRoom? = null,
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("ClassAbsence") val classAbsence: Boolean = false,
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
)

@Serializable
data class RemotePresenceType(
    @SerialName("Symbol") val symbol: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("Presence") val presence: Boolean = false,
    @SerialName("Absence") val absence: Boolean = false,
    @SerialName("Late") val late: Boolean = false,
    @SerialName("AbsenceJustified") val absenceJustified: Boolean = false,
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
    @SerialName("PresenceType") val presenceType: RemotePresenceType? = null,
)
