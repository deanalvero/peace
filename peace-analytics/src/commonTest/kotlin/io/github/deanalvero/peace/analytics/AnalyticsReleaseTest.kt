package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.MemoryLogger
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import io.github.deanalvero.peace.session.toLogFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AnalyticsReleaseTest {
    private fun importState(change: LogEntry.State) =
        readLogFile(listOf(session(0L to payload, 0L to opened(), 1L to change)).toLogFile())

    @Test
    fun scrollValuesAreCheckedBeforePlayback() {
        val invalid = LogEntry.State(StateTarget(StateKind.Scroll, 0), LogValue.TextValue("unknown"))
        assertFailsWith<LogFileException> { importState(invalid) }
    }

    @Test
    fun navigationValuesAreCheckedBeforePlayback() {
        val invalid = LogEntry.State(StateTarget(StateKind.Plugin, 1, "stack"), LogValue.IntValue(2))
        assertFailsWith<LogFileException> { importState(invalid) }
    }

    @Test
    fun unrepresentableConstraintPairsAreRejectedAtImport() {
        val environment = phone.copy(width = 32_768, height = 32_768)
        val file = listOf(session(0L to payload, 0L to opened("store", environment))).toLogFile()

        assertFailsWith<LogFileException> { readLogFile(file) }
    }

    @Test
    fun aTapAfterResizeUsesTheNewViewport() {
        val wide = phone.copy(width = 720, height = 480)
        val log = session(
            0L to payload, 0L to opened("store"),
            100L to LogEntry.Resized(wide), 101L to stack("cart"), 120L to tap("/bar")
        )
        val data = requireNotNull(listOf(log).heatmap(HeatmapQuery("store", "cart")))
        assertEquals(wide, data.opened.environment)
    }

    @Test
    fun rotationSplitsOtherwiseIdenticalCompactLayouts() {
        val portrait = phone.copy(width = phone.height, height = phone.width)
        val log = session(
            0L to payload, 0L to opened("store"), 1L to tap("/bar"),
            2L to LogEntry.Resized(portrait), 3L to tap("/button")
        )
        val map = requireNotNull(listOf(log).heatmap())
        assertEquals(1, map.taps.size)
        assertEquals(1, map.excludedTaps)
    }

    @Test
    fun incompatibleLayoutsDoNotContributeToTheSameBackdrop() {
        val changed = LogEntry.Payload("new", "different-structure", ticket)
        val visits = listOf(
            session(0L to payload, 1L to opened("home"), 2L to tap("/button"), id = "a"),
            session(0L to payload, 1L to opened("home"), 2L to tap("/button"), id = "b"),
            session(0L to changed, 1L to opened("home").copy(payload = changed.hash),
                2L to tap("/button"), id = "c")
        )
        val map = requireNotNull(visits.heatmap(HeatmapQuery("home")))
        assertEquals(2, map.taps.size)
        assertEquals(2, map.sessions)
    }

    @Test
    fun theSmallestAcceptedMemoryLogIsExportable() {
        val logger = try {
            MemoryLogger(maxRecords = 1)
        } catch (_: IllegalArgumentException) {
            return
        }
        session(0L to payload, 1L to opened()).records.forEach(logger::log)
        val logs = logger.sessions()
        assertTrue(logs.all { log -> log.records.any { it.entry is LogEntry.Opened } })
        readLogFile(logs.toLogFile())
    }

    @Test
    fun byteLimitCannotLeaveAnUnopenableSession() {
        val logger = MemoryLogger(maxBytes = 400L)
        session(0L to payload, 1L to opened()).records.forEach(logger::log)
        assertTrue(logger.sessions().isEmpty())
        assertTrue(logger.droppedRecords > 0L)
        assertTrue(readLogFile(logger.sessions().toLogFile()).isEmpty())
    }

    @Test
    fun aNestedStackDoesNotReplaceTheRootRoute() {
        val nested = stack("details").copy(target = StateTarget(StateKind.Plugin, 5, "stack", "child"))
        val log = session(
            0L to payload, 0L to opened("store"), 1L to stack("cart"), 2L to nested, 3L to tap("/button")
        )
        val query = HeatmapQuery(screen = "store", route = "cart")
        assertEquals(1, listOf(log).heatmap(query)?.taps?.size)
        val childQuery = query.copy(route = "details", navigationTarget = nested.target)
        assertEquals(1, listOf(log).heatmap(childQuery)?.taps?.size)
    }

    @Test
    fun malformedCoordinatesAndTinyDensityAreRejected() {
        val badTap = session(0L to payload, 0L to opened(), 1L to tap("/row", u = Float.NaN))
        val badSize = session(0L to payload, 0L to opened(environment = phone.copy(density = 0.001f)))
        for (log in listOf(badTap, badSize)) {
            assertFailsWith<LogFileException> { readLogFile(listOf(log).toLogFile()) }
        }
    }
}
