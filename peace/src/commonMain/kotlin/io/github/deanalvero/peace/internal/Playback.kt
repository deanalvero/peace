package io.github.deanalvero.peace.internal

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.StateUpdater

internal class Playback(val document: CoreDocument) : StateUpdater {
    val scene = document.scene
    private val overrides = mutableStateMapOf<Int, Any>()

    private val system = mutableStateMapOf<Int, Float>()

    fun updateSize(width: Int, height: Int) {
        system[5] = width.toFloat()
        system[6] = height.toFloat()
    }

    fun updateDensity(density: Float, fontScale: Float) {
        system[27] = density
        system[33] = 14f * density * fontScale
    }

    fun clear() = overrides.clear()

    private fun put(name: String, type: Int, value: Any?) {
        val binding = scene.names[name] ?: return
        if (binding.type != type) return
        if (value == null) overrides.remove(binding.id) else overrides[binding.id] = value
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

    fun value(id: Int): Any? = overrides[id] ?: scene.defaults[id] ?: system[id]

    fun text(id: Int): String? = value(id) as? String
    fun int(id: Int, fallback: Int = 0): Int = value(id) as? Int ?: fallback

    fun number(input: Scalar, fallback: Float = 0f): Float {
        var current = input
        repeat(32) {
            val id = current.variable
                ?: return Float.fromBits(current.bits).takeIf { it.isFinite() } ?: fallback
            when (val stored = value(id)) {
                is Scalar -> current = stored
                is Float -> return stored
                is Int -> return stored.toFloat()
                else -> return fallback
            }
        }
        return fallback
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
