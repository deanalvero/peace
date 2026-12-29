package io.github.deanalvero.peace.session

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.deanalvero.peace.CoreDocument
import kotlin.time.Clock
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.uuid.Uuid

@Immutable
public data class RecorderOptions(
    val maskText: Boolean = true,
    val touchMovesPerSecond: Int = 20,
    val allowDocument: (CoreDocument) -> Boolean = { false },
    val allowState: (StateTarget) -> Boolean = { it.kind == StateKind.Scroll },
    val allowAction: (String) -> Boolean = { false }
) {
    init {
        require(touchMovesPerSecond in 1..1000) { "Invalid touch sampling rate" }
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
    private var actions = 0L
    public var failed: Boolean by mutableStateOf(false)
        private set
    private val payloads = mutableSetOf<String>()

    internal fun nextView(): Int = views++

    internal fun nextAction(): Long = actions++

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

public class RecordedAction internal constructor(private val emit: (ActionPhase) -> Unit) {
    private var phase = ActionPhase.Dispatched

    public fun accepted() {
        if (phase != ActionPhase.Dispatched) return
        phase = ActionPhase.Accepted
        emit(phase)
    }

    public fun finish(success: Boolean) {
        if (phase == ActionPhase.Completed || phase == ActionPhase.Failed) return
        phase = if (success) ActionPhase.Completed else ActionPhase.Failed
        emit(phase)
    }
}

public const val NavigationStateKey: String = "stack"

public val LocalSessionRecorder: ProvidableCompositionLocal<SessionRecorder?> = staticCompositionLocalOf { null }

public val LocalSessionScreen: ProvidableCompositionLocal<String?> = compositionLocalOf { null }
