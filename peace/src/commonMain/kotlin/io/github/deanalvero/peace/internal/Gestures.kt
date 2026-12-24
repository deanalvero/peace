package io.github.deanalvero.peace.internal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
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
    val program: FloatProgram, val mode: Int, val stops: List<Scalar>, val easing: List<Scalar>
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
        player.publishInput(id, position)
        spec.velocity.variable?.let { player.publishInput(it, speed) }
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
                player.publishInput(id, value)
                spec.velocity.variable?.let { player.publishInput(it, velocity) }
            }
        }
        spec.velocity.variable?.let { player.publishInput(it, 0f) }
    }
}

private fun Playback.pointer(position: Offset, velocity: Offset, time: Long) {
    fun pointerValue(id: Int, value: Float) = if (id in scene.systemIds) publishInput(id, value) else publish(id, value)
    pointerValue(13, position.x)
    pointerValue(14, position.y)
    pointerValue(15, velocity.x)
    pointerValue(16, velocity.y)
    pointerValue(29, time / 1000f)
}

internal fun Renderer.gestures(group: Group, ripple: MutableInteractionSource?): Modifier {
    val events = group.modifiers.filterIsInstance<Attribute.Touch>()
    val drags = group.modifiers.filterIsInstance<Attribute.Drag>()
    val observe = group === player.scene.root && player.scene.systemIds.any { it in 13..16 || it == 29 }
    val transforms = group === player.scene.root && host.observeTransforms
    if (ripple == null && !observe && !transforms && events.isEmpty() && drags.isEmpty()) return Modifier
    fun dispatch(event: Op) {
        for (handler in events) if (handler.event == event) player.dispatch(handler.actions, callbacks.value)
    }
    return Modifier.pointerInput(player, group, host, transforms, ripple) {
        coroutineScope {
            var settling: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                settling?.cancel()
                val press = PressInteraction.Press(down.position)
                ripple?.tryEmit(press)
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                player.pointer(down.position, Offset.Zero, down.uptimeMillis)
                dispatch(Op.TouchDown)
                val active = drags.map { DragSession(player, it) }
                var previous = down.uptimeMillis
                var released = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (transforms && event.changes.count { it.pressed && it.previousPressed } >= 2) {
                            val centroid = event.calculateCentroid()
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rotation = event.calculateRotation()
                            if (pan != Offset.Zero || zoom != 1f || rotation != 0f) {
                                host.transform(centroid, pan, zoom, rotation, player)
                                event.changes.forEach { it.consume() }
                            }
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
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
                    ripple?.tryEmit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    dispatch(if (released) Op.TouchUp else Op.TouchCancel)
                }
                if (released && active.isNotEmpty()) {
                    settling = launch { for (session in active) launch { session.settle() } }
                }
            }
        }
    }
}

private val keyCodes by lazy {
    buildMap<Key, Int> {
        fun codes(first: Int, keys: List<Key>) {
            keys.forEachIndexed { index, key ->
                if (key != Key.Unknown && key !in this) put(key, first + index)
            }
        }
        codes(3, listOf(Key.SystemHome, Key.Back))
        codes(7, listOf(
            Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine,
            Key.Multiply, Key.Pound, Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
            Key.DirectionCenter, Key.VolumeUp, Key.VolumeDown, Key.Power, Key.Camera, Key.Clear
        ))
        codes(29, listOf(
            Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
            Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
            Key.Comma, Key.Period, Key.AltLeft, Key.AltRight, Key.ShiftLeft, Key.ShiftRight, Key.Tab,
            Key.Spacebar, Key.Symbol, Key.Browser, Key.Envelope, Key.Enter, Key.Backspace, Key.Grave, Key.Minus,
            Key.Equals, Key.LeftBracket, Key.RightBracket, Key.Backslash, Key.Semicolon, Key.Apostrophe,
            Key.Slash, Key.At, Key.Number, Key.HeadsetHook, Key.Focus, Key.Plus, Key.Menu, Key.Notification,
            Key.Search, Key.MediaPlayPause, Key.MediaStop, Key.MediaNext, Key.MediaPrevious, Key.MediaRewind,
            Key.MediaFastForward
        ))
        codes(92, listOf(Key.PageUp, Key.PageDown))
        codes(111, listOf(
            Key.Escape, Key.Delete, Key.CtrlLeft, Key.CtrlRight, Key.CapsLock, Key.ScrollLock, Key.MetaLeft,
            Key.MetaRight, Key.Function, Key.PrintScreen, Key.Break, Key.MoveHome, Key.MoveEnd, Key.Insert,
            Key.Forward, Key.MediaPlay, Key.MediaPause, Key.MediaClose, Key.MediaEject, Key.MediaRecord,
            Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12,
            Key.NumLock, Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6,
            Key.NumPad7, Key.NumPad8, Key.NumPad9, Key.NumPadDivide, Key.NumPadMultiply, Key.NumPadSubtract,
            Key.NumPadAdd, Key.NumPadDot, Key.NumPadComma, Key.NumPadEnter, Key.NumPadEquals,
            Key.NumPadLeftParenthesis, Key.NumPadRightParenthesis
        ))
        codes(277, listOf(Key.Cut, Key.Copy, Key.Paste))
    }
}

