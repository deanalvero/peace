package io.github.deanalvero.peace

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import io.github.deanalvero.peace.internal.Action
import io.github.deanalvero.peace.internal.Attribute
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.ChildBindings
import io.github.deanalvero.peace.internal.CustomValue
import io.github.deanalvero.peace.internal.DocumentPool
import io.github.deanalvero.peace.internal.DocumentSource
import io.github.deanalvero.peace.internal.EmbeddedDocument
import io.github.deanalvero.peace.internal.ExternalDocument
import io.github.deanalvero.peace.internal.Formula
import io.github.deanalvero.peace.internal.Frame
import io.github.deanalvero.peace.internal.Layout
import io.github.deanalvero.peace.internal.Mapping
import io.github.deanalvero.peace.internal.MappingMode
import io.github.deanalvero.peace.internal.Node
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.ScrollBoundary
import io.github.deanalvero.peace.internal.allows
import io.github.deanalvero.peace.internal.branch
import io.github.deanalvero.peace.internal.chooseFit
import io.github.deanalvero.peace.internal.retainedChildren
import io.github.deanalvero.peace.internal.snapDistance
import io.github.deanalvero.peace.internal.source
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.startCoroutine
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private val advanced = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAQABQAEAAABAAAGAAQAAACWAA4ABAAAAgEAGwAEAAAAAmYAAAAyAAAA" +
        "A2FiY2YAAAAzAAAAC1RpY2tldCBjb2RlKQAAADQAAAABAAAAAAAAAPUABIwAAQAAAAEAAAAAAAAA" +
        "BAAFAAQAAAEwAAYABAAAADAADgAEAAACAQAbAAQAAAACZgAAAD0AAAAKdHJhdmVsbGVyc4wAAAA8" +
        "AAAAAYkAAAA8AAAABAAAAApVU0VSOmNvdW50yP////5dAAAAC/////8AAAA9AAAABAABAAkAAAA8" +
        "AAIABQAAADwAAwAAAAAABgAEAAj/0uzgEAAAAAE/gAAAQwAAAAZCQAAAyf////1mABAAQQAAAApU" +
        "cmF2ZWxsZXJz0AAAAAv/////ABAAQf/18d5BiAAAAAAAAEP6AAAAAAABAAAAAQAAAAMAAAAB1tbW" +
        "1mYAAAA1AAAADnJjOmVtYmVkZGVkLzUyyP////7pAAAAC/////8AAAABAAAABEEAAADJ/////TwA" +
        "AAAM/////wAAADIABgEAAAACAgAAAAcDAAAAAwQAAAAGBQAAAAQGAAAAM+sAAAABQEAAAMn////8" +
        "0AAAAAv/////AAAAMv8VPTlBkAAAAAAAAEQvAAAAAAABAAAAAQAAAAMAAAAB1tbWeQAAAA3/////" +
        "AAAANdbW1tY="
)

private fun ints(vararg data: Int) = ByteArray(data.size * 4) {
    (data[it / 4] ushr (24 - 8 * (it % 4))).toByte()
}

private fun <T> immediate(block: suspend () -> T): T {
    var completed: Result<T>? = null
    block.startCoroutine(object : Continuation<T> {
        override val context = EmptyCoroutineContext
        override fun resumeWith(result: Result<T>) {
            completed = result
        }
    })
    return checkNotNull(completed).getOrThrow()
}

private class TestBitmap : ImageBitmap {
    override val width = 1
    override val height = 1
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha = true
    override val config = ImageBitmapConfig.Argb8888
    override fun readPixels(
        buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int
    ) = Unit
    override fun prepareToDraw() = Unit
}

class CompositionTest {
    private val parent = Playback(CoreDocument.decode(advanced))
    private val column = parent.scene.root.children.single().content.children.single()
    private val source = assertIs<EmbeddedDocument>(parent.source(52))
    private val child = Playback(CoreDocument.decode(source.bytes))
    private val custom = child.scene.root.children.single().content.children.single()

