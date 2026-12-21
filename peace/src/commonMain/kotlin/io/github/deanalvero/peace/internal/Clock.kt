package io.github.deanalvero.peace.internal

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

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

private val discreteFields = intArrayOf(2, 3, 4, 9, 10, 11, 12, 32, 34, 35, NOW)

private fun discreteIndex(id: Int): Int = when (id) {
    in 2..4 -> id - 2
    in 9..12 -> id - 6
    32 -> 7
    34, 35 -> id - 26
    NOW -> 10
    else -> -1
}

internal fun Scene.clockReads(): ClockReads? {
    val timed = systemIds.any { it == 1 || it == 30 || it == 31 || discreteIndex(it) >= 0 }
    return if (timed || wakes.isNotEmpty()) ClockReads(systemIds) else null
}

internal class ClockReads(ids: Set<Int>) {
    val continuous = 1 in ids || 30 in ids || 31 in ids
    val mask = discreteFields.indices.fold(0) { bits, i ->
        if (discreteFields[i] in ids) bits or (1 shl i) else bits
    }
    var drawn = false
    var frames = 0
        private set
    val reads = IntArray(discreteFields.size)
    private val probes = Array(reads.size) { i -> if (mask and (1 shl i) != 0) mutableIntStateOf(0) else null }
    private val delta = if (31 in ids) mutableIntStateOf(0) else null
    val wakeups = Channel<Unit>(Channel.CONFLATED)
    var waiting: ClockMode? = null

    fun advanceDelta() {
        delta?.let { it.intValue++ }
    }

    fun read(id: Int) {
        if (id == 1 || id == 30 || id == 31) {
            if (id == 31) delta?.intValue
            frames++
            if (waiting != null) wakeups.trySend(Unit)
        } else {
            val i = discreteIndex(id)
            if (i < 0) return
            probes[i]?.intValue
            reads[i]++
            if (waiting == ClockMode.Parked) wakeups.trySend(Unit)
        }
    }

    fun probe(i: Int) {
        probes[i]?.let { it.intValue++ }
    }
}

internal enum class ClockMode { Continuous, Discrete, Parked }

internal class ClockScheduler(private val reads: ClockReads, private val forced: Boolean) {
    private val initial = if (forced || reads.continuous) ClockMode.Continuous else ClockMode.Discrete
    var mode = initial
        private set
    private val baseline = reads.reads.copyOf()
    private val idle = IntArray(baseline.size)
    private val backoff = IntArray(baseline.size)
    private var frame = reads.frames
    private var quiet = 0
    private var changes = 0
    private var pending = false

    private companion object {
        const val IdleFrames = 3
        const val IdleChanges = 2
        const val ProbeBackoffTicks = 60
    }

    fun written(changed: Int) {
        if (forced) return
        changes = changed
        if (mode == ClockMode.Discrete && reads.drawn) {
            for (i in idle.indices) {
                val bit = 1 shl i
                if (reads.mask and bit == 0 || changed and bit != 0 || idle[i] >= IdleChanges) continue
                if (backoff[i] > 0) backoff[i]-- else {
                    reads.probe(i)
                    changes = changes or bit
                }
            }
        }
        frame = reads.frames
        reads.reads.copyInto(baseline)
        pending = true
    }

    fun evaluate(): ClockMode {
        if (!pending) return mode
        pending = false
        if (!reads.drawn) return mode
        var discrete = false
        for (i in idle.indices) {
            val bit = 1 shl i
            if (reads.mask and bit == 0) continue
            if (baseline[i] != reads.reads[i]) {
                idle[i] = 0
                backoff[i] = ProbeBackoffTicks
            } else if (changes and bit != 0) idle[i]++
            if (idle[i] < IdleChanges) discrete = true
        }
        if (reads.frames != frame && reads.continuous) {
            quiet = 0
            mode = ClockMode.Continuous
        } else if (mode != ClockMode.Continuous || ++quiet >= IdleFrames) {
            mode = if (discrete) ClockMode.Discrete else ClockMode.Parked
        }
        return mode
    }

    suspend fun awaitTick(millis: Long) {
        if (mode == ClockMode.Discrete && !reads.continuous) {
            delay(millis)
            return
        }
        reads.wakeups.tryReceive()
        reads.waiting = mode
        try {
            if (mode == ClockMode.Parked) {
                if (frame == reads.frames && baseline.contentEquals(reads.reads)) reads.wakeups.receive()
                mode = initial
                quiet = 0
                idle.fill(0)
                backoff.fill(0)
            } else if (frame == reads.frames) {
                withTimeoutOrNull(millis) { reads.wakeups.receive() }
            }
        } finally {
            reads.waiting = null
        }
    }
}

@Composable
internal fun Playback.ClockVariables(particles: Boolean): Modifier {
    val reads = timeReads ?: return Modifier
    if (manual) return Modifier
    val forced = scene.wakes.isNotEmpty() || particles
    DisposableEffect(reads) {
        onDispose { reads.drawn = false }
    }
    LaunchedEffect(this, revision, forced) {
        val scheduler = ClockScheduler(reads, forced)
        val schedule = FrameSchedule(document.desiredFramesPerSecond)
        val ids = scene.systemIds
        var start: Long? = null
        var last: Long? = null
        var second: Long? = null
        var secondsInHour = 0
        while (true) {
            val frame = withInfiniteAnimationFrameNanos { it }
            if (manual) return@LaunchedEffect
            if (start == null) start = frame
            if (!schedule.accept(frame)) continue
            val mode = scheduler.evaluate()
            if (mode == ClockMode.Parked) {
                scheduler.awaitTick(0)
                continue
            }
            if (mode == ClockMode.Continuous) {
                if (30 in ids) publish(30, (frame - start) / 1e9f)
                if (31 in ids) {
                    publish(31, (frame - (last ?: frame)) / 1e9f)
                    reads.advanceDelta()
                }
                last = frame
            }
            var wait = 0L
            var changed = 0
            if (reads.mask != 0 || 1 in ids) {
                val now = clock.now()
                if (second != now.epochSeconds) {
                    val zone = offset(now).coerceIn(-64800, 64800)
                    secondsInHour = (now.epochSeconds + zone).mod(3600)
                    changed = updateTime(now, zone)
                    second = now.epochSeconds
                } else if (1 in ids && mode == ClockMode.Continuous) {
                    publish(1, secondsInHour + now.nanosecondsOfSecond / 1e9f)
                }
                wait = 1000L - now.nanosecondsOfSecond / 1_000_000
            }
            scheduler.written(changed)
            if (mode == ClockMode.Discrete) scheduler.awaitTick(wait)
        }
    }
    return if (forced) Modifier else Modifier.drawWithContent {
        drawContent()
        reads.drawn = true
    }
}

internal fun Playback.updateTime(now: Instant, zone: Int = offset(now)): Int {
    var changed = 0
    fun publish(id: Int, value: Any) {
        if (systemValue(id) == value) return
        this@updateTime.publish(id, value)
        if (id != 1) changed = changed or (1 shl discreteIndex(id))
    }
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
    if (ids.none { it == 9 || it == 12 || it == 34 || it == 35 }) return changed
    val date = local.toString().substringBefore('T')
    val year = date.dropLast(6).toInt()
    val month = date.takeLast(5).take(2).toInt()
    val day = date.takeLast(2).toInt()
    publish(9, month.toFloat())
    publish(12, day.toFloat())
    publish(34, dayOfYear(year, month, day).toFloat())
    publish(35, year.toFloat())
    return changed
}
