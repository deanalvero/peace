package io.github.deanalvero.peace.demoapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope

internal class GalleryStage(
    width: Int,
    height: Int,
    official: OfficialRenderer? = null,
    density: Float = 1f
) : AutoCloseable {
    private val dispatcher = StageDispatcher()
    val gallery = GalleryModel(CoroutineScope(dispatcher))
    var exported: SampleFile? = null
    var picked = false
    var logs = emptyList<LogSource>()
    var askedForSeveral: Boolean? = null
    private var time = 0L
    private val scene = ImageComposeScene(
        (width * density).toInt(), (height * density).toInt(), Density(density), dispatcher
    ) {
        MaterialTheme(colorScheme = lightColorScheme(primary = pine, onSurface = pine, surface = Color(0xfff6f8f5))) {
            Surface {
                GalleryContent(
                    gallery, { picked = true }, { exported = it }, official,
                    pickLogs = { several ->
                        askedForSeveral = several
                        gallery.analytics.open(logs)
                    }
                )
            }
        }
    }

    fun render() {
        repeat(10) {
            dispatcher.run()
            scene.render(++time * 100_000_000L).close()
        }
    }

    fun waitFor(label: String) {
        repeat(200) {
            if (label in nodes()) return
            Thread.sleep(10)
            render()
        }
        error("Missing $label in ${nodes().keys}")
    }

    fun image(): ByteArray = scene.render(++time * 100_000_000L).use { checkNotNull(it.encodeToData()).bytes }

    fun nodes() = buildMap<String, SemanticsNode> {
        fun visit(node: SemanticsNode) {
            for (text in node.config.getOrNull(SemanticsProperties.Text).orEmpty()) put(text.text, node)
            for (text in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()) put(text, node)
            node.children.forEach(::visit)
        }
        scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }
    }

    fun tap(label: String) {
        val nodes = nodes()
        val point = checkNotNull(nodes[label]) { "Missing $label in ${nodes.keys}" }.boundsInRoot.center
        scene.sendPointerEvent(PointerEventType.Press, point)
        scene.sendPointerEvent(PointerEventType.Release, point)
        render()
    }

    override fun close() = scene.close()
}
