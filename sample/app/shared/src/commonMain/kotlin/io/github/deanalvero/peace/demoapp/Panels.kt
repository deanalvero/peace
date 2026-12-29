package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.LocalRemotePlayerHost
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.ReplayBitmapLoader
import io.github.deanalvero.peace.inspect
import io.github.deanalvero.peace.rememberRemotePlayerState
import io.github.deanalvero.peace.session.LocalSessionRecorder
import io.github.deanalvero.peace.session.LocalSessionScreen
import io.github.deanalvero.peace.session.NavigationStateKey
import io.github.deanalvero.peace.session.RecorderOptions
import io.github.deanalvero.peace.session.SessionLogger
import io.github.deanalvero.peace.session.SessionRecorder
import io.github.deanalvero.peace.session.StateKind
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import peace.sample.app.shared.generated.resources.Res

internal object SampleImages : ReplayBitmapLoader {
    override suspend fun loadBitmap(url: String): ImageBitmap? = null
}

@Composable
internal fun <T> loadResult(id: Any, read: suspend () -> T): Result<T>? = key(id) {
    val result by produceState<Result<T>?>(null, id) {
        value = try {
            Result.success(read())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    result
}

@Composable
private fun <T> Loaded(id: Any, read: suspend () -> T, content: @Composable (T) -> Unit) {
    Loaded(loadResult(id, read), content)
}

@Composable
internal fun <T> Loaded(item: Result<T>?, content: @Composable (T) -> Unit) {
    when {
        item == null -> Text("Loading…", Modifier.padding(18.dp))
        item.isFailure -> Text(item.exceptionOrNull()?.message ?: "Unable to load example", Modifier.padding(18.dp))
        else -> content(item.getOrThrow())
    }
}

@Composable
private fun PlayerPanel(fullScreen: Boolean, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val frame = if (fullScreen) Modifier else Modifier.verticalScroll(scroll).padding(14.dp, 28.dp)
    Column(Modifier.fillMaxSize().then(frame), horizontalAlignment = Alignment.CenterHorizontally) {
        content()
    }
}

@Composable
internal fun PreviewPanel(
    item: GalleryItem,
    source: SampleFile? = null,
    fullScreen: Boolean = false,
    logger: SessionLogger? = null
) {
    var debug by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    PlayerPanel(fullScreen) {
        Loaded(source ?: item, {
            when (item) {
                is Sample -> source?.decode() ?: item.decode()
                is ImportedDocument -> item.document
            }
        }) { document ->
            val panelWidth = document.width.coerceIn(344, 720)
            Column(
                if (fullScreen) Modifier.fillMaxSize() else Modifier.widthIn(max = panelWidth.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                key(revision) { PreviewCard(document, item, debug, fullScreen, logger) }
                if (!fullScreen) {
                    PlayerControls(debug, { debug = it }, { revision++ })
                    if (item is Sample) ClientRequirements(item)
                    DocumentDetails(document)
                }
            }
        }
    }
}

@Composable
private fun PlayerControls(debug: Boolean, showBounds: (Boolean) -> Unit, reset: () -> Unit) {
    HorizontalDivider(color = rule)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Show bounds", Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Switch(debug, showBounds, Modifier.semantics { contentDescription = "Show bounds" })
        TextButton(onClick = reset, modifier = Modifier.padding(start = 12.dp)) { Text("Reset") }
    }
}

@Composable
internal fun OfficialPanel(source: SampleFile, renderer: OfficialRenderer, fullScreen: Boolean = false) {
    var debug by remember(source) { mutableStateOf(false) }
    var revision by remember(source) { mutableIntStateOf(0) }
    PlayerPanel(fullScreen) {
        val embedded = source.sample.integration.usesMaterialComponents || source.sample.usesRemoteControls
        val document = if (embedded) remember(source) { source.decode() } else null
        Column(
            if (fullScreen) Modifier.fillMaxSize() else Modifier.widthIn(max = (document?.width ?: 344).dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            key(source, revision, debug) {
                val size = if (document == null) Modifier.fitDocument(344, 248)
                else Modifier.previewSize(document, source.sample)
                val card = if (fullScreen) Modifier else size.clip(RoundedCornerShape(20.dp))
                val client = remember { ExampleClient(source.sample.integration, usesEmbeddedPlayer = embedded) }
                Loaded(source, { renderer.open(source.bytes, client, ::resolveSampleDocument) }) { render ->
                    render(card.fillMaxSize(), debug)
                    client.status?.let { Text(it) }
                }
            }
            if (!fullScreen) {
                Text("AndroidX Remote Compose 1.0.0-alpha25", style = MaterialTheme.typography.titleSmall)
                ClientRequirements(source.sample, official = true)
                if (embedded) TextButton(onClick = { revision++ }) { Text("Reset") }
                else PlayerControls(debug, { debug = it }, { revision++ })
            }
        }
    }
}

@Composable
private fun ClientRequirements(sample: Sample, official: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Client integration", style = MaterialTheme.typography.titleSmall)
        Text(sample.integration.requirement, style = MaterialTheme.typography.bodyMedium)
        if (official) sample.integration.official?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun DocumentDetails(document: CoreDocument) {
    var expanded by remember(document) { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "Hide document details" else "Inspect document")
    }
    if (!expanded) return
    val info = remember(document) { document.inspect() }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Profile 0x${document.profiles.toString(16)}", style = MaterialTheme.typography.titleMedium)
            Text("${info.operationCount} operations · ${info.components.size} components · ${info.variables.size} named variables")
            if (info.capabilities.isNotEmpty()) Text(info.capabilities.joinToString())
            if (info.variables.isNotEmpty()) {
                Text(info.variables.joinToString(limit = 12) { it.name }, fontFamily = FontFamily.Monospace)
            }
            for (node in info.components.take(12)) {
                val content = node.contentIds.joinToString(limit = 8)
                val suffix = if (content.isEmpty()) "" else " · content $content"
                Text("${node.layout} #${node.id}$suffix", fontFamily = FontFamily.Monospace, color = secondary)
            }
            if (info.components.size > 12) Text("Showing the first 12 components")
            for (notice in info.diagnostics.take(8)) {
                Text(notice.message, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun Modifier.previewSize(document: CoreDocument, item: GalleryItem): Modifier {
    if (item is Sample && item.section == GallerySection.Apps) {
        return fillMaxWidth().height(document.height.dp)
    }
    return fitDocument(document.width.takeIf { it > 0 } ?: 344, document.height.takeIf { it > 0 } ?: 248)
}

private fun Modifier.fitDocument(width: Int, height: Int): Modifier = layout { measurable, constraints ->
    val w = width.dp.roundToPx().coerceIn(1, 8191)
    val h = height.dp.roundToPx().coerceIn(1, 8191)
    val scale = minOf(1f, constraints.maxWidth.toFloat() / w, 720.dp.toPx() / h)
    val child = measurable.measure(Constraints.fixed(w, h))
    layout((w * scale).roundToInt(), (h * scale).roundToInt()) {
        child.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}

@Composable
private fun PreviewCard(
    document: CoreDocument,
    item: GalleryItem,
    debug: Boolean,
    fullScreen: Boolean,
    logger: SessionLogger?
) {
    val player = rememberRemotePlayerState(document)
    val recorder = remember(document, item, logger) {
        if (item !is Sample || logger == null) null else SessionRecorder(
            logger,
            RecorderOptions(
                maskText = false,
                allowDocument = { it === document },
                allowState = { it.kind == StateKind.Scroll || it.kind == StateKind.Plugin && it.key == NavigationStateKey }
            )
        )
    }
    val haptics = LocalHapticFeedback.current
    val playback = remember(item, player, haptics) {
        GalleryPlayback(item, player) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    val card = when {
        fullScreen -> Modifier
        item is ImportedDocument -> Modifier.previewSize(document, item).background(Color.White)
        else -> Modifier.previewSize(document, item).clip(RoundedCornerShape(20.dp))
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(
            LocalSessionRecorder provides recorder,
            LocalSessionScreen provides (item as? Sample)?.slug
        ) {
            GalleryPlayer(playback, card.fillMaxSize(), debug)
        }
        if (recorder != null && fullScreen) {
            RecordingBadge(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 64.dp))
        }
    }
    if (fullScreen) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val hint = if (item is Sample) item.hint else "Playing a local file. External resources are disabled."
        Text(playback.status ?: hint, style = MaterialTheme.typography.bodyLarge)
        if (recorder != null) {
            Text("This example records a log on this device. Reset starts a new session.", color = secondary)
        }
        Text(
            "API " + document.apiLevel + "   /   " + document.width + " × " + document.height,
            color = secondary, fontFamily = FontFamily.Monospace, fontSize = 13.sp
        )
    }
}

@Composable
private fun RecordingBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.background(MaterialTheme.colorScheme.surface, CircleShape).padding(12.dp, 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        Text("Recording", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun GalleryPlayer(playback: GalleryPlayback, modifier: Modifier, debug: Boolean = false) {
    CompositionLocalProvider(LocalRemotePlayerHost provides playback.host) {
        RemoteDocumentPlayer(
            state = playback.player,
            darkTheme = playback.night ?: isSystemInDarkTheme(),
            modifier = modifier,
            debugMode = if (debug) 1 else 0,
            bitmapLoader = SampleImages,
            customSupport = playback.customSupport,
            rcResolver = fareDocuments,
            onAction = playback::action,
            onNamedAction = playback::namedAction
        )
    }
}

private val tokens = Regex(""""[^"\n]*"|\b(internal|private|fun|val|var|if|else|for|in|return|import|package|class|suspend|true|false)\b|\b(0x[\da-fA-F]+|\d+)\b""")

private fun highlight(code: String) = buildAnnotatedString {
    append(code)
    for (token in tokens.findAll(code)) {
        val color = when (token.value.first()) {
            '"' -> Color(0xffa1e4b2)
            in '0'..'9' -> Color(0xffffce88)
            else -> Color(0xffcbb6ff)
        }
        addStyle(SpanStyle(color), token.range.first, token.range.last + 1)
    }
}

@Composable
internal fun CreatorPanel(sample: Sample) {
    var source by remember(sample) { mutableStateOf(sample.name) }
    val file = "$source.kt"
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (sample.usesRemoteControls) {
                TextButton(onClick = { source = sample.name }, enabled = source != sample.name) { Text("Example") }
                TextButton(onClick = { source = "RemoteControls" }, enabled = source != "RemoteControls") { Text("Controls") }
                TextButton(onClick = { source = "Creator" }, enabled = source != "Creator") { Text("Creator helpers") }
            } else {
                val helper = source == "Creator"
                TextButton(onClick = { source = if (helper) sample.name else "Creator" }) {
                    Text(if (helper) "Example code" else "Creator helpers")
                }
            }
        }
        Text(file, Modifier.padding(start = 8.dp, bottom = 8.dp), fontFamily = FontFamily.Monospace, fontSize = 14.sp)
        key(file) {
            Loaded(file, { highlight(Res.readBytes("files/creators/$file").decodeToString()) }) { code ->
                Box(Modifier.fillMaxSize().background(Color(0xff122f32), RoundedCornerShape(16.dp)).padding(16.dp)) {
                    SelectionContainer {
                        Text(
                            code, Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),
                            color = Color(0xffeff6f1), fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp, lineHeight = 22.sp, softWrap = false
                        )
                    }
                }
            }
        }
    }
}
