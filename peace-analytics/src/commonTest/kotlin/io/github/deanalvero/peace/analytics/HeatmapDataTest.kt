package io.github.deanalvero.peace.analytics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.github.deanalvero.peace.analytics.internal.HeatGrid
import io.github.deanalvero.peace.analytics.internal.at
import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.LogEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeatmapDataTest {
    private val timetable = session(
        0L to payload,
        0L to opened("timetable"),
        0L to stack("departures"),
        10L to tap("/a"),
        20L to stack("departures", "arrivals"),
        30L to tap("/b", responds = false),
        40L to tap("/c"),
        50L to stack("departures"),
        60L to tap("/d"),
        70L to LogEntry.Closed,
        id = "first"
    )
    private val packing = session(0L to payload, 0L to opened("packing"), 5L to tap("/e"), id = "second")
    private val logs = listOf(timetable, packing)

    private fun paths(query: HeatmapQuery) = logs.heatmap(query)?.taps?.map { it.component.path }

    @Test
    fun screensListTheRoutesThatWereVisited() {
        assertEquals(
            listOf(HeatmapScreen("timetable", listOf("departures", "arrivals")), HeatmapScreen("packing", emptyList())),
            logs.heatmapScreens()
        )
    }

    @Test
    fun queriesSelectTapsByScreenRouteAndResponse() {
        assertEquals(listOf("/a", "/d"), paths(HeatmapQuery()))
        assertEquals(3, logs.heatmap()?.excludedTaps)
        assertEquals(listOf("/a", "/d"), paths(HeatmapQuery("timetable", "departures")))
        assertEquals(listOf("/b"), paths(HeatmapQuery("timetable", "arrivals", HeatmapTaps.NotResponding)))
        assertEquals(listOf("/e"), paths(HeatmapQuery("packing")))
        assertNull(paths(HeatmapQuery("unknown")))
    }

    @Test
    fun theBackdropShowsTheChosenRouteOnTheMostCommonSize() {
        val large = phone.copy(width = 800, height = 600)
        val sizes = listOf(phone, large, large).mapIndexed { index, environment ->
            session(0L to payload, 0L to opened("a", environment), 9L to tap("/x"), id = "$index")
        }
        val data = assertNotNull(sizes.heatmap(HeatmapQuery("a")))
        assertEquals(2, data.sessions)
        assertEquals(1, data.excludedTaps)
        assertEquals(large, data.opened.environment)
        val arrivals = assertNotNull(logs.heatmap(HeatmapQuery("timetable", "arrivals")))
        assertEquals(stack("departures", "arrivals"), arrivals.navigation)
        assertEquals(1, arrivals.notResponding)
    }

    @Test
    fun textAndIdsDoNotAffectMatching() {
        val key = ComponentKey("Row", 10, "/Root[0]/Column[1]/Row[2]", role = "Checkbox")
        assertTrue(key.matcher(anyRow = false)(key.copy(id = 99)))
        assertFalse(key.matcher(anyRow = false)(key.copy(path = "/Root[0]/Column[1]/Row[3]")))
        assertFalse(key.matcher(anyRow = false)(key.copy(role = null)))
    }

    @Test
    fun mergingRowsJoinsListItemsButNotTabs() {
        fun merges(a: String, b: String, scopeA: String = "", scopeB: String = ""): Boolean {
            val first = ComponentKey("Text", 1, a, scope = scopeA)
            return first.matcher(anyRow = true)(ComponentKey("Text", 2, b, scope = scopeB))
        }
        assertTrue(merges("/Column[1]/Row[0]/Text[1]", "/Column[1]/Row[7]/Text[1]"))
        assertFalse(merges("/Column[1]/Row[0]/Text[1]", "/Column[1]/Row[7]/Text[0]"))
        assertFalse(merges("/Column[0]/Column[0]/Row[0]", "/Column[0]/Column[1]/Row[0]"))
        assertFalse(merges("/Row[0]/Box[0]", "/Row[0]/Box[1]"))
        assertTrue(merges("/Column[0]/Row[0]", "/Column[0]/Row[0]", "12:0", "12:5"))
        assertFalse(merges("/Column[0]/Row[0]", "/Column[0]/Row[0]", "12", "13"))
    }

    @Test
    fun densityPeaksWhereTapsCluster() {
        val grid = HeatGrid(200, 100, listOf(Offset(50f, 50f), Offset(52f, 50f), Offset(150f, 50f)), radius = 8f)
        fun at(x: Int, y: Int) = grid[x * grid.columns / 200, y * grid.rows / 100]
        assertTrue(at(51, 50) > 0.95f)
        assertTrue(at(150, 50) in 0.4f..0.6f)
        assertEquals(0f, at(100, 90))
        assertEquals(0f, HeatGrid(10, 10, emptyList(), 4f)[0, 0])
        assertEquals(1f, (0 until grid.rows).maxOf { row -> (0 until grid.columns).maxOf { grid[it, row] } })
    }

    @Test
    fun theRampRunsFromLightToDark() {
        val ramp = HeatmapDefaults.Ramp
        assertEquals(ramp.first(), ramp.at(0f))
        assertEquals(ramp.last(), ramp.at(1f))
        fun Color.brightness() = red + green + blue
        val steps = (0..10).map { ramp.at(it / 10f).brightness() }
        assertEquals(steps.sortedDescending(), steps)
    }
}
