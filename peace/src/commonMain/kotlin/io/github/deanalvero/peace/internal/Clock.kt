package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal class FrameSchedule(rate: Int?) {
    private val period = rate?.let { 1_000_000_000L / it.coerceIn(1, 120) } ?: 0L
    private var next: Long? = null

    fun accept(now: Long): Boolean {
        if (period == 0L) return true
        val target = next ?: now
        if (now < target) return false
        next = now + period - (now - target) % period
        return true
    }
}

@Composable
internal fun Playback.ClockVariables() {
    val ids = scene.systemIds
    val frames = 1 in ids || 30 in ids || 31 in ids
    val clock = ids.any { it in 1..4 || it in 9..12 || it in 32..35 && it != 33 }
    if (manual || !frames && !clock) return
    LaunchedEffect(this) {
        val schedule = FrameSchedule(document.desiredFramesPerSecond)
        val secondPrecision = 2 in ids || 32 in ids
        var start: Long? = null
        var last: Long? = null
        var lastSecond: Long? = null
        var secondsInHour = 0
        while (true) {
            if (frames) {
                val now = withFrameNanos { it }
                if (manual) return@LaunchedEffect
                if (start == null) start = now
                if (!schedule.accept(now)) continue
                if (30 in ids) publish(30, (now - start) / 1e9f)
                if (31 in ids) publish(31, (now - (last ?: now)) / 1e9f)
                last = now
            }
            if (clock) {
                if (manual) return@LaunchedEffect
                val now = this@ClockVariables.clock.now()
                if (lastSecond != now.epochSeconds) {
                    val zone = offset(now).coerceIn(-64800, 64800)
                    secondsInHour = (now.epochSeconds + zone).mod(3600)
                    updateTime(now, zone)
                    lastSecond = now.epochSeconds
                } else if (1 in ids) {
                    publish(1, secondsInHour + now.nanosecondsOfSecond / 1e9f)
                }
                if (!frames) {
                    val seconds = if (secondPrecision) 1 else 60 - secondsInHour % 60
                    delay(seconds * 1000L - now.nanosecondsOfSecond / 1_000_000)
                }
            }
        }
    }
}

internal fun Playback.updateTime(now: Instant, zone: Int = offset(now)) {
    if (NOW in scene.systemIds) publish(NOW, now.toEpochMilliseconds())
    val offsetSeconds = zone.coerceIn(-64800, 64800)
    if (10 in scene.systemIds) publish(10, offsetSeconds.toFloat())
    val local = now + offsetSeconds.seconds
    val seconds = local.epochSeconds
    val ids = scene.systemIds
    if (1 in ids) publish(1, seconds.mod(3600) + local.nanosecondsOfSecond / 1e9f)
    if (2 in ids) publish(2, seconds.mod(3600).toFloat())
    if (3 in ids) publish(3, (seconds.mod(86400) / 60).toFloat())
    if (4 in ids) publish(4, (seconds.mod(86400) / 3600).toFloat())
    if (32 in ids) publish(32, now.epochSeconds.toInt())
    if (11 in ids) publish(11, ((seconds.floorDiv(86400L) + 3).mod(7) + 1).toFloat())
    if (ids.none { it == 9 || it == 12 || it == 34 || it == 35 }) return
    val date = local.toString().substringBefore('T')
    val year = date.dropLast(6).toInt()
    val month = date.takeLast(5).take(2).toInt()
    val day = date.takeLast(2).toInt()
    publish(9, month.toFloat())
    publish(12, day.toFloat())
    publish(34, dayOfYear(year, month, day).toFloat())
    publish(35, year.toFloat())
}
