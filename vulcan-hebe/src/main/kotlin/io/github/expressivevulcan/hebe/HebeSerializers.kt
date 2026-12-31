package io.github.expressivevulcan.hebe

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/**
 * Reads a calendar date from either generation of the API: a plain string (`2026-10-30`, with or
 * without a time after it, iris models) or an object with a `Date` field (wulkanowy/sdk Date.kt).
 */
internal object HebeDateSerializer : KSerializer<LocalDate> {

    private const val ISO_DATE_LENGTH = 10

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("HebeDate", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalDate =
        readHebeDate((decoder as JsonDecoder).decodeJsonElement()) ?: throw SerializationException("Unreadable date")

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    fun readHebeDate(element: JsonElement): LocalDate? {
        val text = when (element) {
            is JsonObject -> (element["Date"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> element.contentOrNull
            else -> null
        }
        return try {
            LocalDate.parse(text.orEmpty().take(ISO_DATE_LENGTH))
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

/** For dates nothing depends on: an unreadable one is null, so it cannot fail a whole domain. */
@OptIn(ExperimentalSerializationApi::class)
internal object HebeOptionalDateSerializer : KSerializer<LocalDate?> {

    override val descriptor: SerialDescriptor = HebeDateSerializer.descriptor.nullable

    override fun deserialize(decoder: Decoder): LocalDate? =
        HebeDateSerializer.readHebeDate((decoder as JsonDecoder).decodeJsonElement())

    override fun serialize(encoder: Encoder, value: LocalDate?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value.toString())
    }
}

/**
 * A wall-clock time in any of the shapes the API has used: `2026-09-18 10:00:00`, the same with a fraction,
 * a `Z` or an offset, epoch milliseconds, or an object with `Timestamp` or `Date` and `Time`. A time that
 * names its zone is moved to the school's. Unreadable or missing is null, as nothing depends on it.
 */
@OptIn(ExperimentalSerializationApi::class)
internal object HebeOptionalDateTimeSerializer : KSerializer<LocalDateTime?> {

    private val SCHOOL_ZONE: ZoneId = ZoneId.of("Europe/Warsaw")
    private const val EPOCH_SECONDS_LIMIT = 100_000_000_000L
    private const val MILLIS = 1000L
    private val SHORT_OFFSET = Regex("([+-]\\d{2})(\\d{2})?$")

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("HebeDateTime", PrimitiveKind.STRING).nullable

    override fun deserialize(decoder: Decoder): LocalDateTime? =
        readHebeDateTime((decoder as JsonDecoder).decodeJsonElement())

    fun readHebeDateTime(element: JsonElement?): LocalDateTime? = when (element) {
        is JsonPrimitive -> element.contentOrNull?.let(::parse)
        is JsonObject -> parse(listOfNotNull(element.text("Date"), element.text("Time")).joinToString("T"))
            ?: element.text("Timestamp")?.let(::parse)
        else -> null
    }

    private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    private fun parse(raw: String): LocalDateTime? {
        val text = raw.trim()
        text.toLongOrNull()?.let { epoch ->
            // Far more seconds than any school date has, so a number this size is milliseconds.
            val millis = if (epoch >= EPOCH_SECONDS_LIMIT) epoch else epoch * MILLIS
            return Instant.ofEpochMilli(millis).atZone(SCHOOL_ZONE).toLocalDateTime()
        }
        val iso = text.replaceFirst(Regex("(?<=\\d)\\s+(?=\\d)"), "T").replace(" ", "")
        return attempt { LocalDateTime.parse(iso) }
            ?: attempt { zoned(iso) }
            ?: attempt { LocalDate.parse(iso).atStartOfDay() }
    }

    private fun zoned(iso: String): LocalDateTime {
        // Java wants +02:00, and the API has been seen to write +0200 and +02 as well.
        val time = iso.substringAfter('T', "")
        val fixed = if (SHORT_OFFSET.containsMatchIn(time) && !time.takeLast(6).matches(Regex("[+-]\\d{2}:\\d{2}"))) {
            iso.replace(SHORT_OFFSET) { "${it.groupValues[1]}:${it.groupValues[2].ifEmpty { "00" }}" }
        } else iso
        return OffsetDateTime.parse(fixed).atZoneSameInstant(SCHOOL_ZONE).toLocalDateTime()
    }

    private inline fun <T> attempt(read: () -> T): T? = try {
        read()
    } catch (_: DateTimeParseException) {
        null
    }

    override fun serialize(encoder: Encoder, value: LocalDateTime?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value.toString())
    }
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