    private fun scope(node: Node = custom, action: (Int, String?) -> Unit = { _, _ -> }) =
        CustomComponentScope(child, node, mutableStateOf(Callbacks(action) { _, _, _ -> }))

    @Test
    fun embeddedDataAndAliasAddressTheSameDocument() {
        assertEquals(Layout.CollapsibleColumn, column.layout)
        val nested = column.content.children.last()
        assertEquals(Layout.Nested, nested.layout)
        assertEquals(13, nested.id)
        assertSame(source, parent.source(nested.dataId))
        parent.write(nested.dataId, "rc:embedded/missing")
        assertNull(parent.source(nested.dataId))
        parent.write(nested.dataId, "sample:coach")
        assertEquals(ExternalDocument("sample:coach"), parent.source(nested.dataId))
    }

    @Test
    fun inputOptionsAndVerticalPrioritySurviveReferenceEncoding() {
        val input = column.content.children.first()
        assertEquals(Layout.TextInput, input.layout)
        assertEquals("abc", parent.text(input.dataId))
        val priority = input.content.modifiers.filterIsInstance<Attribute.Priority>().single()
        assertTrue(priority.vertical)
        assertEquals(3f, parent.number(priority.value))
        val options = assertNotNull(input.input)
        assertTrue(options.singleLine)
        assertTrue(options.commitOnDone)
        assertEquals(2, options.keyboard)
        assertEquals(7, options.ime)
        assertEquals("Ticket code", parent.text(options.hintId))
        assertEquals("aBF900", options.filterInput("aBxF9\n00a"))
        val password = options.copy(keyboard = 7, filter = 0, flags = 0, limit = 2)
        assertTrue(password.secure)
        assertEquals("A", password.filterInput("A\n🎫"))
    }

    @Test
    fun customScopeResolvesBoundAndLiteralPropertiesAndPreservesChildren() {
        assertEquals(Layout.Custom, custom.layout)
        assertEquals(Layout.Text, custom.content.children.single().layout)
        val scope = scope()
        assertEquals("travellers", scope.config)
        assertEquals(11, scope.componentId)
        assertEquals(1, scope.int(1))
        assertEquals(6, scope.int(3))
        assertEquals(Color(0xffd2ece0), scope.color(4))
        assertNull(scope.int(2))
        scope.returnInt(1, 9)
        assertEquals(1, scope.int(1))
        scope.returnInt(2, 3)
        assertEquals(3, scope.int(1))
        child.clear()
        assertEquals(1, scope.int(1))
    }

    @Test
    fun customReturnsTargetOnlyMatchingTypedSlots() {
        val ref = Scalar.reference(70).bits
        val scope = scope(custom.copy(properties = listOf(
            CustomValue(1, 1, ref), CustomValue(2, 3, ref),
            CustomValue(3, 2, 71), CustomValue(4, 4, 71),
            CustomValue(5, 7, 72), CustomValue(6, 6, 72)
        )))
        scope.returnFloat(2, 1.5f)
        scope.returnText(4, "ready")
        scope.returnColor(6, Color.Green)
        scope.returnText(6, "ignored")
        assertEquals(1.5f, scope.float(1))
        assertEquals("ready", scope.text(3))
        assertEquals(Color.Green, scope.color(5))
        assertFailsWith<IllegalArgumentException> { scope.returnFloat(2, Float.NaN) }
    }

