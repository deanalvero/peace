package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import io.github.deanalvero.peace.analytics.Heatmap
import io.github.deanalvero.peace.analytics.HeatmapQuery
import io.github.deanalvero.peace.analytics.HeatmapState
import io.github.deanalvero.peace.analytics.HeatmapTaps
import io.github.deanalvero.peace.analytics.heatmap
import io.github.deanalvero.peace.analytics.readLogFile
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.toLogFile
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.junit.Rule

class HeatmapTest {
    @get:Rule
    val uiThread = UiThreadRule()

    private class HeatmapStage(
        logs: List<SessionLog>,
        query: HeatmapQuery,
        private val width: Int = 400,
        height: Int = 1100,
        showText: Boolean = true
    ) : AutoCloseable {
        val state = HeatmapState(checkNotNull(logs.heatmap(query))).also { it.showText = showText }
        private var time = 0L
        private val dispatcher = StageDispatcher()
        private val scene = ImageComposeScene(width, height, coroutineContext = dispatcher) {
            Heatmap(state, Modifier.verticalScroll(rememberScrollState()), replayComponents, SampleImages, rcResolver = fareDocuments)
        }

        val isIdle: Boolean
            get() {
                dispatcher.run()
                return !scene.hasInvalidations()
            }

        fun pixels(): IntArray {
            var ready = 0
            while (ready < 5) {
                check(time < MaxFrames) { "The heatmap never became ready" }
                dispatcher.run()
                scene.render(++time * 50_000_000L).close()
                Thread.sleep(10)
                ready = if (state.isReady) ready + 1 else 0
            }
            return scene.render(++time * 50_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    IntArray(bitmap.width * bitmap.height) { bitmap.getColor(it % bitmap.width, it / bitmap.width) }
                }
            }
        }

        fun hottest(): List<Offset> {
            val pixels = pixels()
            val dark = pixels.indices.filter { heat(pixels[it]) && brightness(pixels[it]) < 260 }
            val spots = mutableListOf<MutableList<Offset>>()
            for (index in dark) {
                val point = Offset((index % width).toFloat(), (index / width).toFloat())
                val spot = spots.firstOrNull { (it.first() - point).getDistance() < 40 }
                if (spot == null) spots += mutableListOf(point) else spot += point
            }
            return spots.map { spot -> spot.reduce(Offset::plus) / spot.size.toFloat() }
        }

        private fun heat(color: Int) = (color shr 16 and 0xff) - (color and 0xff) > 60

        private fun brightness(color: Int) = (color shr 16 and 0xff) + (color shr 8 and 0xff) + (color and 0xff)

        override fun close() = scene.close()

