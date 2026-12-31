package io.github.expressivevulcan.hebe

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

@Serializable
data class SchoolLinks(@SerialName("QuestionnaireRoot") val questionnaires: String? = null)

@Serializable
data class MailAddress(
    @SerialName("GlobalKey") val key: String,
    @SerialName("Name") val name: String,
    @SerialName("Group") val group: String? = null,
)

@Serializable
data class Attachment(@SerialName("Name") val name: String, @SerialName("Link") val link: String)

enum class MailFolder(val path: String) { Inbox("received"), Sent("sent"), Trash("deleted") }

@Serializable
data class RemoteMail(
    @SerialName("Id") val id: String,
    @SerialName("GlobalKey") val key: String,
    @SerialName("ThreadKey") val thread: String? = null,
    @SerialName("Sender") val sender: MailAddress,
    @SerialName("Receiver") val receivers: List<MailAddress> = emptyList(),
    @SerialName("SentAt") @Serializable(with = HebeOptionalDateTimeSerializer::class) val sent: LocalDateTime? = null,
    @SerialName("ReadAt") val read: String? = null,
    @SerialName("Subject") val subject: String = "",
    @SerialName("Content") val content: String = "",
    @SerialName("Withdrawn") val withdrawn: Boolean = false,
    @SerialName("Attachments") val attachments: List<Attachment> = emptyList(),
)

enum class Bulletin(val path: String) {
    Homework("homework/byPupil"),
    Meetings("meetings/byPupil"),
    Announcements("announcements/byPupil"),
    Planned("lesson/planned/byPupil"),
    Extra("schedule/extra/withchanges/byPupil"),
}

/** DateAt is a wall time on meetings, a date on additional lessons. */
@Serializable
data class RemoteBulletin(
    @SerialName("Id") val id: Int,
    @SerialName("Title") val title: String? = null,
    @SerialName("Content") val content: String? = null,
    @SerialName("Attachments") val attachments: List<Attachment> = emptyList(),
    @SerialName("Subject") val subject: RemoteSubject? = null,
    @SerialName("Creator") val creator: RemoteEmployee? = null,
    @SerialName("DeadlineAt") @Serializable(with = HebeOptionalDateSerializer::class) val deadline: LocalDate? = null,
    @SerialName("IsAnswerRequired") val answerRequired: Boolean = false,
    @SerialName("CreatedAt") @Serializable(with = HebeOptionalDateTimeSerializer::class) val createdAt: LocalDateTime? = null,
    @SerialName("AnswerAt") @Serializable(with = HebeOptionalDateTimeSerializer::class) val answerAt: LocalDateTime? = null,
    @SerialName("From") @Serializable(with = HebeOptionalDateSerializer::class) val from: LocalDate? = null,
    @SerialName("To") @Serializable(with = HebeOptionalDateSerializer::class) val to: LocalDate? = null,
    @SerialName("Sender") val sender: RemoteEmployee? = null,
    @SerialName("Why") val why: String? = null,
    @SerialName("Where") val where: String? = null,
    @SerialName("Agenda") val agenda: String? = null,
    @SerialName("AdditionalInfo") val info: String? = null,
    @SerialName("Online") val online: String? = null,
    @SerialName("DateAt") val date: String? = null,
    @SerialName("DayAt") @Serializable(with = HebeOptionalDateSerializer::class) val day: LocalDate? = null,
    @SerialName("Topic") val topic: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("TeacherPrimary") val teacherPrimary: RemoteEmployee? = null,
    @SerialName("Teacher") val teacher: RemoteEmployee? = null,
    @SerialName("ExtraDescription") val extra: String? = null,
    @SerialName("ScheduleDescription") val description: String? = null,
    @SerialName("SchedulePupilDescription") val pupilDescription: String? = null,
    @SerialName("Room") val room: RemoteRoom? = null,
    @SerialName("TimeSlot") val slot: RemoteTimeSlot? = null,
    @SerialName("Substitution") val change: RemoteScheduleChange? = null,
)
