package io.github.expressivevulcan.hebe

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class HebeDateTimeTest {

    private fun read(json: String) = HebeOptionalDateTimeSerializer.readHebeDateTime(Json.parseToJsonElement(json))

    private val ten: LocalDateTime = LocalDateTime.of(2026, 9, 18, 10, 0)

    @Test
    fun `reads the shape mail is sent in, with seven fraction digits and an offset`() {
        assertEquals(ten.plusNanos(123_456_700), read("\"2026-09-18T10:00:00.1234567+02:00\""))
    }

    @Test
    fun `moves a time in another zone to the school's`() {
        assertEquals(ten, read("\"2026-09-18T08:00:00Z\""))
        assertEquals(ten, read("\"2026-09-18T08:00:00+0000\""))
        assertEquals(ten, read("\"2026-09-18T08:00:00+00\""))
    }

    @Test
    fun `keeps a plain wall time as it is`() {
        assertEquals(ten, read("\"2026-09-18 10:00:00\""))
        assertEquals(ten, read("\"2026-09-18T10:00:00\""))
        assertEquals(ten.toLocalDate().atStartOfDay(), read("\"2026-09-18\""))
    }

    @Test
    fun `reads epoch milliseconds and the older object`() {
        assertEquals(ten, read("1789718400000"))
        assertEquals(ten, read("""{"Timestamp":1789718400000,"Date":"2026-09-18","Time":"10:00:00"}"""))
        assertEquals(ten, read("""{"Timestamp":1789718400000}"""))
    }

    @Test
    fun `anything else is no date rather than a failed sync`() {
        assertNull(read("null"))
        assertNull(read("\"\""))
        assertNull(read("\"wkrótce\""))
        assertNull(read("[]"))
        assertNull(read("{}"))
    }
}
