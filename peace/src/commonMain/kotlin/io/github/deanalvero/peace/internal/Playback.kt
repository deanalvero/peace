package io.github.deanalvero.peace.internal

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.EmptyHost
import io.github.deanalvero.peace.MatrixFeature
import io.github.deanalvero.peace.RcPlayerFeatureSet
import io.github.deanalvero.peace.RcPlayerFeatures
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.SoundFeature
import io.github.deanalvero.peace.StateUpdater
import io.github.deanalvero.peace.core.Protocol
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

internal abstract class Variables {
    abstract val scene: Scene
    open val replaying: Boolean get() = false
    open val matrixEnabled: Boolean get() = true
    open fun impulseExpired(end: Float): Boolean = false
    abstract fun raw(id: Int): Any?

    protected open fun evaluation(): Values = Values(this)

    fun value(id: Int): Any? = when (val source = raw(id)) {
        is Formula -> evaluation().get(id)
        else -> source
    }

    fun paintTarget(id: Int): Int =
        if (id and IndirectId != 0) int(id and IndirectId.inv()) else id

    fun text(id: Int): String? = value(id) as? String
    fun int(id: Int, fallback: Int = 0): Int = (value(id) as? Number)?.toInt() ?: fallback

    fun number(input: Scalar, fallback: Float = 0f): Float =
        if (input.variable == null) Float.fromBits(input.bits).takeIf { it.isFinite() } ?: fallback
        else evaluation().number(input, fallback)
}

internal class StateSlots<K, V : Any> {
    private val entries = mutableMapOf<K, MutableState<V?>>()

    private fun slot(key: K) = entries.getOrPut(key) { mutableStateOf(null) }

    fun peek(key: K): V? = entries[key]?.value

    operator fun get(key: K): V? = slot(key).value

    operator fun set(key: K, value: V?) {
        slot(key).value = value
    }

    fun forEach(action: (K, V) -> Unit) {
        for ((key, slot) in entries) slot.value?.let { action(key, it) }
    }

    fun clear(onRemove: ((K) -> Unit)? = null) {
        for ((key, slot) in entries) {
            if (onRemove != null && slot.value != null) onRemove(key)
            slot.value = null
        }
    }
}

internal data class PlaybackTime(val instant: Instant, val elapsed: Float)

