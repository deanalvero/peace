package io.github.deanalvero.peace.internal

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.TouchPhase

private class ObservedTouch(val pointer: Int, val start: Offset, val startMillis: Long, val hit: ComponentHit?) {
    var position = start
    var loggedMillis = startMillis
    var moved = false
}

private class SessionObserverNode(
    var recording: Recording,
    var dark: Boolean
) : Modifier.Node(), PointerInputModifierNode, LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    private val touches = mutableMapOf<PointerId, ObservedTouch>()
    private var size: IntSize? = null

    override fun onRemeasured(size: IntSize) {
        this.size = size
        report()
    }

    fun report() {
        val size = size?.takeIf { it.width > 0 && it.height > 0 } ?: return
        val density = requireDensity()
        recording.resize(
            PlayerEnvironment(
                width = size.width,
                height = size.height,
                density = density.density,
                fontScale = density.fontScale,
                dark = dark,
                rtl = requireLayoutDirection() == LayoutDirection.Rtl
            )
        )
    }

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Initial) return
        for (change in pointerEvent.changes) when {
            change.changedToDownIgnoreConsumed() -> down(change)
            change.changedToUpIgnoreConsumed() -> up(change)
            change.pressed && change.position != change.previousPosition -> move(change)
        }
    }

    override fun onCancelPointerInput() {
        for (touch in touches.values) log(TouchPhase.Cancel, touch)
        touches.clear()
    }

    override fun sharePointerInputWithSiblings(): Boolean = true

    private fun down(change: PointerInputChange) {
        val used = touches.values.map { it.pointer }
        val pointer = generateSequence(0) { it + 1 }.first { it !in used }
        val hit = recording.positions.hit(requireLayoutCoordinates(), change.position)
        val touch = ObservedTouch(pointer, change.position, change.uptimeMillis, hit)
        touches[change.id] = touch
        if (touches.size > 1) touches.values.forEach { it.moved = true }
        log(TouchPhase.Down, touch)
    }

    private fun move(change: PointerInputChange) {
        val touch = touches[change.id] ?: return
        touch.position = change.position
        val slop = currentValueOf(LocalViewConfiguration).touchSlop
        if ((change.position - touch.start).getDistance() > slop) touch.moved = true
        if (change.uptimeMillis - touch.loggedMillis < recording.touchMoveInterval) return
        touch.loggedMillis = change.uptimeMillis
        log(TouchPhase.Move, touch)
    }

    private fun up(change: PointerInputChange) {
        val touch = touches.remove(change.id) ?: return
        touch.position = change.position
        log(TouchPhase.Up, touch)
        if (touch.moved || touch.hit == null) return
        val longPress = change.uptimeMillis - touch.startMillis >= currentValueOf(LocalViewConfiguration).longPressTimeoutMillis
        val component = touch.hit.component
        recording.log(LogEntry.Tap(component.key, touch.hit.u, touch.hit.v, component.responds, longPress))
    }

    private fun log(phase: TouchPhase, touch: ObservedTouch) {
        recording.log(LogEntry.Touch(phase, touch.pointer, touch.position.x, touch.position.y))
    }
}

private data class SessionObserverElement(
    val recording: Recording,
    val dark: Boolean
) : ModifierNodeElement<SessionObserverNode>() {
    override fun create() = SessionObserverNode(recording, dark)

    override fun update(node: SessionObserverNode) {
        if (node.recording !== recording) node.onCancelPointerInput()
        node.recording = recording
        node.dark = dark
        node.report()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "observeSession"
    }
}

internal fun Modifier.observeSession(recording: Recording, dark: Boolean): Modifier =
    this then SessionObserverElement(recording, dark)
