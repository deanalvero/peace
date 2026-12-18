package io.github.deanalvero.peace.internal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round

internal class TouchSpec(
    val initial: Scalar, val min: Scalar, val max: Scalar, val velocity: Scalar,
    val program: FloatProgram, val mode: Int, val stops: List<Scalar>, val easing: List<Scalar>,
) : Formula {
    override fun evaluate(values: Values) = values.number(initial)
}

internal fun Wire.touch(): TouchSpec {
    val initial = scalar()
    val min = scalar()
    val max = scalar()
    val velocity = scalar()
    int()
    val program = program(int() and 0xffff)
    val stop = int()
    val mode = count(stop ushr 16, 7)
    val stops = scalars(count(stop and 0xffff, 256))
    if ((mode == 3 || mode == 7) && stops.isEmpty()) fail("Missing notch count")
    val easing = scalars(count(int(), 200))
    return TouchSpec(initial, min, max, velocity, program, mode, stops, easing)
}

internal class DragSession(private val player: Playback, drag: Attribute.Drag) {
    val id = drag.id
    private val spec = drag.spec
    private val origin = player.number(Scalar.reference(id))
    private val initial = spec.program.evaluate(Values(player))
    private val wrap = spec.min.variable == null && Float.fromBits(spec.min.bits).isNaN()
    private val low = if (wrap) 0f else player.number(spec.min)
    private val high = player.number(spec.max).coerceAtLeast(low)
    private val stops = spec.stops.map { player.number(it) }
    private val step = ((stops.getOrNull(1) ?: high) - low) / (stops.firstOrNull() ?: 1f).coerceAtLeast(1f)
    val millis = ((spec.easing.getOrNull(1)?.let { player.number(it) } ?: 0.28f) * 1000).toInt().coerceIn(0, 2000)
    var position = origin
        private set
    private var speed = 0f

    fun move(elapsedMillis: Long) {
        val result = spec.program.evaluate(Values(player))
        val raw = if (spec.mode == 6) result else origin + result - initial
        val next = bound(raw)
        if (elapsedMillis > 0) speed = (next - position) * 1000 / elapsedMillis
        position = next
        player.publish(id, position)
        spec.velocity.variable?.let { player.publish(it, speed) }
    }

    private fun bound(value: Float): Float {
        if (!value.isFinite()) return low
        if (wrap && high > 0f) return value.mod(high)
        if (spec.mode == 7 && step > 0f) return value.coerceIn(origin - step, origin + step).coerceIn(low, high)
        return value.coerceIn(low, high)
    }

    fun destination(): Float {
        val target = bound(position + speed / 2)
        return bound(when (spec.mode) {
            1, 6 -> position
            2 -> if (position + speed > (low + high) / 2) high else low
            3, 7 -> if (step > 0) low + step * round((target - low) / step) else low
            4 -> (stops.map { low + it * (high - low) } + low).minBy { abs(it - target) }
            5 -> stops.minByOrNull { abs(it - target) } ?: position
            else -> target
        })
    }

    suspend fun settle() {
        val target = destination()
        if (target != position) {
            Animatable(position).animateTo(target, tween(millis, easing = LinearOutSlowInEasing)) {
                player.publish(id, value)
                spec.velocity.variable?.let { player.publish(it, velocity) }
            }
        }
        spec.velocity.variable?.let { player.publish(it, 0f) }
    }
}

private fun Playback.pointer(position: Offset, velocity: Offset, time: Long) {
    publish(13, position.x)
    publish(14, position.y)
    publish(15, velocity.x)
    publish(16, velocity.y)
    publish(29, time / 1000f)
}

internal fun Renderer.gestures(group: Group): Modifier {
    val events = group.modifiers.filterIsInstance<Attribute.Touch>()
    val drags = group.modifiers.filterIsInstance<Attribute.Drag>()
    val observe = group === player.scene.root && player.scene.systemIds.any { it in 13..16 || it == 29 }
    if (!observe && events.isEmpty() && drags.isEmpty()) return Modifier
    fun dispatch(event: Op) {
        for (handler in events) if (handler.event == event) player.dispatch(handler.actions, callbacks.value)
    }
    return Modifier.pointerInput(player, group) {
        coroutineScope {
            var settling: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                settling?.cancel()
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                player.pointer(down.position, Offset.Zero, down.uptimeMillis)
                dispatch(Op.TouchDown)
                val active = drags.map { DragSession(player, it) }
                var previous = down.uptimeMillis
                var released = false
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed && change.pressed) break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val velocity = tracker.calculateVelocity()
                        player.pointer(change.position, Offset(velocity.x, velocity.y), change.uptimeMillis)
                        if (change.position != change.previousPosition) {
                            for (session in active) session.move(change.uptimeMillis - previous)
                            if (active.isNotEmpty()) change.consume()
                            previous = change.uptimeMillis
                        }
                        if (!change.pressed) {
                            released = true
                            break
                        }
                    }
                } finally {
                    dispatch(if (released) Op.TouchUp else Op.TouchCancel)
                }
                if (released && active.isNotEmpty()) {
                    settling = launch { for (session in active) launch { session.settle() } }
                }
            }
        }
    }
}
