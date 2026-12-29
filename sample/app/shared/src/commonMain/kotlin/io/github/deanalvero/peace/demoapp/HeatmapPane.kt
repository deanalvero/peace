package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.analytics.Heatmap
import io.github.deanalvero.peace.analytics.HeatmapDefaults
import io.github.deanalvero.peace.analytics.HeatmapLegend
import io.github.deanalvero.peace.analytics.HeatmapQuery
import io.github.deanalvero.peace.analytics.HeatmapState
import io.github.deanalvero.peace.analytics.HeatmapTaps
import io.github.deanalvero.peace.analytics.heatmap
import io.github.deanalvero.peace.analytics.heatmapScreens
import io.github.deanalvero.peace.analytics.rememberHeatmapState
import io.github.deanalvero.peace.session.SessionLog

@Composable
internal fun HeatmapPane(sessions: List<SessionLog>) {
    val screens = remember(sessions) { sessions.heatmapScreens() }
    var screenIndex by rememberSaveable(sessions) { mutableIntStateOf(0) }
    val screen = screens.getOrNull(screenIndex) ?: screens.firstOrNull() ?: return
    var route by rememberSaveable(sessions, screenIndex) { mutableStateOf(screen.routes.firstOrNull()) }
    var onlyUnanswered by rememberSaveable { mutableStateOf(false) }
    var mergeRows by rememberSaveable { mutableStateOf(false) }
    var showText by rememberSaveable { mutableStateOf(false) }
    val query = HeatmapQuery(
        screen = screen.name,
        route = route,
        taps = if (onlyUnanswered) HeatmapTaps.NotResponding else HeatmapTaps.All,
        mergeRows = mergeRows
    )
    val data = remember(sessions, query) { sessions.heatmap(query) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (screens.size > 1) ChipRow {
            screens.forEachIndexed { index, item ->
                Chip(item.name?.let(::screenTitle) ?: "Untitled screen", index == screenIndex) { screenIndex = index }
            }
        }
        if (screen.routes.size > 1) ChipRow {
            for (item in screen.routes) {
                Chip(item.replaceFirstChar { it.uppercase() }, item == route) { route = item }
            }
        }
        ChipRow {
            Chip("No detected handler", onlyUnanswered) { onlyUnanswered = !onlyUnanswered }
            Chip("Merge rows", mergeRows) { mergeRows = !mergeRows }
            Chip("Show text", showText) { showText = !showText }
        }
        if (data != null) {
            val heatmap = rememberHeatmapState(data)
            SideEffect { heatmap.showText = showText }
            Text(heatmap.summary, color = secondary, textAlign = TextAlign.Center)
            Heatmap(
                heatmap,
                customSupport = replayComponents,
                bitmapLoader = SampleImages,
                rcResolver = fareDocuments
            )
            HeatmapLegend(Modifier.padding(top = 8.dp), HeatmapDefaults.colors(content = pine))
        }
    }
}

private val HeatmapState.summary: String
    get() = listOfNotNull(
        counted(data.sessions, "session"),
        counted(data.taps.size, "tap"),
        data.notResponding.takeIf { it > 0 }?.let { "$it without a detected handler" },
        data.excludedTaps.takeIf { it > 0 }?.let { "$it in other layouts" },
        notShown.takeIf { it > 0 }?.let { "$it not shown" }
    ).joinToString("   /   ")

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        content()
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, label = { Text(label) })
}
