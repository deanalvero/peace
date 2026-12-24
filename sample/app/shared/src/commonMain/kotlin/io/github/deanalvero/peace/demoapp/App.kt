package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculateThreePaneScaffoldValue
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

internal val pine = Color(ink)
internal val secondary = Color(0xff536865)
internal val rule = Color(0xffdee5df)
private val canvas = Color(0xfff6f8f5)

@Composable
@Preview
fun App(official: OfficialRenderer? = null) {
    MaterialTheme(colorScheme = lightColorScheme(primary = pine, onSurface = pine, surface = canvas)) {
        val gallery = viewModel { GalleryModel() }
        val pick = rememberRcPicker(gallery::open)
        val pickLogs = rememberLogPicker(gallery.analytics::open)
        var exportFailed by remember { mutableStateOf(false) }
        val export = rememberRcExporter { exportFailed = true }
        Surface(Modifier.fillMaxSize()) {
            GalleryContent(gallery, pick, export, official, pickLogs)
        }
        if (exportFailed) {
            AlertDialog(
                onDismissRequest = { exportFailed = false },
                title = { Text("Couldn’t save file") },
                text = { Text("The file could not be saved. Try another location.") },
                confirmButton = { TextButton(onClick = { exportFailed = false }) { Text("Close") } }
            )
        }
        gallery.error?.let { message ->
            AlertDialog(
                onDismissRequest = gallery::dismissError,
                title = { Text("Couldn’t import document") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = gallery::dismissError) { Text("Close") } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun GalleryContent(
    gallery: GalleryModel,
    pick: () -> Unit,
    export: (SampleFile) -> Unit,
    official: OfficialRenderer?,
    pickLogs: (multiple: Boolean) -> Unit = {}
) {
    val logs = remember(gallery, export) { SampleLogs(gallery.recordings, export) }
    val screen = gallery.screen
    val fullScreen = screen is GalleryScreen.FullScreen
    val window = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val directive = if (fullScreen) window.copy(maxHorizontalPartitions = 1) else window
    val dual = directive.maxHorizontalPartitions > 1
    val back = { gallery.back(dual) }
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = screen != GalleryScreen.Home,
            onBackCompleted = back
        )
    }
    val sample = when (screen) {
        GalleryScreen.Home -> {
            Box(Modifier.safeContentPadding()) { GalleryHome(gallery, pick) }
            return
        }
        GalleryScreen.Analytics -> {
            Box(Modifier.safeContentPadding()) { AnalyticsScreen(gallery.analytics, pickLogs, back) }
            return
        }
        is GalleryScreen.Catalogue -> screen.sample
        is GalleryScreen.Detail -> when (val item = screen.item) {
            is Sample -> item
            is ImportedDocument -> {
                Box(Modifier.safeContentPadding()) {
                    Detail(item, false, gallery::home, export, official)
                }
                return
            }
        }
        is GalleryScreen.FullScreen -> screen.sample
    }
    val list = key(sample.section) { rememberLazyListState() }
    val destination = if (screen is GalleryScreen.Catalogue) {
        ListDetailPaneScaffoldRole.List
    } else {
        ListDetailPaneScaffoldRole.Detail
    }
    val value = calculateThreePaneScaffoldValue(
        maxHorizontalPartitions = directive.maxHorizontalPartitions,
        adaptStrategies = ListDetailPaneScaffoldDefaults.adaptStrategies(),
        currentDestination = ThreePaneScaffoldDestinationItem<Nothing>(destination)
    )
    ListDetailPaneScaffold(
        directive = directive,
        value = value,
        modifier = Modifier.safeContentPadding(),
        listPane = {
            AnimatedPane(Modifier.preferredWidth(308.dp)) {
                Catalogue(list, sample, dual, gallery::home, gallery::show)
            }
        },
        detailPane = {
            AnimatedPane {
                key(sample) {
                    Box(Modifier.fillMaxSize()) {
                        Detail(sample, dual, back, export, official, fullScreen, logs) { gallery.show(sample) }
                        if (fullScreen) ExitFullScreen(back, Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
    )
}

@Composable
private fun ExitFullScreen(exit: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = exit,
        modifier = modifier.padding(8.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
    ) {
        Icon(Icons.Filled.FullscreenExit, contentDescription = "Exit full screen")
    }
}

@Composable
private fun Catalogue(
    list: LazyListState,
    selected: Sample,
    dual: Boolean,
    home: () -> Unit,
    show: (Sample) -> Unit
) {
    val section = selected.section
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp, 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = home) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to gallery")
            }
            Text(section.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(color = rule)
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "examples") {
                Text(
                    "EXAMPLES   /   ${section.samples.size}",
                    Modifier.padding(start = 10.dp, top = 16.dp, bottom = 4.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = secondary, letterSpacing = 1.5.sp
                )
            }
            items(section.samples, key = { it.name }) { item ->
                val active = dual && selected == item
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (active) pine else Color.Transparent)
                        .clickable(role = Role.Button) { show(item) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Emblem(item)
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = if (active) Color.White else pine, fontWeight = FontWeight.SemiBold)
                        Text(item.feature, color = if (active) Color(mint) else secondary, fontSize = 13.sp)
                    }
                    Text("›", color = if (active) Color.White else secondary, fontSize = 21.sp)
                }
            }
        }
    }
}

@Composable
private fun Emblem(item: Sample) {
    Canvas(Modifier.size(42.dp).background(item.accent, RoundedCornerShape(12.dp))) {
        val u = size.width / 42
        fun dot(x: Int, y: Int, radius: Int) = drawCircle(pine, radius * u, Offset(x * u, y * u))
        fun line(x: Int, y: Int, endX: Int, endY: Int) =
            drawLine(pine, Offset(x * u, y * u), Offset(endX * u, endY * u), 2.3f * u, StrokeCap.Round)
        when (item) {
            Sample.Switch, Sample.ToggleButton, Sample.FilterChip -> {
                drawRoundRect(pine, Offset(8 * u, 13 * u), Size(26 * u, 16 * u), CornerRadius(8 * u))
                drawCircle(item.accent, 5 * u, Offset(26 * u, 21 * u))
            }
            Sample.Checkbox, Sample.TriStateCheckbox, Sample.PackingAssistant -> {
                drawRoundRect(pine, Offset(11 * u, 11 * u), Size(20 * u, 20 * u), CornerRadius(4 * u), style = Stroke(2 * u))
                if (item == Sample.TriStateCheckbox) line(16, 21, 26, 21)
                else {
                    line(15, 21, 19, 25)
                    line(19, 25, 27, 17)
                }
            }
            Sample.CircularProgressIndicator, Sample.LoadingIndicator, Sample.RadioButton -> {
                drawArc(pine, -90f, if (item == Sample.RadioButton) 360f else 265f, false,
                    Offset(11 * u, 11 * u), Size(20 * u, 20 * u), style = Stroke(3 * u))
                if (item != Sample.CircularProgressIndicator) dot(21, 21, 4)
            }
            Sample.LinearProgressIndicator, Sample.HorizontalDivider, Sample.VerticalDivider -> {
                if (item == Sample.VerticalDivider) line(21, 10, 21, 32) else line(10, 21, 32, 21)
                if (item == Sample.LinearProgressIndicator) dot(25, 21, 4)
            }
            Sample.TextField, Sample.Text, Sample.ListItem, Sample.Card -> {
                line(11, 14, 31, 14)
                line(11, 21, 26, 21)
                line(11, 28, 20, 28)
                if (item == Sample.TextField) line(31, 18, 31, 30)
            }
            Sample.Icon, Sample.IconButton, Sample.FloatingActionButton, Sample.Badge -> {
                drawCircle(pine, 11 * u, Offset(21 * u, 21 * u), style = Stroke(2 * u))
                if (item == Sample.Badge) dot(29, 13, 5)
                else {
                    line(16, 21, 26, 21)
                    line(21, 16, 21, 26)
                }
            }
            Sample.Button, Sample.SegmentedButton, Sample.InputChip, Sample.AssistChip,
            Sample.SuggestionChip, Sample.SplitButtonLayout -> {
                drawRoundRect(pine, Offset(8 * u, 14 * u), Size(26 * u, 14 * u), CornerRadius(6 * u), style = Stroke(2 * u))
                if (item == Sample.SplitButtonLayout || item == Sample.SegmentedButton) line(23, 14, 23, 28)
                else line(16, 21, 26, 21)
            }
            Sample.Tab, Sample.ScrollableTabRow, Sample.BottomAppBar, Sample.NavigationRail -> {
                if (item == Sample.NavigationRail) {
                    for (y in 12..30 step 9) dot(14, y, 3)
                    line(22, 12, 31, 12)
                } else {
                    for (x in 12..30 step 9) dot(x, 18, 3)
                    line(9, 26, if (item == Sample.BottomAppBar) 33 else 16, 26)
                }
            }
            Sample.Pass, Sample.Fares -> {
                drawRect(pine, Offset(10 * u, 13 * u), Size(22 * u, 16 * u), style = Stroke(2 * u))
                if (item == Sample.Pass) {
                    line(16, 21, 20, 24)
                    line(20, 24, 26, 18)
                } else {
                    line(21, 17, 21, 25)
                    line(17, 21, 25, 21)
                }
            }
            Sample.Orbit, Sample.Light -> {
                drawCircle(pine, 10 * u, style = Stroke(2 * u))
                if (item == Sample.Light) drawArc(pine, 90f, 180f, true, Offset(11 * u, 11 * u), Size(20 * u, 20 * u))
                else {
                    dot(21, 21, 4)
                    dot(28, 14, 3)
                }
            }
            Sample.Sunset, Sample.Peaks -> {
                dot(26, 14, 4)
                line(10, 29, 18, 16)
                line(18, 16, 26, 29)
                line(23, 25, 27, 21)
                line(27, 21, 32, 29)
                line(10, 29, 32, 29)
            }
            Sample.Lookout -> {
                for (x in listOf(10, 32)) line(x, 11, x, 25)
                for (y in listOf(11, 25)) line(10, y, 32, y)
                line(10, 23, 18, 16)
                line(18, 16, 27, 25)
                dot(13, 31, 2)
                line(19, 31, 32, 31)
            }
            Sample.TopBar, Sample.BottomBar -> {
                val y = if (item == Sample.TopBar) 13 else 29
                for (dy in listOf(-4, 4)) line(9, y + dy, 33, y + dy)
                for (x in listOf(9, 33)) line(x, y - 4, x, y + 4)
                if (item == Sample.TopBar) line(13, y, 21, y)
                else for (x in 15..27 step 6) dot(x, y, 2)
            }
            Sample.Timetable, Sample.IslandGuide, Sample.TicketOffice -> {
                for (x in listOf(10, 32)) line(x, 11, x, 31)
                for (y in listOf(11, 17, 31)) line(10, y, 32, y)
                if (item == Sample.IslandGuide) line(16, 17, 16, 31)
                else if (item == Sample.Timetable) for (x in 15..27 step 6) dot(x, 26, 2)
                else {
                    line(17, 24, 20, 27)
                    line(20, 27, 26, 21)
                }
            }
            Sample.BarChart -> {
                line(10, 30, 32, 30)
                for ((i, h) in listOf(8, 17, 12, 20).withIndex()) line(13 + 5 * i, 30, 13 + 5 * i, 30 - h)
            }
            Sample.LineChart -> {
                line(10, 28, 17, 18)
                line(17, 18, 23, 23)
                line(23, 23, 32, 12)
                dot(17, 18, 2)
                dot(23, 23, 2)
            }
            Sample.FareTable -> {
                for (y in 12..30 step 6) line(10, y, 32, y)
                for (x in listOf(10, 23, 32)) line(x, 12, x, 30)
            }
            Sample.LuggageTag -> {
                line(11, 13, 25, 13)
                line(25, 13, 32, 21)
                line(32, 21, 25, 29)
                line(25, 29, 11, 29)
                line(11, 29, 11, 13)
                dot(25, 21, 2)
            }
            Sample.StationClock, Sample.Postmark -> {
                drawCircle(pine, 11 * u, style = Stroke(2 * u))
                if (item == Sample.StationClock) {
                    line(21, 21, 21, 14)
                    line(21, 21, 26, 24)
                } else {
                    drawCircle(pine, 7 * u, style = Stroke(2 * u))
                    line(11, 21, 31, 21)
                }
            }
            Sample.Wayfinding -> {
                line(21, 11, 21, 32)
                line(11, 15, 31, 15)
                line(27, 11, 31, 15)
                line(27, 19, 31, 15)
                line(11, 24, 31, 24)
                line(15, 20, 11, 24)
                line(15, 28, 11, 24)
            }
            Sample.Semaphore -> {
                line(16, 18, 16, 32)
                line(16, 18, 30, 11)
                line(11, 32, 21, 32)
                dot(16, 18, 3)
            }
            Sample.Tide -> {
                for (y in listOf(17, 25)) {
                    line(10, y, 16, y - 3)
                    line(16, y - 3, 26, y + 3)
                    line(26, y + 3, 32, y)
                }
            }
            Sample.Snowfall -> {
                line(21, 10, 21, 32)
                line(12, 15, 30, 27)
                line(12, 27, 30, 15)
                for (x in listOf(12, 30)) dot(x, 21, 1)
            }
            Sample.Crystal -> {
                for (x in listOf(12, 21, 30)) {
                    line(21, 9, x, 20)
                    line(x, 20, 21, 33)
                }
                line(12, 20, 30, 20)
            }
            Sample.Transit -> {
                for (x in listOf(13, 29)) {
                    line(x, 12, x, 27)
                    dot(x, 30, 2)
                }
                for (y in listOf(12, 21, 27)) line(13, y, 29, y)
                line(21, 12, 21, 21)
            }
            Sample.Packing -> {
                for (x in listOf(12, 30)) line(x, 15, x, 30)
                for (y in listOf(15, 30)) line(12, y, 30, y)
                line(18, 11, 24, 11)
                for (x in listOf(18, 24)) line(x, 11, x, 30)
            }
            Sample.Beacon -> {
                line(14, 32, 18, 15)
                line(28, 32, 24, 15)
                line(15, 32, 27, 32)
                line(16, 24, 26, 24)
                dot(21, 13, 4)
                line(9, 13, 12, 13)
                line(30, 13, 33, 13)
            }
            Sample.Contours -> {
                for (r in listOf(5, 10)) drawCircle(pine, r * u, style = Stroke(2 * u))
                dot(21, 21, 1)
            }
            Sample.Journey -> {
                line(10, 29, 32, 13)
                dot(10, 29, 3)
                dot(21, 21, 3)
                dot(32, 13, 3)
            }
            Sample.Chime -> {
                line(15, 28, 15, 14)
                line(15, 14, 29, 11)
                line(29, 11, 29, 25)
                dot(12, 28, 3)
                dot(26, 25, 3)
            }
            Sample.Postcard -> {
                for (x in listOf(10, 32)) line(x, 13, x, 29)
                for (y in listOf(13, 29)) line(10, y, 32, y)
                line(10, 27, 18, 19)
                line(18, 19, 28, 29)
                dot(26, 18, 2)
            }
            Sample.Charge -> {
                for (x in listOf(10, 30)) line(x, 15, x, 27)
                for (y in listOf(15, 27)) line(10, y, 30, y)
                line(33, 19, 33, 23)
                for (x in listOf(14, 18, 22)) line(x, 19, x, 23)
            }
            Sample.Planet -> {
                drawCircle(pine, 10 * u, style = Stroke(2 * u))
                line(14, 14, 22, 20)
                line(22, 20, 16, 29)
                dot(31, 10, 2)
            }
            Sample.Signals -> listOf(4, 8, 5, 11, 3).forEachIndexed { n, h -> line(11 + n * 5, 21 - h, 11 + n * 5, 21 + h) }
            Sample.Board, Sample.Trail -> for (y in 14..28 step 7) {
                dot(13, y, 2)
                line(19, y, if (item == Sample.Board) 30 else y / 2 + 18, y)
            }
            Sample.Lettering -> {
                line(11, 30, 21, 11)
                line(21, 11, 31, 30)
                line(16, 23, 26, 23)
            }
            Sample.Stamps, Sample.Tiles -> {
                for (x in 15..27 step 12) for (y in 15..27 step 12) dot(x, y, 5)
                if (item == Sample.Stamps) dot(21, 21, 4)
            }
        }
    }
}

private enum class ExampleTab { Preview, Official, Creator }

@Composable
internal fun Detail(
    item: GalleryItem,
    wide: Boolean,
    back: () -> Unit,
    export: (SampleFile) -> Unit,
    official: OfficialRenderer?,
    fullScreen: Boolean = false,
    logs: SampleLogs? = null,
    launch: (() -> Unit)? = null
) {
    var selected by rememberSaveable { mutableStateOf(ExampleTab.Preview.name) }
    val file = if (item is Sample) loadResult(item) { item.file() } else null
    val tab = when {
        item !is Sample -> ExampleTab.Preview
        !fullScreen && selected == ExampleTab.Creator.name -> ExampleTab.Creator
        selected == ExampleTab.Official.name && official != null -> ExampleTab.Official
        else -> ExampleTab.Preview
    }
    Column(Modifier.fillMaxSize()) {
        if (!fullScreen) {
            Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = if (wide) 32.dp else 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!wide) TextButton(onClick = back) {
                        Text(if (item is ImportedDocument) "‹   Gallery" else "‹   Examples")
                    }
                    Spacer(Modifier.weight(1f).height(26.dp))
                    if (item is Sample) {
                        if (item.section == GallerySection.Apps && tab != ExampleTab.Creator && launch != null) {
                            IconButton(onClick = launch) {
                                Icon(Icons.Filled.Fullscreen, contentDescription = "Open full screen")
                            }
                        }
                        if (logs != null && item.isRecorded) {
                            DownloadLogs(wide, enabled = tab != ExampleTab.Official) { logs.download(item) }
                        }
                        val ready = file?.getOrNull()
                        TextButton(enabled = ready != null, onClick = { ready?.let(export) }) { Text("Export .rc") }
                    }
                }
                Text(
                    item.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(item.feature, color = secondary)
                Row(
                    Modifier.selectableGroup().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Tab("Preview", tab == ExampleTab.Preview) { selected = ExampleTab.Preview.name }
                    if (item is Sample) {
                        if (official != null) Tab("Official", tab == ExampleTab.Official) { selected = ExampleTab.Official.name }
                        Tab("Creator", tab == ExampleTab.Creator) { selected = ExampleTab.Creator.name }
                    }
                }
            }
            HorizontalDivider(color = rule)
        }
        when {
            item is ImportedDocument -> PreviewPanel(item)
            item is Sample && tab == ExampleTab.Creator -> CreatorPanel(item)
            else -> Loaded(file) { source ->
                if (tab == ExampleTab.Official && official != null) OfficialPanel(source, official, fullScreen)
                else PreviewPanel(source.sample, source, fullScreen, logs?.takeIf { source.sample.isRecorded }?.logger)
            }
        }
    }
}

@Composable
private fun DownloadLogs(wide: Boolean, enabled: Boolean, download: () -> Unit) {
    if (wide) {
        TextButton(onClick = download, enabled = enabled) { Text("Download logs") }
    } else {
        IconButton(onClick = download, enabled = enabled) {
            Icon(Icons.Filled.Download, contentDescription = "Download logs")
        }
    }
}

@Composable
private fun Tab(title: String, selected: Boolean, select: () -> Unit) {
    Box(
        Modifier.width(86.dp).height(48.dp).selectable(selected, role = Role.Tab, onClick = select),
        contentAlignment = Alignment.Center
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, color = if (selected) pine else secondary)
        if (selected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(pine))
    }
}
