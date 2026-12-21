package io.github.deanalvero.peace

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.isDebugInspectorInfoEnabled
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.ClockMode
import io.github.deanalvero.peace.internal.ClockReads
import io.github.deanalvero.peace.internal.ClockScheduler
import io.github.deanalvero.peace.internal.ComponentInspection
import io.github.deanalvero.peace.internal.Control
import io.github.deanalvero.peace.internal.Frame
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Visibility
import io.github.deanalvero.peace.internal.animation
import io.github.deanalvero.peace.internal.delay
import io.github.deanalvero.peace.internal.inspectAttribute
import io.github.deanalvero.peace.internal.inspectComponent
import io.github.deanalvero.peace.internal.inspectNumber
import io.github.deanalvero.peace.internal.inspectRoot
import io.github.deanalvero.peace.internal.iterations
import io.github.deanalvero.peace.internal.visibility
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlaybackParityTest {
    private fun op(code: Int, vararg args: Int): ByteArray = byteArrayOf(code.toByte()) + ByteArray(args.size * 4) {
        (args[it / 4] ushr (24 - 8 * (it % 4))).toByte()
    }

    private fun document(bytes: ByteArray) =
        CoreDocument.decode(op(0, 0x048c0001, 2, 0, 1, 0x000e0004, 0x201) + bytes)

    @Test
    fun clockRequiresDrawThenParksAfterThreeUnreadFramesAndWakesOnDemand() {
        val reads = ClockReads(setOf(30))
        val clock = ClockScheduler(reads, false)
        fun tick(): ClockMode {
            clock.written(0)
            return clock.evaluate()
        }
        repeat(8) { assertEquals(ClockMode.Continuous, tick()) }
        reads.drawn = true
        repeat(2) { assertEquals(ClockMode.Continuous, tick()) }
        clock.written(0)
        reads.read(30)
        assertEquals(ClockMode.Continuous, clock.evaluate())
        repeat(2) { assertEquals(ClockMode.Continuous, tick()) }
        assertEquals(ClockMode.Parked, tick())
        var resumed = false
        val await: suspend () -> Unit = { clock.awaitTick(0) }
        await.startCoroutine(object : Continuation<Unit> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<Unit>) {
                result.getOrThrow()
                resumed = true
            }
        })
        assertFalse(resumed)
        reads.read(30)
        assertTrue(resumed)
        assertEquals(ClockMode.Continuous, clock.mode)
        assertNull(reads.waiting)
    }

    @Test
    fun secondsAndSlowFieldsUseIndependentProbeBackoff() {
        val reads = ClockReads(setOf(30, 2, 35)).apply { drawn = true }
        val clock = ClockScheduler(reads, false)
        repeat(3) {
            clock.written(0)
            clock.evaluate()
        }
        assertEquals(ClockMode.Discrete, clock.mode)
        clock.written(1)
        reads.read(35)
        clock.evaluate()
        repeat(60) {
            clock.written(1)
            assertEquals(ClockMode.Discrete, clock.evaluate())
        }
        clock.written(0)
        assertEquals(ClockMode.Discrete, clock.evaluate())
        clock.written(0)
        assertEquals(ClockMode.Parked, clock.evaluate())
        val forced = ClockScheduler(reads, true)
        repeat(10) {
            forced.written(reads.mask)
            assertEquals(ClockMode.Continuous, forced.evaluate())
        }
    }

    @Test
    fun discreteReadersCanReturnToFramesWithoutWaitingForASecond() {
        val reads = ClockReads(setOf(2, 30)).apply { drawn = true }
        val clock = ClockScheduler(reads, false)
        repeat(5) {
            clock.written(1)
            reads.read(2)
            clock.evaluate()
        }
        assertEquals(ClockMode.Discrete, clock.mode)
        clock.written(1)
        reads.read(30)
        assertEquals(ClockMode.Continuous, clock.evaluate())
    }

    @Test
    fun expiredImpulseStopsReadingTheClockAndAllowsManualRewind() {
        val state = RemotePlayerState(document(op(164, 1f.toBits(), 0) + op(139) + op(214)))
        val player = state.player
        val reads = assertNotNull(player.timeReads)
        val impulse = Control.Impulse(Scalar.One, Scalar.Zero)
        player.publish(30, 2f)
        assertTrue(Frame(player).iterations(impulse).none())
        assertEquals(0, reads.frames)
        state.updateTime(500f)
        assertTrue(Frame(player).iterations(impulse).any())
    }

    @Test
    fun animationPreservesBothPackedSequencesAndFunctionIds() {
        val definition = op(168, 77, 6, 60, 61, 62, 63, 64, 65)
        val spec = op(14, 42, 240f.toBits(), 1, 130f.toBits(), 3, 0x108, 0x208, 77, 78)
        val scene = document(definition + op(139) + op(214) + spec).scene
        val animation = assertNotNull(scene.root.animation)
        assertEquals(77, animation.enterFunction)
        assertEquals(78, animation.exitFunction)
        assertEquals(6, scene.functions.getValue(77).arguments.size)
        assertNull(scene.functions[78])
        assertEquals(130, animation.delay(true, true))
        assertEquals(0, animation.delay(true, false))
        assertEquals(0, animation.delay(false, true))
        assertEquals(240, animation.delay(false, false))
        assertEquals(0, animation.copy(enterSequence = 0).delay(true, true))
        assertTrue(scene.notices.isEmpty())
        assertFailsWith<DocumentException> {
            document(definition + op(190, 80, 0, 0) + op(214) + spec)
        }
    }

    @Test
    fun visibilityOverridesTakePrecedenceOverBaseFlags() {
        assertEquals(Visibility.Visible, visibility(1))
        assertEquals(Visibility.Gone, visibility(0))
        assertEquals(Visibility.Invisible, visibility(2))
        assertEquals(Visibility.Visible, visibility(32 or 2))
        assertEquals(Visibility.Gone, visibility(16 or 1))
        assertEquals(Visibility.Invisible, visibility(64 or 1))
    }

    @Test
    fun featureSetsUseKeyIdentityAndKeepTheLastReplacement() {
        fun feature(key: RcPlayerFeature.Key) = object : RcPlayerFeature(key) {
            override val opcodes = setOf(105)
        }
        val original = feature(MeshFeature.key)
        val other = feature(RcPlayerFeature.Key("Mesh"))
        val replacement = feature(MeshFeature.key)
        val selected = RcPlayerFeatureSet(original, other) + RcPlayerFeatureSet(replacement)
        assertEquals(listOf(other, replacement), selected.features)
        assertEquals(selected, RcPlayerFeatureSet(other, replacement))
        assertEquals(selected.hashCode(), RcPlayerFeatureSet(other, replacement).hashCode())
        assertNotEquals(selected, RcPlayerFeatureSet(replacement, other))
        assertTrue(105 !in selected.unsupportedOpcodes(0x201))
        assertTrue(141 in selected.unsupportedOpcodes(0x201))
        assertTrue(240 !in selected.unsupportedOpcodes(0x201))
        assertEquals(MatrixFeature.opcodes + ParticlesFeature.opcodes, RcPlayerFeatureSet.Empty.unsupportedOpcodes(0x200))
        assertTrue(RcPlayerFeatureSet(MatrixFeature, ParticlesFeature).unsupportedOpcodes(0).isEmpty())
        assertEquals(0x201, RcPlayerFeatures.forProfiles(0x201).profiles)
        assertFalse(MeshFeature in RcPlayerFeatures.forProfiles(0x200).features)
    }

    @Test
    fun matrixPolicyAlsoAppliesToExpressionsAndCanvasReads() {
        val player = Playback(document(op(187, 50, 0, 0) + op(81, 51, 1, Scalar.reference(7).bits)))
        assertTrue(player.value(50) is FloatArray)
        player.selectedFeatures = RcPlayerFeatureSet.Empty
        assertFalse(player.forCanvas(100f, 100f).value(50) is FloatArray)
        player.selectedFeatures = RcPlayerFeatureSet(MatrixFeature)
        assertTrue(player.forCanvas(100f, 100f).value(50) is FloatArray)
    }

    @Test
    fun inspectionIsLazyAndDoesNotSubscribeToTimeOrRequestImages() {
        val player = Playback(document(
            op(81, 50, 1, Scalar.reference(30).bits) + op(101, 51, 1, (3 shl 16) or 1, 0) +
                op(202, 70, -1, 2, 2) + op(211, 52) + op(42, 0, 0, Scalar.reference(50).bits, 0) + op(214),
        ))
        val component = player.scene.root.children.single()
        val attribute = component.content.modifiers.single() as Attribute.Visibility
        val original = isDebugInspectorInfoEnabled
        try {
            isDebugInspectorInfoEnabled = false
            fun modifiers() = Modifier.inspectRoot(player).inspectComponent(player, component)
                .inspectAttribute(player, attribute).inspectComponent(player, component, true)
            assertSame(Modifier, modifiers())
            isDebugInspectorInfoEnabled = true
            val names = modifiers().foldIn(emptyList<String?>()) { list, element ->
                list + (element as InspectableValue).nameFallback
            }
            assertEquals(listOf("rcPlayerRoot", "rcComponentOuter", "rcModifier", "rcComponentContent"), names)
            val data = ComponentInspection(player, component)
            player.write(52, 2)
            assertEquals(Visibility.Invisible, data.visibility)
            val operation = data.operations.single()
            player.publish(30, 9f)
            assertEquals(9f, operation.inspectableElements.first { it.name == "arg2" }.value)
            assertEquals(0, assertNotNull(player.timeReads).frames)
            assertNull(player.inspectNumber(51))
            assertFalse(player.imageRequests.getValue(51).value)
            player.write(52, "private text")
            assertNull(player.inspectNumber(52))
        } finally {
            isDebugInspectorInfoEnabled = original
        }
    }
}
