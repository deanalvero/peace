package io.github.deanalvero.peace.session

public sealed interface LogEntry {
    public class Payload(
        public val hash: String,
        public val structure: String,
        public val bytes: ByteArray,
        public val allowTextOnCircle: Boolean = false
    ) : LogEntry

    public data class Opened(
        val payload: String,
        val screen: String?,
        val environment: PlayerEnvironment,
        val clockMillis: Long,
        val loadedMillis: Long = clockMillis,
        val utcOffsetSeconds: Int = 0
    ) : LogEntry

    public data class State(val target: StateTarget, val value: LogValue) : LogEntry

    public data class Touch(val phase: TouchPhase, val pointer: Int, val x: Float, val y: Float) : LogEntry

    public data class Tap(
        val component: ComponentKey,
        val u: Float,
        val v: Float,
        val responds: Boolean,
        val longPress: Boolean = false
    ) : LogEntry

    public data class Resized(val environment: PlayerEnvironment) : LogEntry

    public data object Closed : LogEntry
}

public data class PlayerEnvironment(
    val width: Int,
    val height: Int,
    val density: Float,
    val fontScale: Float,
    val dark: Boolean = false,
    val rtl: Boolean = false
)

public enum class StateKind { Variable, Drag, Scroll, Property, Plugin }

public data class StateTarget(
    val kind: StateKind,
    val id: Int,
    val key: String? = null,
    val scope: String = ""
)

public enum class TouchPhase { Down, Move, Up, Cancel }

public data class ComponentKey(
    val type: String,
    val id: Int,
    val path: String,
    val role: String? = null,
    val part: String? = null,
    val scope: String = ""
)

public sealed interface LogValue {
    public data class IntValue(val value: Int) : LogValue
    public data class FloatValue(val value: Float) : LogValue
    public data class LongValue(val value: Long) : LogValue
    public data class TextValue(val value: String) : LogValue
    public data class FloatListValue(val items: List<FloatItem>) : LogValue
    public data class TextListValue(val items: List<String>) : LogValue
    public data object Cleared : LogValue
    public data class Skipped(val reason: String) : LogValue
}

public sealed interface FloatItem {
    public data class Number(val value: Float) : FloatItem
    public data class Reference(val id: Int) : FloatItem
}
