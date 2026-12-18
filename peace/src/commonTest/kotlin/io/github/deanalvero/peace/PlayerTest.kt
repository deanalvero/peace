package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.Action
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.DrawOp
import io.github.deanalvero.peace.internal.Layout
import io.github.deanalvero.peace.internal.Op
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Wire
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val rectangle = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAIABQAEAAAAoAAGAAQAAABQKAAAAAIAAAAE/yVj6ypBAAAAQQAA" +
        "AEMYAABCkAAA",
)

private val interactive = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAIABQAEAAAAoAAGAAQAAABQZgAQACoAAAADVGFwiQAQACoAAAAA" +
        "AAAAClVTRVI6bGFiZWxmABAAKwAAAAdjb25maXJtyP////7QAAAACv////8AEAAq/yVj60Hg" +
        "AAAAAAAAQ8gAAP////8AAAAAAAAAAAAAAAE70QAAAAfSABAAK///////////1tbW",
)

private val typography = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAQABQAEAAAAyAAGAAQAAABQAA4ABAAAAgAAGwAEAAAAAmYAAABk" +
        "AAAABUNhZsOpZgAAAGUAAAAIR3JlZXRpbmfI/////swAAAAD/////wAAAAIAAAACQIAAABAA" +
        "AAABP4AAAMn////9ywAAAAT/////AAAAAQAAAAJAoAAAyf////zKAAAABf////8AAAACAAAA" +
        "AhAAAAADP4AAADcAAAAAAAAAAAAAAAAAAAAAPaioqT6urq8+RMTFP4AAAAAAAAA6QQAAAEEg" +
        "AABBAAAAQSAAAPoAAABlBQAAAGQAAAAAAgEAyf////vvAAAAZAAMAQAAAAYD/wAAqgVBoAAA" +
        "BgAAAAEHRC8AAAgAAAACCQAAAAMKAAAAAwsAAAABDD4ZmZoOP5mZmhIB1tbW1tbW1tY=",
)

class PlayerTest {
    @Test
    fun rectangleUsesLtrbAndStatefulPaint() {
        val remote = RemoteDocument(rectangle)
        assertEquals(160, remote.width)
        assertEquals(80, remote.height)
        assertEquals(7, remote.document.apiLevel)
        val commands = remote.document.scene.root.drawing
        val paint = assertIs<DrawOp.Paint>(commands.first())
        assertEquals(0xff2563eb.toInt(), paint.changes.single().value)
        val shape = assertIs<DrawOp.Shape>(commands.last())
        assertEquals(Op.Rect, shape.kind)
        assertEquals(listOf(8f, 8f, 152f, 72f), shape.values.map { Float.fromBits(it.bits) })
    }

    @Test
    fun callbacksAreOrderedAndOverridesBelongToOnePlayer() {
        val document = CoreDocument.decode(interactive)
        val first = Playback(document)
        val second = Playback(document)
        val root = first.scene.root.children.single()
        assertEquals(Layout.Root, root.layout)
        val label = root.content.children.single()
        val click = assertIs<Attribute.Click>(label.content.modifiers.single())
        val events = mutableListOf<String>()
        val callbacks = Callbacks(
            id = { id, payload ->
                assertNull(payload)
                events += "id $id"
            },
            named = { name, payload, updater ->
                assertNull(payload)
                events += name
                updater.setUserLocalString("label", "Done")
            },
        )
        first.dispatch(click.actions, callbacks)
        assertEquals(listOf("id 7", "confirm"), events)
        assertEquals("Done", first.text(label.dataId))
        assertEquals("Tap", second.text(label.dataId))
        first.setUserLocalString("label", null)
        assertEquals("Tap", first.text(label.dataId))
    }

    @Test
    fun readsNamedPayloadAtDispatchAndRestoresDefaults() {
        val player = Playback(CoreDocument.decode(interactive))
        val id = player.scene.names.getValue("USER:label").single().id
        val received = mutableListOf<Any?>()
        val callbacks = Callbacks({ _, metadata -> received += metadata }, { _, v, _ -> received += v })
        player.dispatch(
            listOf(
                Action.SetInt(44, 3), Action.Named(id, 1, 44),
                Action.SetFloat(45, Scalar(0.5f.toBits())), Action.Named(id, 0, 45),
                Action.Host(8, id), Action.SetText(id, id + 1), Action.Named(id, 2, id),
            ),
            callbacks,
        )
        assertEquals(listOf<Any?>(3, 0.5f, "Tap", "confirm"), received)
        player.clear()
        assertEquals("Tap", player.text(id))
        assertNull(player.value(44))
    }

