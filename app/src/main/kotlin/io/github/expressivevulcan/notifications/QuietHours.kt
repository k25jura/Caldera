package io.github.expressivevulcan.notifications

import java.time.LocalTime

private val QUIET_FROM = LocalTime.of(22, 0)
private val QUIET_UNTIL = LocalTime.of(6, 0)

/** 22:00 inclusive to 06:00 exclusive, local time. No check runs then, whatever asked for it. */
fun isQuiet(time: LocalTime): Boolean = time >= QUIET_FROM || time < QUIET_UNTIL
