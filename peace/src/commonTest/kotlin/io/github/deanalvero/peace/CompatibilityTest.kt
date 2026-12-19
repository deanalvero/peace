package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Values
import io.github.deanalvero.peace.internal.Wire
import io.github.deanalvero.peace.internal.program
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class CompatibilityTest {
    private fun words(vararg fields: Int) = ByteArray(fields.size * 4) {
        (fields[it / 4] ushr (24 - (it % 4) * 8)).toByte()
    }

    private fun op(code: Int, vararg fields: Int) = byteArrayOf(code.toByte()) + words(*fields)
    private fun ref(id: Int) = Scalar.reference(id).bits
    private fun math(code: Int) = ref(0x310000 + code)
    private fun text(s: String) = s.encodeToByteArray().let { words(it.size) + it }
    private fun header(profile: Int = 0x201) = op(0, 0x048c0001, 2, 0, 1, 0x000e0004, profile)
    private fun document(bytes: ByteArray) = CoreDocument.decode(header() + bytes)
    private fun number(player: Playback, id: Int) = player.number(Scalar.reference(id))

    @Test
    fun preflightReportsProfileErrorsOffsetsAndResources() {
        val invalid = CoreDocument.preflight(header(0) + op(45, 50, 51, 0))
        assertFalse(invalid.canPlay)
        assertEquals(25, invalid.diagnostics.single().offset)
        val payload = header() + op(102, 51) + text("shader source") + op(45, 50, 51, 0) +
            op(40, 2, 9, 50) + op(101, 65, 0, 1 shl 16) + text("https://example.org/a.png") +
            op(101, 66, 0, 2 shl 16) + text("sample.png")
        val report = CoreDocument.preflight(payload)
        val needed = setOf(PlayerCapability.Shaders, PlayerCapability.ExternalImages, PlayerCapability.FileImages)
        assertEquals(needed, report.missing)
        assertEquals(6, assertNotNull(report.inspection).operationCount)
        assertTrue(CoreDocument.preflight(payload, needed).canPlay)
        val doc = CoreDocument.decode(payload)
        val saved = doc.toByteArray()
        saved.fill(0)
        assertContentEquals(payload, doc.toByteArray())
        assertFailsWith<DocumentException> { CoreDocument.read { _, _, _ -> 0 } }
    }

    @Test
    fun scopedBindingsAreIndependentAndAtomic() {
        val source = document(
            op(140, 52, 2) + op(137, 52, 4) + text("USER:count") +
                op(80, 53, 1f.toBits()) + op(137, 53, 1) + text("USER:ratio") +
                op(147, 0x200045, 1, 2f.toBits()) + op(137, 0x200045, 6) + text("USER:data"),
        )
        val state = RemotePlayerState(source)
        val count = state.intState("count")
        state.edit {
            count.value = 7
            floatState("ratio").value = 3.5f
        }
        assertEquals(7, count.value)
        assertTrue(state.booleanState("count").value)
        assertEquals(2, RemotePlayerState(source).intState("count").value)
        assertFailsWith<IllegalArgumentException> {
            state.edit {
                count.value = 8
                floatState("ratio").value = Float.NaN
            }
        }
        assertEquals(7, count.value)
        val data = state.floatArrayState("data")
        val input = floatArrayOf(1f, 2f)
        data.value = input
        input[0] = 7f
        assertContentEquals(floatArrayOf(1f, 2f), data.value)
        state.clearOverride("count")
        assertEquals(2, count.value)
        state.clearOverrides()
        assertEquals(1f, state.floatState("ratio").value)
        assertContentEquals(floatArrayOf(2f), data.value)
    }

    @Test
    fun clockOffsetAffectsCalendarWithoutChangingEpoch() {
        val source = document(op(80, 52, ref(4)) + op(80, 53, ref(12)) + op(80, 54, ref(32)))
        val state = RemotePlayerState(source, utcOffsetSeconds = { 3600 })
        val now = Instant.parse("2026-12-31T23:30:00Z")
        state.updateTime(now)
        assertEquals(0f, number(state.player, 52))
        assertEquals(1f, number(state.player, 53))
        assertEquals(now.epochSeconds.toInt(), state.player.int(32))
        state.resumeClock()
        assertFalse(state.player.manual)
    }

    @Test
    fun propertyChangesNotifyOnceAndEventsFilterMetadata() {
        val source = document(
            op(200, -2) + op(95, 0, 64, -1, 1, 7, 3) + op(96, 0, 70, -1, 7, 2) +
                op(98) + byteArrayOf(0, 0) + words(2, -1, 7) + op(209, 9) + op(214) +
                op(100, 0, 3, 12, 0x00010001, 1, 75) + op(209, 10) + op(214) + op(214),
        )
        val state = RemotePlayerState(source)
        val events = mutableListOf<Int>()
        state.player.properties.callbacks = Callbacks({ event, _ -> events += event }, { _, _, _ -> })
        assertEquals(3, state.player.int(70))
        state.setProperty(-2, 7, 4)
        state.setProperty(-2, 7, 4)
        assertEquals(4, state.player.int(70))
        assertEquals(0, state.sendEvent(-2, 3, 11))
        assertEquals(1, state.sendEvent(-2, 3, 12, floatArrayOf(42f)))
        assertEquals(42f, number(state.player, 75))
        assertEquals(listOf(9, 10), events)
        state.reset()
        assertEquals(3, state.player.int(70))
    }

    @Test
    fun vectorAndRandomExpressionsHaveDefinedResults() {
        val vec = op(116, 42, 0x02000004, 3f.toBits(), 4f.toBits(), math(100), math(107))
        val player = Playback(document(vec))
        assertEquals(0.6f, number(player, 42), 1e-5f)
        assertEquals(0.8f, number(player, 43), 1e-5f)
        val registers = op(116, 42, 0x02000005, 1f.toBits(), 2f.toBits(), math(100), math(56), math(60))
        assertEquals(2f, number(Playback(document(registers)), 43))
        val seeded = Wire(words(2f.toBits(), math(40), math(39))).program(3)
        val first = seeded.evaluate(Values(player))
        assertEquals(first, seeded.evaluate(Values(player)))
        assertTrue(first >= 0f && first < 1f)
        val ranged = Wire(words(2f.toBits(), 4f.toBits(), math(42))).program(3)
        assertTrue(ranged.evaluate(Values(player)) in 2f..4f)
        val dot = document(
            op(147, 0x200042, 2, 1f.toBits(), 2f.toBits()) +
                op(147, 0x200043, 2, 3f.toBits(), 4f.toBits()) +
                op(81, 60, 3, ref(0x200042), ref(0x200043), math(77)),
        )
        assertEquals(11f, number(Playback(dot), 60))
        assertFailsWith<DocumentException> { document(op(116, 42, 0x02000001, math(104))) }
    }

    @Test
    fun loopReadsItsPreviousScalarResult() {
        val source = document(
            op(80, 52, 3f.toBits()) + op(215, 55, 1f.toBits(), 1f.toBits(), 5f.toBits()) +
                op(81, 52, 3, ref(52), ref(55), math(1)) + op(214),
        )
        val player = Playback(source)
        assertEquals(13f, number(player, 52))
        assertEquals(13f, number(player, 52))
    }

    @Test
    fun componentOffscreenBufferUsesTheEmbeddedOwner() {
        val source = document(op(101, 53, 1, 0x40001, 4, -6))
        assertEquals(-6, source.scene.bufferOwners[53])
        assertFailsWith<DocumentException> { document(op(101, 53, 1, 0x40001, 1) + byteArrayOf(1)) }
    }

    @Test
    fun extendedPaintAndSpatialRecordsStayAligned() {
        val paint = op(40, 17, 22, ref(59), 0x10017, 0x77676874, 450f.toBits(), 24, 60, 0, 0,
            0x50019, 1, 0, 2, 1f.toBits(), 1f.toBits(), 0x190001a, 1)
        val triangle = op(104, 65, 1, 0, 0, 0, 0, 0, 0, 6, 0, 0, 0, 0, 1f.toBits(), 0, 0, 1f.toBits())
        val spatial = op(110, 64, 3, 0, 1, 2, 9, 0, 0, 0, 1f.toBits(), 0, 0, 0, 1f.toBits(), 0, 0, 0) +
            op(111, 0, 0, 0) + op(112, 0, 0) + op(114, 0, 0) + op(115, 0, 0) + op(118, 0) +
            op(117, 70, 0, 0, 0, 0, 0, 0) + op(120, 71, 0, 0, 0, 0) + op(113, 64, 0)
        val info = document(paint + triangle + op(105, 65, 0, 0) + op(106, 65, 0, 0, 0) + spatial).inspect()
        assertEquals(14, info.operationCount)
        assertTrue(PlayerCapability.Graphics3D in info.capabilities)
        assertFailsWith<DocumentException> { document(op(110, 42, Int.MAX_VALUE)) }
        assertFailsWith<DocumentException> { document(op(40, 2, 24, 51)) }
    }
}