        private companion object {
            const val MaxFrames = 2_000L
        }
    }

    private val sizes = listOf(344 to 640, 390 to 780, 412 to 860, 344 to 640)

    private fun record(bytes: ByteArray, actions: SessionStage.() -> Unit): List<SessionLog> = sizes.flatMap { (width, height) ->
        SessionStage(bytes, "screen", width = width, height = height).use {
            it.settle()
            it.actions()
            readLogFile(it.logger.sessions().toLogFile())
        }
    }

    private fun assertNear(expected: Offset, actual: Offset) =
        assertTrue(abs(expected.x - actual.x) < 6 && abs(expected.y - actual.y) < 6, "expected $expected but was $actual")

    @Test
    fun tapsFromEveryScreenSizeLandOnTheSameTab() {
        val logs = record(timetable()) { tap("Arrivals") }
        HeatmapStage(logs, HeatmapQuery("screen", "departures"), height = 700).use { stage ->
            val expected = SessionStage(timetable(), width = 344, height = 640).use {
                it.settle()
                it.nodes().getValue("Arrivals").parent!!.boundsInRoot.center
            }
            assertNear(expected, stage.hottest().single())
            assertEquals(0, stage.state.notShown)
            assertEquals(4, stage.state.data.sessions)
        }
    }

    @Test
    fun everyListRowIsVisibleWhenExpanded() {
        val logs = record(packingAssistant()) {
            tap("Passport")
            drag(Offset(170f, 480f), Offset(170f, 100f))
            tap("Book")
        }
        HeatmapStage(logs, HeatmapQuery("screen")).use { stage ->
            assertEquals(2, stage.hottest().size)
            assertEquals(0, stage.state.notShown)
            stage.state.expanded = false
            assertEquals(1, stage.hottest().size)
            assertEquals(4, stage.state.notShown)
        }
        HeatmapStage(logs, HeatmapQuery("screen", mergeRows = true)).use { stage ->
            assertEquals(1, stage.hottest().size)
            assertEquals(0, stage.state.notShown)
        }
    }

    @Test
    fun tapsWithNoResponseCanBeShownAlone() {
        val logs = record(timetable()) {
            tap("Myrdal")
            tap("Arrivals")
        }
        val query = HeatmapQuery("screen", "departures")
        assertEquals(8, logs.heatmap(query)?.taps?.size)
        HeatmapStage(logs, query.copy(taps = HeatmapTaps.NotResponding), height = 700).use { stage ->
            val row = SessionStage(timetable(), width = 344, height = 640).use {
                it.settle()
                it.point("Myrdal")
            }
            assertNear(row, stage.hottest().single())
        }
    }

    private fun greeting(name: String): ByteArray = document("Greeting", layout = true) {
        root {
            container(Rc.Column, gap = 20, modifiers = {
                fill()
                height(248)
                background(cream)
                padding(20, 20)
            }) {
                label(text("Hello, $name"), 24, 700, ink)
                container(Rc.Box, modifiers = {
                    fill()
                    height(60)
                    background(mint)
                    click(text("Open")) { op(Rc.Host, 1) }
                }) { label(text("Open $name’s ticket"), 16, 600, ink) }
            }
        }
    }

    @Test
    fun personalisedTextSharesOneHeatmap() {
        val logs = listOf("Bob", "John").flatMap { name ->
            SessionStage(greeting(name), "greeting").use {
                it.settle()
                it.tap("Open $name’s ticket")
                readLogFile(it.logger.sessions().toLogFile())
            }
        }
        val singleRevision = checkNotNull(logs.heatmap(HeatmapQuery("greeting")))
        assertEquals(1, singleRevision.sessions)
        assertEquals(1, singleRevision.excludedTaps)
        HeatmapStage(logs, HeatmapQuery("greeting", mergeRevisions = true), height = 300).use { stage ->
            assertEquals(1, stage.hottest().size)
            assertEquals(2, stage.state.data.taps.size)
            assertEquals(0, stage.state.notShown)
            assertEquals(2, stage.state.data.sessions)
        }
    }

    @Test
    fun tapsInsideNestedDocumentsAreShown() {
        val logs = record(fares()) { tap("First class") }
        assertTrue(logs.heatmap()!!.taps.all { it.component.scope.isNotEmpty() })
        HeatmapStage(logs, HeatmapQuery("screen"), height = 300).use { stage ->
            assertEquals(1, stage.hottest().size)
            assertEquals(0, stage.state.notShown)
        }
    }

    @Test
    fun aFinishedHeatmapStopsDrawing() {
        val logs = record(timetable()) { tap("Arrivals") }
        HeatmapStage(logs, HeatmapQuery("screen", "departures"), height = 700).use { stage ->
            stage.pixels()
            assertTrue(stage.isIdle)
        }
    }

    @Test
    fun hiddenTextLosesItsLettersButKeepsTheLayout() {
        val logs = record(packingAssistant()) { tap("Reset list") }
        fun backdrop(showText: Boolean) = HeatmapStage(logs, HeatmapQuery("screen"), showText = showText).use { it.pixels() }
        fun IntArray.brightness(x: Int, y: Int) = this[y * 400 + x] and 0xff
        fun IntArray.edges(y: Int) = (40 until 200).count { abs(brightness(it, y) - brightness(it + 1, y)) > 12 }
        val visible = backdrop(showText = true)
        val hidden = backdrop(showText = false)
        assertTrue((44..68).maxOf { visible.edges(it) } > 30)
        assertEquals(0, (44..68).maxOf { hidden.edges(it) })
        for (pixels in listOf(visible, hidden)) {
            assertTrue(pixels.brightness(300, 211) - pixels.brightness(300, 20) > 60)
        }
    }
}
