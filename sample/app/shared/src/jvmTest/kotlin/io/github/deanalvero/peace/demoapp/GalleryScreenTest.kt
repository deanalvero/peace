package io.github.deanalvero.peace.demoapp

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsProperties
import io.github.deanalvero.peace.RemotePlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule

class GalleryScreenTest {
    @get:Rule
    val uiThread = UiThreadRule()

    @Test
    fun sectionsSeparateBasePlaybackFromComponentsAndApps() = runBlocking {
        assertEquals(
            listOf("Remote Compose components", "Custom components", "Peace examples", "Full-screen apps"),
            GallerySection.entries.map { it.title }
        )
        assertEquals("Explore navigation and adaptive layouts with these app examples", GallerySection.Apps.description)
        assertEquals(29, GallerySection.Remote.samples.size)
        val samples = GallerySection.entries.flatMap { it.samples }
        assertEquals(Sample.entries.size, samples.size)
        assertEquals(Sample.entries.toSet(), samples.toSet())
        assertEquals(
            setOf(Sample.TopBar, Sample.BottomBar, Sample.Lookout, Sample.Fares),
            GallerySection.Components.samples.toSet()
        )
        assertEquals(
            setOf(Sample.Timetable, Sample.IslandGuide, Sample.TicketOffice, Sample.PackingAssistant),
            GallerySection.Apps.samples.toSet()
        )
        for (sample in samples) {
            val playback = GalleryPlayback(sample, RemotePlayerState(sample.decode())) {}
            val requiresPlugin = sample.section == GallerySection.Components || sample.integration == Integration.Navigation
            assertEquals(requiresPlugin, playback.customSupport != null, sample.name)
        }
    }

    @Test
    fun backReturnsToTheActiveCollectionOrHome() {
        val gallery = GalleryModel()
        gallery.browse(GallerySection.Components)
        gallery.show(Sample.Lookout)
        gallery.back(dual = false)
        assertEquals(GalleryScreen.Catalogue(Sample.Lookout), gallery.screen)
        gallery.back(dual = false)
        assertEquals(GalleryScreen.Home, gallery.screen)
        gallery.browse(GallerySection.Peace)
        gallery.show(Sample.BarChart)
        gallery.back(dual = true)
        assertEquals(GalleryScreen.Home, gallery.screen)
        gallery.show(decodeImport("ticket.rc") { ticketOffice() })
        gallery.back(dual = false)
        assertEquals(GalleryScreen.Home, gallery.screen)
    }

    @Test
    fun landscapeAppCanScrollWhileTheBarStaysVisible() {
        GalleryStage(720, 320).use { screen ->
            screen.gallery.show(Sample.Timetable)
            screen.render()
            val nodes = screen.nodes()
            var node = nodes["TO"]
            while (node != null && SemanticsProperties.VerticalScrollAxisRange !in node.config) {
                node = node.parent
            }
            val scroll = checkNotNull(node).config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue(scroll.maxValue() > 0f)
            screen.tap("Arrivals")
            assertTrue("FROM" in screen.nodes())
        }
    }

    @Test
    fun homeOpensOnlyTheChosenSectionAndKeepsImportAvailable() {
        GalleryStage(390, 800).use { screen ->
            screen.render()
            screen.tap("Import .rc")
            assertTrue(screen.picked)
            screen.tap("Remote Compose components")
            assertTrue("List item" in screen.nodes())
            assertFalse("Rail pass" in screen.nodes())
            screen.tap("Switch")
            screen.tap("Quiet mode")
            assertTrue("On" in screen.nodes())
            screen.tap("Export .rc")
            assertEquals(Sample.Switch, screen.exported?.sample)
            screen.tap("Creator")
            screen.tap("Controls")
            assertTrue("RemoteControls.kt" in screen.nodes())
            screen.tap("‹   Examples")
            screen.tap("Back to gallery")
            screen.tap("Peace examples")
            assertTrue("Rail pass" in screen.nodes())
            assertFalse("Lookout" in screen.nodes())
            screen.tap("Back to gallery")
            screen.tap("Custom components")
            assertTrue("Top app bar" in screen.nodes())
            assertFalse("Rail timetable" in screen.nodes())
            screen.tap("Navigation bar")
            assertTrue("Oslo" in screen.nodes())
        }
    }

