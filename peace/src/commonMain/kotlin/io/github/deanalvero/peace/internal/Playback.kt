package io.github.deanalvero.peace.internal

import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.StateUpdater

internal abstract class Variables {
    abstract val scene: Scene
    abstract fun raw(id: Int): Any?

    fun value(id: Int): Any? = when (val source = raw(id)) {
        is Formula -> Values(this).get(id)
        else -> source
    }

    fun text(id: Int): String? = value(id) as? String
    fun int(id: Int, fallback: Int = 0): Int = (value(id) as? Number)?.toInt() ?: fallback

    fun number(input: Scalar, fallback: Float = 0f): Float =
        if (input.variable == null) Float.fromBits(input.bits).takeIf { it.isFinite() } ?: fallback
        else Values(this).number(input, fallback)
}

internal class Playback(val document: CoreDocument) : Variables(), StateUpdater {
    override val scene = document.scene
    private val overrides = mutableStateMapOf<Int, Any>()
    var revision by mutableIntStateOf(0)
        private set

    private val system = mutableStateMapOf<Int, Any>()
    private val animated = mutableStateMapOf<Int, State<Float>>()
    private val builtin = Array(36) { mutableStateOf<Any?>(null) }

    init {
        publish(10, 0f)
        publish(28, scene.header.api.toFloat())
    }

    fun publish(id: Int, value: Any?) {
        if (id in 1..35) builtin[id].value = value
        else if (value == null) system.remove(id) else system[id] = value
    }

    fun animate(id: Int, state: State<Float>?) {
        if (state == null) animated.remove(id) else animated[id] = state
    }

    fun updateSize(width: Int, height: Int) {
        publish(5, width.toFloat())
        publish(6, height.toFloat())
    }

    fun updateDensity(density: Float, fontScale: Float) {
        publish(27, density)
        publish(33, 14f * density * fontScale)
    }

    fun clear() {
        revision++
        overrides.clear()
        for ((id, default) in scene.defaults) if (default is TouchSpec) publish(id, null)
    }

    private fun put(name: String, type: Int, value: Any?) {
        for (binding in scene.names[name].orEmpty()) {
            if (binding.type == type) write(binding.id, value)
        }
    }

    fun write(id: Int, value: Any?) {
        if (value == null) overrides.remove(id) else overrides[id] = value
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

    override fun raw(id: Int): Any? = overrides[id] ?: animated[id]?.value
        ?: (if (id in 1..35) builtin[id].value else system[id]) ?: scene.defaults[id]

    fun forCanvas(width: Float, height: Float): Variables {
        if (7 !in scene.systemIds && 8 !in scene.systemIds) return this
        return object : Variables() {
            override val scene = this@Playback.scene
            override fun raw(id: Int): Any? = when (id) {
                7 -> width
                8 -> height
                else -> this@Playback.raw(id)
            }
        }
    }

    fun dispatch(actions: List<Action>, callbacks: Callbacks) {
        for (action in actions) {
            when (action) {
                is Action.Host -> callbacks.id(action.id, action.metadata?.let { text(it).orEmpty() })
                is Action.Named -> {
                    val payload = if (action.value == -1) null else when (action.type) {
                        0 -> when (val input = value(action.value)) {
                            is Scalar -> number(input)
                            is Float -> input
                            else -> 0f
                        }
                        1 -> int(action.value)
                        2 -> text(action.value)
                        else -> null
                    }
                    callbacks.named(text(action.name).orEmpty(), payload, this)
                }
                is Action.Evaluate -> {
                    val result = value(action.source) as? Number ?: continue
                    overrides[action.id] = if (action.integer) result.toInt() else result.toFloat()
                }
                is Action.SetInt -> overrides[action.id] = action.value
                is Action.SetFloat -> overrides[action.id] = number(action.value)
                is Action.SetText -> overrides[action.id] = text(action.source).orEmpty()
            }
        }
    }
}

internal class Callbacks(
    val id: (Int, String?) -> Unit,
    val named: (String, Any?, StateUpdater) -> Unit,
)
