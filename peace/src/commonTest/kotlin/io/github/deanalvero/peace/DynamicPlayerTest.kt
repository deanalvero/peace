package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.Action
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.DragSession
import io.github.deanalvero.peace.internal.DrawOp
import io.github.deanalvero.peace.internal.FloatFormula
import io.github.deanalvero.peace.internal.ImageSource
import io.github.deanalvero.peace.internal.Op
import io.github.deanalvero.peace.internal.PathData
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.updateTime
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private val dynamic = Base64.decode(
    "AAAAAAEAAAAAAAAAAAAAAMgAAABQAAAAAAAAAABQAAAAMkEgAACJAAAAMgAAAAEAAAAKVVNFUjps" +
        "ZXZlbFEAAAAzAAAABf+AADJAAAAA/7EAA/+AAAX/sQABhwAAADT/gAAzAAQAAQAAAAdmAAAANQAA" +
        "AAMga22IAAAANgAAADQAAAA1nAAAADcAAAA2jAAAADgAAAADiQAAADgAAAAEAAAAClVTRVI6Y291" +
        "bnSQAAAAOQAAAAUAAAADAAAAOAAAAAcAAQADhgAAADoAAAAA/wAAAP////8/AAAAUQAAADsAAwAB" +
        "/4AAMj7MzM0AAAIEQEAAAJ0AAAA8QaAAAAAAAABCyAAAf8AAAAAAAAAAAAAB/4AADQADAAFAgAAA" +
        "AAAAAIJ//4AAMkEAAAB7AAAAPQAAAA//gAAKAAAAAAAAAAD/gAALAAAAAAAAAABAoAAAQSAAAP+A" +
        "AAtAoAAAQSAAAEEgAAAAAAAA/4AAD/+AABAoAAAADAAAAAsAAgAC/wAAAAAAADoAAAACAAAAAD+A" +
        "AAAAAAAAAAAAAP+AADNCIAAAAAAAAHwAAAA9g2UAAAA+AAAAAgAAAAEAAABEiVBORw0KGgoAAAAN" +
        "SUhEUgAAAAIAAAABCAYAAAD0In+KAAAAC0lEQVR4XmNggAIAAAkAAYcYZjUAAAAASUVORK5CYIIs" +
        "AAAAPgAAAAAAAAAAQkgAAEHIAAAAAAAA",
)

private fun words(vararg data: Int) = ByteArray(4 * data.size) { index ->
    (data[index / 4] ushr (24 - 8 * (index % 4))).toByte()
}

private fun op(code: Int) = Scalar.reference(0x310000 + code).bits
private fun document(vararg ops: ByteArray) = CoreDocument.decode(
    ops.fold(dynamic.copyOf(29)) { bytes, next -> bytes + next },
)

private fun expression(id: Int, vararg tokens: Int) =
    byteArrayOf(81) + words(id, tokens.size, *tokens)

class DynamicPlayerTest {
    @Test
    fun expressionGraphReadsLiveSizeAndOverridesWithoutChangingSharedDefaults() {
        val doc = CoreDocument.decode(dynamic)
        val player = Playback(doc)
        player.updateSize(200, 80)
        assertEquals(220f, player.value(51))
        assertEquals("220.0 km", player.text(54))
        assertEquals(8f, player.value(55))
        player.setUserLocalFloat("level", 3.5f)
        assertEquals("207.0 km", player.text(54))
        player.setUserLocalFloat("level", null)
        assertEquals(220f, player.value(51))
        assertEquals("20.0 km", Playback(doc).text(54))
    }

    @Test
    fun integerMaskColorAndExpressionActions() {
        val player = Playback(CoreDocument.decode(dynamic))
        assertEquals(21, player.int(57))
        player.setUserLocalInt("count", 6)
        assertEquals(42, player.int(57))
        val color = player.int(58)
        assertEquals(255, color ushr 24)
        assertTrue((color and 255) in 185..187)
        player.dispatch(
            listOf(Action.Evaluate(56, 57, true), Action.Evaluate(50, 51, false)),
            Callbacks({ _, _ -> }, { _, _, _ -> }),
        )
        assertEquals(42, player.int(56))
        assertEquals(40f, player.value(51))
    }