    @Test
    fun packingProgressSurvivesTheFullScreenPreviewRoundTrip() {
        GalleryStage(390, 800).use { screen ->
            screen.render()
            screen.tap("Full-screen apps")
            screen.tap("Packing assistant")
            screen.tap("Passport")
            assertTrue("1 of 10 packed" in screen.nodes())
            screen.tap("Exit full screen")
            assertTrue("1 of 10 packed" in screen.nodes())
            screen.tap("Open full screen")
            screen.tap("Reset list")
            assertTrue("0 of 10 packed" in screen.nodes())
        }
    }

    @Test
    fun compactAppReturnsToTheActivePageAfterInspectingIt() {
        GalleryStage(360, 680).use { screen ->
            screen.render()
            screen.tap("Full-screen apps")
            screen.tap("Ticket office")
            screen.tap("View seat")
            screen.tap("Exit full screen")
            assertTrue("Seat reservation" in screen.nodes())
            screen.tap("Open full screen")
            screen.tap("Baggage rules")
            screen.tap("Back")
            assertTrue("Seat reservation" in screen.nodes())
        }
    }

    @Test
    fun officialTabKeepsItsRendererWhenExpanded() {
        var opened = 0
        val official = OfficialRenderer { _, client, _ ->
            assertEquals(Integration.Navigation, client.integration)
            opened++
            return@OfficialRenderer { modifier, _ -> Text("Comparison", modifier) }
        }
        GalleryStage(390, 800, official).use { screen ->
            screen.gallery.show(Sample.TicketOffice)
            screen.render()
            screen.tap("Exit full screen")
            screen.tap("Official")
            screen.tap("Open full screen")
            assertTrue("Comparison" in screen.nodes())
            assertFalse("Export .rc" in screen.nodes())
            screen.tap("Exit full screen")
            assertTrue("Comparison" in screen.nodes())
            assertEquals(1, opened)
        }
    }

    @Test
    fun recordedAppCanDownloadEverySession() {
        GalleryStage(390, 1200).use { screen ->
            screen.gallery.show(Sample.PackingAssistant)
            screen.render()
            assertTrue("Recording" in screen.nodes())
            assertFalse("Download logs" in screen.nodes())
            screen.tap("Passport")
            screen.tap("Exit full screen")
            assertFalse("Recording" in screen.nodes())
            screen.tap("Download logs")
            val first = checkNotNull(screen.exported)
            assertEquals("packing-assistant-log.json", first.name)
            assertEquals(1, first.bytes.decodeToString().split("\"type\":\"payload\"").size - 1)
            assertTrue("\"type\":\"tap\"" in first.bytes.decodeToString())
            screen.tap("Reset")
            screen.tap("Download logs")
            assertEquals(2, screen.exported?.bytes?.decodeToString()?.split("\"type\":\"payload\"")?.size?.minus(1))
        }
    }

    @Test
    fun onlyFullScreenAppsAreRecorded() {
        GalleryStage(1100, 720, OfficialRenderer { _, _, _ -> { _, _ -> } }).use { screen ->
            screen.gallery.show(Sample.Switch)
            screen.render()
            assertFalse("Download logs" in screen.nodes())
            assertTrue(screen.gallery.recordings.sessions().isEmpty())
            screen.gallery.show(Sample.Timetable)
            screen.render()
            screen.tap("Exit full screen")
            screen.tap("Official")
            screen.tap("Download logs")
            assertNull(screen.exported)
        }
    }

    @Test
    fun appFillsWindowAndCanReturnToExportAndSource() {
        GalleryStage(1100, 720).use { screen ->
            screen.render()
            screen.tap("Full-screen apps")
            screen.tap("Island guide")
            val nodes = screen.nodes()
            assertTrue("Walks" in nodes)
            assertFalse("Export .rc" in nodes)
            assertTrue(nodes.getValue("Walks").boundsInRoot.right < 120f)
            screen.tap("Water")
            assertTrue("Shell beach" in screen.nodes())
            screen.tap("Exit full screen")
            assertTrue("Shell beach" in screen.nodes())
            assertNull(screen.exported)
            screen.tap("Export .rc")
            assertEquals(Sample.IslandGuide, screen.exported?.sample)
            assertTrue("Creator" in screen.nodes())
            screen.tap("Open full screen")
            assertTrue("Exit full screen" in screen.nodes())
            assertTrue("Shell beach" in screen.nodes())
        }
    }
}
