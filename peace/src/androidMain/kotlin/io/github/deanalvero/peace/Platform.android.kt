package io.github.deanalvero.peace

actual fun platform() = "Android"

internal actual fun localOffsetSeconds(epochMillis: Long): Int =
    java.util.TimeZone.getDefault().getOffset(epochMillis) / 1000