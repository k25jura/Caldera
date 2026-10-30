package io.github.expressivevulcan.hebe

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A completed pairing. [tenantUrl] is the root that account lookups hang off. */
data class Registration(val tenantUrl: String)

@Serializable
data class Account(
    @SerialName("Unit") val unit: SchoolUnit,
    @SerialName("Pupil") val pupil: Pupil,
    @SerialName("Periods") val periods: List<Period> = emptyList(),
)

@Serializable
data class SchoolUnit(
    @SerialName("Id") val id: Int,
    @SerialName("Symbol") val symbol: String,
    @SerialName("RestURL") val restUrl: String,
)

@Serializable
data class Pupil(
    @SerialName("Id") val id: Int,
)

@Serializable
data class Period(
    @SerialName("Id") val id: Int,
    @SerialName("Current") val current: Boolean = false,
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
