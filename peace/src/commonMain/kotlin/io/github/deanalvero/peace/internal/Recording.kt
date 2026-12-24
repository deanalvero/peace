package io.github.deanalvero.peace.internal

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.session.FloatItem
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.SessionRecorder
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import kotlin.time.Instant

internal class Recording(
    private val recorder: SessionRecorder,
    private val player: Playback,
    private val screen: String?
) : PlayerSession {
    override val positions = ComponentPositions()
    val root = SessionScope(this, "", player.scene.components)
    val touchMoveInterval: Long = 1000L / recorder.options.touchMovesPerSecond
    private val values = linkedMapOf<StateTarget, LogValue>()
    private val secrets = mutableMapOf<StateTarget, String>()
    private val payloadHash by lazy { Fingerprint().add(player.document.source).toString() }
    private var view = -1
    private var environment: PlayerEnvironment? = null
    private var started = false

    fun start() {
        view = recorder.nextView()
        player.session = root
        started = true
        environment?.let(::open)
    }

    fun stop() {
        if (player.session === root) player.session = null
        if (environment != null) log(LogEntry.Closed)
        started = false
    }

    fun resize(environment: PlayerEnvironment) {
        val previous = this.environment
        if (previous == environment) return
        this.environment = environment
        if (!started) return
        if (previous == null) open(environment) else log(LogEntry.Resized(environment))
    }

    fun log(entry: LogEntry) {
        if (started && environment != null) recorder.log(view, entry)
    }

    override fun observe(dark: Boolean): Modifier = Modifier.observeSession(this, dark)

    override fun attach(player: Playback, scope: SessionScope) {
        player.forEachState { kind, id, key, value -> scope.changed(kind, id, value, key) }
    }

    override fun changed(target: StateTarget, value: Any?, input: InputOptions?) {
        val next = mask(target, value, input).toLogValue()
        if (next == (values[target] ?: target.kind.initial)) return
        values[target] = next
        log(LogEntry.State(target, next))
    }

    override fun restarted() {
        values.keys.removeAll { it.kind != StateKind.Scroll && it.kind != StateKind.Plugin }
        secrets.clear()
        environment?.let(::open)
    }

    override fun overflowed(target: StateTarget, pixels: Int) = Unit

    override suspend fun sync(target: StateTarget, read: () -> Any, restore: suspend (Any) -> Unit) {
        snapshotFlow(read).collect { changed(target, it) }
    }

    private fun open(environment: PlayerEnvironment) {
        val document = player.document
        val now = player.clock.now()
        log(LogEntry.Payload(payloadHash, document.scene.components.structure, document.source, document.allowTextOnCircle))
        log(
            LogEntry.Opened(
                payload = payloadHash,
                screen = screen,
                environment = environment,
                clockMillis = now.toEpochMilliseconds(),
                loadedMillis = player.startClockMillis,
                utcOffsetSeconds = player.offset(now)
            )
        )
        for ((target, value) in values) if (value != target.kind.initial) log(LogEntry.State(target, value))
    }

    private fun mask(target: StateTarget, value: Any?, input: InputOptions?): Any? {
        val text = value as? String ?: return value
        val sensitive = input != null && (input.sensitive || recorder.options.maskText)
        if (sensitive) secrets[target] = text
        val hidden = sensitive || secrets.values.any { it.isNotEmpty() && (it == text || it.length >= 3 && it in text) }
        return if (hidden) "•".repeat(text.length) else text
    }
}

private val StateKind.initial: LogValue
    get() = if (this == StateKind.Scroll) LogValue.IntValue(0) else LogValue.Cleared

private fun Any?.toLogValue(): LogValue = when (this) {
    null -> LogValue.Cleared
    is Int -> LogValue.IntValue(this)
    is Float -> LogValue.FloatValue(this)
    is Long -> LogValue.LongValue(this)
    is String -> LogValue.TextValue(this)
    is FloatList -> LogValue.FloatListValue(items.map { item ->
        item.variable?.let(FloatItem::Reference) ?: FloatItem.Number(Float.fromBits(item.bits))
    })
    is List<*> -> LogValue.TextListValue(map { it.toString() })
    is ImageBitmap -> LogValue.Skipped("image")
    else -> LogValue.Skipped("unsupported")
}