    @Test
    fun animationAndRelativeDragUseDifferentStartingValues() {
        val player = Playback(CoreDocument.decode(dynamic))
        assertEquals(3f, assertIs<FloatFormula>(player.raw(59)).motion?.initial)
        val drag = assertIs<Attribute.Drag>(player.scene.root.modifiers.single())
        player.publish(13, 15f)
        val session = DragSession(player, drag)
        player.publish(13, 35f)
        session.move(0)
        assertEquals(40f, player.value(60))
        assertEquals(50f, session.destination())
        player.publish(13, 200f)
        session.move(16)
        assertEquals(100f, player.value(60))
        player.clear()
        assertEquals(20f, player.value(60))
    }

    @Test
    fun imageGradientAndTransformPreserveWireData() {
        val scene = CoreDocument.decode(dynamic).scene
        val drawing = scene.root.drawing
        val transforms = drawing.filterIsInstance<DrawOp.Transform>()
        assertEquals(listOf(Op.Save, Op.Translate, Op.Restore), transforms.map { it.kind })
        val gradient = assertNotNull(drawing.filterIsInstance<DrawOp.Paint>().single().changes.single().gradient)
        assertEquals(2, gradient.mask)
        assertEquals(51, gradient.geometry[2].variable)
        assertEquals(listOf(10, 11, 11, 15), assertIs<PathData>(scene.defaults[61]).segments.map { it.kind })
        val source = assertIs<ImageSource>(scene.defaults[62])
        assertEquals(2, source.width)
        assertEquals(1, source.height)
        assertEquals(0x89.toByte(), assertNotNull(source.bytes).first())
        assertEquals(62, assertIs<DrawOp.Bitmap>(drawing.last()).id)
    }

    @Test
    fun calendarClockUsesTheRemoteComposeUnits() {
        val player = Playback(document(expression(50, Scalar.reference(2).bits)))
        player.updateTime(Instant.parse("2024-02-29T15:37:20Z"))
        assertEquals(2240f, player.value(50))
        val date = Playback(document(expression(51, Scalar.reference(34).bits)))
        date.updateTime(Instant.parse("2024-03-01T00:00:00Z"))
        assertEquals(61f, date.value(51))
        assertEquals(2024f, date.value(35))
    }

    @Test
    fun boundedCyclesAndDivisionByZero() {
        val player = Playback(document(
            expression(50, Scalar.reference(51).bits),
            expression(51, Scalar.reference(50).bits),
            expression(52, 1f.toBits(), 0, op(4)),
            byteArrayOf(144.toByte()) + words(53, 4, 3, 8, 0, 0x10004),
        ))
        assertEquals(0f, player.value(50))
        assertEquals(0f, player.value(52))
        assertEquals(0, player.int(53))
    }

    @Test
    fun listLookupAndStackManipulation() {
        val list = 0x20002a
        val player = Playback(document(
            byteArrayOf(147.toByte()) + words(list, 3, 1f.toBits(), 3f.toBits(), 5f.toBits()),
            expression(52, Scalar.reference(list).bits, op(36), op(46), op(3)),
            expression(53, Scalar.reference(list).bits, 1f.toBits(), op(32)),
        ))
        assertEquals(9f, player.value(52))
        assertEquals(3f, player.value(53))
    }

    @Test
    fun canvasSizesAreLocalToEachDrawing() {
        val player = Playback(document(expression(50, Scalar.reference(7).bits, Scalar.reference(8).bits, op(1))))
        val first = player.forCanvas(200f, 60f)
        val second = player.forCanvas(20f, 50f)
        assertEquals(260f, first.value(50))
        assertEquals(70f, second.value(50))
        assertEquals(260f, first.value(50))
    }

