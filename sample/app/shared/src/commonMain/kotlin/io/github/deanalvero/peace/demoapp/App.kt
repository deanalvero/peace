package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import kotlin.coroutines.cancellation.CancellationException
import org.jetbrains.compose.resources.decodeToImageBitmap
import peace.sample.app.shared.generated.resources.Res

private enum class Sample(val title: String, val file: String) {
    Pass("Rail pass", "pass.rc"),
    Landscape("Landscape", "sunset.rc"),
    Images("Images", "light.rc"),
    Fares("Fares", "fares.rc"),
}

private object SampleImages : BitmapLoader {
    override suspend fun loadBitmap(url: String): ImageBitmap? = null
    override suspend fun decodeBitmap(bytes: ByteArray): ImageBitmap = bytes.decodeToImageBitmap()
}

private val ink = Color(0xff153d39)
private val paper = Color(0xfff7f7f2)

@Composable
@Preview
fun App() {
    MaterialTheme(colorScheme = lightColorScheme(primary = ink, onSurface = ink, surface = paper)) {
        var selected by remember { mutableStateOf(Sample.Pass) }
        var debug by remember { mutableStateOf(false) }
        var revision by remember { mutableIntStateOf(0) }
        Surface(Modifier.fillMaxSize()) {
            Box(
                Modifier.safeContentPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 344.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Column {
                        Text("Peace", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text("Remote Compose player", style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(
                        Modifier.fillMaxWidth().selectableGroup().background(
                            Color(0xffe3eae4), RoundedCornerShape(14.dp),
                        ).padding(4.dp),
                    ) {
                        for (sample in Sample.entries) {
                            val active = selected == sample
                            Box(
                                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(11.dp))
                                    .background(if (active) Color.White else Color.Transparent)
                                    .selectable(active, role = Role.Tab) { selected = sample },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    sample.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    key(selected, revision) { Example(selected, debug) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Show bounds", Modifier.weight(1f))
                        Switch(
                            checked = debug,
                            onCheckedChange = { debug = it },
                            modifier = Modifier.semantics { contentDescription = "Show bounds" },
                        )
                        TextButton(onClick = { revision++ }) { Text("Reset") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Example(sample: Sample, debug: Boolean) {
    val result by produceState<Result<CoreDocument>?>(null, sample) {
        value = try {
            Result.success(CoreDocument.decode(Res.readBytes("files/${sample.file}")))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    var checkedIn by remember { mutableStateOf(false) }
    var lastId by remember { mutableStateOf<String?>(null) }
    val document = result?.getOrNull()
    Box(
        Modifier.fillMaxWidth().height(248.dp).clip(RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (document == null) {
            Text(result?.exceptionOrNull()?.message ?: if (result == null) "Loading…" else "Unable to load document")
        } else {
            RemoteDocumentPlayer(
                document = document,
                documentWidth = 344,
                documentHeight = 248,
                modifier = Modifier.fillMaxSize(),
                debugMode = if (debug) 1 else 0,
                bitmapLoader = SampleImages,
                customSupport = fareComponents,
                rcResolver = fareDocuments,
                onAction = { id, metadata -> lastId = "Action $id · $metadata" },
                onNamedAction = { name, _, state ->
                    if (name == "checkIn") {
                        checkedIn = !checkedIn
                        state.setUserLocalString("label", if (checkedIn) "Checked in" else null)
                    }
                },
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            when (sample) {
                Sample.Pass -> lastId ?: "Tap Check in to update the document."
                Sample.Landscape -> "Scaled canvas drawing"
                Sample.Images -> "Drag the divider to compare day and night."
                Sample.Fares -> "Change the number of travellers or ticket class."
            },
            fontWeight = FontWeight.Medium,
        )
        if (document != null) {
            Text(
                "${sample.file}  ·  API ${document.apiLevel}  ·  ${document.width} × ${document.height}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
