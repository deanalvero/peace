package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.ValueElement
import androidx.compose.ui.platform.isDebugInspectorInfoEnabled
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.getOrNull

internal class DrawInspection(val group: Group) {
    val executed = mutableSetOf<DrawOp>()
}

@Composable
internal fun Playback.inspectDraw(group: Group): DrawInspection? {
    if (!isDebugInspectorInfoEnabled) return null
    val inspection = remember(this, group) { DrawInspection(group) }
    DisposableEffect(this, inspection) {
        val entries = drawInspections ?: mutableListOf<DrawInspection>().also { drawInspections = it }
        entries.add(inspection)
        onDispose {
            entries.remove(inspection)
            if (entries.isEmpty()) drawInspections = null
        }
    }
    return inspection
}

internal object RcPlayerInspector {
    val PlayerStateKey = SemanticsPropertyKey<Playback>("RcPlayerState")
    val ComponentIdKey = SemanticsPropertyKey<Int>("RcComponentId")
    val ContentComponentIdKey = SemanticsPropertyKey<Int>("RcContentComponentId")
    val ComponentKey = SemanticsPropertyKey<ComponentInspection>("RcComponent")

    data class TreeNodeSnapshot(
        val id: Int,
        val layout: Layout,
        val bounds: Rect,
        val depth: Int,
        val visibility: Visibility,
        val operations: List<InspectableValue>,
    )

    fun captureTreeSnapshot(root: SemanticsNode): List<TreeNodeSnapshot> = buildList {
        fun visit(node: SemanticsNode, depth: Int) {
            val component = node.config.getOrNull(ComponentKey)
            if (component != null) {
                add(TreeNodeSnapshot(
                    component.node.id, component.node.layout, node.boundsInRoot, depth,
                    component.visibility, component.activeOperations,
                ))
            }
            for (child in node.children) visit(child, if (component == null) depth else depth + 1)
        }
        visit(root, 0)
    }
}

internal class ComponentInspection(
    private val player: Playback,
    val node: Node,
) : InspectableValue {
    val visibility: Visibility
        get() {
            val rule = node.content.modifiers.filterIsInstance<Attribute.Visibility>().lastOrNull()
            return visibility(rule?.let { player.inspectNumber(it.id)?.toInt() } ?: 1)
        }

    val operations: List<InspectableValue>
        get() = buildList {
            fun collect(group: Group) {
                for (operation in group.drawing) add(OperationInspection(player, operation))
                group.canvas?.let(::collect)
                group.legacyCanvas?.let(::collect)
            }
            collect(node.content)
        }

    val activeOperations: List<InspectableValue>
        get() {
            val entries = player.drawInspections ?: return emptyList()
            val group = node.content
            return entries.filter {
                it.group === group || it.group === group.canvas || it.group === group.legacyCanvas ||
                    it.group === group.legacyCanvas?.canvas
            }.flatMap { it.executed }.map { OperationInspection(player, it) }
        }

    override val nameFallback get() = node.layout.name
    override val valueOverride get() = node.id
    override val inspectableElements: Sequence<ValueElement>
        get() = sequenceOf(
            ValueElement("componentId", node.id),
            ValueElement("visibility", visibility.name),
            ValueElement("modifiers", node.content.modifiers.map { OperationInspection(player, it) }),
            ValueElement("operations", operations),
            ValueElement("activeOperations", activeOperations),
        )
}

private class OperationInspection(private val player: Playback, private val op: Any) : InspectableValue {
    override val nameFallback: String?
        get() = when (op) {
            is Spatial -> op.op.name
            is DrawOp.Shape -> op.kind.name
            is DrawOp.Transform -> op.kind.name
            else -> op::class.simpleName
        }

