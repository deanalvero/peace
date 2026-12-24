package io.github.deanalvero.peace.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import io.github.deanalvero.peace.analytics.internal.ReplaySegment
import io.github.deanalvero.peace.analytics.internal.ReplayTimeline
import io.github.deanalvero.peace.analytics.internal.ReplayTouch
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.SessionLog
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.collectLatest

public enum class ReplayStatus { Paused, Playing, Rewinding, FastForwarding, Ended }

public enum class ReplayMarkerKind { Opened, Tap, Scroll, Navigation }

@Immutable
public data class ReplayMarker(val position: Duration, val kind: ReplayMarkerKind)

@Stable
public class SessionReplayState(public val log: SessionLog) {
    private val timeline = ReplayTimeline(log)
    private var positionMillis by mutableDoubleStateOf(0.0)
    private var normalSpeed by mutableFloatStateOf(1f)

    public val duration: Duration get() = timeline.duration.milliseconds
    public val position: Duration get() = positionMillis.toLong().milliseconds
    public val markers: List<ReplayMarker> get() = timeline.markers

    public var status: ReplayStatus by mutableStateOf(ReplayStatus.Paused)
        private set
    public var rate: Float by mutableFloatStateOf(1f)
        private set
    public var skipIdle: Boolean by mutableStateOf(false)
    public var loop: Boolean by mutableStateOf(false)
    public var speed: Float
        get() = normalSpeed
        set(value) {
            require(value > 0f && value.isFinite()) { "speed must be positive" }
            normalSpeed = value
        }

    public val isMoving: Boolean
        get() = status == ReplayStatus.Playing || status == ReplayStatus.Rewinding || status == ReplayStatus.FastForwarding

    internal val segment: ReplaySegment by derivedStateOf { timeline.segment(positionMillis.toLong()) }
    internal val environment: PlayerEnvironment by derivedStateOf { segment.environment(positionMillis.toLong()) }
    internal val touches: List<ReplayTouch> get() = segment.touches(positionMillis)

    init {
        moveTo(0.0)
    }

    public fun play() {
        if (positionMillis >= timeline.duration) moveTo(0.0)
        status = ReplayStatus.Playing
    }

    public fun pause() {
        if (isMoving) status = ReplayStatus.Paused
    }

    public fun stop() {
        status = ReplayStatus.Paused
        moveTo(0.0)
    }

    public fun rewind(rate: Float = 2f) {
        require(rate > 0f && rate.isFinite()) { "rate must be positive" }
        this.rate = rate
        status = ReplayStatus.Rewinding
    }

    public fun fastForward(rate: Float = 2f) {
        require(rate > 0f && rate.isFinite()) { "rate must be positive" }
        this.rate = rate
        status = ReplayStatus.FastForwarding
    }

    public fun skip(by: Duration) {
        seekTo(position + by)
    }

    public fun seekTo(position: Duration) {
        if (status == ReplayStatus.Ended) status = ReplayStatus.Paused
        moveTo(position.toDouble(DurationUnit.MILLISECONDS))
    }

    public fun nextEvent() {
        step(markers.firstOrNull { it.position > position })
    }

    public fun previousEvent() {
        step(markers.lastOrNull { it.position < position })
    }

    internal fun advance(elapsedMillis: Double) {
        val change = when (status) {
            ReplayStatus.Playing -> elapsedMillis * speed
            ReplayStatus.FastForwarding -> elapsedMillis * rate
            ReplayStatus.Rewinding -> -elapsedMillis * rate
            ReplayStatus.Paused, ReplayStatus.Ended -> return
        }
        val next = positionMillis + change
        moveTo(if (skipIdle) timeline.skipIdle(next, forwards = change > 0) else next)
        when {
            change > 0 && positionMillis >= timeline.duration -> if (loop) moveTo(0.0) else status = ReplayStatus.Ended
            change < 0 && positionMillis <= 0.0 -> status = ReplayStatus.Paused
        }
    }

    private fun step(marker: ReplayMarker?) {
        status = ReplayStatus.Paused
        if (marker != null) seekTo(marker.position)
    }

    private fun moveTo(millis: Double) {
        positionMillis = millis.coerceIn(0.0, timeline.duration.toDouble())
        val position = positionMillis.toLong()
        timeline.segment(position).seek(position)
    }

    internal companion object {
        fun saver(log: SessionLog): Saver<SessionReplayState, Any> = listSaver(
            save = { listOf(it.positionMillis, it.speed, it.skipIdle, it.loop) },
            restore = { (position, speed, skipIdle, loop) ->
                SessionReplayState(log).apply {
                    moveTo(position as Double)
                    this.speed = speed as Float
                    this.skipIdle = skipIdle as Boolean
                    this.loop = loop as Boolean
                }
            }
        )
    }
}

@Composable
public fun rememberSessionReplayState(log: SessionLog): SessionReplayState {
    val state = rememberSaveable(log, saver = SessionReplayState.saver(log)) { SessionReplayState(log) }
    LaunchedEffect(state) {
        snapshotFlow { state.isMoving }.collectLatest { moving ->
            if (!moving) return@collectLatest
            var previous = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    state.advance((now - previous) / 1_000_000.0)
                    previous = now
                }
            }
        }
    }
    return state
}
