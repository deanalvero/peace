package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.inspect
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class GalleryPlaybackTest {
    private class Preview(sample: Sample, document: CoreDocument) {
        val state = RemotePlayerState(document)
        var vibrations = 0
        val playback = GalleryPlayback(sample, state) { vibrations++ }
        val scene = ImageComposeScene(document.width, document.height) {
            GalleryPlayer(playback, Modifier.fillMaxSize())
        }
        private var time = 0L

        fun render() {
            repeat(4) {
                time += 150_000_000L
                scene.render(time).close()
            }
        }

        fun color(x: Int, y: Int): Int {
            time += 150_000_000L
            return scene.render(time).use { image -> Bitmap.makeFromImage(image).use { it.getColor(x, y) } }
        }

        fun tap(x: Int, y: Int) {
            val point = Offset(x.toFloat(), y.toFloat())
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            render()
        }
    }

    private fun show(sample: Sample, check: Preview.() -> Unit) = runBlocking {
        val preview = Preview(sample, sample.decode())
        try {
            preview.render()
            preview.check()
        } finally {
            preview.scene.close()
        }
    }

    @Test
    fun mergedPluginsShowDocumentImagesAndForwardClicks() = show(Sample.Lookout) {
        assertEquals(0xffa9d5d0.toInt(), color(170, 24))
        assertEquals(ink, color(300, 170))
        assertEquals(amber, color(240, 213))
        tap(170, 90)
        assertEquals(1, state.intState("view").value)
        repeat(2) { tap(280, 213) }
        assertEquals(14, state.intState("likes").value)
        assertEquals(0xff0e2536.toInt(), color(170, 24))
        tap(170, 90)
        assertEquals(0, state.intState("view").value)
    }

    @Test
    fun weekSwitchUpdatesBarsAndTotal() = show(Sample.BarChart) {
        assertEquals("492 riders", state.stringState("total").value)
        tap(290, 32)
        assertEquals(1, state.intState("week").value)
        assertContentEquals(floatArrayOf(62f, 52f, 78f, 84f, 94f, 73f, 58f), state.floatArrayState("riders").value)
        assertEquals("501 riders", state.stringState("total").value)
        tap(213, 32)
        assertEquals("492 riders", state.stringState("total").value)
    }

    @Test
    fun routeDragUsesTheNearestStationAndClampsAtBothEnds() = show(Sample.LineChart) {
        assertEquals("Finse", state.stringState("stop").value)
        assertEquals("1222 m", state.stringState("elevation").value)
        scene.sendPointerEvent(PointerEventType.Press, Offset(1f, 98f))
        render()
        assertEquals("Oslo", state.stringState("stop").value)
        scene.sendPointerEvent(PointerEventType.Move, Offset(86f, 98f))
        render()
        assertEquals("Hønefoss", state.stringState("stop").value)
        assertEquals("96 m", state.stringState("elevation").value)
        scene.sendPointerEvent(PointerEventType.Move, Offset(343f, 98f))
        scene.sendPointerEvent(PointerEventType.Release, Offset(343f, 98f))
        render()
        assertEquals("Bergen", state.stringState("stop").value)
    }

    @Test
    fun tableReversesTheActiveColumnAndResetsDirectionForANewColumn() = show(Sample.FareTable) {
        val sort = state.intState("sort")
        assertEquals(0, sort.value)
        for ((column, x) in listOf(88, 205, 284).withIndex()) {
            if (column != 0) tap(x, 42)
            assertEquals(column * 2, sort.value)
            tap(x, 42)
            assertEquals(column * 2 + 1, sort.value)
        }
    }

    @Test
    fun editingAndClearingTheTagRecalculatesBothLabels() = show(Sample.LuggageTag) {
        state.stringState("destination").value = "Voss"
        render()
        assertEquals("VOS", state.stringState("code").value)
        assertEquals("4 / 12", state.stringState("length").value)
        tap(278, 70)
        assertEquals("", state.stringState("code").value)
        assertEquals("0 / 12", state.stringState("length").value)
    }

    @Test
    fun clockUsesTheProvidedTimeAndOffset() {
        val clock = object : Clock {
            override fun now() = Instant.parse("2026-05-03T23:07:04Z")
        }
        val player = RemotePlayerState(CoreDocument.decode(stationClock()), clock, { 3600 })
        player.toggleClock()
        assertEquals("00:07:04", player.stringState("time").value)
        assertEquals("Resume", player.stringState("button").value)
        player.toggleClock()
        assertEquals("Pause", player.stringState("button").value)
    }

    @Test
    fun propertyChangesUpdateTheVehicleAndOnlyVibrateOnce() = show(Sample.Transit) {
        tap(173, 210)
        tap(173, 210)
        assertEquals("FERRY", state.stringState("vehicle").value)
        assertEquals(1, vibrations)
        tap(277, 210)
        assertEquals("BUS", state.stringState("vehicle").value)
        assertEquals(2, vibrations)
    }

    @Test
    fun packedWeightsReachTheHost() = show(Sample.Packing) {
        tap(80, 115)
        tap(170, 115)
        assertEquals("12 kg", state.stringState("weight").value)
        tap(171, 208)
        assertEquals("Last weighing · 2 of 3 packed · 12 kg", playback.status)
        tap(80, 115)
        assertEquals("9 kg", state.stringState("weight").value)
    }

    @Test
    fun steppingThroughAllStopsWrapsAtTheTerminus() = show(Sample.Journey) {
        repeat(5) { tap(254, 202) }
        assertEquals("Headland", state.stringState("station").value)
        assertEquals("0 min left", state.stringState("remaining").value)
        tap(254, 202)
        assertEquals("Harbour", state.stringState("station").value)
        assertEquals("75 min left", state.stringState("remaining").value)
    }

    @Test
    fun onlyTheBuiltInBeaconGetsTheTrustedShaderHost() = show(Sample.Beacon) {
        tap(278, 208)
        assertEquals("500 lux", state.stringState("reading").value)
        assertTrue(playback.host.trustedContent)
        val imported = ImportedDocument("copy.rc", state.document)
        assertFalse(GalleryPlayback(imported, state) {}.host.trustedContent)
    }

    @Test
    fun themesAreLocalToTheSign() = show(Sample.Wayfinding) {
        assertEquals(false, playback.night)
        tap(268, 35)
        assertEquals(true, playback.night)
        tap(268, 35)
        assertEquals(false, playback.night)
    }

    @Test
    fun arrowEventsOperateTheSignalAndLeaveOtherKeysAlone() = show(Sample.Semaphore) {
        val component = state.document.inspect().components.first { it.layout == "Column" }
        fun press(code: Int) = state.sendEvent(component.id, 2, 0x101, floatArrayOf(code.toFloat()))
        assertEquals(0, press(25))
        assertEquals(1, press(22))
        assertEquals("Clear", state.stringState("signal").value)
        assertEquals(-45f, state.floatState("angle").value)
        assertEquals(1, press(21))
        assertEquals("Stop", state.stringState("signal").value)
    }

    @Test
    fun mapButtonsChangeTheTransform() = show(Sample.Contours) {
        tap(295, 128)
        tap(295, 186)
        assertEquals(1.25f, state.floatState("scale").value)
        assertEquals(30f, state.floatState("heading").value)
        tap(295, 65)
        assertEquals(1f, state.floatState("scale").value)
    }

    @Test
    fun chimeUsesTheRequestedChannelAndEmbeddedSample() = show(Sample.Chime) {
        tap(74, 120)
        assertEquals("262 Hz   /   left   /   2044 B", state.stringState("request").value)
        tap(267, 120)
        assertEquals("392 Hz   /   right   /   2044 B", state.stringState("request").value)
    }

    @Test
    fun imageAttributesSupplyThePostcardCaption() = show(Sample.Postcard) {
        assertEquals("120 x 46 px", state.stringState("dimensions").value)
        assertTrue(state.booleanState("expanded").value)
        tap(172, 205)
        assertFalse(state.booleanState("expanded").value)
    }

    @Test
    fun animatedDocumentsUseThePlayerClockAndMeshOperations() {
        val crystal = RemotePlayerState(CoreDocument.decode(crystal()))
        crystal.updateTime(Instant.fromEpochMilliseconds(0), 2f)
        assertEquals(1.6f, crystal.floatState("turn").value)
        val water = RemotePlayerState(CoreDocument.decode(tide()))
        water.updateTime(Instant.fromEpochMilliseconds(0), 0f)
        assertEquals(0.5f, water.floatState("phase").value)
        val snow = CoreDocument.decode(snowfall()).inspect()
        assertTrue(Rc.ParticleLoop.code in snow.operations)
        assertTrue(Rc.DrawMesh.code in snow.operations)
    }

    @Test
    fun chargeStaysWithinTheBatteryRange() = show(Sample.Charge) {
        val level = state.floatState("charge")
        assertEquals(60f, level.value)
        repeat(3) { tap(240, 207) }
        assertEquals(100f, level.value)
        repeat(6) { tap(98, 207) }
        assertEquals(0f, level.value)
    }

    @Test
    fun planetUsesATexturedSurfaceAndAMoon() {
        val operations = CoreDocument.decode(planet()).inspect().operations
        assertTrue(Rc.Texture.code in operations)
        assertTrue(Rc.Surface3D.code in operations)
        assertTrue(Rc.Primitive.code in operations)
        assertEquals(2, operations[Rc.Draw3D.code])
    }

    @Test
    fun circularTextRemainsOptInForImports() = runBlocking {
        val doc = Sample.Postmark.decode()
        assertTrue(Rc.CircleText.code in doc.inspect().operations)
        assertFailsWith<DocumentException> { decodeImport("copy.rc") { postmark() } }
        Unit
    }
}
