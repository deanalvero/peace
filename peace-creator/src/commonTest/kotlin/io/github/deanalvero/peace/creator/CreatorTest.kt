package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.Argb
import io.github.deanalvero.peace.core.ComponentSpec
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CreatorTest {
    private object Counter : ComponentSpec("example:counter", childCount = 1..1) {
        val count = intInput(1)
        val changed = intReturn(2)
        val limit = intInput(3)
        val color = colorInput(4)
    }

    private val target = Targets.Peace8WithCustomComponents(Counter)

    @Test
    fun headerMatchesIndependentBigEndianFixture() {
        val bytes = peaceDocument("Title") { Text("Hello") }
        val expected = "00048c0001000000020000000000000004000500040000015800060004000000f8" +
            "000e000400000200001b000400000002"
        assertContentEquals(expected.hexToByteArray(), bytes.copyOf(49))
        assertEquals(0xff80003c.toInt(), ref(60))
    }

    @Test
    fun buildsRunOnceAndReturnIndependentBytes() {
        var builds = 0
        fun make() = createPeaceDocument("Example", target = target) {
            builds++
            val count = namedInt("count", 1)
            CustomComponent(
                Counter,
                modifier = Modifier.onClick { hostAction("increment") },
                properties = {
                    input(Counter.count, count)
                    bindReturn(Counter.changed, count)
                    input(Counter.limit, 6)
                    input(Counter.color, Argb(0xffabcdef.toInt()))
                }
            ) { Text("Count") }
        }
        val first = make()
        val next = make()
        assertEquals(2, builds)
        assertEquals(mapOf("example:counter" to 1), first.requiredComponents)
        assertEquals(setOf("increment"), first.actions)
        assertEquals(0x201, first.profile)
        assertContentEquals(first.bytes, next.bytes)
        first.bytes[0] = 1
        assertEquals(0, next.bytes[0].toInt())
    }

    @Test
    fun rejectsInvalidSchemasAndForeignReferences() {
        lateinit var foreign: MutableTextRef
        peaceDocument("one") { foreign = namedText("a", "old") }
        assertFailsWith<IllegalArgumentException> { peaceDocument("two") { Text(foreign) } }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("two") { Box(Modifier.onClick { setText(foreign, "bad") }) {} }
        }
        assertFailsWith<IllegalArgumentException> { peaceDocument("bad") { CustomComponent(Counter) } }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("bad", target = target) { CustomComponent(Counter) }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("bad", target = target) {
                CustomComponent(Counter, properties = {
                    input(Counter.limit, 1)
                    input(Counter.limit, 2)
                })
            }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("bad", target = target) {
                val count = namedInt("count", 1)
                CustomComponent(Counter, properties = {
                    input(Counter.count, count)
                    bindReturn(Counter.changed, count)
                    input(Counter.limit, 6)
                    input(Counter.color, Argb(0))
                })
            }
        }
    }

    private object Fields : ComponentSpec("test:fields") {
        val literal = intInput(10)
        val floating = floatInput(11)
        val title = textInput(12)
        val changedFloat = floatReturn(13)
        val changedTitle = textReturn(14)
        val changedInt = intReturn(15)
        val changedColor = colorReturn(16)
        val color = colorInput(17)
        val tint = colorInput(18)
        val integer = intInput(19)
    }

    @Test
    fun allTenPropertyCodesUseBigEndianKeysAndPreserveReferenceBits() {
        val bytes = peaceDocument("Fields", target = Targets.Peace8WithCustomComponents(Fields)) {
            val title = namedText("title", "A")
            val number = namedInt("number", 2)
            val color = namedColor("color", Argb(0))
            val amount = namedFloat("amount", 0.5f)
            CustomComponent(Fields, key = 512, properties = {
                input(Fields.literal, 123)
                input(Fields.floating, amount)
                input(Fields.title, title)
                bindReturn(Fields.changedFloat, amount)
                bindReturn(Fields.changedTitle, title)
                bindReturn(Fields.changedInt, number)
                bindReturn(Fields.changedColor, color)
                input(Fields.color, color)
                input(Fields.tint, Argb(0xff123456.toInt()))
                input(Fields.integer, number)
            })
        }
        fun word(offset: Int): Int {
            var value = 0
            repeat(4) { value = (value shl 8) or (bytes[offset + it].toInt() and 255) }
            return value
        }
        val start = (0..bytes.size - 17).first {
            bytes[it].toInt() == 93 && word(it + 1) == 512 && word(it + 5) == -1
        }
        assertEquals(10, word(start + 13))
        fun payload(code: Int) = word(start + 21 + code * 8)
        for (code in 0..9) {
            assertEquals(((10 + code) shl 16) or code, word(start + 17 + code * 8))
        }
        assertEquals(123, payload(0))
        assertEquals(0xff800000.toInt(), payload(1) and 0xff800000.toInt())
        assertEquals(payload(1), payload(3))
        assertEquals(payload(2), payload(4))
        assertEquals(payload(5), payload(9))
        assertEquals(payload(6), payload(7))
        assertEquals(0xff123456.toInt(), payload(8))
    }

    @Test
    fun advancedOperationsRejectMalformedNestingAndMacros() {
        assertFailsWith<IllegalArgumentException> { peaceCanvasDocument("bad") { end() } }
        assertFailsWith<IllegalArgumentException> { peaceLayoutDocument("bad") { op(Op.Root, 1) } }
        assertFailsWith<IllegalArgumentException> {
            peaceCanvasDocument("bad") {
                macro(80, 62) { circle(1, 1, 1) }
                expand(80, 60, 61)
            }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceLayoutDocument("bad") { root { Box(modifiers = { repeat(97) { fill() } }) {} } }
        }
    }

    @Test
    fun limitsApplyBeforeReturningPayloads() {
        assertFailsWith<IllegalArgumentException> { peaceDocument("bad", width = 0) {} }
        assertFailsWith<IllegalArgumentException> { peaceDocument("bad") { Text("ø".repeat(2001)) } }
        assertFailsWith<IllegalArgumentException> { peaceDocument("bad") { Text("x", key = 17) } }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("bad") {
                Text("x", key = 42)
                Text("y", key = 42)
            }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("deep") {
                fun PeaceScope.nest() { Column { nest() } }
                nest()
            }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceCanvasDocument("bad") { repeat(Protocol.MaxOperations) { op(Op.Save) } }
        }
        assertFailsWith<IllegalArgumentException> { peaceCanvasDocument("bad") { op(Op.Restore) } }
        assertFailsWith<IllegalArgumentException> { peaceCanvasDocument("bad") { op(Op.CircleText) } }
        assertFailsWith<IllegalArgumentException> {
            peaceLayoutDocument("bad", target = Targets.Peace8) { root { op(Op.Custom) } }
        }
        assertTrue(peaceDocument("ok") { Text("ø".repeat(2000)) }.size > 4000)
    }
}
