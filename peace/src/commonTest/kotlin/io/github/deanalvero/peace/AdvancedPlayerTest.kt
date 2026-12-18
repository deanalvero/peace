package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.CombinedPath
import io.github.deanalvero.peace.internal.Control
import io.github.deanalvero.peace.internal.DrawOp
import io.github.deanalvero.peace.internal.FloatList
import io.github.deanalvero.peace.internal.FontResource
import io.github.deanalvero.peace.internal.GlyphFont
import io.github.deanalvero.peace.internal.GlyphRun
import io.github.deanalvero.peace.internal.ImageSource
import io.github.deanalvero.peace.internal.NOW
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.ZlibReader
import io.github.deanalvero.peace.internal.bounds
import io.github.deanalvero.peace.internal.iterations
import io.github.deanalvero.peace.internal.pixel
import io.github.deanalvero.peace.internal.spline
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun bytes(vararg numbers: Int) = ByteArray(numbers.size) { numbers[it].toByte() }
private fun words4(vararg numbers: Int) = ByteArray(numbers.size * 4) {
    (numbers[it / 4] ushr (24 - it % 4 * 8)).toByte()
}

private fun command(code: Int, vararg numbers: Int) = bytes(code) + words4(*numbers)
private fun string4(value: String) = words4(value.encodeToByteArray().size) + value.encodeToByteArray()
private fun ref4(id: Int) = Scalar.reference(id).bits
private val Int.bits get() = toFloat().toBits()
private val end = bytes(214)
private fun header(profile: Int = 0x201) = command(0, 0x048c0001, 2, 0, 1, 0x000e0004, profile)
private fun play(data: ByteArray) = Playback(CoreDocument.decode(header() + data))

class AdvancedPlayerTest {
    @Test
    fun branchesReevaluateAndPreservePreviousValues() {
        val player = play(
            command(80, 60, 2.bits) + command(80, 61, 9.bits) +
                bytes(178, 2) + words4(ref4(60), 3.bits) + command(80, 61, 7.bits) + end,
        )
        assertEquals(7f, player.number(Scalar.reference(61)))
        player.write(60, 4f)
        assertEquals(9f, player.number(Scalar.reference(61)))
    }

    @Test
    fun selfReferentialConditionIsBounded() {
        val player = play(bytes(178, 0) + words4(ref4(64), 0) + command(80, 64, 6.bits) + end)
        assertEquals(6f, player.number(Scalar.reference(64)))
    }

    @Test
    fun loopSupportsDescendingRangesAndCapsWork() {
        val player = play(command(215, 60, 7.bits, (-2).bits, 0) + command(80, 61, ref4(60)) + end)
        assertEquals(1f, player.number(Scalar.reference(61)))
        val rule = Control.Loop(60, Scalar.Zero, Scalar.One, Scalar.literal(3000))
        assertEquals(1024, player.iterations(rule).count())
        assertFailsWith<DocumentException> { play(command(215, 60, 0, 0, 1.bits) + end) }
    }

    @Test
    fun callBindsParametersWithoutMutatingDocument() {
        val definition = command(168, 80, 1, 61) +
            command(81, 62, 3, ref4(61), 2.bits, ref4(0x310003)) + end
        val player = play(definition + command(166, 80, 1, 3.bits))
        assertEquals(6f, player.number(Scalar.reference(62)))
        assertEquals(null, player.raw(61))
        assertFailsWith<DocumentException> { play(definition + command(166, 80, 0)) }
    }

    @Test
    fun lookupTracksKeyAndCollectionChanges() {
        val player = play(
            command(102, 60) + string4("city") + command(102, 61) + string4("Oslo") +
                command(145, 62, 1) + string4("city") + bytes(0) + words4(61) +
                command(154, 63, 62, 60) + command(146, 64, 2, 60, 61) + command(192, 65, 64, 1.bits),
        )
        assertEquals("Oslo", player.text(63))
        assertEquals(61, player.int(65))
        player.write(61, "Bergen")
        assertEquals("Bergen", player.text(63))
        player.write(60, "missing")
        assertEquals(0, player.int(63))
    }

    @Test
    fun matrixExpressionRotatesThenTranslatesAPoint() {
        val player = play(
            command(187, 71, 0, 5, 8.bits, 11.bits, ref4(0x320008), 90.bits, ref4(0x320004)) +
                bytes(188, 0, 0) + words4(71, 2, 72, 73, 2, 3.bits, 0),
        )
        assertEquals(8f, player.number(Scalar.reference(72)), 0.001f)
        assertEquals(14f, player.number(Scalar.reference(73)), 0.001f)
        assertFailsWith<DocumentException> { play(command(187, 71, 0, 1, ref4(0x32000f))) }
    }