    override val inspectableElements: Sequence<ValueElement>
        get() = sequence {
            suspend fun SequenceScope<ValueElement>.field(name: String, value: Scalar) {
                val id = value.variable
                if (id != null) yield(ValueElement("${name}Id", id))
                yield(ValueElement(name, if (id == null) Float.fromBits(value.bits) else player.inspectNumber(id)))
            }
            when (op) {
                is Attribute.Size -> field(if (op.width) "width" else "height", op.value)
                is Attribute.Bounds -> {
                    field("min", op.min)
                    field("max", op.max)
                }
                is Attribute.Offset -> {
                    field("x", op.x)
                    field("y", op.y)
                }
                is Attribute.Visibility -> field("visibility", Scalar.reference(op.id))
                is Attribute.Scroll -> {
                    field("position", op.position)
                    field("maximum", op.maximum)
                }
                is Attribute.Graphics -> for ((key, value) in op.properties) field("property$key", value)
                is Attribute.Padding -> for ((index, edge) in op.edges.withIndex()) field("edge$index", edge)
                is Attribute.ZIndex -> field("zIndex", op.z)
                is Attribute.Animation -> {
                    yield(ValueElement("animationId", op.id))
                    yield(ValueElement("duration", op.millis))
                    yield(ValueElement("motionDuration", op.motionMillis))
                }
                is DrawOp.Shape -> for ((index, value) in op.values.withIndex()) field("arg$index", value)
                is DrawOp.Transform -> for ((index, value) in op.values.withIndex()) field("arg$index", value)
                is DrawOp.Text -> {
                    yield(ValueElement("textId", op.id))
                    field("x", op.x)
                    field("y", op.y)
                }
                is DrawOp.Bitmap -> yield(ValueElement("bitmapId", op.id))
                is DrawOp.Path -> yield(ValueElement("pathId", op.id))
                is DrawOp.Mesh -> yield(ValueElement("meshId", op.id))
                is DrawOp.Run -> yield(ValueElement("body", op.program.body.drawing.map { OperationInspection(player, it) }))
            }
        }
}

private data class InspectorElement(
    val label: String,
    val player: Playback,
    val component: Node? = null,
    val attribute: Attribute? = null,
) : ModifierNodeElement<InspectorNode>() {
    override fun create() = InspectorNode(this)
    override fun update(node: InspectorNode) {
        node.element = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = label
        if (attribute != null) {
            val operation = OperationInspection(player, attribute)
            value = operation.nameFallback
            properties["operation"] = operation
        } else if (component != null) {
            value = component.id
            properties["componentId"] = component.id
            properties["component"] = ComponentInspection(player, component)
        } else {
            properties["profiles"] = player.document.profiles
            properties["operations"] = player.scene.operations
            properties["functions"] = player.scene.functions.keys
        }
    }
}

private class InspectorNode(var element: InspectorElement) : Modifier.Node(), SemanticsModifierNode {
    override fun SemanticsPropertyReceiver.applySemantics() {
        val component = element.component
        when (element.label) {
            "rcPlayerRoot" -> this[RcPlayerInspector.PlayerStateKey] = element.player
            "rcComponentOuter" -> if (component != null) {
                this[RcPlayerInspector.ComponentIdKey] = component.id
                this[RcPlayerInspector.ComponentKey] = ComponentInspection(element.player, component)
            }
            "rcComponentContent" -> if (component != null) {
                this[RcPlayerInspector.ContentComponentIdKey] = component.id
            }
        }
    }
}

internal fun Modifier.inspectRoot(player: Playback): Modifier =
    if (isDebugInspectorInfoEnabled) then(InspectorElement("rcPlayerRoot", player)) else this

internal fun Modifier.inspectComponent(player: Playback, node: Node, content: Boolean = false): Modifier =
    if (isDebugInspectorInfoEnabled) {
        then(InspectorElement(if (content) "rcComponentContent" else "rcComponentOuter", player, node))
    } else this

internal fun Modifier.inspectAttribute(player: Playback, attribute: Attribute): Modifier =
    if (isDebugInspectorInfoEnabled) then(InspectorElement("rcModifier", player, attribute = attribute)) else this

internal fun Playback.inspectNumber(id: Int): Number? = Snapshot.withoutReadObservation {
    val preview = object : Variables() {
        override val scene get() = this@inspectNumber.scene
        override val matrixEnabled get() = this@inspectNumber.matrixEnabled
        override fun raw(id: Int): Any? = peek(id)
    }
    Values(preview).get(id) as? Number
}
