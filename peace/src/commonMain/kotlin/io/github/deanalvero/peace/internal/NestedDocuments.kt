package io.github.deanalvero.peace.internal

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.RcResolver
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class MappingMode { Forward, Reverse, Bidirectional, HostAction }

internal data class Mapping(val mode: MappingMode, val local: Int, val remote: Int)

internal sealed interface DocumentSource
internal class EmbeddedDocument(val bytes: ByteArray) : DocumentSource
internal data class ExternalDocument(val url: String) : DocumentSource

internal fun Playback.source(id: Int): DocumentSource? {
    val reference = value(id)
    if (reference is EmbeddedDocument) return reference
    if (reference !is String || reference.isBlank()) return null
    if (!reference.startsWith("rc:embedded/")) return ExternalDocument(reference)
    val target = reference.substringAfter("rc:embedded/").trim().toIntOrNull() ?: return null
    return value(target) as? EmbeddedDocument
}

internal fun DocumentSource.inheritsTrust(parentTrusted: Boolean): Boolean =
    parentTrusted && this is EmbeddedDocument

internal class DocumentPool(private val resolver: RcResolver?, private val allowTextOnCircle: Boolean) {
    constructor(resolver: RcResolver?) : this(resolver, false)

    private class Entry {
        val lock = Mutex()
        var document: CoreDocument? = null
    }

    private val entries = mutableMapOf<DocumentSource, Entry>()
    private var bytesUsed = 0
    private var active = 0

    fun acquire(): Boolean {
        if (active >= 64) return false
        active++
        return true
    }

    fun release() {
        active--
    }

    suspend fun load(source: DocumentSource): CoreDocument? {
        val entry = entries[source] ?: run {
            if (entries.size >= 64) return null
            Entry().also { entries[source] = it }
        }
        return entry.lock.withLock {
            entry.document?.let { return@withLock it }
            try {
                val bytes = when (source) {
                    is EmbeddedDocument -> source.bytes
                    is ExternalDocument -> resolver?.resolve(source.url)
                } ?: return@withLock null
                if (bytes.size > 8 * 1024 * 1024 - bytesUsed) return@withLock null
                CoreDocument.decode(bytes, allowTextOnCircle).also {
                    bytesUsed += bytes.size
                    entry.document = it
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
}

internal fun Set<DocumentSource>.allows(source: DocumentSource): Boolean = size < 4 && source !in this

internal class ChildBindings(
    private val parent: Playback,
    private val child: Playback,
    mappings: List<Mapping>
) {
    private val actions = mappings.filter { it.mode == MappingMode.HostAction }
    private val links = mappings.filter { it.mode != MappingMode.HostAction }
    private val previous = mutableMapOf<Mapping, Pair<Binding, Any>>()

    private data class Sample(
        val mapping: Mapping,
        val targets: List<Binding>,
        val parentValue: Any?,
        val childValue: Any?
    )

    private fun Playback.read(id: Int, type: Int): Any? = when (type) {
        0 -> text(id)
        1 -> if (raw(id) == null) null else number(Scalar.reference(id))
        2, 4 -> value(id) as? Int
        else -> null
    }

    private fun samples(): List<Sample> = links.mapNotNull { link ->
        val name = parent.text(link.remote) ?: return@mapNotNull null
        val targets = child.scene.names[name] ?: return@mapNotNull null
        val first = targets.first()
        val local = if (link.mode != MappingMode.Reverse) parent.read(link.local, first.type) else null
        val remote = if (link.mode != MappingMode.Forward) child.read(first.id, first.type) else null
        Sample(link, targets, local, remote)
    }

    fun initialize() {
        sync(samples().filter { it.mapping.mode != MappingMode.Reverse })
        sync(samples().filter { it.mapping.mode == MappingMode.Reverse })
    }

    suspend fun observe(): Nothing {
        if (links.isNotEmpty()) snapshotFlow { samples() }.collect(::sync)
        awaitCancellation()
    }

    fun refresh() = sync(samples())

    private fun sync(samples: List<Sample>) {
        for ((link, targets, local, remote) in samples) {
            val first = targets.first()
            val last = previous[link]?.takeIf { it.first == first }?.second
            when {
                local != null && local != last -> {
                    for (target in targets) {
                        if (target.type == first.type) child.write(target.id, local)
                    }
                    previous[link] = first to local
                }
                remote != null && remote != last -> {
                    parent.write(link.local, remote)
                    previous[link] = first to remote
                }
            }
        }
    }

    fun action(id: Int, value: String?, fallback: (Int, String?) -> Unit) {
        var matched = false
        for (action in actions) {
            if (action.remote == id) {
                parent.write(action.local, value.orEmpty())
                matched = true
            }
        }
        if (!matched) fallback(id, value)
    }
}

private class Child(val state: Playback, val bindings: ChildBindings)

@Composable
internal fun Renderer.Nested(node: Node, modifier: Modifier) {
    val source = player.source(node.dataId)
    if (source == null || !ancestors.allows(source)) {
        Spacer(modifier)
        return
    }
    if (probe) {
        val header = if (source is EmbeddedDocument) {
            remember(source) { runCatching { Wire(source.bytes).header() }.getOrNull() }
        } else null
        Spacer(modifier.childSize(header, density.density))
        return
    }
    key(source, pool, player, player.revision, node.id) {
        val current by produceState<Child?>(null) {
            if (!pool.acquire()) {
                host.report(DiagnosticKind.Limit, "Child mount limit reached", node.id)
                return@produceState
            }
            try {
                val document = pool.load(source)
                if (document == null) {
                    host.report(DiagnosticKind.Resource, "Nested document unavailable", node.id)
                    return@produceState
                }
                val child = Playback(document, clock = player.clock, offset = player.offset, replay = player.replay)
                child.setTime(player.manualTime)
                val bindings = ChildBindings(player, child, player.scene.mappings[node.id].orEmpty())
                bindings.initialize()
                value = Child(child, bindings)
                bindings.observe()
            } finally {
                pool.release()
            }
        }
        val mounted = current
        if (mounted == null) {
            Spacer(modifier)
        } else {
            val childSession = remember(session, node, mounted) {
                session?.takeIf { it.permits(mounted.state.document) }?.nested(node, mounted.state.scene)
            }
            DisposableEffect(mounted, childSession) {
                mounted.state.session = childSession
                onDispose {
                    if (mounted.state.session === childSession) mounted.state.session = null
                }
            }
            LaunchedEffect(mounted, player) {
                snapshotFlow { player.manualTime }.collect { mounted.state.setTime(it) }
            }
            val handlers = remember(mounted, hostCallbacks) {
                Callbacks(
                    id = { id, metadata -> mounted.bindings.action(id, metadata, hostCallbacks.value.id) },
                    named = { name, payload, state -> hostCallbacks.value.named(name, payload, state) }
                )
            }
            val child = copy(
                player = mounted.state,
                callbacks = rememberUpdatedState(handlers),
                placement = remember(mounted) { DocumentPlacement() },
                trustedContent = source.inheritsTrust(trustedContent),
                ancestors = ancestors + source,
                input = null,
                transition = null,
                inheritedAnimation = null,
                session = childSession
            )
            child.Document(modifier.childSize(mounted.state.scene.header, density.density))
        }
    }
}

private fun Modifier.childSize(header: Header?, density: Float): Modifier {
    if (header == null || header.width <= 0 || header.height <= 0) return this
    val scale = if (header.densityMode == 2) 1f else density
    return size(
        (header.width / scale).coerceAtMost(8192f).dp,
        (header.height / scale).coerceAtMost(8192f).dp
    )
}