    @Test
    fun typedTextKeepsLayoutModifierOrderAndSemantics() {
        val player = Playback(CoreDocument.decode(typography))
        val column = player.scene.root.children.single().content.children.single()
        assertEquals(Layout.Column, column.layout)
        val row = column.content.children.single()
        assertEquals(Layout.Row, row.layout)
        val box = row.content.children.single()
        assertEquals(Layout.Box, box.layout)
        val modifiers = box.content.modifiers
        assertEquals(3, assertIs<Attribute.Size>(modifiers[0]).type)
        assertIs<Attribute.Surface>(modifiers[1])
        assertIs<Attribute.Padding>(modifiers[2])
        val semantics = assertIs<Attribute.Semantics>(modifiers[3])
        assertEquals("Greeting", player.text(semantics.description))
        assertEquals(5, semantics.role)
        assertEquals(2, semantics.mode)
        val text = box.content.children.single()
        assertEquals("Café", player.text(text.dataId))
        assertEquals(700f, Float.fromBits(text.text.getValue(7)))
        assertEquals(1, text.text[18])
        assertEquals(0.15f.toBits(), text.text.getValue(12))
    }

    @Test
    fun preservesNanPayloadBeforeConvertingFloats() {
        val token = Wire(byteArrayOf(-1, -112, 0, 42)).scalar()
        assertEquals(0x10002a, token.variable)
        assertNull(Scalar(0x7fc00000).variable)
        val player = Playback(CoreDocument.decode(interactive))
        player.dispatch(
            listOf(Action.SetFloat(0x10002a, Scalar(42f.toBits()))),
            Callbacks({ _, _ -> }, { _, _, _ -> }),
        )
        assertEquals(42f, player.number(token))
    }

    @Test
    fun sizesUseSystemValuesAndOverridesRespectTypes() {
        val player = Playback(CoreDocument.decode(interactive))
        player.updateSize(400, 300)
        player.updateDensity(2f, 1.25f)
        fun system(id: Int) = player.number(Scalar(0xff800000.toInt() or id))
        assertEquals(400f, system(5))
        assertEquals(300f, system(6))
        assertEquals(2f, system(27))
        assertEquals(35f, system(33))
        player.setUserLocalInt("label", 1)
        assertEquals("Tap", player.text(0x10002a))
        assertFailsWith<IllegalArgumentException> { player.setUserLocalFloat("bad", Float.NaN) }
    }

    @Test
    fun restoresTheOriginalLabelInsteadOfMutatingDocumentData() {
        val doc = CoreDocument.decode(interactive)
        val controller = RemoteComposePlayer(Playback(doc))
        controller.stateUpdater.setUserLocalString("label", "Changed")
        assertEquals("Changed", controller.playback.text(0x10002a))
        controller.reset()
        assertEquals("Tap", controller.playback.text(0x10002a))
        controller.playback = Playback(CoreDocument.decode(typography))
        assertEquals("Café", controller.playback.text(100))
        assertNull(controller.playback.text(0x10002a))
    }

    @Test
    fun supportsFlatAndPropertyHeaders() {
        val flat = ByteArray(29)
        flat[4] = 1
        flat[16] = 100
        flat[20] = 80
        assertEquals(6, CoreDocument.decode(flat).apiLevel)
        val newHeader = rectangle.copyOf().also { it[8] = 2 }
        assertEquals(8, CoreDocument.decode(newHeader).apiLevel)
    }

    @Test
    fun rejectsIncompleteContainersAndUnknownOperationsWithOffsets() {
        val truncated = interactive.copyOf(interactive.size - 1)
        assertEquals(truncated.size, reject(truncated).offset)
        assertEquals(rectangle.size, reject(rectangle + 255.toByte()).offset)
        reject(rectangle + 214.toByte())
        reject(rectangle.copyOf(42))
        reject(typography.copyOf().also { it[39] = 0 })
    }

    @Test
    fun limitsInvalidLengthsCompressionAndRecursion() {
        val header = rectangle.copyOf(33)
        reject(header.copyOf().also { it[18] = 31 })
        reject(header.copyOf().also { it[13] = 127 })
        reject(header + byteArrayOf(102, 0, 0, 0, 1, -1, -1, -1, -1))
        reject(header + byteArrayOf(102, 0, 0, 0, 1, 0, 0, 0, 1, -1))
        reject(header + ByteArray(60) { 59 })
        reject(header + ByteArray(20_001) { 108 })
        reject(ByteArray(4 * 1024 * 1024 + 1))
    }

    @Test
    fun corruptDocumentsFailWithControlledErrors() {
        for (bytes in listOf(rectangle, interactive, typography)) {
            for (end in bytes.indices) {
                try {
                    CoreDocument.decode(bytes.copyOf(end))
                } catch (error: DocumentException) {
                    assertTrue(error.offset in 0..end)
                }
            }
        }
    }

    private fun reject(bytes: ByteArray) = assertFailsWith<DocumentException> {
        CoreDocument.decode(bytes)
    }
}
