package io.github.expressivevulcan.ui.home

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ClockTest {

    private class MovableClock(var current: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
    }

    @Test
    fun `ticks start now and then land on each new minute`() = runBlocking {
        val clock = MovableClock(Instant.parse("2026-10-29T08:20:30Z"))
        val waits = mutableListOf<Long>()

        val ticks = minuteTicks(clock) { millis ->
            waits += millis
            clock.current = clock.current.plusMillis(millis)
        }.take(3).toList()

        assertEquals(
            listOf(
                LocalDateTime.of(2026, 10, 29, 8, 20, 30),
                LocalDateTime.of(2026, 10, 29, 8, 21, 0),
                LocalDateTime.of(2026, 10, 29, 8, 22, 0),
            ),
            ticks,
        )
        assertEquals(listOf(30_000L, 60_000L), waits)
    }

    @Test
    fun `a tick carries across midnight`() = runBlocking {
        val clock = MovableClock(Instant.parse("2026-10-29T23:59:50Z"))

        val ticks = minuteTicks(clock) { clock.current = clock.current.plusMillis(it) }.take(2).toList()

        assertEquals(LocalDateTime.of(2026, 10, 30, 0, 0, 0), ticks[1])
    }
}
