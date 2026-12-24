package io.github.deanalvero.peace.session

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.internal.Replay
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@PeaceReplayApi
@Immutable
public data class ComponentPlacement(
    val origin: Offset,
    val right: Offset,
    val down: Offset,
    val visible: Rect
) {
    public fun at(u: Float, v: Float): Offset = origin + right * u + down * v
}

@PeaceReplayApi
@Stable
public class DocumentReplay(payload: LogEntry.Payload, private val opened: LogEntry.Opened) {
    private val replay = Replay()

    public val state: RemotePlayerState = RemotePlayerState(
        document = CoreDocument.decode(payload.bytes, payload.allowTextOnCircle),
        defaultPrefix = null,
        clock = StoppedClock(opened.loadedMillis),
        utcOffsetSeconds = { opened.utcOffsetSeconds },
        replay = replay
    )

    public val layoutVersion: Int get() = replay.layoutVersion
    public val verticalOverflow: Int get() = replay.verticalOverflow

    init {
        update(0, emptyList())
    }

    public fun locate(matches: (ComponentKey) -> Boolean): ComponentPlacement? = replay.locate(matches)

    public fun update(elapsedMillis: Long, changes: List<LogEntry.State>) {
        require(elapsedMillis >= 0) { "elapsedMillis must not be negative" }
        val elapsed = elapsedMillis.milliseconds
        state.edit {
            for (change in changes) replay.apply(change.target, change.value)
            updateTime(Instant.fromEpochMilliseconds(opened.clockMillis) + elapsed, elapsed.inWholeNanoseconds / 1e9f)
        }
    }
}

private class StoppedClock(private val millis: Long) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
}
