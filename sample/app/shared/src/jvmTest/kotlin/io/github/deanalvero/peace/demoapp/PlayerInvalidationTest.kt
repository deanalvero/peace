package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.CustomContent
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.ref
import io.github.deanalvero.peace.customComponents
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class PlayerInvalidationTest {
    private enum class Read { Property, Binding, Drawing }

    @Test
    fun customPropertiesObserveOnlyTheirOwnValues() = exercise(Read.Property)

    @Test
    fun namedBindingsObserveOnlyTheirOwnValues() = exercise(Read.Binding)

    @Test
    fun drawReadsInvalidateOnlyTheirOwnLayers() = exercise(Read.Drawing)

    private fun exercise(read: Read) {
        val bytes = document("Independent values", layout = true) {
            val config = text("item")
            repeat(9) {
                op(Rc.IntData, 60 + it, it)
                bind(60 + it, 4, "value$it")
            }
            root {
                container(Rc.Column, modifiers = { fill() }) {
                    repeat(8) {
                        op(Rc.Custom, 10 + it, -1, config, 1)
                        short(1)
                        short(9)
                        word(60 + it)
                        fill()
                        height(28)
                        op(Rc.Content, 110 + it)
                        end()
                        end()
                    }
                }
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val commits = IntArray(8)
        val measures = IntArray(8)
        val placements = IntArray(8)
        val draws = IntArray(8)
        val latest = IntArray(8)
        val item: CustomContent = { modifier, _ ->
            val index = componentId - 10
            val current = when (read) {
                Read.Property -> int(1)
                Read.Binding -> state.intState("value$index").value
                Read.Drawing -> null
            }
            SideEffect {
                commits[index]++
                if (current != null) latest[index] = current
            }
            Box(
                modifier.layout { measurable, constraints ->
                    measures[index]++
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) {
                        placements[index]++
                        child.place(0, 0)
                    }
                }.graphicsLayer {}.drawBehind {
                    draws[index]++
                    if (read == Read.Drawing) latest[index] = checkNotNull(int(1))
                }
            )
        }
        val registry = customComponents(mapOf("item" to item))
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = registry)
        }
        var time = 0L
        fun render() {
            time += 16_666_667L
            scene.render(time).close()
        }
        fun checkFrames(changed: Int, update: (Int) -> Unit) {
            for (counts in listOf(commits, measures, placements, draws)) counts.fill(0)
            repeat(10) {
                update(it)
                render()
            }
            val expected = IntArray(8) { if (it < changed) 10 else 0 }
            assertContentEquals(expected, if (read == Read.Drawing) draws else commits)
            if (read == Read.Drawing || changed == 0) {
                assertEquals(0, commits.sum())
                assertEquals(0, measures.sum())
                assertEquals(0, placements.sum())
            }
            if (changed == 0) assertEquals(0, draws.sum())
        }
        try {
            repeat(8) { render() }
            assertContentEquals(IntArray(8) { it }, latest)
            checkFrames(0) {}
            checkFrames(1) { state.intState("value0").value = 100 + it }
            assertEquals(109, latest[0])
            checkFrames(0) { state.intState("value8").value = 200 + it }
            checkFrames(0) { state.intState("value0").value = 109 }
            checkFrames(2) {
                state.edit {
                    intState("value0").value = 300 + it
                    intState("value1").value = 400 + it
                }
            }
            assertContentEquals(intArrayOf(309, 409, 2, 3, 4, 5, 6, 7), latest)
            state.reset()
            render()
            assertContentEquals(IntArray(8) { it }, latest)
        } finally {
            scene.close()
        }
    }

    @Test
    fun sizeOffsetAndTimeAreReadInTheirOwnPhases() {
        val bytes = document("Phases", layout = true) {
            val config = text("phases")
            op(Rc.FloatData, 60, 50.f)
            op(Rc.FloatData, 61, 0.f)
            bind(60, 1, "width")
            bind(61, 1, "offset")
            root {
                op(Rc.Custom, 10, -1, config, 1)
                short(1)
                short(1)
                word(ref(30))
                op(Rc.Width, 6, ref(60))
                height(20)
                op(Rc.Offset, ref(61), 0.f)
                op(Rc.Content, 110)
                end()
                end()
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        state.updateTime(0f)
        var commits = 0
        var measures = 0
        var width = 0
        var x = 0f
        var time = 0f
        val content: CustomContent = { modifier, _ ->
            SideEffect { commits++ }
            Box(
                modifier.layout { measurable, constraints ->
                    measures++
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) { child.place(0, 0) }
                }.onGloballyPositioned {
                    width = it.size.width
                    x = it.positionInRoot().x
                }.drawBehind { time = checkNotNull(float(1)) }
            )
        }
        val registry = customComponents(mapOf("phases" to content))
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = registry)
        }
        var frame = 0L
        fun render() {
            repeat(3) { scene.render(++frame * 16_666_667L).close() }
        }
        try {
            render()
            commits = 0
            assertEquals(50, width)
            state.floatState("width").value = 90f
            render()
            assertEquals(90, width)
            val origin = x
            measures = 0
            state.floatState("offset").value = 25f
            render()
            assertEquals(origin + 25f, x)
            state.updateTime(2500f)
            render()
            assertEquals(2.5f, time)
            assertEquals(0, measures)
            assertEquals(0, commits)
        } finally {
            scene.close()
        }
    }
}
