package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.geometry.Offset
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.RecorderOptions
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.TouchPhase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule

class SessionRecordingTest {
    @get:Rule
    val uiThread = UiThreadRule()

    private val SessionStage.stacks: List<List<String>>
        get() = entries.filterIsInstance<LogEntry.State>().filter { it.target.kind == StateKind.Plugin }
            .map { assertIs<LogValue.TextListValue>(it.value).items }

    @Test
    fun timetableLogsTabsBackAndTapsThatDoNothing() = SessionStage(timetable(), "rail-timetable").use { stage ->
        stage.settle()
        assertIs<LogEntry.Payload>(stage.entries.first())
        val opened = assertIs<LogEntry.Opened>(stage.entries[1])
        assertEquals("rail-timetable", opened.screen)
        assertEquals(344 to 496, opened.environment.width to opened.environment.height)
        stage.tap("Arrivals")
        stage.tap("Back")
        stage.tap("Myrdal")
        val (tab, back, row) = stage.taps
        assertEquals("peace:navigation-item", tab.component.type)
        assertTrue(tab.responds)
        assertEquals("peace:top-app-bar" to "back", back.component.type to back.component.part)
        assertTrue(back.responds)
        assertFalse(row.responds)
        assertEquals(
            listOf(listOf("departures"), listOf("departures", "arrivals"), listOf("departures")),
            stage.stacks
        )
        val arrivals = LogValue.TextListValue(listOf("departures", "arrivals"))
        val change = stage.entries.indexOfFirst { it is LogEntry.State && it.value == arrivals }
        assertTrue(stage.entries.indexOf(tab) < change)
    }

    @Test
    fun navigationRailItemsAreIdentifiedOnLargeScreens() =
        SessionStage(islandGuide(), width = 800, height = 700).use { stage ->
            stage.settle()
            stage.tap("Water")
            assertEquals("peace:navigation-item", stage.taps.single().component.type)
            assertEquals(listOf("walks", "water"), stage.stacks.last())
        }

    @Test
    fun ticketOfficeButtonsRespond() = SessionStage(ticketOffice()).use { stage ->
        stage.settle()
        stage.tap("View seat")
        assertEquals("peace:navigate", stage.taps.single().component.type)
        assertTrue(stage.taps.single().responds)
    }

    @Test
    fun packingAssistantFollowsRowsThroughScrolling() = SessionStage(packingAssistant()).use { stage ->
        stage.settle()
        stage.tap("Passport")
        stage.drag(Offset(170f, 480f), Offset(170f, 240f))
        stage.tap("Book")
        assertEquals(2, stage.taps.size)
        val (first, last) = stage.taps.map { it.component }
        assertEquals("Row", first.type)
        assertEquals("Checkbox", first.role)
        assertTrue(first.path.endsWith("/Row[0]"), first.path)
        assertTrue(last.path.endsWith("/Row[9]"), last.path)
        val scrolls = stage.entries.filterIsInstance<LogEntry.State>().filter { it.target.kind == StateKind.Scroll }
        assertTrue(assertIs<LogValue.IntValue>(scrolls.last().value).value > 100)
        val phases = stage.entries.filterIsInstance<LogEntry.Touch>().map { it.phase }
        assertEquals(3, phases.count { it == TouchPhase.Down })
        assertEquals(3, phases.count { it == TouchPhase.Up })
        assertTrue(TouchPhase.Move in phases)
    }

    @Test
    fun holdingARowIsALongPress() = SessionStage(packingAssistant()).use { stage ->
        stage.settle()
        stage.tap(stage.point("Wallet"), holdFrames = 30)
        assertTrue(stage.taps.single().longPress)
    }

    @Test
    fun touchMovesAreLimited() =
        SessionStage(packingAssistant(), options = RecorderOptions(touchMovesPerSecond = 4)).use { stage ->
            stage.settle()
            stage.drag(Offset(170f, 480f), Offset(170f, 240f), steps = 40)
            val moves = stage.entries.count { it is LogEntry.Touch && it.phase == TouchPhase.Move }
            assertEquals(4, moves)
        }

    @Test
    fun nestedDocumentsKeepTheirOwnState() = SessionStage(fares()).use { stage ->
        stage.settle()
        val scopes = stage.entries.filterIsInstance<LogEntry.State>().map { it.target.scope }.toSet()
        assertTrue(scopes.any { it.isNotEmpty() }, "$scopes")
    }

    @Test
    fun recordingNeverChangesThePicture() = runBlocking {
        for (sample in Sample.entries - Sample.Snowfall) {
            val bytes = sample.generate()
            fun picture(recorded: Boolean) = SessionStage(
                bytes, recorded = recorded,
                document = CoreDocument.decode(bytes, allowTextOnCircle = sample == Sample.Postmark)
            ).use {
                it.frames(12)
                it.pixels()
            }
            assertContentEquals(picture(recorded = false), picture(recorded = true), sample.title)
        }
    }

    @Test
    fun aRecordedScreenStopsDrawingWhenNothingHappens() = SessionStage(packingAssistant()).use { stage ->
        stage.settle()
        stage.tap("Passport")
        assertTrue(stage.isIdle)
    }

    @Test
    fun nothingIsRecordedWithoutARecorder() = SessionStage(packingAssistant(), recorded = false).use { stage ->
        stage.settle()
        stage.tap("Passport")
        assertTrue(stage.logger.sessions().isEmpty())
    }
}
