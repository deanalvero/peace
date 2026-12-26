package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.LocalRemotePlayerHost
import io.github.deanalvero.peace.RcFeatureDocumentScope
import io.github.deanalvero.peace.RcFeatureDrawScope
import io.github.deanalvero.peace.RcFeatureOperation
import io.github.deanalvero.peace.RcPlayerFeature
import io.github.deanalvero.peace.RcPlayerFeatureSet
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.RemoteSensor
import io.github.deanalvero.peace.SensorFeature
import io.github.deanalvero.peace.SoundFeature
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.ref
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class PlaybackParityDesktopTest {
    private fun ImageComposeScene.pixel(millis: Long, x: Int = 20, y: Int = 20): Int =
        render(millis * 1_000_000).use { image ->
            Bitmap.makeFromImage(image).use { it.getColor(x, y) }
        }

    @Test
    fun onlyInstalledFeaturesAccessSoundAndSensors() {
        val bytes = document("Host features") {
            op(Rc.Sound, 60)
            data(byteArrayOf(1, 2))
            op(Rc.PlaySound, 60)
            color(0xffff0000)
            op(Rc.Rect, 0, 0, ref(26), 64.f)
        }
        var sounds = 0
        var sensors = 0
        val host = object : RemotePlayerHost {
            override fun sensor(sensor: RemoteSensor): Float {
                assertEquals(RemoteSensor.Light, sensor)
                sensors++
                return 64f
            }

            override fun sound(id: Int, data: ByteArray, left: Float, right: Float, rate: Float, parameters: List<Float>) {
                assertEquals(60, id)
                sounds++
            }
        }
        for (enabled in listOf(false, true)) {
            var features by mutableStateOf(
                if (enabled) RcPlayerFeatureSet(SoundFeature.Default, SensorFeature) else RcPlayerFeatureSet.Empty
            )
            val state = RemotePlayerState(CoreDocument.decode(bytes))
            val scene = ImageComposeScene(344, 248) {
                CompositionLocalProvider(LocalRemotePlayerHost provides host) {
                    RemoteDocumentPlayer(state, features)
                }
            }
            try {
                repeat(4) { scene.pixel(it * 16L) }
                assertEquals(if (enabled) 0xffff0000.toInt() else 0, scene.pixel(80))
                assertEquals(if (enabled) 1 else 0, sounds)
                assertEquals(enabled, sensors > 0)
                features = RcPlayerFeatureSet.Empty
                repeat(4) { scene.pixel(100L + it * 16) }
                assertEquals(0, scene.pixel(200))
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun hiddenTimeBranchParksAndReappearsOnInput() {
        val clock = object : Clock {
            var calls = 0
            override fun now(): Instant = Instant.fromEpochMilliseconds(30_000L + 20L * calls++)
        }
        val bytes = document("Clock") {
            op(Rc.FloatData, 60, 1.f)
            bind(60, 1, "hidden")
            whenLessThan(ref(60), 1.f) {
                color(0xffff0000)
                op(Rc.Rect, 0, 0, ref(1), 64.f)
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes), clock)
        val scene = ImageComposeScene(344, 248) { RemoteDocumentPlayer(state) }
        var time = 0L
        fun frames(count: Int) = repeat(count) { scene.render(++time * 20_000_000).close() }
        try {
            frames(12)
            val initial = clock.calls
            frames(12)
            assertEquals(initial, clock.calls)
            state.floatState("hidden").value = 0f
            frames(12)
            assertTrue(clock.calls >= initial + 6)
            assertEquals(0xffff0000.toInt(), scene.pixel(++time * 20))
            state.floatState("hidden").value = 1f
            frames(12)
            val paused = clock.calls
            frames(12)
            assertEquals(paused, clock.calls)
            assertEquals(0, scene.pixel(++time * 20))
        } finally {
            scene.close()
        }
    }

    @Test
    fun explicitFeaturesAndTrustReachEmbeddedChildren() {
        val child = document("Child") { op(Rc.MatrixPath, 60, 0, 0, 0) }
        val bytes = document("Parent", layout = true) {
            op(Rc.Binary, 100, 1, 0)
            data(child)
            root {
                op(Rc.Nested, 80, -1, 100)
                fill()
                height(248)
                end()
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val mounts = mutableListOf<Boolean>()
        val host = object : RemotePlayerHost {
            override val trustedContent = true
        }
        val feature = object : RcPlayerFeature(Key("Child drawing")) {
            override val opcodes = setOf(181)

            @Composable
            override fun Install(scope: RcFeatureDocumentScope) {
                DisposableEffect(scope) {
                    mounts += scope.trustedContent
                    onDispose { mounts.remove(scope.trustedContent) }
                }
            }

            override fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean {
                scope.drawScope.drawRect(Color.Green)
                return true
            }
        }
        val scene = ImageComposeScene(344, 248) {
            CompositionLocalProvider(LocalRemotePlayerHost provides host) {
                RemoteDocumentPlayer(state, RcPlayerFeatureSet(feature))
            }
        }
        try {
            repeat(6) { scene.pixel(it * 16L) }
            assertEquals(listOf(true, true), mounts)
            assertEquals(0xff00ff00.toInt(), scene.pixel(112))
        } finally {
            scene.close()
        }
        assertTrue(mounts.isEmpty())
    }

    @Test
    fun featurePaintingStopsAtFirstHandlerAndReleasesOnRemoval() {
        val state = RemotePlayerState(CoreDocument.decode(document("Feature") { op(Rc.MatrixPath, 60, 0, 0, 0) }))
        val events = mutableListOf<String>()
        fun feature(name: String, handles: Boolean) = object : RcPlayerFeature(Key(name)) {
            override val opcodes = setOf(181)

            @Composable
            override fun Install(scope: RcFeatureDocumentScope) {
                DisposableEffect(scope) {
                    assertTrue(scope.containsOperation(181))
                    events += "+$name"
                    onDispose { events += "-$name" }
                }
            }

            override fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean {
                events += name
                assertEquals(60, op.id)
                if (handles) scope.drawScope.drawRect(Color.Red)
                return handles
            }
        }
        val first = feature("first", false)
        val second = feature("second", true)
        val last = feature("last", true)
        var selected by mutableStateOf(RcPlayerFeatureSet(first, second, last))
        val scene = ImageComposeScene(344, 248) { RemoteDocumentPlayer(state, selected) }
        try {
            repeat(3) { scene.pixel(it * 16L) }
            assertEquals(0xffff0000.toInt(), scene.pixel(64))
            assertEquals(1, events.count { it == "+first" })
            assertTrue(events.count { it == "first" } > 0)
            assertEquals(events.count { it == "first" }, events.count { it == "second" })
            assertEquals(0, events.count { it == "last" })
            selected = RcPlayerFeatureSet.Empty
            repeat(3) { scene.pixel(100L + it * 16) }
            assertEquals(0, scene.pixel(164))
            assertEquals(3, events.count { it.startsWith("-") })
        } finally {
            scene.close()
        }
    }

    private fun animationState(transition: Int, define: Boolean = true): RemotePlayerState {
        val bytes = document("Transition", layout = true, width = 64, height = 64) {
            op(Rc.IntData, 70, 1)
            bind(70, 4, "visible")
            if (define) function(75, 80, 81, 82, 83, 84, 85) {
                op(Rc.Bitmap, 88, 1, (4 shl 16) or 1)
                data(byteArrayOf())
                op(Rc.Bitmap, 89, 64, (3 shl 16) or 64)
                data(byteArrayOf())
                op(Rc.Offscreen, 88, 0, 0)
                op(Rc.Offscreen, 89, 0, 0)
                op(Rc.DrawContent)
                op(Rc.Offscreen, 0, 0, 0)
                bitmap(89, w = 64, h = 64)
                op(Rc.Offscreen, 0, 0, 0)
                op(Rc.DrawBitmap, 88, ref(83), ref(84), ref(81), ref(82), 0)
                color(0xff0000ff)
                expression(90, ref(80), ref(81), math(3))
                op(Rc.Rect, 0, 0, ref(90), ref(82))
            }
            root {
                container(Rc.Box, modifiers = {
                    width(64)
                    height(64)
                    op(Rc.Visibility, 70)
                    op(Rc.Animation, 77, 0, 1, 400.f, 3, transition, transition)
                    if (transition == 8) {
                        word(75)
                        word(75)
                    }
                    background(0xffff0000.toInt())
                }) {}
            }
        }
        return RemotePlayerState(CoreDocument.decode(bytes))
    }

    @Test
    fun exitSequenceDelaysTheRequestedPartOfTheTransitionAndDisablesInput() {
        for (sequence in 0..2) {
            val bytes = document("Sequence", layout = true, width = 64, height = 64) {
                val label = text("Tap")
                op(Rc.IntData, 70, 1)
                bind(70, 4, "visible")
                root {
                    container(Rc.Box, modifiers = {
                        width(64)
                        height(64)
                        op(Rc.Visibility, 70)
                        op(Rc.Animation, 77, 400.f, 4, 400.f, 4, 0, (sequence shl 8) or 1)
                        background(0xffff0000.toInt())
                        click(label) { op(Rc.Host, 75) }
                    }) {}
                }
            }
            val state = RemotePlayerState(CoreDocument.decode(bytes))
            val clicks = mutableListOf<Int>()
            val scene = ImageComposeScene(64, 64) { RemoteDocumentPlayer(state, onAction = { id, _ -> clicks += id }) }
            fun tap() {
                scene.sendPointerEvent(PointerEventType.Press, Offset(15f, 15f))
                scene.sendPointerEvent(PointerEventType.Release, Offset(15f, 15f))
            }
            try {
                scene.pixel(0)
                tap()
                scene.pixel(10)
                assertEquals(listOf(75), clicks)
                state.intState("visible").value = 0
                repeat(4) { scene.pixel(20L + it * 16) }
                tap()
                val alpha = scene.pixel(210, 15, 15) ushr 24
                if (sequence == 2) assertEquals(255, alpha) else assertTrue(alpha in 60..205, "alpha=$alpha")
                assertEquals(listOf(75), clicks)
                repeat(4) { scene.pixel(900L + it * 16) }
                assertEquals(0, scene.pixel(1000))
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun customExitReceivesProgressAndOffscreenContentBeforeDisposal() {
        val state = animationState(8)
        val scene = ImageComposeScene(64, 64) { RemoteDocumentPlayer(state) }
        try {
            assertEquals(0xffff0000.toInt(), scene.pixel(0))
            state.intState("visible").value = 0
            repeat(4) { scene.pixel(10L + it * 16) }
            assertEquals(0xff0000ff.toInt(), scene.pixel(200, 4))
            assertEquals(0xffff0000.toInt(), scene.pixel(201, 61))
            repeat(3) { scene.pixel(600L + it * 16) }
            assertEquals(0, scene.pixel(700))
            state.intState("visible").value = 1
            repeat(4) { scene.pixel(710L + it * 16) }
            assertEquals(0xff0000ff.toInt(), scene.pixel(900, 4))
            assertEquals(0xffff0000.toInt(), scene.pixel(901, 61))
            assertEquals(0xffff0000.toInt(), scene.pixel(1300))
        } finally {
            scene.close()
        }
    }

    @Test
    fun particleAndMissingCustomTransitionsKeepContentAndCanBeInterrupted() {
        for (kind in listOf(7, 8)) {
            val state = animationState(kind, false)
            val scene = ImageComposeScene(64, 64) { RemoteDocumentPlayer(state) }
            try {
                scene.pixel(0)
                state.intState("visible").value = 0
                repeat(4) { scene.pixel(10L + it * 16) }
                assertEquals(0xffff0000.toInt(), scene.pixel(200, 2))
                state.intState("visible").value = 1
                repeat(6) { scene.pixel(210L + it * 100) }
                assertEquals(0xffff0000.toInt(), scene.pixel(810))
                state.intState("visible").value = 2
                repeat(7) { scene.pixel(850L + it * 100) }
                assertEquals(0, scene.pixel(1550))
            } finally {
                scene.close()
            }
        }
    }
}
