@file:OptIn(ExperimentalSerializationApi::class)

package io.github.expressivevulcan.hebe

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.time.LocalDate

/** A completed pairing. [tenantUrl] is the root that account lookups hang off. */
data class Registration(val tenantUrl: String)

@Serializable
data class Account(
    @SerialName("Unit") val unit: SchoolUnit,
    @SerialName("Pupil") val pupil: Pupil,
    @SerialName("ClassDisplay") val classDisplay: String? = null,
    @SerialName("Periods") val periods: List<Period> = emptyList(),
    @SerialName("ConstituentUnit") val constituentUnit: ConstituentUnit? = null,
    @SerialName("Login") val login: Login? = null,
    @SerialName("Journal") val journal: Journal? = null,
    @SerialName("MessageBox") val mailbox: MailAddress? = null,
    @SerialName("Links") val links: SchoolLinks? = null,
    @SerialName("EducatorsList") val educators: List<Educator> = emptyList(),
) {
    /** The period marked current, or the last one between terms when the server marks none. */
    val currentPeriod: Period?
        get() = periods.firstOrNull { it.current } ?: periods.lastOrNull()
}

@Serializable
data class SchoolUnit(
    @SerialName("Id") val id: Int,
    @SerialName("Symbol") val symbol: String,
    @SerialName("RestURL") val restUrl: String,
    @SerialName("DisplayName") val displayName: String? = null,
    @SerialName("Short") val short: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("Patron") val patron: String? = null,
    @SerialName("SchoolTopic") val schoolTopic: String? = null,
)

/** The school within a [SchoolUnit]. Holidays and the lucky number are keyed on its id. */
@Serializable
data class ConstituentUnit(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("Patron") val patron: String? = null,
    @SerialName("SchoolTopic") val schoolTopic: String? = null,
)

/** The sign-in this account belongs to; the server can send it as null. */
@Serializable
data class Login(
    @SerialName("Id") val id: Int? = null,
    @SerialName("LoginRole") val loginRole: String? = null,
)

/** The pupil's school year, which [Account.periods] may not cover: VULCAN can list only the current term. */
@Serializable
data class Journal(
    @SerialName("StartAt")
    @JsonNames("Start")
    @Serializable(with = HebeDateSerializer::class)
    val start: LocalDate? = null,
    @SerialName("EndAt")
    @JsonNames("End")
    @Serializable(with = HebeDateSerializer::class)
    val end: LocalDate? = null,
    @SerialName("PupilNumber") val pupilNumber: Int? = null,
)

@Serializable
data class Educator(
    @SerialName("Name") val name: String? = null,
)

@Serializable
data class Pupil(
    @SerialName("Id") val id: Int,
    @SerialName("FirstName") val firstName: String? = null,
    @SerialName("Surname") val surname: String? = null,
    @SerialName("LoginId") val loginId: Int? = null,
)

@Serializable
data class Period(
    @SerialName("Id") val id: Int,
    @SerialName("Number") val number: Int? = null,
    @SerialName("Current") val current: Boolean = false,
    @SerialName("StartAt")
    @JsonNames("Start")
    @Serializable(with = HebeDateSerializer::class)
    val start: LocalDate? = null,
    @SerialName("EndAt")
    @JsonNames("End")
    @Serializable(with = HebeDateSerializer::class)
    val end: LocalDate? = null,
    @SerialName("Level") val level: Int? = null,
)

@Serializable
internal data class ApiRequest<T>(
    @SerialName("AppName") val appName: String,
    @SerialName("AppVersion") val appVersion: String,
    @SerialName("NotificationToken") val notificationToken: String,
    @SerialName("API") val api: Int,
    @SerialName("RequestId") val requestId: String,
    @SerialName("Timestamp") val timestamp: Long,
    @SerialName("TimestampFormatted") val timestampFormatted: String,
    @SerialName("Envelope") val envelope: T,
)

@Serializable
internal data class RegisterRequest(
    @SerialName("OS") val os: String,
    @SerialName("Certificate") val certificate: String,
    @SerialName("CertificateType") val certificateType: String,
    @SerialName("DeviceModel") val deviceModel: String,
    @SerialName("SelfIdentifier") val selfIdentifier: String,
    @SerialName("CertificateThumbprint") val certificateThumbprint: String,
    @SerialName("SecurityToken") val securityToken: String,
    @SerialName("PIN") val pin: String,
)

@Serializable
internal data class RegisterResponse(
    @SerialName("RestURL") val restUrl: String? = null,
)

@Serializable
internal data class ApiStatus(
    @SerialName("Code") val code: Int,
    @SerialName("Message") val message: String = "",
)

@Serializable
internal data class ApiStatusResponse(
    @SerialName("Status") val status: ApiStatus,
)

@Serializable
internal data class ApiEnvelope<T>(
    @SerialName("Envelope") val envelope: T? = null,
)