    @Test
    fun typedPropertiesKeepReferencesSeparateAndUseTheFirstMatchingKey() {
        val argb = 0xffd2ece0.toInt()
        child.write(70, argb)
        child.write(71, 12)
        val scope = scope(custom.copy(properties = listOf(
            CustomValue(1, 8, argb), CustomValue(2, 7, 70),
            CustomValue(3, 0, 5), CustomValue(4, 9, 71),
            CustomValue(5, 7, 70), CustomValue(5, 8, 0),
            CustomValue(5, 9, 71), CustomValue(5, 0, 5),
            CustomValue(6, 9, 9999), CustomValue(6, 0, 11)
        )))
        for (key in 1..2) {
            assertEquals(Color(argb), scope.color(key))
            assertNull(scope.int(key))
            assertFalse(scope.hasProperty(IntProperty(key)))
        }
        for (key in 3..4) {
            assertNull(scope.color(key))
            assertFalse(scope.hasProperty(ColorProperty(key)))
        }
        assertEquals(5, scope.int(3))
        assertEquals(12, scope.int(4))
        assertEquals(9, scope.findProperty(IntProperty(5))?.type)
        assertEquals(7, scope.findProperty(ColorProperty(5))?.type)
        assertEquals(12, scope.int(5))
        assertEquals(Color(argb), scope.color(5))
        child.write(70, Color.Red.toArgb())
        child.write(71, 15)
        assertEquals(Color.Red, scope.color(5))
        assertEquals(15, scope.int(5))
        assertTrue(scope.hasProperty(IntProperty(6)))
        assertNull(scope.int(6))
    }

    @Test
    fun imageStateIsCachedPerPlayerAndIdAndTracksOverridesWithoutLoading() {
        val data = byteArrayOf(101) + ints(80, (3 shl 16) or 1, 1, 4, -1)
        val document = CoreDocument.decode(advanced + data)
        val player = Playback(document)
        val state = player.imageState(80)
        assertSame(state, player.imageState(80))
        assertNull(state.value)
        assertNull(player.imageState(-1).value)
        assertFalse(player.imageRequests.getValue(80).value)
        player.requestImage(80)
        assertTrue(player.imageRequests.getValue(80).value)
        val decoded = TestBitmap()
        player.publish(80, decoded)
        assertSame<ImageBitmap?>(decoded, state.value)
        val override = TestBitmap()
        player.write(80, override)
        assertSame<ImageBitmap?>(override, state.value)
        player.write(80, null)
        assertSame<ImageBitmap?>(decoded, state.value)
        assertNull(Playback(document).imageState(80).value)
    }

    @Test
    fun mergedRegistriesRejectTwoFallbacks() {
        val first = customComponents(emptyMap())
        val second = customComponents(emptyMap())
        val base = CustomPluginRegistry(emptyList(), first)
        base + CustomPluginRegistry()
        CustomPluginRegistry() + base
        base + CustomPluginRegistry(emptyList(), base)
        assertFailsWith<IllegalArgumentException> { base + CustomPluginRegistry(emptyList(), second) }
    }

    @Test
    fun customActionsHonorTriggerAndDisabledSemantics() {
        val calls = mutableListOf<Int>()
        val modifiers = List(3) { Attribute.Click(listOf(Action.Host(it, null)), it) }
        val node = custom.copy(content = custom.content.copy(modifiers = modifiers))
        val scope = scope(node) { id, _ -> calls += id }
        scope.click()
        scope.doubleClick()
        scope.longClick()
        val disabled = Attribute.Semantics(0, 0, 0, 0, 0, enabled = false, clickable = true)
        val blocked = node.copy(content = node.content.copy(modifiers = modifiers + disabled))
        scope(blocked) { id, _ -> calls += id }.click()
        assertEquals(listOf(0, 2, 1), calls)
    }

    private fun link(mode: MappingMode): ChildBindings {
        parent.write(61, "USER:count")
        parent.write(62, 2)
        return ChildBindings(parent, child, listOf(Mapping(mode, 62, 61))).also { it.initialize() }
    }

    @Test
    fun bidirectionalUpdatesPreferParentOnInitializationAndConflicts() {
        val bindings = link(MappingMode.Bidirectional)
        assertEquals(2, child.int(60))
        child.setUserLocalInt("count", 3)
        bindings.refresh()
        assertEquals(3, parent.int(62))
        parent.write(62, 4)
        child.write(60, 5)
        bindings.refresh()
        bindings.refresh()
        assertEquals(4, child.int(60))
        assertEquals(4, parent.int(62))
    }