internal class Playback(
    val document: CoreDocument,
    private val parent: Playback? = null,
    private val locals: Map<Int, Any> = emptyMap(),
    val clock: Clock = parent?.clock ?: Clock.System,
    val offset: (Instant) -> Int = parent?.offset ?: { 0 },
    val replay: Replay? = parent?.replay
) : Variables(), StateUpdater {
    var manualTime by mutableStateOf<PlaybackTime?>(null)
        private set
    val manual: Boolean by derivedStateOf(structuralEqualityPolicy()) { manualTime != null }
    var host: RemotePlayerHost = EmptyHost
        get() = parent?.host ?: field
    override val scene = document.scene
    val defaultFeatures: RcPlayerFeatureSet by lazy {
        parent?.defaultFeatures ?: RcPlayerFeatures.forProfiles(document.profiles)
    }
    var selectedFeatures by mutableStateOf<RcPlayerFeatureSet?>(null)
    private val features: RcPlayerFeatureSet? get() = parent?.features ?: selectedFeatures
    override val replaying: Boolean get() = replay != null
    override val matrixEnabled: Boolean get() = features?.features?.contains(MatrixFeature) != false
    var drawInspections: MutableList<DrawInspection>? = null
    val timeReads = if (parent == null) scene.clockReads() else null
    val componentSizes = StateSlots<Int, IntSize>()
    val imageRequests by lazy {
        scene.definitions.filterValues { it is ImageSource }.mapValues { MutableStateFlow(false) }
    }
    private val imageStates = mutableMapOf<Int, State<ImageBitmap?>>()
    private val namedBitmaps by lazy {
        scene.names.values.flatten().filter { it.type == 3 }.mapTo(mutableSetOf()) { it.id }
    }
    private val missingImage: State<ImageBitmap?> = mutableStateOf(null)

    fun imageState(id: Int): State<ImageBitmap?> {
        if (parent != null && id !in locals) return parent.imageState(id)
        if (id !in imageRequests && id !in namedBitmaps && id !in locals) return missingImage
        return imageStates.getOrPut(id) {
            derivedStateOf(structuralEqualityPolicy()) {
                (overrides[id] ?: system[id] ?: locals[id]) as? ImageBitmap
            }
        }
    }

    fun requestImage(id: Int) {
        if (parent != null && id !in locals) return parent.requestImage(id)
        imageRequests[id]?.value = true
    }

    private val pixels by lazy {
        scene.definitions.mapNotNull { (id, entry) ->
            (entry as? ImageSource)?.let { id to it.width * it.height }
        }.toMap().toMutableMap()
    }

    private var scopedPixels = 0

    fun reserveBuffer(width: Int, height: Int, previous: Int): Boolean {
        if (!Protocol.validBitmap(width, height)) return false
        val total = scopedPixels - previous + width * height
        if (pixels.values.sum() + total > Protocol.MaxPixels) return false
        scopedPixels = total
        return true
    }

    fun releaseBuffer(pixels: Int) {
        scopedPixels -= pixels
    }

    fun reserveImage(id: Int, width: Int, height: Int): Boolean {
        if (!Protocol.validBitmap(width, height)) return false
        val size = width * height
        if (scopedPixels + pixels.values.sum() - (pixels[id] ?: 0) + size > Protocol.MaxPixels) return false
        pixels[id] = size
        return true
    }

    private val overrides = StateSlots<Int, Any>()
    private class Effects {
        val changes = linkedMapOf<Pair<SessionScope, StateTarget>, Any?>()
        val callbacks = mutableListOf<() -> Unit>()
        var reset: SessionScope? = null

        fun append(other: Effects) {
            if (other.reset != null) {
                reset = other.reset
                changes.clear()
            }
            changes.putAll(other.changes)
            callbacks.addAll(other.callbacks)
        }

        fun publish() {
            reset?.restarted()
            for ((entry, value) in changes) {
                val (scope, target) = entry
                scope.changed(target.kind, target.id, value, target.key)
            }
            callbacks.forEach { it() }
        }
    }

    private var pending: Effects? = null

    fun edit(block: () -> Unit) {
        val outer = pending
        val effects = Effects()
        pending = effects
        try {
            Snapshot.withMutableSnapshot { block() }
        } finally {
            pending = outer
        }
        if (outer == null) effects.publish() else outer.append(effects)
    }

    private fun afterCommit(block: () -> Unit) {
        val effects = pending
        if (effects == null) block() else effects.callbacks.add(block)
    }

    fun record(kind: StateKind, id: Int, value: Any?, key: String? = null) {
        val scope = session ?: return
        val effects = pending
        if (effects == null) scope.changed(kind, id, value, key)
        else effects.changes[scope to StateTarget(kind, id, key)] = value
    }

    var session: SessionScope? = null
        set(value) {
            if (field === value) return
            field?.detach(this)
            field = value
            value?.attach(this)
        }
    var revision by mutableIntStateOf(0)
        private set

    private val system = StateSlots<Int, Any>()
    private val canvasData = StateSlots<Int, Any>()

    fun activateCanvas(group: Group) {
        for ((id, value) in group.deferred) canvasData[id] = value
    }

    fun data(id: Int): Any? {
        if (scene.defaults === scene.definitions) return scene.defaults[id]
        return canvasData[id] ?: scene.defaults[id]
    }

    private val animated = StateSlots<Int, State<Float>>()

    val startClockMillis: Long

    init {
        if (parent == null) {
            val now = clock.now()
            startClockMillis = now.toEpochMilliseconds()
            publish(LOADED, startClockMillis)
            publish(NOW, startClockMillis)
            if (30 in scene.systemIds) publish(30, 0f)
            if (31 in scene.systemIds) publish(31, 0f)
            updateTime(now)
        } else {
            startClockMillis = parent.startClockMillis
        }
        publish(28, PlayerApiLevel.toFloat())
    }

    val properties: ComponentProperties = parent?.properties ?: ComponentProperties(this)

    override fun impulseExpired(end: Float): Boolean {
        if (parent != null) return parent.impulseExpired(end)
        if (manual || overrides[30] != null) return false
        return Snapshot.withoutReadObservation { (system[30] as? Float ?: 0f) > end }
    }

    fun systemValue(id: Int): Any? = system[id] ?: parent?.systemValue(id)

    fun publish(id: Int, value: Any?) {
        system[id] = value
    }

    fun publishInput(id: Int, value: Any?) {
        if (replay != null) return
        publish(id, value)
        record(StateKind.Drag, id, value)
    }

    fun forEachState(action: (StateKind, Int, String?, Any) -> Unit) {
        overrides.forEach { id, value -> action(StateKind.Variable, id, null, value) }
        for ((id, default) in scene.defaults) {
            if (default is TouchSpec) system.peek(id)?.let { action(StateKind.Drag, id, null, it) }
        }
        if (parent == null) properties.forEach { id, key, value -> action(StateKind.Property, id, key.toString(), value) }
    }

    fun animate(id: Int, state: State<Float>?) {
        animated[id] = state
    }

    fun updateSize(width: Int, height: Int) {
        if (scene.bufferOwners.isNotEmpty()) componentSizes[0] = IntSize(width, height)
        publish(5, width.toFloat())
        publish(6, height.toFloat())
    }

    fun updateDensity(density: Float, fontScale: Float) {
        publish(27, density)
        publish(33, 14f * density * fontScale)
    }

    fun setTime(time: PlaybackTime?) {
        if (manualTime == time) return
        val previous = manualTime?.elapsed ?: (peek(30) as? Float ?: 0f)
        manualTime = time
        if (time != null) {
            publish(31, (time.elapsed - previous).coerceAtLeast(0f))
            publish(30, time.elapsed)
        }
        updateTime(time?.instant ?: clock.now())
    }

    fun clear() {
        setTime(null)
        revision++
        overrides.clear()
        canvasData.clear { system[it] = null }
        properties.reset()
        for ((id, default) in scene.defaults) if (default is TouchSpec) publish(id, null)
        val effects = pending
        if (effects == null) session?.restarted() else {
            effects.changes.clear()
            effects.reset = session
        }
    }

    fun put(name: String, type: Int, value: Any?) {
        for (binding in scene.names[name].orEmpty()) {
            if (binding.type == type) write(binding.id, value)
        }
    }

    fun write(id: Int, value: Any?) {
        if (parent != null && id !in locals) return parent.write(id, value)
        if (replay != null) return
        overrides[id] = value
        record(StateKind.Variable, id, value)
    }

    override fun setNamedLong(name: String, value: Long?) = put(name, 5, value)
    override fun setUserLocalFloat(floatName: String, value: Float?) {
        require(value == null || value.isFinite()) { "Expected a finite float" }
        put("USER:$floatName", 1, value)
    }

    override fun setUserLocalInt(integerName: String, value: Int?) = put("USER:$integerName", 4, value)
    override fun setUserLocalColor(name: String, value: Int?) = put("USER:$name", 2, value)
    override fun setUserLocalBitmap(name: String, content: ImageBitmap?) = put("USER:$name", 3, content)
    override fun setUserLocalString(stringName: String, value: String?) = put("USER:$stringName", 0, value)

    fun overrideNumber(id: Int): Float? {
        if (parent != null && id !in locals) return parent.overrideNumber(id)
        return (overrides[id] as? Number)?.toFloat()?.takeIf { it.isFinite() }
    }

    fun peek(id: Int): Any? = overrides.peek(id) ?: animated.peek(id)?.value ?: system.peek(id)
        ?: locals[id] ?: parent?.peek(id) ?: canvasData.peek(id) ?: scene.defaults[id]

    override fun raw(id: Int): Any? = overrides[id] ?: animated[id]?.value
        ?: system[id]?.also { timeReads?.read(id) } ?: locals[id] ?: parent?.raw(id)
        ?: data(id).also { if (it is ImageSource) requestImage(id) }

    fun forCanvas(width: Float, height: Float): Variables {
        if (7 !in scene.systemIds && 8 !in scene.systemIds) return this
        return object : Variables() {
            override val scene = this@Playback.scene
            override val replaying get() = this@Playback.replaying
            override val matrixEnabled get() = this@Playback.matrixEnabled
            override fun impulseExpired(end: Float) = this@Playback.impulseExpired(end)
            override fun raw(id: Int): Any? = when (id) {
                7 -> width
                8 -> height
                else -> this@Playback.raw(id)
            }
        }
    }

    fun acceptsClick(trigger: Int): Boolean = trigger == 0 || scene.header.fields[26] != 1

    fun restore(target: StateTarget, value: Any?) {
        when (target.kind) {
            StateKind.Variable -> overrides[target.id] = value
            StateKind.Drag -> publish(target.id, value)
            StateKind.Property -> {
                val key = target.key?.toIntOrNull() ?: return
                properties.restore(target.id, key, value as? Int)
            }
            StateKind.Scroll, StateKind.Plugin -> Unit
        }
    }

    fun dispatch(actions: List<Action>, callbacks: Callbacks) {
        if (replay != null) return
        var remaining = 20_000
        fun Variables.execute(block: List<Action>) {
            for (action in block) {
                if (--remaining < 0) return
                when (action) {
                    is Action.Controlled -> for (args in iterations(action.rule)) {
                        if (--remaining < 0) return
                        Frame(this, action.locals + args).execute(action.body)
                    }
                    is Action.Edit -> {
                        val frame = Frame(this)
                        frame.update(action.change)
                        frame.outputs.forEach { (id, value) -> write(id, value) }
                    }
                    is Action.Haptic -> afterCommit { host.haptic(action.type) }
                    is Action.Play -> {
                        if (features?.features?.contains(SoundFeature.Default) == false) continue
                        val data = (value(action.id) as? SoundResource)?.bytes ?: byteArrayOf()
                        val sound = scene.sounds[action.id]
                        val left = sound?.let { number(it.left) } ?: 1f
                        val right = sound?.let { number(it.right) } ?: 1f
                        val rate = sound?.let { number(it.rate) } ?: 1f
                        val params = sound?.parameters?.map { number(it) }.orEmpty()
                        afterCommit { host.sound(action.id, data.copyOf(), left, right, rate, params) }
                    }
                    is Action.Message -> {
                        val message = "${text(action.id).orEmpty()} ${number(action.value)}"
                        afterCommit { host.report(DiagnosticKind.Message, message, action.id) }
                    }
                    is Action.Host -> {
                        val metadata = action.metadata?.let { text(it).orEmpty() }
                        afterCommit { callbacks.id(action.id, metadata) }
                    }
                    is Action.Named -> {
                        val payload = if (action.value == -1) null else when (action.type) {
                            0 -> when (val input = value(action.value)) {
                                is Scalar -> number(input)
                                is Float -> input
                                else -> 0f
                            }
                            1 -> int(action.value)
                            2 -> text(action.value)
                            3 -> (value(action.value) as? FloatList)?.items?.let { items ->
                                FloatArray(items.size) { index -> number(items[index]) }
                            }
                            else -> null
                        }
                        val name = text(action.name).orEmpty()
                        afterCommit { callbacks.named(name, payload, this@Playback) }
                    }
                    is Action.Evaluate -> {
                        val result = value(action.source) as? Number ?: continue
                        write(action.id, if (action.integer) result.toInt() else result.toFloat())
                    }
                    is Action.SetInt -> write(action.id, action.value)
                    is Action.SetFloat -> write(action.id, number(action.value))
                    is Action.SetText -> write(action.id, text(action.source).orEmpty())
                }
            }
        }
        execute(actions)
        if (remaining < 0) afterCommit { host.report(DiagnosticKind.Limit, "Action budget exceeded") }
    }
}

internal class Callbacks(
    val id: (Int, String?) -> Unit,
    val named: (String, Any?, StateUpdater) -> Unit
)
