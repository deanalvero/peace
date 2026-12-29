package io.github.deanalvero.peace.internal

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.session.ActionPhase
import io.github.deanalvero.peace.session.FloatItem
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.RecordedAction
import io.github.deanalvero.peace.session.SessionRecorder
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import kotlin.time.Instant

internal class Recording(
    private val recorder: SessionRecorder,
    private val player: Playback,
    private val screen: String?
) : PlayerSession {
    override fun allowsDocument(document: CoreDocument): Boolean = recorder.options.allowDocument(document)
    val permitted = allowsDocument(player.document)
    override val positions = ComponentPositions()
    val root = SessionScope(this, "", player.scene.components)
    val touchMoveInterval: Long = 1000L / recorder.options.touchMovesPerSecond
    private val values = linkedMapOf<StateTarget, LogValue>()
    private val secrets = mutableMapOf<StateTarget, String>()
    private val payload by lazy {
        val document = player.document
        val hash = Fingerprint().add(document.source).toString()
        LogEntry.Payload(hash, document.scene.components.structure, document.source, document.allowTextOnCircle)
    }
    private var view = -1
    private var environment: PlayerEnvironment? = null
    private var started = false

    fun start() {
        if (!permitted || started) return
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
        if (!environment.isRenderable) {
            if (this.environment != null) log(LogEntry.Closed)
            this.environment = null
            return
        }
        val previous = this.environment
        if (previous == environment) return
        this.environment = environment
        if (!started) return
        if (previous == null) open(environment) else log(LogEntry.Resized(environment))
    }

    fun log(entry: LogEntry) {
        if (started && environment != null) recorder.log(view, entry)
    }

    override fun beginAction(name: String): RecordedAction? {
        if (!started || environment == null || name.isBlank() || name.length > 128) return null
        if (!recorder.options.allowAction(name)) return null
        val correlation = recorder.nextAction()
        val revision = player.revision
        log(LogEntry.Action(correlation, name, ActionPhase.Dispatched))
        return RecordedAction { phase ->
            if (player.revision == revision) log(LogEntry.Action(correlation, name, phase))
        }
    }

    override fun observe(dark: Boolean): Modifier = Modifier.observeSession(this, dark)

    override fun attach(player: Playback, scope: SessionScope) {
        player.forEachState { kind, id, key, value -> scope.changed(kind, id, value, key) }
    }

    override fun changed(target: StateTarget, value: Any?, input: InputOptions?) {
        if (!permitted) return
        if (!recorder.options.maskText && input?.sensitive == true) {
            if (value is String && value.isNotEmpty()) secrets[target] = value else secrets.remove(target)
        }
        if (!recorder.options.allowState(target)) return
        val next = mask(value, input?.sensitive == true).toLogValue()
        if (next == (values[target] ?: target.kind.initial)) return
        values[target] = next
        log(LogEntry.State(target, next))
    }

    override fun restarted() {
        values.clear()
        secrets.clear()
        environment?.let(::open)
    }

    override fun overflowed(target: StateTarget, pixels: Int) = Unit

    override suspend fun sync(target: StateTarget, read: () -> Any, restore: suspend (Any) -> Unit) {
        snapshotFlow(read).collect { changed(target, it) }
    }

    private fun open(environment: PlayerEnvironment) {
        if (!started || !permitted) return
        val now = player.clock.now()
        log(payload)
        log(
            LogEntry.Opened(
                payload = payload.hash,
                screen = screen,
                environment = environment,
                clockMillis = now.toEpochMilliseconds(),
                loadedMillis = player.startClockMillis,
                utcOffsetSeconds = player.offset(now)
            )
        )
        for ((target, value) in values) if (value != target.kind.initial) log(LogEntry.State(target, value))
    }

    private fun mask(value: Any?, sensitive: Boolean): Any? {
        if (value is List<*>) return value.map { item -> mask(item.toString(), sensitive) }
        val text = value as? String ?: return value
        val hidden = recorder.options.maskText || sensitive || secrets.values.any {
            it == text || it.length >= 3 && it in text
        }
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
