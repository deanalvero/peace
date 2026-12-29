package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.components.PeaceComponents
import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.Modifier as WireModifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.TextInputOptions
import io.github.deanalvero.peace.creator.bitmap
import io.github.deanalvero.peace.creator.createPeaceDocument
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.namedInt
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.preflight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CreatorReleaseTest {
    private fun mustRoundTripOrReject(make: () -> ByteArray) {
        val bytes = try {
            make()
        } catch (_: IllegalArgumentException) {
            return
        }
        CoreDocument.decode(bytes)
    }

    @Test
    fun rawImageDimensionIsCheckedOnBothSides() = mustRoundTripOrReject {
        peaceDocument("Panorama") { bitmap(4097, 1, IntArray(4097)) }
    }

    @Test
    fun stateBudgetCountsBothDefaultsAndNames() = mustRoundTripOrReject {
        peaceDocument("Catalog") { repeat(5000) { namedInt("stock$it", it) } }
    }

    @Test
    fun expressionHelperRespectsDecoderTokenLimit() = mustRoundTripOrReject {
        peaceLayoutDocument("Expression") {
            val sum = mutableListOf(1.f)
            repeat(16) {
                sum += 1.f
                sum += io.github.deanalvero.peace.creator.math(1)
            }
            expression(valueId(), *sum.toIntArray())
            root { }
        }
    }

    @Test
    fun numberHelperDoesNotOverwriteTheNextAllocatedValue() {
        val bytes = peaceLayoutDocument("Total") {
            val output = valueId()
            val quantity = valueId()
            op(Op.IntData, quantity, 7)
            bind(quantity, 4, "quantity")
            val shown = valueId()
            op(Op.IntData, shown, 3)
            number(output, shown, " items")
            root { }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        assertEquals(7, state.intState("quantity").value)
    }

    @Test
    fun anAcceptedLocalNameResolvesUsingTheSameSpelling() {
        val bytes = try {
            peaceDocument("Cart") { namedInt("cart:count", 1) }
        } catch (_: IllegalArgumentException) {
            return
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        assertEquals(1, state.intState("cart:count").value)
    }

    @Test
    fun preflightChecksManifestAndInstalledPackAgainstActualComponents() {
        val created = createPeaceDocument("Store", target = Targets.Peace8WithComponentsV1) {
            NavController("home") {
                Destination("home") { Text("Home") }
            }
        }
        val manifest = created.requiredComponents
        val installed = PeaceComponents.contracts
        assertTrue(CoreDocument.preflight(created.bytes, manifest, installed).canPlay)
        assertFalse(CoreDocument.preflight(created.bytes, manifest, installed - PeaceComponents.NavController).canPlay)
        assertFalse(CoreDocument.preflight(created.bytes, emptyMap(), installed).canPlay)
        val newer = manifest + (PeaceComponents.Destination to 2)
        assertFalse(CoreDocument.preflight(created.bytes, newer, installed).canPlay)
    }

    @Test
    fun validLimitsAndTypedActionsRoundTrip() {
        val created = createPeaceDocument("Store", target = Targets.Peace8Experimental) {
            val prompt = namedText("prompt", "")
            TextInput(prompt, "Ask", 1024, options = TextInputOptions(singleLine = false))
            Image(bitmap(4096, 1, IntArray(4096)))
            Text("Send", modifier = WireModifier.onClick {
                hostAction(7)
                hostAction("7", prompt)
            })
        }
        assertEquals(setOf(7), created.numericActions)
        assertEquals(setOf("7"), created.namedActions)
        val state = RemotePlayerState(CoreDocument.decode(created.bytes))
        assertEquals("", state.stringState("prompt").value)
    }

    @Test
    fun productLabelsSupportFontScalingAndMultipleLines() {
        val created = createPeaceDocument("Catalog") {
            Text("Ceramic mug", size = 18, maxLines = 2, scaleWithFont = true)
            Text("Hand painted", size = 18, maxLines = 3, scaleWithFont = true)
        }
        val report = CoreDocument.preflight(created.bytes)
        assertTrue(report.canPlay)
        assertEquals(1, report.inspection?.operations?.get(Op.FloatExpression.code))
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("Catalog") { Text("Title", maxLines = 0) }
        }
    }

    @Test
    fun expressionAndCallHelpersRejectInvalidPrograms() {
        assertFailsWith<IllegalArgumentException> {
            peaceLayoutDocument("Invalid") { expression(valueId(), 1.f, 2.f) }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceLayoutDocument("Invalid") { function(70, *IntArray(65)) {} }
        }
        assertFailsWith<IllegalArgumentException> {
            peaceLayoutDocument("Invalid") {
                function(70, 71) {}
                call(70)
            }
        }
    }
}
