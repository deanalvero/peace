package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.ref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayerScrollTest {
    @Test
    fun verticalScrollPublishesAndClamps() = exercise(horizontal = false)

    @Test
    fun horizontalScrollPublishesAndClamps() = exercise(horizontal = true)

    private fun exercise(horizontal: Boolean) {
        val bytes = document("Scroll position", true, 100, 100) {
            bind(60, 1, "position")
            bind(61, 1, "maximum")
            bind(62, 1, "content")
            root {
                container(if (horizontal) Rc.Row else Rc.Column, horizontal = 1, vertical = 4, modifiers = {
                    fill()
                    op(Rc.Height, 1, 1.f)
                    op(Rc.Scroll, if (horizontal) 1 else 0, ref(60), ref(61), ref(62))
                    op(Rc.TouchExpression, 60, 0.f, 0.f, ref(61), Float.NaN.toBits(), 0, 1, ref(if (horizontal) 13 else 14))
                    opStopSpec()
                    end()
                }) {
                    repeat(5) {
                        container(Rc.Box, modifiers = {
                            width(100)
                            height(100)
                            background(if (it % 2 == 0) ink else cream)
                        }) {}
                    }
                }
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val position = state.floatState("position")
        val maximum = state.floatState("maximum")
        val content = state.floatState("content")
        position.value = 50f
        val viewport = mutableIntStateOf(100)
        val scene = ImageComposeScene(500, 500) {
            RemoteDocumentPlayer(
                state, Modifier,
                documentWidth = if (horizontal) viewport.intValue else 100,
                documentHeight = if (horizontal) 100 else viewport.intValue
            )
        }
        var time = 0L
        fun frames(count: Int = 6) {
            repeat(count) { scene.render(++time * 16_666_667L).close() }
        }
        fun touch(type: PointerEventType, coordinate: Float) {
            val point = if (horizontal) Offset(coordinate, 50f) else Offset(50f, coordinate)
            scene.sendPointerEvent(type, point, type = PointerType.Touch, timeMillis = time * 17)
            frames(2)
        }
        try {
            frames()
            assertEquals(50f, position.value)
            assertEquals(400f, maximum.value)
            assertEquals(500f, content.value)
            position.value = 900f
            frames()
            assertEquals(400f, position.value)
            position.value = -10f
            frames()
            assertEquals(0f, position.value)
            touch(PointerEventType.Press, 96f)
            touch(PointerEventType.Move, 60f)
            touch(PointerEventType.Move, 4f)
            assertTrue(position.value > 0f)
            touch(PointerEventType.Release, 4f)
            frames(120)
            assertTrue(position.value > 0f)
            assertEquals(0f, position.value % 100f)
            position.value = 350f
            frames()
            viewport.intValue = 300
            frames()
            assertEquals(200f, maximum.value)
            assertEquals(200f, position.value)
            viewport.intValue = 500
            frames()
            assertEquals(0f, maximum.value)
            assertEquals(0f, position.value)
        } finally {
            scene.close()
        }
    }

    private fun Creator.opStopSpec() {
        word((3 shl 16) or 2)
        word(4.f)
        word(ref(61))
        word(0)
    }
}
