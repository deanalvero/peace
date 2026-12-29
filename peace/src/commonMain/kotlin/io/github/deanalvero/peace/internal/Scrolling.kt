package io.github.deanalvero.peace.internal

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.session.StateKind
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

internal fun Attribute.Scroll.notchCount(): Int {
    val drag = body.body.modifiers.firstOrNull { it is Attribute.Drag } as? Attribute.Drag ?: return 0
    if (drag.spec.mode != 3) return 0
    val count = drag.spec.stops.firstOrNull() ?: return 0
    return Float.fromBits(count.bits).takeIf { it.isFinite() && it > 0f }?.toInt() ?: 0
}

internal fun snapDistance(current: Int, maximum: Int, count: Int, velocity: Float, threshold: Float): Float {
    if (maximum <= 0 || count <= 0) return 0f
    val step = maximum.toFloat() / count
    val position = current / step
    val target = when {
        velocity > threshold -> ceil(position).let { if (it - position < 0.02f) it + 1 else it }
        velocity < -threshold -> floor(position).let { if (position - it < 0.02f) it - 1 else it }
        else -> position.roundToInt().toFloat()
    }
    return target.coerceIn(0f, count.toFloat()) * step - current
}

private class NotchLayout(
    private val state: ScrollState,
    private val count: Int,
    private val threshold: Float
) : SnapLayoutInfoProvider {
    override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float {
        val maximum = state.maxValue
        if (maximum <= 0) return 0f
        val step = maximum.toFloat() / count
        return (abs(decayOffset) - step).coerceAtLeast(0f) * sign(decayOffset)
    }

    override fun calculateSnapOffset(velocity: Float): Float =
        snapDistance(state.value, state.maxValue, count, velocity, threshold)
}

internal class ScrollBoundary(
    private val horizontal: Boolean,
    private val scrollable: () -> Boolean
) : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = when {
        !scrollable() -> Offset.Zero
        horizontal -> Offset(available.x, 0f)
        else -> Offset(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = when {
        !scrollable() -> Velocity.Zero
        horizontal -> Velocity(available.x, 0f)
        else -> Velocity(0f, available.y)
    }
}

private data class ScrollSample(val offset: Int, val maximum: Int, val viewport: Int, val requested: Float)

private class ScrollBinding(private val player: Playback, private val item: Attribute.Scroll) {
    private val id = item.position.variable?.takeIf { it > 0 }
    private val values = if (item.body.locals.isEmpty()) player else Frame(player, item.body.locals)

    private fun request(): Float {
        if (id != null && id in item.body.locals) player.overrideNumber(id)?.let { return it }
        return values.number(item.position)
    }

    private val initial = Snapshot.withoutReadObservation { request() }
    val start = initial.roundToInt().coerceAtLeast(0)

    suspend fun synchronize(state: ScrollState) {
        var previous = initial
        snapshotFlow {
            ScrollSample(state.value, state.maxValue, state.viewportSize, request())
        }.collect { sample ->
            if (sample.maximum == Int.MAX_VALUE) return@collect
            item.maximum.variable?.let { player.publish(it, sample.maximum.toFloat()) }
            item.notch.variable?.let { player.publish(it, sample.maximum.toFloat() + sample.viewport) }
            val target = id ?: return@collect
            val requested = sample.requested
            if (requested != previous) {
                val desired = requested.roundToInt().coerceIn(0, sample.maximum)
                if (desired != state.value) {
                    try {
                        state.scrollTo(desired)
                    } catch (cancelled: CancellationException) {
                        currentCoroutineContext().ensureActive()
                    }
                }
            }
            if (requested != previous && requested != request()) return@collect
            val actual = state.value.toFloat()
            previous = actual
            val local = target in item.body.locals && player.overrideNumber(target) == null
            if (requested != actual || local || player.raw(target) == null) player.write(target, actual)
        }
    }
}

@Composable
internal fun Renderer.SyncScroll(state: ScrollState, id: (SessionScope) -> Int) {
    val scope = session ?: return
    LaunchedEffect(scope, state) {
        scope.sync(StateKind.Scroll, id(scope), read = { state.value }) { position ->
            snapshotFlow { state.maxValue }.collect { maximum ->
                if (maximum != Int.MAX_VALUE && position is Int) {
                    state.scrollTo(position.coerceIn(0, maximum))
                }
            }
        }
    }
}

@Composable
internal fun Renderer.ReportOverflow(state: ScrollState, id: (SessionScope) -> Int) {
    val scope = session?.takeIf { player.replay != null } ?: return
    LaunchedEffect(scope, state) {
        val target = id(scope)
        snapshotFlow { state.maxValue }.collect { if (it != Int.MAX_VALUE) scope.overflowed(target, it) }
    }
}

@Composable
internal fun Renderer.scrolling(item: Attribute.Scroll): Modifier {
    val binding = remember(player, item, player.revision) { ScrollBinding(player, item) }
    val state = if (probe) {
        remember(binding) { ScrollState(binding.start) }
    } else {
        rememberSaveable(binding, saver = ScrollState.Saver) { ScrollState(binding.start) }
    }
    if (!probe) LaunchedEffect(binding, state) { binding.synchronize(state) }
    if (!probe && item.position.variable == null) SyncScroll(state) { it.scrollId(item) }
    if (!probe && !item.horizontal) ReportOverflow(state) { it.scrollId(item) }

    val count = remember(item) { item.notchCount() }
    val fling = if (count > 0 && !probe) {
        val threshold = with(density) { 150.dp.toPx() }
        val provider = remember(state, count, threshold) { NotchLayout(state, count, threshold) }
        rememberSnapFlingBehavior(provider)
    } else null
    val limit = with(density) { 8191f.toDp() }
    val boundary = remember(state, item.horizontal) { ScrollBoundary(item.horizontal) { state.maxValue > 0 } }
    val scroll = if (probe) Modifier else Modifier.nestedScroll(boundary)
    return if (item.horizontal) {
        scroll.widthIn(max = limit).horizontalScroll(
            state, enabled = !probe, flingBehavior = fling,
            reverseScrolling = LocalLayoutDirection.current == LayoutDirection.Rtl
        )
    } else {
        scroll.heightIn(max = limit).verticalScroll(state, enabled = !probe, flingBehavior = fling)
    }
}