    @Test
    fun oneWayLinksNeverEchoChanges() {
        val forward = link(MappingMode.Forward)
        child.write(60, 4)
        forward.refresh()
        assertEquals(2, parent.int(62))
        val reverse = link(MappingMode.Reverse)
        assertEquals(4, parent.int(62))
        parent.write(62, 5)
        reverse.refresh()
        assertEquals(4, child.int(60))
    }

    @Test
    fun mappedHostActionsConsumeOnlyTheMatchingChildEvent() {
        val bytes = advanced + byteArrayOf(122) + ints(13) + byteArrayOf(3) + ints(50, 8)
        val mappings = CoreDocument.decode(bytes).scene.mappings.getValue(13)
        val bindings = ChildBindings(parent, child, mappings)
        val actions = mutableListOf<Int>()
        bindings.action(8, "First class") { id, _ -> actions += id }
        bindings.action(9, null) { id, _ -> actions += id }
        assertEquals("First class", parent.text(50))
        assertEquals(listOf(9), actions)
    }

    @Test
    fun cacheSharesDecodedDocumentsButIsolatesSiblingPlayback() {
        var requests = 0
        val pool = DocumentPool {
            requests++
            source.bytes
        }
        val url = ExternalDocument("sample:counter")
        val first = assertNotNull(immediate { pool.load(url) })
        val second = assertNotNull(immediate { pool.load(url) })
        assertSame(first, second)
        assertEquals(1, requests)
        val left = Playback(first)
        val right = Playback(second)
        left.setUserLocalInt("count", 4)
        assertEquals(4, left.int(60))
        assertEquals(1, right.int(60))
    }

    @Test
    fun badChildrenFailLocallyAndCancellationPropagates() {
        val url = ExternalDocument("missing")
        assertNull(immediate { DocumentPool(null).load(url) })
        assertNull(immediate { DocumentPool(null).load(EmbeddedDocument(byteArrayOf(1))) })
        assertNull(immediate { DocumentPool { error("offline") }.load(url) })
        assertFailsWith<CancellationException> {
            immediate { DocumentPool { throw CancellationException("cancelled") }.load(url) }
        }
    }

    @Test
    fun nestingChecksCyclesDepthAndActiveMounts() {
        val path = List(4) { ExternalDocument("child-$it") }
        val ancestors: Set<DocumentSource> = path.take(3).toSet()
        assertFalse(ancestors.allows(path.first()))
        assertTrue(ancestors.allows(path.last()))
        assertFalse((ancestors + path.last()).allows(source))
        val pool = DocumentPool(null)
        repeat(64) { assertTrue(pool.acquire()) }
        assertFalse(pool.acquire())
        pool.release()
        assertTrue(pool.acquire())
    }

    @Test
    fun stateClampsSelectionsAndHandlesEmptyContainers() {
        val state = column.copy(layout = Layout.State, dataId = 70)
        parent.write(70, -1)
        assertEquals(0, parent.branch(state))
        parent.write(70, 20)
        assertEquals(1, parent.branch(state))
        assertNull(parent.branch(state.copy(content = state.content.copy(children = emptyList()))))
    }

    @Test
    fun fitChecksBothAxesBeforeFallingBackToNarrowest() {
        val sizes = listOf(IntSize(60, 70), IntSize(80, 40), IntSize(30, 30))
        assertEquals(0, chooseFit(sizes, 100, 70))
        assertEquals(1, chooseFit(sizes, 80, 45))
        assertEquals(2, chooseFit(sizes, 20, 15))
        assertNull(chooseFit(emptyList(), 100, 100))
    }

