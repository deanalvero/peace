package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.analytics.SessionControls
import io.github.deanalvero.peace.analytics.SessionControlsDefaults
import io.github.deanalvero.peace.analytics.SessionPlayer
import io.github.deanalvero.peace.analytics.rememberSessionReplayState
import io.github.deanalvero.peace.components.peaceComponents
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.SessionLog
import kotlin.time.Duration.Companion.milliseconds

internal val replayComponents = lookoutComponents + peaceComponents()

internal fun screenTitle(screen: String): String = Sample.entries.firstOrNull { it.slug == screen }?.title ?: screen

private val SessionLog.title: String
    get() = screens.joinToString(transform = ::screenTitle).ifEmpty { "Untitled screen" }

private val SessionLog.summary: String
    get() {
        val length = records.last().elapsedMillis.milliseconds.toComponents { minutes, seconds, _ ->
            "$minutes:${seconds.toString().padStart(2, '0')}"
        }
        return "$length   /   ${counted(records.count { it.entry is LogEntry.Tap }, "tap")}"
    }

internal fun counted(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

@Composable
internal fun AnalyticsScreen(model: AnalyticsModel, pick: (multiple: Boolean) -> Unit, back: () -> Unit) {
    val tool = model.tool
    val selected = model.selected
    Column(Modifier.fillMaxSize()) {
        AnalyticsBar(selected?.title ?: tool?.title ?: SessionAnalyticsTitle, back)
        when {
            tool == null -> AnalyticsPage { ToolChooser(model::choose) }
            selected != null -> key(selected) { ReplayPane(selected) }
            tool == AnalyticsTool.Heatmaps && model.sessions.isNotEmpty() -> HeatmapPane(model.sessions)
            else -> AnalyticsPage {
                LogChooser(model, tool, pick)
                SessionChooser(model.sessions, model::select)
            }
        }
    }
}

@Composable
private fun AnalyticsBar(title: String, back: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color.White).padding(10.dp, 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = back) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
    HorizontalDivider(color = rule)
}

@Composable
private fun AnalyticsPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
private fun ToolChooser(choose: (AnalyticsTool) -> Unit) {
    Text(
        "Open a full-screen app, use it, then choose Download logs. Bring the file here to see what happened.",
        color = secondary, style = MaterialTheme.typography.bodyLarge
    )
    for (tool in AnalyticsTool.entries) {
        AnalyticsCard(tool.title, tool.description) { choose(tool) }
    }
}

@Composable
private fun LogChooser(model: AnalyticsModel, tool: AnalyticsTool, pick: (multiple: Boolean) -> Unit) {
    Text(tool.description, color = secondary, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { pick(tool.several) }, enabled = !model.loading, shape = RoundedCornerShape(12.dp)) {
            Text(if (model.loading) "Opening…" else if (tool.several) "Open log files" else "Open log file")
        }
        OutlinedButton(
            onClick = model::useRecordings,
            enabled = !model.loading && model.hasRecordings,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Use this visit’s recordings")
        }
    }
    Text("Files stay on this device.", color = secondary, style = MaterialTheme.typography.bodySmall)
    model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun SessionChooser(sessions: List<SessionLog>, select: (SessionLog) -> Unit) {
    if (sessions.isEmpty()) return
    Text("Choose a session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    sessions.forEachIndexed { index, session ->
        AnalyticsCard("${index + 1}.  ${session.title}", session.summary) { select(session) }
    }
}

@Composable
private fun AnalyticsCard(title: String, description: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = pine)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, color = secondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ReplayPane(session: SessionLog) {
    val replay = rememberSessionReplayState(session)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            SessionPlayer(
                replay,
                customSupport = replayComponents,
                bitmapLoader = SampleImages,
                rcResolver = fareDocuments
            )
        }
        SessionControls(
            replay,
            Modifier.background(Color.White).widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 8.dp),
            SessionControlsDefaults.colors(content = pine, track = rule)
        )
    }
}
