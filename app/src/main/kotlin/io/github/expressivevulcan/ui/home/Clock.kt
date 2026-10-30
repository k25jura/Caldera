package io.github.expressivevulcan.ui.home

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.LocalDateTime

private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_SECOND = 1_000L
private const val NANOS_PER_MILLI = 1_000_000L

/** The current time now and on every new minute, so Today moves on while the app stays open. */
fun minuteTicks(clock: Clock, delayMillis: suspend (Long) -> Unit = { delay(it) }): Flow<LocalDateTime> = flow {
    while (true) {
        val now = LocalDateTime.now(clock)
        emit(now)
        delayMillis(MILLIS_PER_MINUTE - now.second * MILLIS_PER_SECOND - now.nano / NANOS_PER_MILLI)
    }
}
