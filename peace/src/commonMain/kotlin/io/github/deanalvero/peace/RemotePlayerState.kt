package io.github.deanalvero.peace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.internal.FloatList
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.PlaybackTime
import io.github.deanalvero.peace.internal.Scalar
import kotlin.time.Clock
import kotlin.time.Instant

@Stable
public class RemotePlayerState(
    public val document: CoreDocument,
    public val clock: Clock = Clock.System,
    public val utcOffsetSeconds: (Instant) -> Int = { localOffsetSeconds(it.toEpochMilliseconds()) },
) {
    internal val player = Playback(document, clock = clock, offset = utcOffsetSeconds)

    public val updater: StateUpdater get() = player

    private fun <T> binding(name: String, type: Int, prefix: String?, read: (Int) -> T, encode: (T) -> Any? = { it }): MutableState<T> {
        val key = if (prefix.isNullOrEmpty()) name else "$prefix:$name"
        val ids = document.scene.names[key].orEmpty().filter { it.type == type }
        require(ids.isNotEmpty()) { "Undeclared variable or incompatible type for $key" }
        return object : MutableState<T> {
            override var value: T
                get() = read(ids.first().id)
                set(value) {
                    val encoded = encode(value)
                    ids.forEach { player.write(it.id, encoded) }
                }
            override fun component1(): T = value
            override fun component2(): (T) -> Unit = { value = it }
        }
    }

    public fun floatState(name: String, prefix: String? = "USER"): MutableState<Float> =
        binding(name, 1, prefix, { player.number(Scalar.reference(it)) }) { value ->
            require(value.isFinite())
            value
        }

    public fun intState(name: String, prefix: String? = "USER"): MutableState<Int> =
        binding(name, 4, prefix, { player.int(it) })

    public fun booleanState(name: String, prefix: String? = "USER"): MutableState<Boolean> =
        binding(name, 4, prefix, { player.int(it) != 0 }) { if (it) 1 else 0 }

    public fun colorState(name: String, prefix: String? = "USER"): MutableState<Int> =
        binding(name, 2, prefix, { player.int(it) })

    public fun stringState(name: String, prefix: String? = "USER"): MutableState<String> =
        binding(name, 0, prefix, { player.text(it).orEmpty() })

    public fun longState(name: String, prefix: String? = null): MutableState<Long> =
        binding(name, 5, prefix, { (player.value(it) as? Number)?.toLong() ?: 0L })

    public fun bitmapState(name: String, prefix: String? = "USER"): MutableState<ImageBitmap?> =
        binding(name, 3, prefix, { player.value(it) as? ImageBitmap })

    public fun floatArrayState(name: String, prefix: String? = "USER"): MutableState<FloatArray> =
        binding(name, 6, prefix, { id ->
            val items = (player.value(id) as? FloatList)?.items.orEmpty()
            FloatArray(items.size) { player.number(items[it]) }
        }) { array ->
            require(array.size <= 65536 && array.all { it.isFinite() })
            FloatList(array.map { Scalar(it.toBits()) })
        }

    public fun clearOverride(name: String, prefix: String? = "USER") {
        val key = if (prefix.isNullOrEmpty()) name else "$prefix:$name"
        document.scene.names[key].orEmpty().forEach { player.write(it.id, null) }
    }

    public fun clearOverrides(prefix: String = "USER") {
        require(prefix.isNotEmpty())
        edit {
            for ((key, ids) in document.scene.names) {
                if (key.startsWith("$prefix:")) ids.forEach { player.write(it.id, null) }
            }
        }
    }

    public fun property(componentId: Int, key: Int): Int? = player.properties.read(componentId, key)

    public fun setProperty(componentId: Int, key: Int, value: Int) {
        player.properties.update(componentId, key, value)
    }

    public fun sendEvent(componentId: Int, type: Int, metadata: Int, data: FloatArray = floatArrayOf()): Int =
        player.properties.send(componentId, type, metadata, data)

    public fun edit(block: RemotePlayerState.() -> Unit) {
        Snapshot.withMutableSnapshot { block() }
    }

    public fun updateTime(time: Instant, elapsedSeconds: Float = 0f) {
        require(elapsedSeconds.isFinite() && elapsedSeconds >= 0f)
        edit { player.setTime(PlaybackTime(time, elapsedSeconds)) }
    }

    public fun resumeClock() {
        edit { player.setTime(null) }
    }

    public fun reset() {
        edit { player.clear() }
    }
}

@Composable
public fun rememberRemotePlayerState(document: CoreDocument): RemotePlayerState =
    remember(document) { RemotePlayerState(document) }

internal expect fun localOffsetSeconds(epochMillis: Long): Int