    @Test
    fun computedLayoutUpdatesOnlyRequestedBounds() {
        val player = play(command(238, 0, 80) + bytes(1) + command(198, 80, 2.bits, 40.bits) + end)
        val compute = assertIs<Attribute.Compute>(player.scene.root.modifiers.single())
        assertTrue(compute.animate)
        assertContentEquals(intArrayOf(0, 0, 40, 25), compute.bounds(player, 18, 25, 50, 70))
    }

    @Test
    fun dynamicListsRespectLengthAndSkipInvalidIndices() {
        val player = play(
            command(197, 60, 3.bits) + command(198, 60, 1.bits, 7.bits) +
                command(198, 60, 8.bits, 9.bits),
        )
        assertEquals(listOf(0f, 7f, 0f), assertIs<FloatList>(player.value(60)).items.map { player.number(it) })
    }

    @Test
    fun textStylesIncludeAutoSizeAndVariableAxes() {
        val fields = bytes(0, 6, 1) + words4(50) + bytes(22, 1, 25) + words4(8.bits) +
            bytes(26) + words4(24.bits) + bytes(20, 0, 1) + words4(63) + bytes(21, 0, 1) + words4(500.bits)
        val player = play(command(239, 52) + fields + end)
        val style = player.scene.root.children.single().text
        assertEquals(24.bits, style[26])
        assertEquals(63, style[2000])
        assertEquals(500.bits, style[2100])
    }

    @Test
    fun glyphRunUsesKerningAndSpacing() {
        val player = play(
            command(167, 80) + bytes(0, 1, 0, 1) + string4("A") + words4(60, 0, 0, (8 shl 16) or 12) +
                bytes(0, 1) + string4("AA") + bytes(255, 254),
        )
        val run = GlyphRun(assertIs<GlyphFont>(player.raw(80)), "AA", 1f)
        assertEquals(15f, run.width)
        assertEquals(12f, run.height)
    }

    @Test
    fun fontAndTextLengthUseSeparateState() {
        val player = play(
            command(189, 53, 0, 3) + bytes(1, 2, 3) + command(102, 54) + string4("Ål") +
                command(170, 55, 54, 6 shl 16),
        )
        assertContentEquals(bytes(1, 2, 3), assertIs<FontResource>(player.raw(53)).bytes)
        assertEquals(2f, player.number(Scalar.reference(55)))
    }

    @Test
    fun rawPixelsPreserveAlphaAndGrayscale() {
        val player = play(
            command(101, 51, 0x30001, 1, 4, 0x7fabcd01) + command(101, 52, 0x20001, 1, 1) + bytes(128),
        )
        assertEquals(0x7fabcd01, assertIs<ImageSource>(player.raw(51)).pixel(0))
        assertEquals(0xff808080.toInt(), assertIs<ImageSource>(player.raw(52)).pixel(0))
        assertFailsWith<DocumentException> { play(command(101, 60, 0x30001, 1, 1) + bytes(0)) }
    }

    @Test
    fun pathsAndOffscreenTargetsRetainDrawingOrder() {
        val player = play(
            command(101, 51, 64, 0x30040, 0) + command(190, 51, 0, 0) +
                command(175, 60, 52, 53) + bytes(1) + command(124, 60) + command(190, 0, 0, 0),
        )
        val commands = player.scene.root.drawing
        assertEquals(51, assertIs<DrawOp.Target>(commands.first()).id)
        assertEquals(60, assertIs<DrawOp.Path>(commands[1]).id)
        assertEquals(0, assertIs<DrawOp.Target>(commands.last()).id)
        assertEquals(1, assertIs<CombinedPath>(player.raw(60)).operation)
    }

    @Test
    fun splineHitsItsControlPointsAndLoops() {
        val points = listOf(0f, 2f, 0f)
        assertEquals(2f, spline(points, 0.5f, false))
        assertEquals(0f, spline(points, 1f, true))
        assertEquals(0f, spline(points, -1f, true))
    }

    @Test
    fun macroArgumentsAndBlockOperationsAreScoped() {
        val body = command(46, ref4(91), 2.bits, 4.bits) + command(248, 0)
        val define = command(246, 80, 1, 91, body.size) + body + end
        fun call(id: Int) = command(247, 80, 1, id) + command(249, 0) + command(124, 70) + end + end
        val commands = play(define + call(55) + call(56)).scene.root.drawing
        assertEquals(listOf(55, 56), commands.filterIsInstance<DrawOp.Shape>().map { it.values[0].variable })
        assertEquals(2, commands.filterIsInstance<DrawOp.Path>().size)
        assertFailsWith<DocumentException> { play(define + command(247, 80, 0) + end) }
    }

    @Test
    fun referenceCanBeReusedWithoutReadingTheBodyTwice() {
        val player = play(command(142, 55) + command(124, 71) + end + command(245, 55) + command(245, 55))
        assertEquals(2, player.scene.root.drawing.size)
        assertFailsWith<DocumentException> { play(command(245, 99)) }
    }

