package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput

interface OfficialInput {
    fun tap(position: Offset)
    fun doubleTap(position: Offset)
    fun hold(position: Offset)
    fun arrow(code: Int)
    fun drag(position: Offset, down: Boolean)
    fun transform(zoom: Float, rotation: Float)
}

@Composable
fun OfficialSurface(
    modifier: Modifier,
    integration: Integration,
    input: OfficialInput,
    content: @Composable (Modifier) -> Unit,
) {
    Box(modifier) {
        content(Modifier.fillMaxSize())
        val overlay = Modifier.matchParentSize()
        when (integration) {
            Integration.Signal -> {
                val focus = remember { FocusRequester() }
                Box(
                    overlay.focusRequester(focus).onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft -> input.arrow(21)
                            Key.DirectionRight -> input.arrow(22)
                            else -> return@onKeyEvent false
                        }
                        true
                    }.focusable().pointerInput(input) {
                        detectTapGestures(
                            onPress = { focus.requestFocus() },
                            onTap = input::tap,
                            onDoubleTap = input::doubleTap,
                            onLongPress = input::hold,
                        )
                    }
                )
            }
            Integration.Cursor, Integration.Divider -> Box(overlay.pointerInput(input) {
                awaitEachGesture {
                    fun logical(p: Offset) = Offset(p.x * 344 / size.width, p.y * 248 / size.height)
                    val first = awaitFirstDown()
                    first.consume()
                    input.drag(logical(first.position), true)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        if (change.isConsumed) break
                        change.consume()
                        if (!change.pressed) break
                        input.drag(logical(change.position), false)
                    }
                }
            })
            Integration.Map, Integration.Week, Integration.Sensor, Integration.Clock ->
                Box(overlay.pointerInput(input) {
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        first.consume()
                        var moved = false
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) break
                            if (integration == Integration.Map && event.changes.size > 1) {
                                moved = true
                                input.transform(event.calculateZoom(), event.calculateRotation())
                                event.changes.forEach { it.consume() }
                            }
                            val change = event.changes.firstOrNull { it.id == first.id } ?: break
                            if ((change.position - first.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            if (!change.pressed && !moved) {
                                change.consume()
                                input.tap(Offset(change.position.x * 344 / size.width, change.position.y * 248 / size.height))
                            }
                        } while (event.changes.any { it.pressed })
                    }
                })
            else -> Unit
        }
    }
}
