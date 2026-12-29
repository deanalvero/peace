package io.github.deanalvero.peace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.graphics.ImageBitmap
import io.github.deanalvero.peace.internal.FloatList
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.PlaybackTime
import io.github.deanalvero.peace.internal.Replay
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.SessionScope
import io.github.deanalvero.peace.session.RecordedAction
import kotlin.time.Clock
import kotlin.time.Instant

@Stable
public class RemotePlayerState internal constructor(
    public val document: CoreDocument,
    public val defaultPrefix: String?,
    public val clock: Clock,
    public val utcOffsetSeconds: (Instant) -> Int,
    replay: Replay?
) {
    public constructor(
        document: CoreDocument,
        defaultPrefix: String?,
        clock: Clock = Clock.System,
        utcOffsetSeconds: (Instant) -> Int = { localOffsetSeconds(it.toEpochMilliseconds()) }
    ) : this(document, defaultPrefix, clock, utcOffsetSeconds, replay = null)

    public constructor(
        document: CoreDocument,
        clock: Clock = Clock.System,
        utcOffsetSeconds: (Instant) -> Int = { localOffsetSeconds(it.toEpochMilliseconds()) }
    ) : this(document, "USER", clock, utcOffsetSeconds)

    internal val player = Playback(document, clock = clock, offset = utcOffsetSeconds, replay = replay).apply {
        if (replay != null) session = SessionScope(replay, "", scene.components)
    }
    public val startClockMillis: Long get() = player.startClockMillis

    public val updater: StateUpdater get() = player

    private val floats = mutableMapOf<String, MutableState<Float>>()
    private val ints = mutableMapOf<String, MutableState<Int>>()
    private val booleans = mutableMapOf<String, MutableState<Boolean>>()
    private val colors = mutableMapOf<String, MutableState<Int>>()
    private val strings = mutableMapOf<String, MutableState<String>>()
    private val longs = mutableMapOf<String, MutableState<Long>>()
    private val bitmaps = mutableMapOf<String, MutableState<ImageBitmap?>>()
    private val arrays = mutableMapOf<String, MutableState<FloatArray>>()

    private fun resolveName(name: String, prefix: String?): String {
        if (':' in name || prefix.isNullOrEmpty()) return name
        val qualified = "$prefix:$name"
        val names = document.scene.names
        return if (qualified in names || name !in names) qualified else name
    }

    private fun <T> binding(
        cache: MutableMap<String, MutableState<T>>,
        name: String,
        type: Int,
        prefix: String?,
        read: (Int) -> T,
        copy: (T) -> T = { it },
        policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy(),
        encode: (T) -> Any? = { it }
    ): MutableState<T> {
        val key = resolveName(name, prefix)
        cache[key]?.let { return it }
        val ids = document.scene.names[key].orEmpty().filter { it.type == type }
        require(ids.isNotEmpty()) { "Undeclared variable or incompatible type for $key" }
        val first = ids.first().id
        val resolved = derivedStateOf(policy) { read(first) }
        return object : MutableState<T> {
            override var value: T
                get() = copy(resolved.value)
                set(value) {
                    val encoded = encode(value)
                    if (ids.size == 1) player.write(first, encoded)
                    else edit { ids.forEach { player.write(it.id, encoded) } }
                }
            override fun component1(): T = value
            override fun component2(): (T) -> Unit = { value = it }
        }.also { cache[key] = it }
    }

    public fun floatState(name: String, prefix: String? = defaultPrefix): MutableState<Float> =
        binding(floats, name, 1, prefix, { player.number(Scalar.reference(it)) }) { value ->
            require(value.isFinite())
            value
        }

    public fun intState(name: String, prefix: String? = defaultPrefix): MutableState<Int> =
        binding(ints, name, 4, prefix, { player.int(it) })

    public fun booleanState(name: String, prefix: String? = defaultPrefix): MutableState<Boolean> =
        binding(booleans, name, 4, prefix, { player.int(it) != 0 }) { if (it) 1 else 0 }

    public fun colorState(name: String, prefix: String? = defaultPrefix): MutableState<Int> =
        binding(colors, name, 2, prefix, { player.int(it) })

    public fun stringState(name: String, prefix: String? = defaultPrefix): MutableState<String> =
        binding(strings, name, 0, prefix, { player.text(it).orEmpty() })

    public fun longState(name: String, prefix: String? = null): MutableState<Long> =
        binding(longs, name, 5, prefix, { (player.value(it) as? Number)?.toLong() ?: 0L })

    public fun bitmapState(name: String, prefix: String? = defaultPrefix): MutableState<ImageBitmap?> =
        binding(bitmaps, name, 3, prefix, { player.value(it) as? ImageBitmap })

    public fun floatArrayState(name: String, prefix: String? = defaultPrefix): MutableState<FloatArray> =
        binding(
            arrays, name, 6, prefix,
            read = { id ->
                val items = (player.value(id) as? FloatList)?.items.orEmpty()
                FloatArray(items.size) { player.number(items[it]) }
            },
            copy = { it.copyOf() },
            policy = object : SnapshotMutationPolicy<FloatArray> {
                override fun equivalent(a: FloatArray, b: FloatArray): Boolean = a.contentEquals(b)
            }
        ) { array ->
            require(array.size <= 65536 && array.all { it.isFinite() })
            FloatList(array.map { Scalar(it.toBits()) })
        }

    public fun clearOverride(name: String, prefix: String? = defaultPrefix) {
        val key = resolveName(name, prefix)
        edit { document.scene.names[key].orEmpty().forEach { player.write(it.id, null) } }
    }

    public fun clearOverrides(prefix: String? = defaultPrefix) {
        edit {
            for ((key, ids) in document.scene.names) {
                val matches = if (prefix.isNullOrEmpty()) ':' !in key else key.startsWith("$prefix:")
                if (matches) ids.forEach { player.write(it.id, null) }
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
        player.edit { block() }
    }

    public fun updateTime(time: Instant, elapsedSeconds: Float = 0f) {
        require(elapsedSeconds.isFinite() && elapsedSeconds >= 0f)
        Snapshot.withMutableSnapshot { player.setTime(PlaybackTime(time, elapsedSeconds)) }
    }

    public fun updateTime(frameMillis: Float, updateContinuous: Boolean = true): Boolean {
        require(frameMillis.isFinite() && frameMillis >= 0f)
        val elapsed = frameMillis.toLong()
        require(startClockMillis <= Long.MAX_VALUE - elapsed)
        val now = Instant.fromEpochMilliseconds(startClockMillis + elapsed)
        val previous = player.manualTime?.instant?.epochSeconds ?: startClockMillis.floorDiv(1000L)
        if (!updateContinuous && now.epochSeconds == previous) return false
        updateTime(now, frameMillis / 1000f)
        return true
    }

    public fun resumeClock() {
        edit { player.setTime(null) }
    }

    public fun beginAction(name: String): RecordedAction? = player.session?.beginAction(name)

    public fun reset() {
        edit { player.clear() }
    }
}

@Composable
public fun rememberRemotePlayerState(document: CoreDocument): RemotePlayerState =
    remember(document) { RemotePlayerState(document) }

@Composable
public fun rememberRemotePlayerState(document: CoreDocument, defaultPrefix: String?): RemotePlayerState =
    remember(document, defaultPrefix) { RemotePlayerState(document, defaultPrefix) }

internal expect fun localOffsetSeconds(epochMillis: Long): Int