    @Test
    fun textSlicesUseStartAndLength() {
        val header = byteArrayOf(0) + words(0x048c0001, 1, 0, 1, 0x000e0004, 0x200)
        val player = Playback(CoreDocument.decode(
            header + byteArrayOf(102) + words(40, 6) + "abcdef".encodeToByteArray() +
            byteArrayOf(182.toByte()) + words(41, 40, 2f.toBits(), 3f.toBits()) +
            byteArrayOf(199.toByte()) + words(42, 41, 1f.toBits(), (-1f).toBits(), 2),
        ))
        assertEquals("cde", player.text(41))
        assertEquals("DE", player.text(42))
    }

    @Test
    fun touchHandlersAreBoundToTheMatchingEvent() {
        val player = Playback(document(
            byteArrayOf(219.toByte(), 212.toByte()) + words(55, 2) + byteArrayOf(214.toByte()),
            byteArrayOf(220.toByte(), 212.toByte()) + words(55, 4) + byteArrayOf(214.toByte()),
            byteArrayOf(225.toByte(), 212.toByte()) + words(55, 6) + byteArrayOf(214.toByte()),
        ))
        val handlers = player.scene.root.modifiers.filterIsInstance<Attribute.Touch>()
        assertEquals(listOf(Op.TouchDown, Op.TouchUp, Op.TouchCancel), handlers.map { it.event })
        for ((index, handler) in handlers.withIndex()) {
            player.dispatch(handler.actions, Callbacks({ _, _ -> }, { _, _, _ -> }))
            assertEquals(2 * (index + 1), player.int(55))
        }
    }

    @Test
    fun rejectsStackUnderflowUnsupportedOperatorsAndBadMotion() {
        assertFailsWith<DocumentException> { document(expression(51, op(1))) }
        assertFailsWith<DocumentException> { document(expression(51, 0, op(99))) }
        assertFailsWith<DocumentException> { document(expression(51, 0, 0)) }
        assertFailsWith<DocumentException> { document(byteArrayOf(81) + words(60, 0x20001, 0, 1f.toBits(), 0x204)) }
        assertFailsWith<DocumentException> { document(byteArrayOf(144.toByte()) + words(52, 1, 1, 0x10003)) }
    }

    @Test
    fun embeddedPngUsesTheSharedDecoderAndRetainsAlphaMode() {
        val png = assertNotNull(assertIs<ImageSource>(CoreDocument.decode(dynamic).scene.defaults[62]).bytes)
        fun bytes(type: Int) = dynamic.copyOf(29) + byteArrayOf(101) + words(50, type shl 16 or 2, 1, png.size) + png
        val report = CoreDocument.preflight(bytes(0))
        assertTrue(report.canPlay)
        assertTrue(PlayerCapability.EmbeddedImages in assertNotNull(report.inspection).capabilities)
        assertTrue(assertIs<ImageSource>(CoreDocument.decode(bytes(4)).scene.defaults[50]).alphaOnly)
        assertFailsWith<DocumentException> { CoreDocument.decode(bytes(1)) }
    }

    @Test
    fun rejectsCorruptPathsPaintAndPngDimensions() {
        assertFailsWith<DocumentException> { document(byteArrayOf(123) + words(50, 1, Scalar.reference(14).bits)) }
        assertFailsWith<DocumentException> { document(byteArrayOf(40) + words(4, 11, 2, 0, 1)) }
        assertFailsWith<DocumentException> { document(byteArrayOf(101) + words(50, 4097, 1, 0)) }
        val png = assertNotNull(assertIs<ImageSource>(CoreDocument.decode(dynamic).scene.defaults[62]).bytes)
        assertFailsWith<DocumentException> { document(byteArrayOf(101) + words(50, 1, 1, png.size) + png) }
    }
}
