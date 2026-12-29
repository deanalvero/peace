package io.github.deanalvero.peace.internal

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import io.github.deanalvero.peace.session.ComponentKey

internal data class TrackedComponent(
    val key: ComponentKey,
    val order: List<Int>,
    val responds: Boolean
)

internal class ComponentHit(val component: TrackedComponent, val u: Float, val v: Float)

internal class ComponentPositions(val onChanged: () -> Unit = {}) {
    private val nodes = mutableSetOf<TrackedNode>()

    fun add(node: TrackedNode) {
        nodes += node
    }

    fun remove(node: TrackedNode) {
        nodes -= node
    }

    fun find(matches: (ComponentKey) -> Boolean): LayoutCoordinates? =
        nodes.filter { it.isPlaced && matches(it.component.key) }.minWithOrNull(TopMost)?.coordinates

    fun hit(root: LayoutCoordinates, point: Offset): ComponentHit? {
        val hits = nodes.filter { it.contains(root, point) }
        val top = hits.maxWithOrNull(TopMost) ?: return null
        val node = hits.filter { candidate ->
            val component = candidate.component
            val front = top.component
            val ancestor = front.key.path.startsWith(component.key.path + "/") &&
                front.key.scope == component.key.scope
            component.responds && (candidate === top || ancestor || component.order == front.order)
        }.maxWithOrNull(TopMost) ?: top
        val coordinates = node.coordinates ?: return null
        val local = coordinates.localPositionOf(root, point)
        return ComponentHit(
            node.component,
            (local.x / coordinates.size.width).coerceIn(0f, 1f),
            (local.y / coordinates.size.height).coerceIn(0f, 1f)
        )
    }

    private fun TrackedNode.contains(root: LayoutCoordinates, point: Offset): Boolean {
        val coordinates = coordinates?.takeIf { isPlaced } ?: return false
        if (!root.localBoundingBoxOf(coordinates).contains(point)) return false
        val local = coordinates.localPositionOf(root, point)
        return local.x >= 0f && local.y >= 0f &&
            local.x < coordinates.size.width && local.y < coordinates.size.height
    }

    private companion object {
        val TopMost = Comparator<TrackedNode> { a, b -> compareOrder(a.component.order, b.component.order) }

        fun compareOrder(a: List<Int>, b: List<Int>): Int {
            for (index in 0 until minOf(a.size, b.size)) {
                if (a[index] != b[index]) return a[index].compareTo(b[index])
            }
            return a.size.compareTo(b.size)
        }
    }
}

internal class TrackedNode(
    private var positions: ComponentPositions,
    var component: TrackedComponent
) : Modifier.Node(), LayoutAwareModifierNode {
    var coordinates: LayoutCoordinates? = null
        private set

    val isPlaced: Boolean
        get() = coordinates?.let { it.isAttached && it.size.width > 0 && it.size.height > 0 } == true

    override fun onAttach() {
        positions.add(this)
    }

    override fun onDetach() {
        positions.remove(this)
        coordinates = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        positions.onChanged()
    }

    fun update(positions: ComponentPositions, component: TrackedComponent) {
        if (this.positions !== positions) {
            this.positions.remove(this)
            positions.add(this)
            this.positions = positions
        }
        this.component = component
    }
}

private data class TrackedElement(
    val positions: ComponentPositions,
    val component: TrackedComponent
) : ModifierNodeElement<TrackedNode>() {
    override fun create() = TrackedNode(positions, component)

    override fun update(node: TrackedNode) = node.update(positions, component)

    override fun InspectorInfo.inspectableProperties() {
        name = "trackComponent"
        properties["path"] = component.key.path
    }
}

internal fun Modifier.trackComponent(positions: ComponentPositions, component: TrackedComponent): Modifier =
    this then TrackedElement(positions, component)
