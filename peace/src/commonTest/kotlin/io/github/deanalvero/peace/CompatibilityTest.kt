package io.github.deanalvero.peace

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.DrawOp
import io.github.deanalvero.peace.internal.EmbeddedDocument
import io.github.deanalvero.peace.internal.ExternalDocument
import io.github.deanalvero.peace.internal.FrameSchedule
import io.github.deanalvero.peace.internal.ImageSource
import io.github.deanalvero.peace.internal.Layout
import io.github.deanalvero.peace.internal.Measurement
import io.github.deanalvero.peace.internal.Node
import io.github.deanalvero.peace.internal.PathFormula
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.PointerSlots
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Values
import io.github.deanalvero.peace.internal.Wire
import io.github.deanalvero.peace.internal.animateLayerValue
import io.github.deanalvero.peace.internal.event
import io.github.deanalvero.peace.internal.inheritsTrust
import io.github.deanalvero.peace.internal.program
import io.github.deanalvero.peace.internal.remoteKeyCode
import io.github.deanalvero.peace.internal.resolve
import io.github.deanalvero.peace.internal.textLineLimit
import io.github.deanalvero.peace.internal.transitionSpec
import io.github.deanalvero.peace.internal.validFontTag
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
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
    fun polarEquationsUseTheSampleAngleAndTwoCentreCoordinates() {
        val prefix = op(80, 61, 20f.toBits()) +
            op(193, 60, 13, 0, 6.2831855f.toBits(), 4f.toBits(), 1, 10f.toBits())
        val doc = document(prefix + words(2, ref(61), 30f.toBits()))
        val points = (doc.scene.defaults[60] as PathFormula).points(Values(Playback(doc)))
        val expected = listOf(30f to 30f, 20f to 40f, 10f to 30f, 20f to 20f)
        assertEquals(expected.size, points.size)
        expected.zip(points).forEach { (point, actual) ->
            assertEquals(point.first, actual.first, 0.001f)
            assertEquals(point.second, actual.second, 0.001f)
        }
        assertFailsWith<DocumentException> { document(prefix + words(1, 0)) }
    }

    @Test
    fun drawingMarkerDoesNotConsumeSiblingModifiersOrComponentContent() {
        val source = document(
            op(202, 70, -1, 2, 2) + op(174) + op(108) + op(173) + op(150, 0, -1, 61) +
                op(139) + op(214) + op(201, 71) + op(205, 72, -1) + op(201, 73) +
                op(207, 74) + op(150, 1, 74, 62) + op(42, 0, 0, ref(61), ref(62)) +
                op(214) + op(214) + op(214) + op(214) + op(214),
        ).scene
        val owner = source.root.children.single()
        assertSame(Attribute.ContentDrawing, owner.content.modifiers.first())
        assertTrue(owner.content.modifiers.last() is Attribute.Clip)
        assertEquals(1, assertNotNull(owner.content.canvas).drawing.size)
        val canvas = owner.content.children.single()
        assertEquals(listOf(73, 74), canvas.content.contentIds)
        assertTrue(canvas.content.drawing.isEmpty())
        assertEquals(1, assertNotNull(canvas.content.legacyCanvas).drawing.size)
        assertEquals(listOf(Measurement(0, 70, 61), Measurement(1, 72, 62)), source.measurements)
        assertFailsWith<DocumentException> { document(op(173) + op(214) + op(173) + op(214)) }
    }

    @Test
    fun canvasDataCanBeDeferredUntilPaint() {
        val stream = op(173) + op(140, 60, 32) + op(214)
        assertEquals(32, document(stream).scene.defaults[60])
        val flags = op(0, 0x048c0001, 1, 0, 1, 0x001e0004, 0)
        val doc = CoreDocument.decode(flags + stream)
        val player = Playback(doc)
        assertEquals(0, player.int(60))
        player.activateCanvas(assertNotNull(doc.scene.root.canvas))
        assertEquals(32, player.int(60))
        player.clear()
        assertEquals(0, player.int(60))
        val image = op(101, 65, 0, 1 shl 16) + text("https://example.org/a.png")
        val report = CoreDocument.preflight(flags + op(173) + image + op(214))
        assertEquals(setOf(PlayerCapability.ExternalImages), report.missing)
    }

    @Test
    fun canvasPropertyLookupsUseTheirLayoutOwner() {
        val doc = document(
            op(202, 70, -1, 2, 2) + op(95, 0, 64, -1, 1, 7, 3) +
                op(173) + op(96, 0, 61, -1, 7, 0) + op(214) + op(214),
        )
        val player = Playback(doc)
        assertEquals(3, player.int(61))
        player.properties.update(70, 7, 5)
        assertEquals(5, player.int(61))
    }

    @Test
    fun diagnosticsIdentifyProfileAndMutableTargetsWithoutRejectingCollections() {
        val report = CoreDocument.preflight(header(0x301) + op(100))
        val detail = report.diagnostics.single().message
        assertTrue("0x301" in detail && "100" in detail && "API 8" in detail)
        val notes = document(
            op(137, 10000, 0) + text("USER:name") + op(137, 0x200040, 6) + text("USER:weights") +
                op(59) + op(213, 10000, 60) + op(212, 9999, 1) + op(214),
        ).scene.notices
        assertEquals(10000, notes.single().id)
        assertEquals(26, notes.single().offset)
    }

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

    @Test
    fun rawBitmapTypeAllowsEmptyAndComponentBuffers() {
        val doc = document(
            op(101, 52, 0x30040, 0x30040, 0) + op(101, 53, 0x30001, 0x40001, 4, -6) +
                op(140, 54, 81),
        )
        val image = doc.scene.defaults[52] as ImageSource
        assertEquals(-1, image.rawType)
        assertFalse(image.componentSized)
        assertEquals(-6, doc.scene.bufferOwners[53])
        assertEquals(81, Playback(doc).int(54))
        assertFailsWith<DocumentException> { document(op(101, 52, 0x30040, 64, 0)) }
    }

    @Test
    fun indirectPaintIdsFollowRuntimeChanges() {
        val one = 1f.toBits()
        val doc = document(
            op(140, 60, 82) + op(149, 60, 0, 0, one, one, 0, 0, one, one, 0x105, one, 0) +
                op(124, 0x4000003c) + op(44, 75, 0, 0, one, one, 0),
        )
        val player = Playback(doc)
        val draws = doc.scene.root.drawing
        val image = draws[0] as DrawOp.Bitmap
        assertEquals(5, image.scale)
        assertEquals(82, player.paintTarget(image.id))
        player.write(60, 93)
        assertEquals(93, player.paintTarget(image.id))
        assertEquals(93, player.paintTarget((draws[1] as DrawOp.Path).id))
        assertEquals(75, player.paintTarget((draws[2] as DrawOp.Bitmap).id))
    }

    @Test
    fun namedActionReceivesAnIndependentLiveArray() {
        val doc = document(
            op(80, 55, 2f.toBits()) + op(147, 0x200045, 2, ref(55), 1f.toBits()) +
                op(102, 60) + text("send") + op(59) + op(210, 60, 3, 0x200045) + op(214),
        )
        val player = Playback(doc)
        val click = doc.scene.root.modifiers.single() as Attribute.Click
        val arrays = mutableListOf<FloatArray>()
        val callbacks = Callbacks({ _, _ -> }) { name, value, _ ->
            assertEquals("send", name)
            arrays += value as FloatArray
        }
        player.dispatch(click.actions, callbacks)
        assertContentEquals(floatArrayOf(2f, 1f), arrays.first())
        arrays.first()[1] = 12f
        player.write(55, 5f)
        player.dispatch(click.actions, callbacks)
        assertContentEquals(floatArrayOf(5f, 1f), arrays.last())
    }

    @Test
    fun skipAndPlatformVersionUsePlayerCapabilities() {
        val bytes = header(0x100) + op(241, 5, 0x200, 1) + byteArrayOf(-1) + op(140, 52, 17)
        assertEquals(17, Playback(CoreDocument.decode(bytes)).int(52))
        val older = CoreDocument.decode(op(0, 0x048c0001, 1, 0, 0) + op(80, 52, ref(28)))
        assertEquals(7, older.apiLevel)
        assertEquals(8f, number(Playback(older), 52))
    }

    @Test
    fun explicitOffsetUpdatesWithTheManualClock() {
        val doc = document(op(80, 52, ref(10)) + op(80, 53, ref(32)))
        val state = RemotePlayerState(doc, utcOffsetSeconds = { if (it.epochSeconds < 3600) -18000 else -14400 })
        state.updateTime(Instant.fromEpochSeconds(1))
        assertEquals(-18000f, number(state.player, 52))
        state.updateTime(Instant.fromEpochSeconds(3600))
        assertEquals(-14400f, number(state.player, 52))
        assertEquals(3600, state.player.int(32))
    }

    @Test
    fun qualifiedAndUnqualifiedVariablesCanBeCleared() {
        val doc = document(
            op(140, 51, 1) + op(137, 51, 4) + text("count") +
                op(140, 52, 2) + op(137, 52, 4) + text("USER:other"),
        )
        val state = RemotePlayerState(doc)
        state.intState("count").value = 10
        state.intState("USER:other").value = 20
        assertEquals(10, state.intState("count", null).value)
        assertEquals(20, state.intState("other").value)
        state.clearOverride("count")
        state.clearOverride("USER:other")
        assertEquals(1, state.intState("count").value)
        assertEquals(2, state.intState("other").value)
    }

    @Test
    fun graphicsPropertiesRetainTypeAndIdentity() {
        val doc = document(op(224, 4, 1024, 1f.toBits(), 13, 1, 14, 58, 1045, ref(63)))
        val layer = doc.scene.root.modifiers.single() as Attribute.Graphics
        assertEquals(Scalar.One, layer.properties[0])
        assertEquals(63, layer.properties[21]?.variable)
        assertEquals(mapOf(13 to 1, 14 to 58), layer.integers)
        assertFailsWith<DocumentException> { document(op(224, 1, 2048, 0)) }
        assertFailsWith<DocumentException> { document(op(224, 1, 1024 + 22, 0)) }
    }

    @Test
    fun circleTextIsExplicitAndConsumesBothFlagBytes() {
        val bytes = header() + op(57, 50, 0, 0, 30f.toBits(), 90f.toBits(), 0) +
            byteArrayOf(2, 1) + op(140, 55, 17)
        assertFalse(CoreDocument.preflight(bytes).canPlay)
        assertTrue(CoreDocument.preflight(bytes, allowTextOnCircle = true).canPlay)
        val doc = CoreDocument.decode(bytes, allowTextOnCircle = true)
        val circle = assertNotNull((doc.scene.root.drawing.single() as DrawOp.Along).circle)
        assertEquals(2, circle.alignment)
        assertTrue(circle.inside)
        assertEquals(-90f, circle.sweep(15f * kotlin.math.PI.toFloat(), 30f), 0.001f)
        assertEquals(17, Playback(doc).int(55))
        assertFailsWith<DocumentException> { CoreDocument.decode(bytes.copyOf(bytes.size - 10), true) }
    }

    @Test
    fun componentValuesSeparateParentRootAndContent() {
        val fields = (0..7).map {
            Measurement(it, -2, 50 + it).resolve(IntSize(100, 40), IntSize(24, 50), Offset(7f, 9f), Offset(20f, 35f))
        }
        assertEquals(listOf(100f, 40f, 7f, 9f, 20f, 35f, 76f, 0f), fields)
    }

    @Test
    fun nestedTrustCannotBeRestoredByAnEmbeddedGrandchild() {
        val local = EmbeddedDocument(header())
        val remote = ExternalDocument("https://example.org/doc")
        assertTrue(local.inheritsTrust(true))
        assertFalse(remote.inheritsTrust(true))
        assertFalse(local.inheritsTrust(remote.inheritsTrust(true)))
    }

    @Test
    fun pointerSlotsAreBoundedAndReusable() {
        val slots = PointerSlots()
        repeat(32) { assertEquals(it, slots.acquire()) }
        assertEquals(null, slots.acquire())
        slots.release(31)
        slots.release(2)
        assertEquals(2, slots.acquire())
        assertEquals(31, slots.acquire())
    }

    @Test
    fun mainPassBubblesAndPropagatesConsumption() {
        fun handler(type: Int, filter: Int, flags: Int, action: Int) =
            op(100, 0, type, filter, 0x30000 or flags) + op(209, action) + op(214)
        val doc = document(
            handler(1, 130, 0, 10) + handler(1, 2, 1, 11) +
                handler(2, 512, 0, 20) + handler(2, 512, 1, 21),
        )
        val player = Playback(doc)
        val events = mutableListOf<Int>()
        val callbacks = Callbacks({ event, _ -> events += event }) { _, _, _ -> }
        assertEquals(1, player.event(doc.scene.root, 1, 2, floatArrayOf(), callbacks))
        assertEquals(1, player.event(doc.scene.root, 2, 512, floatArrayOf(), callbacks))
        assertEquals(listOf(11, 10, 21), events)
    }

    @Test
    fun imageDemandIsPerPlayerAndRespectsOverrides() {
        val doc = document(op(101, 61, 0, 1 shl 16) + text("image") + op(101, 62, 0, 2 shl 16) + text("asset"))
        val player = Playback(doc)
        assertTrue(player.imageRequests.values.none { it.value })
        player.write(61, 1)
        assertEquals(1, player.raw(61))
        assertFalse(player.imageRequests.getValue(61).value)
        player.write(61, null)
        assertTrue(player.raw(61) is ImageSource)
        assertTrue(player.imageRequests.getValue(61).value)
        assertFalse(player.imageRequests.getValue(62).value)
        assertFalse(Playback(doc).imageRequests.getValue(61).value)
    }

    @Test
    fun declaredScrollDirectionsAddToTheDetectedContainers() {
        fun declared(mask: Int) = op(0, 0x048c0001, 2, 0, 1, 0x00200004, mask)
        val both = CoreDocument.decode(declared(3))
        assertTrue(both.hasVerticalScroll && both.hasHorizontalScroll)
        val horizontal = CoreDocument.decode(declared(5))
        assertTrue(horizontal.hasHorizontalScroll)
        assertFalse(horizontal.hasVerticalScroll)
        val combined = CoreDocument.decode(declared(1) + op(200, -2) + op(226, 0, 0, 0, 0) + op(214) + op(214))
        assertTrue(combined.hasVerticalScroll && combined.hasHorizontalScroll)
        assertEquals(null, combined.scene.behavior)
    }

    @Test
    fun transitionsRespectDisabledAndInheritedSpecsAndChildDurations() {
        val group = document(byteArrayOf()).scene.root
        val shorter = Attribute.Animation(100, 1, 0, 1, 200, 1, 5)
        val longer = shorter.copy(motionMillis = 500, id = 6)
        fun child(spec: Attribute.Animation) = Node(Layout.Box, spec.id, group.copy(modifiers = listOf(spec)))
        val state = Node(Layout.State, -2, group.copy(children = listOf(child(shorter), child(longer))))
        assertEquals(longer, state.transitionSpec(null))
        assertEquals(shorter, state.transitionSpec(shorter))
        assertEquals(null, state.transitionSpec(shorter.copy(id = 0)))
        assertEquals(300, Node(Layout.FitBox, -3, group).transitionSpec(null)?.motionMillis)
    }

    @Test
    fun layerTweenSkipsTimeAndMeasurementDependencies() {
        val doc = document(
            op(80, 50, 10f.toBits()) + op(81, 51, 3, ref(50), 1f.toBits(), math(1)) +
                op(81, 52, 3, ref(51), ref(30), math(1)) + op(80, 53, ref(52)) +
                op(150, 1, -2, 54) + op(81, 55, 1, ref(54)) + op(81, 56, 1, math(39)),
        )
        assertTrue(doc.scene.animateLayerValue(51))
        assertFalse(doc.scene.animateLayerValue(53))
        assertFalse(doc.scene.animateLayerValue(55))
        assertFalse(doc.scene.animateLayerValue(56))
    }

    @Test
    fun fractionalFrameIntervalsPreserveTheRequestedRate() {
        val scheduler = FrameSchedule(24)
        assertEquals(24, (0L until 60L).count { scheduler.accept(it * 1_000_000_000L / 60) })
        assertTrue(scheduler.accept(10_000_000_000L))
        assertFalse(scheduler.accept(10_000_000_001L))
    }

    @Test
    fun scopedStateCachesTypedBindingsAndClearsOnlyItsDomain() {
        val doc = document(
            op(140, 51, 1) + op(137, 51, 4) + text("count") +
                op(140, 52, 2) + op(137, 52, 4) + text("OTHER:count"),
        )
        val state = RemotePlayerState(doc, defaultPrefix = "OTHER")
        val count = state.intState("count")
        assertSame(count, state.intState("OTHER:count"))
        count.value = 0
        assertFalse(state.booleanState("count").value)
        state.intState("count", null).value = 7
        state.clearOverrides()
        assertEquals(2, count.value)
        assertEquals(7, state.intState("count", null).value)
        state.clearOverrides(null)
        assertEquals(1, state.intState("count", null).value)
    }

    @Test
    fun timeInMillisecondsCanSkipContinuousUpdates() {
        val doc = document(op(80, 50, ref(30)) + op(80, 51, ref(31)) + op(80, 52, ref(32)))
        val state = RemotePlayerState(doc)
        assertFalse(state.updateTime(0f, false))
        assertTrue(state.updateTime(1250f, false))
        assertEquals(1.25f, number(state.player, 50))
        assertEquals((state.startClockMillis + 1250L).floorDiv(1000L).toInt(), state.player.int(32))
        assertFalse(state.updateTime(1250f, false))
        assertTrue(state.updateTime(1500f))
        assertEquals(0.25f, number(state.player, 51))
        assertFailsWith<IllegalArgumentException> { state.updateTime(Float.NaN) }
        state.resumeClock()
        assertFalse(state.player.manual)
    }

    @Test
    fun textLimitsAndFontTagsMatchTheComposePlayer() {
        assertEquals(1, textLineLimit(1, 2))
        assertEquals(Int.MAX_VALUE, textLineLimit(4, 1))
        assertEquals(Int.MAX_VALUE, textLineLimit(0, 3))
        for (overflow in 3..5) assertEquals(4, textLineLimit(4, overflow))
        assertTrue(validFontTag("liga"))
        assertTrue(validFontTag("wght"))
        for (tag in listOf("abc", " abc", "a'bc", "abc,", "漢字漢字")) assertFalse(validFontTag(tag))
    }

    @Test
    fun singleClickHeaderFiltersOtherTriggers() {
        val player = Playback(CoreDocument.decode(op(0, 0x048c0001, 2, 0, 1, 0x001a0004, 1)))
        assertTrue(player.acceptsClick(0))
        assertFalse(player.acceptsClick(1))
        assertFalse(player.acceptsClick(2))
        assertTrue(Playback(document(byteArrayOf())).acceptsClick(2))
    }

    @Test
    fun keyboardActionsUseTheWireKeyCodes() {
        assertEquals(0, remoteKeyCode(Key.Unknown))
        assertEquals(29, remoteKeyCode(Key.A))
        assertEquals(54, remoteKeyCode(Key.Z))
        assertEquals(66, remoteKeyCode(Key.Enter))
        assertEquals(111, remoteKeyCode(Key.Escape))
        assertEquals(131, remoteKeyCode(Key.F1))
        assertEquals(160, remoteKeyCode(Key.NumPadEnter))
    }
}