    @Test
    fun collapsingHonorsPrioritiesSpacingAndOriginalOrder() {
        val sizes = intArrayOf(40, 25, 40)
        val priorities = floatArrayOf(3f, 1f, 5f)
        assertEquals(listOf(0, 2), retainedChildren(sizes, priorities, 85, 5))
        assertEquals(listOf(2), retainedChildren(sizes, priorities, 84, 5))
        assertEquals(listOf(0, 1), retainedChildren(sizes, FloatArray(3), 70, 5))
        assertEquals(listOf(0, 1), retainedChildren(intArrayOf(0, 35), FloatArray(2), 40, 5))
    }

    @Test
    fun multipleBindingsOfOneNameReceiveUpdatesOfTheRightType() {
        val name = "USER:count".encodeToByteArray()
        fun binding(id: Int, type: Int) = byteArrayOf(137.toByte()) + ints(id, type, name.size) + name
        val document = CoreDocument.decode(source.bytes + binding(70, 4) + binding(71, 0))
        val state = Playback(document)
        state.setUserLocalString("count", "label")
        parent.write(61, "USER:count")
        parent.write(62, 5)
        ChildBindings(parent, state, listOf(Mapping(MappingMode.Forward, 62, 61))).initialize()
        assertEquals(5, state.int(60))
        assertEquals(5, state.int(70))
        assertEquals("label", state.text(71))
        state.setUserLocalInt("count", null)
        assertEquals(1, state.int(60))
        assertNull(state.value(70))
    }

    @Test
    fun nestedAdaptiveContainersPreserveTheirWireFields() {
        val state = byteArrayOf(217.toByte()) + ints(20, -1, 2, 2, 62)
        val fit = byteArrayOf(176.toByte()) + ints(21, -1, 3, 5)
        val row = byteArrayOf(230.toByte()) + ints(22, -1, 2, 4, 8f.toBits())
        val marquee = byteArrayOf(228.toByte()) +
            ints(-1, 1, 500f.toBits(), 50f.toBits(), Scalar.reference(65).bits, 32f.toBits())
        val stream = advanced.copyOf(49) + state + fit + row + marquee + ByteArray(3) { 214.toByte() }
        val first = CoreDocument.decode(stream).scene.root.children.single()
        assertEquals(Layout.State, first.layout)
        assertEquals(62, first.dataId)
        val second = first.content.children.single()
        assertEquals(Layout.FitBox, second.layout)
        assertEquals(3, second.horizontal)
        assertEquals(5, second.vertical)
        val third = second.content.children.single()
        assertEquals(Layout.CollapsibleRow, third.layout)
        assertEquals(Scalar.literal(8), third.gap)
        assertEquals(
            Attribute.Marquee(Int.MAX_VALUE, true, 500, 50, Scalar.reference(65), 32f),
            third.content.modifiers.single()
        )
    }

    @Test
    fun invalidExperimentalRecordsAreRejectedAtDecode() {
        val header = advanced.copyOf(49)
        val malformed = listOf(
            byteArrayOf(41) + ints(55, 1, 0, 100_001),
            byteArrayOf(122) + ints(13) + byteArrayOf(4) + ints(50, 8),
            byteArrayOf(235.toByte()) + ints(2, 0),
            byteArrayOf(60) + ints(12, -1, 50) + byteArrayOf(0, 1, 4) + ints(-1)
        )
        for (record in malformed) {
            assertFailsWith<DocumentException> { CoreDocument.decode(header + record) }
        }
        assertFailsWith<DocumentException> { CoreDocument.decode(advanced.copyOf().also { it[40] = 0 }) }
    }

    @Test
    fun expressionsAreSharedWithinADrawPassUntilTheNextWrite() {
        var evaluations = 0
        val output = Formula {
            evaluations++
            it.int(60) * 2
        }
        val frame = Frame(child, mapOf(61 to output))
        frame.beginPass()
        assertEquals(2, frame.int(61))
        assertEquals(2f, frame.number(Scalar.reference(61)))
        assertEquals(1, evaluations)
        frame[60] = 4
        assertEquals(8, frame.int(61))
        assertEquals(2, evaluations)
        val next = Frame(child, mapOf(61 to output))
        next.beginPass()
        assertEquals(2, next.int(61))
        assertEquals(3, evaluations)
    }

