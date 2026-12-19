package io.github.deanalvero.peace

import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone

actual fun platform() = "iOS"

internal actual fun localOffsetSeconds(epochMillis: Long): Int =
    platform.Foundation.NSTimeZone.localTimeZone.secondsFromGMTForDate(
        platform.Foundation.NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0),
    ).toInt()