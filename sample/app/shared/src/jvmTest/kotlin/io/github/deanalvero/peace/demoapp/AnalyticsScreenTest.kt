package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.session.toLogFile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule

class AnalyticsScreenTest {
    @get:Rule
    val uiThread = UiThreadRule()

    private fun log(sample: Sample, bytes: ByteArray, actions: SessionStage.() -> Unit): String =
        SessionStage(bytes, sample.slug).use {
            it.settle()
            it.actions()
            it.logger.sessions().toLogFile()
        }

    private val packing by lazy { log(Sample.PackingAssistant, packingAssistant()) { tap("Passport") } }
    private val timetable by lazy { log(Sample.Timetable, timetable()) { tap("Arrivals") } }

    private fun source(name: String, text: String) = LogSource(name) { text }

    private fun GalleryStage.openAnalytics() {
        render()
        tap("Session analytics")
        assertTrue("Session analytics" in nodes())
    }

    @Test
    fun aDownloadedLogOpensInThePlayer() = GalleryStage(390, 1000).use { stage ->
        stage.openAnalytics()
        stage.tap("Replay")
        stage.logs = listOf(source("packing.json", packing))
        stage.tap("Open log file")
        assertEquals(false, stage.askedForSeveral)
        stage.waitFor("Session replay")
        assertTrue("Packing assistant" in stage.nodes())
        assertTrue("Play" in stage.nodes())
        stage.tap("Play")
        assertTrue("Pause" in stage.nodes())
        stage.tap("Pause")
        for (label in listOf("Rewind", "Fast forward", "Stop", "Next event", "Previous event", "Speed 1×", "Loop")) {
            assertTrue(label in stage.nodes(), label)
        }
        stage.tap("Speed 1×")
        assertTrue("Speed 1.5×" in stage.nodes())
        stage.tap("Back")
        assertTrue("Open log file" in stage.nodes())
        stage.tap("Back")
        assertTrue("Replay" in stage.nodes())
        stage.tap("Back")
        assertTrue("Import .rc" in stage.nodes())
    }

    @Test
    fun aFileWithSeveralSessionsAsksWhichToPlay() = GalleryStage(390, 1000).use { stage ->
        stage.openAnalytics()
        stage.tap("Replay")
        stage.logs = listOf(source("a.json", packing), source("b.json", timetable))
        stage.tap("Open log file")
        stage.waitFor("Choose a session")
        stage.tap("2.  Rail timetable")
        assertTrue("Session replay" in stage.nodes())
        stage.tap("Back")
        assertTrue("1.  Packing assistant" in stage.nodes())
    }

    @Test
    fun badFilesShowTheirNameAndTheReason() = GalleryStage(390, 1000).use { stage ->
        stage.openAnalytics()
        stage.tap("Replay")
        stage.logs = listOf(LogSource("notes.json") { "{\"a\":1}" })
        stage.tap("Open log file")
        stage.waitFor("notes.json: This isn't a Peace log.")
        stage.logs = listOf(LogSource("big.json") { throw ImportFailure(LogSizeError) })
        stage.tap("Open log file")
        stage.waitFor(LogSizeError)
    }

    @Test
    fun severalLogsCombineIntoHeatmaps() = GalleryStage(390, 1400).use { stage ->
        stage.openAnalytics()
        stage.tap("Heatmaps")
        stage.logs = listOf(
            source("a.json", packing), source("b.json", timetable), source("c.json", packing)
        )
        stage.tap("Open log files")
        assertEquals(true, stage.askedForSeveral)
        stage.waitFor("Heatmap of 2 taps")
        assertFalse("Arrivals" in stage.nodes())
        stage.tap("Rail timetable")
        stage.waitFor("Heatmap of 1 tap")
        assertTrue("Departures" in stage.nodes())
        stage.tap("Arrivals")
        stage.waitFor("Heatmap of 0 taps")
        stage.tap("Back")
        assertTrue("Open log files" in stage.nodes())
    }

    @Test
    fun recordingsFromThisVisitNeedNoFile() = GalleryStage(390, 1000).use { stage ->
        stage.gallery.show(Sample.PackingAssistant)
        stage.render()
        stage.tap("Passport")
        stage.gallery.home()
        stage.openAnalytics()
        stage.tap("Replay")
        stage.tap("Use this visit’s recordings")
        assertTrue("Session replay" in stage.nodes())
        assertFalse("Recording" in stage.nodes())
    }

    @Test
    fun desktopFilesAreReadAsText() = kotlinx.coroutines.runBlocking {
        val file = File.createTempFile("peace", ".json")
        try {
            file.writeText(packing)
            val source = file.logSource()
            assertEquals(file.name, source.name)
            assertEquals(packing, source.read())
        } finally {
            file.delete()
        }
    }
}