    @Test
    fun typedReturnsAndDelegatedHandlersRespectProbeAndEnabledState() {
        val calls = mutableListOf<Int>()
        val callbacks = mutableStateOf(Callbacks({ id, _ -> calls += id }) { _, _, _ -> })
        val clicks = List(3) { Attribute.Click(listOf(Action.Host(it, null)), it) }
        val node = custom.copy(content = custom.content.copy(modifiers = clicks))
        val active = CustomComponentScope(child, node, callbacks, handlesClick = true)
        assertNotNull(active.onClick).invoke()
        assertNotNull(active.onLongClick).invoke()
        assertNotNull(active.onDoubleClick).invoke()
        assertTrue(active.hasProperty(IntReturnProperty(2)))
        assertFalse(active.hasProperty(TextReturnProperty(2)))
        active.returnIntHandler(IntReturnProperty(2))(5)
        assertEquals(5, active.int(1))
        val disabled = Attribute.Semantics(0, 0, 0, 0, 0, enabled = false, clickable = true)
        val blocked = node.copy(content = node.content.copy(modifiers = clicks + disabled))
        val probe = CustomComponentScope(child, node, callbacks, isMeasureProbe = true, handlesClick = true)
        probe.returnIntHandler(IntReturnProperty(2))(6)
        assertEquals(5, active.int(1))
        for (scope in listOf(probe, CustomComponentScope(child, blocked, callbacks, handlesClick = true))) {
            assertFalse(scope.enabled)
            assertNull(scope.onClick)
            assertNull(scope.onLongClick)
            assertNull(scope.onDoubleClick)
            scope.click()
        }
        assertEquals(listOf(0, 1, 2), calls)
        assertNull(scope(node).onClick)
    }

    @Test
    fun notchesFollowReleaseDirectionAndClampToTheMeasuredRange() {
        fun snap(offset: Int, speed: Float) = offset + snapDistance(offset, 400, 4, speed, 150f)
        assertEquals(100f, snap(149, 150f))
        assertEquals(200f, snap(150, 0f))
        assertEquals(200f, snap(99, 151f))
        assertEquals(0f, snap(101, -151f))
        assertEquals(200f, snap(160, 200f))
        assertEquals(100f, snap(160, -200f))
        assertEquals(400f, snap(400, 200f))
        assertEquals(0f, snap(0, -200f))
        assertEquals(0f, snapDistance(0, 0, 4, 200f, 150f))
        assertEquals(0f, snapDistance(10, 400, 0, 200f, 150f))
    }

    @Test
    fun nestedScrollOnlyConsumesItsOwnAxisWhileScrollable() {
        var scrollable = true
        val vertical = ScrollBoundary(horizontal = false) { scrollable }
        val horizontal = ScrollBoundary(horizontal = true) { scrollable }
        fun drag(boundary: ScrollBoundary) =
            boundary.onPostScroll(Offset.Zero, Offset(20f, -10f), NestedScrollSource.UserInput)
        fun fling(boundary: ScrollBoundary) = immediate {
            boundary.onPostFling(Velocity.Zero, Velocity(30f, -40f))
        }
        assertEquals(Offset(0f, -10f), drag(vertical))
        assertEquals(Offset(20f, 0f), drag(horizontal))
        assertEquals(Velocity(0f, -40f), fling(vertical))
        assertEquals(Velocity(30f, 0f), fling(horizontal))
        scrollable = false
        assertEquals(Offset.Zero, drag(vertical))
        assertEquals(Offset.Zero, drag(horizontal))
        assertEquals(Velocity.Zero, fling(vertical))
        assertEquals(Velocity.Zero, fling(horizontal))
    }
}