    @Test
    fun compressedHeadersReadStoredAndFixedBlocks() {
        val prefix = command(0, 0x048c0001, 1, 0, 1, 0x001f0004, 1) + bytes(119)
        for (source in listOf("eAEBCQD2/1AAAABQQigAAAXpAQs=", "eNoLYGBgCHDSYGAAAAXpAQs=")) {
            val input = prefix + Base64.decode(source)
            val player = Playback(CoreDocument.decode(input))
            assertEquals(42f, player.number(Scalar.reference(80)))
            input[input.lastIndex] = 0
            assertFailsWith<DocumentException> { CoreDocument.decode(input) }
        }
    }

    @Test
    fun dynamicDeflateHandlesBackReferencesAcrossOutputGrowth() {
        val data = Base64.decode(
            "eNrtylkBgCAURcEqN4FpKOAC7j5EcUuvPTzfM67zWnNfj6qSnYuCXRryHDfZ4ZP2j6fyudVYWzgul8vlcrlcLpfL5XK5XC6Xy+X+/r4+5iQH",
        )
        val expected = "The quick brown fox jumps over the lazy dog.".repeat(130)
        assertEquals(expected, ZlibReader(data, 0).inflate().decodeToString())
        assertFailsWith<DocumentException> { ZlibReader(data.copyOf(22), 0).inflate() }
    }

    @Test
    fun baselineRejectsExperimentalOperationsWithOffsets() {
        val events = mutableListOf<PlayerDiagnostic>()
        val input = header(0) + command(245, 83)
        assertFailsWith<DocumentException> { CoreDocument.decode(input, events::add) }
        assertEquals(DiagnosticKind.Decode, events.single().kind)
        assertEquals(header(0).size, events.single().offset)
    }

    @Test
    fun hostEffectsRespectConditionsAndLoops() {
        val player = play(
            bytes(178, 0) + words4(1.bits, 0) + command(177, 9) + end +
                command(215, 56, 0, 1.bits, 2.bits) + command(177, 3) + end +
                command(169, 61, 2) + bytes(7, 8) + command(141, 61),
        )
        val events = mutableListOf<Int>()
        player.host = object : RemotePlayerHost {
            override fun haptic(type: Int) {
                events += type
            }

            override fun sound(id: Int, data: ByteArray, left: Float, right: Float, rate: Float, parameters: List<Float>) {
                assertContentEquals(bytes(7, 8), data)
                events += id
            }
        }
        player.dispatch(player.scene.startup, Callbacks({ _, _ -> }) { _, _, _ -> })
        assertEquals(listOf(3, 3, 61), events)
    }

    @Test
    fun loopPopulatesDynamicListWithScopedVariables() {
        val player = play(
            command(197, 60, 3.bits) + command(215, 61, 0, 1.bits, 3.bits) +
                command(81, 62, 3, ref4(61), 5.bits, ref4(0x310001)) +
                command(198, 60, ref4(61), ref4(62)) + end,
        )
        val list = assertIs<FloatList>(player.value(60))
        assertEquals(listOf(5f, 6f, 7f), list.items.map { player.number(it) })
        assertEquals(null, player.raw(61))
    }

    @Test
    fun offscreenTargetsRequireBalancedCommandsAndRespectLimits() {
        val definition = command(101, 60, 1, 0x40001, 0)
        val start = command(190, 60, 2, 501)
        assertFailsWith<DocumentException> { play(definition + start) }
        assertFailsWith<DocumentException> { play(command(190, 0, 0, 0)) }
        val player = play(definition + start + command(190, 0, 0, 0))
        assertEquals(501, player.scene.bufferOwners[60])
        assertTrue(player.reserveImage(60, 256, 128))
        assertTrue(!player.reserveImage(60, 4096, 4096))
    }

    @Test
    fun integerActionKeepsTheFollowingCommandAligned() {
        val player = play(
            command(144, 51, 0, 1, 42) + command(59) + command(218, 0, 52, 0, 51) +
                command(212, 53, 12) + end,
        )
        val click = assertIs<Attribute.Click>(player.scene.root.modifiers.single())
        player.dispatch(click.actions, Callbacks({ _, _ -> }) { _, _, _ -> })
        assertEquals(42, player.int(52))
        assertEquals(12, player.int(53))
    }

    @Test
    fun timestampUsesUtcCalendarAndElapsedTime() {
        val player = play(
            command(148, 61, 0, 86_401_000) + command(172, 62, 61, 9 shl 16) + command(172, 63, 61, 0),
        )
        player.publish(NOW, 86_400_000L)
        assertEquals(2f, player.value(62))
        assertEquals(1f, player.value(63))
    }
}
