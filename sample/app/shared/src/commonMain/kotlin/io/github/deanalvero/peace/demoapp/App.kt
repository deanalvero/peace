package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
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

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
@Preview
fun App() {
    MaterialTheme(colorScheme = lightColorScheme(primary = pine, onSurface = pine, surface = canvas)) {
        val gallery = viewModel { GalleryModel() }
        val pick = rememberRcPicker(gallery::open)
        val list = rememberLazyListState()
        LaunchedEffect(gallery.imported) {
            if (gallery.imported != null) list.requestScrollToItem(0)
        }
        val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
        val dual = directive.maxHorizontalPartitions > 1
        val destination = if (gallery.showingDetail) ListDetailPaneScaffoldRole.Detail else ListDetailPaneScaffoldRole.List
        val value = calculateThreePaneScaffoldValue(
            maxHorizontalPartitions = directive.maxHorizontalPartitions,
            adaptStrategies = ListDetailPaneScaffoldDefaults.adaptStrategies(),
            currentDestination = ThreePaneScaffoldDestinationItem<Nothing>(destination),
        )
        if (LocalNavigationEventDispatcherOwner.current != null) {
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = !dual && gallery.showingDetail,
                onBackCompleted = gallery::showList,
            )
        }
        Surface(Modifier.fillMaxSize()) {
            ListDetailPaneScaffold(
                directive = directive,
                value = value,
                modifier = Modifier.safeContentPadding(),
                listPane = {
                    AnimatedPane(Modifier.preferredWidth(308.dp)) {
                        Catalogue(list, gallery, dual, pick)
                    }
                },
                detailPane = {
                    AnimatedPane {
                        val item = gallery.selected
                        key(item) { Detail(item, dual, gallery::showList) }
                    }
                },
            )
        }
        gallery.error?.let { message ->
            AlertDialog(
                onDismissRequest = gallery::dismissError,
                title = { Text("Couldn’t import document") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = gallery::dismissError) { Text("Close") } },
            )
        }
    }
}

@Composable
private fun Catalogue(list: LazyListState, gallery: GalleryModel, dual: Boolean, pick: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(Modifier.fillMaxWidth().padding(22.dp, 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Peace", fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                Text("Remote Compose", color = secondary, fontSize = 14.sp)
            }
            val uriHandler = LocalUriHandler.current
            IconButton(onClick = { uriHandler.openUri("https://github.com/deanalvero/peace") }) {
                Icon(Icons.Filled.Code, contentDescription = "View Peace on GitHub")
            }
            Text("0.1.0", Modifier.background(canvas, RoundedCornerShape(8.dp)).padding(8.dp, 5.dp), fontSize = 12.sp)
        }
        Button(
            onClick = pick,
            enabled = !gallery.importing,
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 16.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(if (gallery.importing) "Opening…" else "Import .rc")
        }
        HorizontalDivider(color = rule)
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            gallery.imported?.let { document ->
                item(key = "import") {
                    val active = dual && gallery.selected === document
                    Column(
                        Modifier.fillMaxWidth().padding(top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) pine else canvas)
                            .clickable(role = Role.Button) { gallery.show(document) }.padding(14.dp),
                    ) {
                        Text(
                            document.title, color = if (active) Color.White else pine, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(document.feature, color = if (active) Color(mint) else secondary, fontSize = 13.sp)
                    }
                }
            }
            item(key = "examples") {
                Text(
                    "EXAMPLES   /   ${Sample.entries.size}",
                    Modifier.padding(start = 10.dp, top = 16.dp, bottom = 4.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = secondary, letterSpacing = 1.5.sp,
                )
            }
            items(Sample.entries, key = { it.name }) { item ->
                val active = dual && gallery.selected == item
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (active) pine else Color.Transparent)
                        .clickable(role = Role.Button) { gallery.show(item) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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

@Composable
private fun Detail(item: GalleryItem, wide: Boolean, back: () -> Unit) {
    var creator by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = if (wide) 32.dp else 16.dp)) {
            if (wide) Spacer(Modifier.height(26.dp))
            else TextButton(onClick = back) { Text("‹   Examples") }
            Text(
                item.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(item.feature, color = secondary)
            Row(Modifier.selectableGroup().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Tab("Preview", !creator) { creator = false }
                if (item is Sample) Tab("Creator", creator) { creator = true }
            }
        }
        HorizontalDivider(color = rule)
        if (item is Sample && creator) CreatorPanel(item) else PreviewPanel(item)
    }
}

@Composable
private fun Tab(title: String, selected: Boolean, select: () -> Unit) {
    Box(
        Modifier.width(86.dp).height(48.dp).selectable(selected, role = Role.Tab, onClick = select),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, color = if (selected) pine else secondary)
        if (selected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(pine))
    }
}
