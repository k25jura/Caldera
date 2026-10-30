package io.github.expressivevulcan.hebe

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * Reads a calendar date from either generation of the API: a plain string (`2026-10-30`, with or
 * without a time after it, iris models) or an object with a `Date` field (wulkanowy/sdk Date.kt).
 */
internal object HebeDateSerializer : KSerializer<LocalDate> {

    private const val ISO_DATE_LENGTH = 10

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("HebeDate", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalDate {
        val text = when (val element = (decoder as JsonDecoder).decodeJsonElement()) {
            is JsonObject -> (element["Date"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> element.contentOrNull
            else -> null
        }
        return try {
            LocalDate.parse(text.orEmpty().take(ISO_DATE_LENGTH))
        } catch (_: DateTimeParseException) {
            throw SerializationException("Unreadable date")
        }
    }

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
}

/** Reads `08:00` or `08:00:00`, the two forms the references show for time slots. */
internal object HebeTimeSerializer : KSerializer<LocalTime> {

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("HebeTime", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalTime = try {
        LocalTime.parse(decoder.decodeString())
    } catch (_: DateTimeParseException) {
        throw SerializationException("Unreadable time")
    }

    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
}
