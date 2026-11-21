package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.NotificationSettings
import java.time.LocalTime

/** The start is inclusive and the end is exclusive, in the device's local time. */
internal fun NotificationSettings.isQuiet(time: LocalTime): Boolean = quietHours &&
    if (quietStartsAt > quietEndsAt) time >= quietStartsAt || time < quietEndsAt
    else time >= quietStartsAt && time < quietEndsAt
