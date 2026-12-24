package io.github.deanalvero.peace.session

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.time.Clock
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.uuid.Uuid

@Immutable
public data class RecorderOptions(
    val maskText: Boolean = false,
    val touchMovesPerSecond: Int = 20
) {
    init {
        require(touchMovesPerSecond > 0) { "touchMovesPerSecond must be positive" }
    }
}

@Stable
public class SessionRecorder(
    private val logger: SessionLogger,
    public val options: RecorderOptions = RecorderOptions(),
    private val clock: Clock = Clock.System,
    private val timeSource: TimeSource = TimeSource.Monotonic
) {
    public val sessionId: String = Uuid.random().toString()

    private class Start(val millis: Long, val mark: TimeMark)

    private var start: Start? = null
    private var sequence = 0L
    private var views = 0
    private var failed = false
    private val payloads = mutableSetOf<String>()

    internal fun nextView(): Int = views++

    internal fun log(view: Int, entry: LogEntry) {
        if (failed || entry is LogEntry.Payload && !payloads.add(entry.hash)) return
        val start = start ?: Start(clock.now().toEpochMilliseconds(), timeSource.markNow()).also { start = it }
        val elapsed = start.mark.elapsedNow().inWholeMilliseconds
        val record = LogRecord(sessionId, sequence++, start.millis + elapsed, elapsed, view, entry)
        try {
            logger.log(record)
        } catch (_: Exception) {
            failed = true
        }
    }
}

public const val NavigationStateKey: String = "stack"

public val LocalSessionRecorder: ProvidableCompositionLocal<SessionRecorder?> = staticCompositionLocalOf { null }

public val LocalSessionScreen: ProvidableCompositionLocal<String?> = compositionLocalOf { null }
