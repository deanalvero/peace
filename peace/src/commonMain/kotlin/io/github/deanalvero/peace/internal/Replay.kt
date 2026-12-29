package io.github.deanalvero.peace.internal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.ComponentPlacement
import io.github.deanalvero.peace.session.FloatItem
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PeaceReplayApi
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import kotlinx.coroutines.flow.collectLatest

@OptIn(PeaceReplayApi::class)
internal class Replay : PlayerSession {
    var layoutVersion by mutableIntStateOf(0)
        private set
    val verticalOverflow: Int get() = overflows.values.maxOrNull() ?: 0
    private var placements = 0
    override val positions = ComponentPositions { layoutVersion = ++placements }
    private var root: LayoutCoordinates? = null
    private val overflows = mutableStateMapOf<StateTarget, Int>()
    private val values = mutableMapOf<String, MutableMap<StateTarget, Any?>>()
    private val players = mutableMapOf<String, Playback>()
    private val synced = StateSlots<StateTarget, Any>()

    fun apply(target: StateTarget, value: LogValue) {
        if (value is LogValue.Skipped) return
        val restored = value.toPlaybackValue()
        if (target.kind == StateKind.Scroll || target.kind == StateKind.Plugin) {
            synced[target] = restored
        } else {
            values.getOrPut(target.scope) { mutableMapOf() }[target] = restored
            players[target.scope]?.restore(target, restored)
        }
    }

    fun locate(matches: (ComponentKey) -> Boolean): ComponentPlacement? {
        val root = root?.takeIf { it.isAttached } ?: return null
        val component = positions.find(matches) ?: return null
        val origin = root.localPositionOf(component, Offset.Zero)
        return ComponentPlacement(
            origin = origin,
            right = root.localPositionOf(component, Offset(component.size.width.toFloat(), 0f)) - origin,
            down = root.localPositionOf(component, Offset(0f, component.size.height.toFloat())) - origin,
            visible = root.localBoundingBoxOf(component)
        )
    }

    override fun observe(dark: Boolean): Modifier = Modifier.onPlaced { root = it }

    override fun attach(player: Playback, scope: SessionScope) {
        players[scope.id] = player
        for ((target, value) in values[scope.id].orEmpty()) player.restore(target, value)
    }

    override fun detach(player: Playback, scope: SessionScope) {
        if (players[scope.id] === player) {
            players.remove(scope.id)
            for (target in overflows.keys.filter { it.scope == scope.id }) overflows.remove(target)
        }
    }

    override fun changed(target: StateTarget, value: Any?, input: InputOptions?) = Unit

    override fun restarted() = Unit

    override fun overflowed(target: StateTarget, pixels: Int) {
        overflows[target] = pixels
    }

    override suspend fun sync(target: StateTarget, read: () -> Any, restore: suspend (Any) -> Unit) {
        val initial = read()
        snapshotFlow { synced[target] }.collectLatest { restore(it ?: initial) }
    }
}

private fun LogValue.toPlaybackValue(): Any? = when (this) {
    is LogValue.IntValue -> value
    is LogValue.FloatValue -> value
    is LogValue.LongValue -> value
    is LogValue.TextValue -> value
    is LogValue.TextListValue -> items
    is LogValue.FloatListValue -> FloatList(items.map { item ->
        when (item) {
            is FloatItem.Number -> Scalar(item.value.toBits())
            is FloatItem.Reference -> Scalar.reference(item.id)
        }
    })
    LogValue.Cleared, is LogValue.Skipped -> null
}
