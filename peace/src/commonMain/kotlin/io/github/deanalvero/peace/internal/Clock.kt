package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
internal fun Playback.ClockVariables() {
    val ids = scene.systemIds
    val frames = 1 in ids || 30 in ids || 31 in ids
    val clock = ids.any { it in 1..4 || it in 9..12 || it in 32..35 && it != 33 }
    if (!frames && !clock) return
    LaunchedEffect(this) {
        var start: Long? = null
        var last: Long? = null
        var lastSecond: Long? = null
        while (true) {
            if (frames) {
                val now = withFrameNanos { it }
                if (start == null) start = now
                if (30 in ids) publish(30, (now - start) / 1e9f)
                if (31 in ids) publish(31, (now - (last ?: now)) / 1e9f)
                last = now
            }
            if (clock) {
                val now = Clock.System.now()
                if (1 in ids) publish(1, now.epochSeconds.mod(3600) + now.nanosecondsOfSecond / 1e9f)
                if (lastSecond != now.epochSeconds) updateTime(now)
                lastSecond = now.epochSeconds
                if (!frames) delay(1000L - now.nanosecondsOfSecond / 1_000_000)
            }
        }
    }
}

internal fun Playback.updateTime(now: Instant) {
    val seconds = now.epochSeconds
    val ids = scene.systemIds
    if (2 in ids) publish(2, seconds.mod(3600).toFloat())
    if (3 in ids) publish(3, (seconds.mod(86400) / 60).toFloat())
    if (4 in ids) publish(4, (seconds.mod(86400) / 3600).toFloat())
    if (32 in ids) publish(32, seconds.toInt())
    if (11 in ids) publish(11, ((seconds.floorDiv(86400L) + 3).mod(7) + 1).toFloat())
    if (ids.none { it == 9 || it == 12 || it == 34 || it == 35 }) return
    val date = now.toString().substringBefore('T')
    val year = date.dropLast(6).toInt()
    val month = date.takeLast(5).take(2).toInt()
    val day = date.takeLast(2).toInt()
    val leap = month > 2 && year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    val offset = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)[month - 1]
    publish(9, month.toFloat())
    publish(12, day.toFloat())
    publish(34, (day + offset + if (leap) 1 else 0).toFloat())
    publish(35, year.toFloat())
}