internal fun remoteKeyCode(key: Key): Int = keyCodes[key] ?: 0

@Composable
internal fun Renderer.eventHandlers(group: Group): Modifier {
    var result: Modifier = Modifier
    if (group.modifiers.any { it is PropertyOp.Event && it.type == 2 }) {
        val pressed = remember(group, player) { mutableMapOf<Key, Int>() }
        fun keyEvent(event: KeyEvent, pass: Int): Boolean {
            val subtype = when (event.type) {
                KeyEventType.KeyDown -> 1
                KeyEventType.KeyUp -> 2
                else -> return false
            }
            val key = event.key
            if (pass == 1) {
                if (subtype == 1) pressed[key] = (pressed[key] ?: -1) + 1
                else pressed.remove(key)
            }
            var meta = 0
            if (event.isShiftPressed) meta = meta or 1
            if (event.isAltPressed) meta = meta or 2
            if (event.isCtrlPressed) meta = meta or 4096
            if (event.isMetaPressed) meta = meta or 65536
            val data = floatArrayOf(remoteKeyCode(key).toFloat(), meta.toFloat(), (pressed[key] ?: 0).toFloat())
            return player.event(group, 2, (pass shl 8) or subtype, data, callbacks.value) and 1 != 0
        }
        result = result.onFocusChanged { if (!it.hasFocus) pressed.clear() }
            .onPreviewKeyEvent { keyEvent(it, 1) }
            .onKeyEvent { keyEvent(it, 2) }
    }
    if (group.modifiers.any { it is PropertyOp.Event && it.type == 1 }) {
        result = result.then(pointerHandlers(group))
    }
    return result
}

internal class PointerSlots {
    private var mask = 0

    fun acquire(): Int? {
        val index = mask.inv().countTrailingZeroBits()
        if (index >= 32) return null
        mask = mask or (1 shl index)
        return index
    }

    fun release(index: Int) {
        mask = mask and (1 shl index).inv()
    }
}

private class TrackedPointer(val slot: Int, var position: Offset) {
    val velocity = VelocityTracker()
    var selfConsumed = false
    var accepted = false
}

private fun Renderer.pointerHandlers(group: Group): Modifier = Modifier.pointerInput(player, group, callbacks) {
    val slots = PointerSlots()
    val tracked = mutableMapOf<Long, TrackedPointer>()
    fun send(point: TrackedPointer, pass: Int, subtype: Int, consumed: Boolean): Boolean {
        val speed = if (subtype == 1) point.velocity.calculateVelocity() else null
        val metadata = pass or (subtype shl 2) or (if (consumed) 128 else 0)
        val data = floatArrayOf(
            point.slot.toFloat(), point.position.x, point.position.y, speed?.x ?: 0f, speed?.y ?: 0f
        )
        return player.event(group, 1, metadata, data, callbacks.value) and 1 != 0
    }
    fun cancel(id: Long, allPasses: Boolean = false) {
        val point = tracked.remove(id) ?: return
        slots.release(point.slot)
        if (!point.accepted) return
        if (!allPasses) {
            send(point, 2, 3, false)
            return
        }
        var consumed = false
        for (pass in 1..3) {
            if (send(point, pass, 3, consumed)) consumed = true
        }
    }
    try {
        awaitPointerEventScope {
            while (true) {
                for (pass in PointerEventPass.entries) {
                    val event = awaitPointerEvent(pass)
                    val initial = pass == PointerEventPass.Initial
                    val finalPass = pass == PointerEventPass.Final
                    for (change in event.changes) {
                        val id = change.id.value
                        val down = change.pressed && !change.previousPressed
                        val up = !change.pressed && change.previousPressed
                        if (initial && down) {
                            val slot = slots.acquire() ?: continue
                            tracked[id] = TrackedPointer(slot, change.position)
                        }
                        val point = tracked[id] ?: continue
                        if (initial) {
                            point.position = change.position
                            point.selfConsumed = false
                            point.velocity.addPosition(change.uptimeMillis, point.position)
                        }
                        if (pass == PointerEventPass.Main) {
                            val external = change.isConsumed && !point.selfConsumed
                            if (down) point.accepted = !external
                            else if (external) {
                                cancel(id)
                                continue
                            }
                        }
                        val subtype = when {
                            down -> 0
                            up -> 1
                            change.position != change.previousPosition -> 2
                            else -> -1
                        }
                        if (subtype >= 0 && send(point, pass.ordinal + 1, subtype, change.isConsumed)
                            && !finalPass && !change.isConsumed
                        ) {
                            change.consume()
                            point.selfConsumed = true
                        }
                        if (finalPass) {
                            if (up || !point.accepted) {
                                tracked.remove(id)
                                slots.release(point.slot)
                            } else if (!down && change.isConsumed && !point.selfConsumed) {
                                cancel(id)
                            }
                        }
                    }
                    if (pass == PointerEventPass.Main && tracked.isNotEmpty()) {
                        val missing = tracked.keys.filter { id -> event.changes.none { it.id.value == id } }
                        missing.forEach { cancel(it) }
                    }
                }
            }
        }
    } finally {
        tracked.keys.toList().forEach { cancel(it, allPasses = true) }
    }
}
