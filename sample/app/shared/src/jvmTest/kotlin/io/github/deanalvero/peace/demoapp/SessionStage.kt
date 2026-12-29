package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import io.github.deanalvero.peace.ComposeCustomSupport
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.session.LocalSessionRecorder
import io.github.deanalvero.peace.session.LocalSessionScreen
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.MemoryLogger
import io.github.deanalvero.peace.session.RecorderOptions
import io.github.deanalvero.peace.session.SessionRecorder
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import org.jetbrains.skia.Bitmap

internal const val FrameMillis = 25L

internal class StageClock : Clock {
    var elapsed = 0L

    override fun now(): Instant = Instant.fromEpochMilliseconds(1_790_000_000_000 + elapsed)
}

internal val publicFixtureOptions = RecorderOptions(maskText = false, allowDocument = { true }, allowState = { true })

internal class SessionStage(
    bytes: ByteArray,
    screen: String? = null,
    recorded: Boolean = true,
    options: RecorderOptions = publicFixtureOptions,
    width: Int? = null,
    height: Int? = null,
    density: Float = 1f,
    support: ComposeCustomSupport? = galleryComponents,
    document: CoreDocument = CoreDocument.decode(bytes),
    private val clock: StageClock = StageClock(),
    val state: RemotePlayerState = RemotePlayerState(document, clock) { 0 }
) : AutoCloseable {
    val logger = MemoryLogger()
    val actions = mutableListOf<String>()
    private val timeSource = TestTimeSource()
    private val recorder = if (recorded) SessionRecorder(logger, options, clock, timeSource) else null
    private val size = (width ?: state.document.width) to (height ?: state.document.height)
    private var millis = 0L
    private lateinit var focus: FocusManager
    private val scene = ImageComposeScene(
        (size.first * density).toInt(), (size.second * density).toInt(), Density(density)
    ) {
        focus = LocalFocusManager.current
        CompositionLocalProvider(LocalSessionRecorder provides recorder, LocalSessionScreen provides screen) {
            RemoteDocumentPlayer(
                state, Modifier.fillMaxSize(), customSupport = support, rcResolver = fareDocuments,
                darkTheme = false, onAction = { id, _ -> actions += "$id" }, onNamedAction = { name, _, _ -> actions += name }
            )
        }
    }

    val log get() = logger.sessions().single()
    val entries: List<LogEntry> get() = logger.sessions().flatMap { it.records }.map { it.entry }
    val taps: List<LogEntry.Tap> get() = entries.filterIsInstance<LogEntry.Tap>()
    val elapsed: Long get() = log.records.last().elapsedMillis
    val now: Long get() = millis
    val isIdle: Boolean get() = !scene.hasInvalidations()

    init {
        scene.render(0).close()
    }

    fun frames(count: Int = 40) = repeat(count) {
        millis += FrameMillis
        clock.elapsed = millis
        timeSource += FrameMillis.milliseconds
        scene.render(millis * 1_000_000).close()
    }

    fun nodes(): Map<String, SemanticsNode> = buildMap {
        fun visit(node: SemanticsNode) {
            for (text in node.config.getOrNull(SemanticsProperties.Text).orEmpty()) put(text.text, node)
            node.children.forEach(::visit)
        }
        scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }
    }

    fun point(label: String): Offset {
        val nodes = nodes()
        return checkNotNull(nodes[label]) { "Missing $label in ${nodes.keys}" }.boundsInRoot.center
    }

    fun tap(label: String) = tap(point(label))

    fun tap(at: Offset, holdFrames: Int = 1) {
        send(PointerEventType.Press, at)
        frames(holdFrames)
        send(PointerEventType.Release, at)
        settle()
    }

    fun drag(from: Offset, to: Offset, steps: Int = 8) {
        send(PointerEventType.Press, from)
        for (step in 1..steps) {
            frames(1)
            send(PointerEventType.Move, from + (to - from) * (step / steps.toFloat()))
        }
        frames(1)
        send(PointerEventType.Release, to)
        settle()
    }

    fun settle() {
        frames()
        focus.clearFocus(true)
        frames(10)
    }

    fun pixels(): IntArray = scene.render(millis * 1_000_000).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            IntArray(bitmap.width * bitmap.height) { bitmap.getColor(it % bitmap.width, it / bitmap.width) }
        }
    }

    private fun send(type: PointerEventType, at: Offset) {
        scene.sendPointerEvent(type, at, timeMillis = millis, type = PointerType.Touch)
    }

    override fun close() = scene.close()
}
