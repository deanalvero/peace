package io.github.deanalvero.peace.internal

import kotlin.jvm.JvmInline

@JvmInline
internal value class Scalar(val bits: Int) {
    val variable: Int?
        get() = if ((bits and 0x7f800000) == 0x7f800000) {
            (bits and 0x3fffff).takeIf { it != 0 }
        } else null

    companion object {
        val Zero = Scalar(0)
        val One = Scalar(1f.toBits())
        fun reference(id: Int) = Scalar(0xff800000.toInt() or id)
        fun literal(value: Int) = Scalar(value.toFloat().toBits())
    }
}

internal data class Header(
    val api: Int,
    val width: Int,
    val height: Int,
    val profiles: Int,
    val densityMode: Int,
    val description: String?,
    val fields: Map<Int, Any> = emptyMap(),
    val capabilities: Long = 0L
)

internal data class Scene(
    val header: Header,
    val root: Group,
    val defaults: Map<Int, Any>,
    val names: Map<String, List<Binding>>,
    val styles: Map<Int, Map<Int, Int>>,
    val descriptionId: Int?,
    val behavior: RootBehavior?,
    val systemIds: Set<Int> = emptySet(),
    val measurements: List<Measurement> = emptyList(),
    val startup: List<Action> = emptyList(),
    val notices: List<io.github.deanalvero.peace.PlayerDiagnostic> = emptyList(),
    val wakes: List<Scalar> = emptyList(),
    val sounds: Map<Int, SoundSettings> = emptyMap(),
    val mappings: Map<Int, List<Mapping>> = emptyMap(),
    val bufferOwners: Map<Int, Int> = emptyMap(),
    val operations: Map<Int, Int> = emptyMap(),
    val definitions: Map<Int, Any> = defaults,
    val functions: Map<Int, FunctionBody> = emptyMap()
) {
    val components: ComponentIndex by lazy { ComponentIndex(this) }

    val scrollVariables: Set<Int> by lazy {
        buildSet {
            fun collect(group: Group) {
                for (item in group.modifiers) if (item is Attribute.Scroll) {
                    item.position.variable?.let(::add)
                    item.maximum.variable?.let(::add)
                    item.notch.variable?.let(::add)
                }
                for (child in group.children) collect(child.content)
            }
            collect(root)
        }
    }

    val scrollDirections: Int by lazy {
        var directions = ((header.fields[32] as? Int ?: 0) or (behavior?.scroll ?: 0)) and 3
        fun visit(group: Group) {
            for (attribute in group.modifiers) {
                if (attribute is Attribute.Scroll) directions = directions or if (attribute.horizontal) 1 else 2
            }
            for (child in group.children) {
                if (directions == 3) break
                visit(child.content)
            }
        }
        visit(root)
        directions
    }

    private val measurementsByComponent = measurements.groupBy { it.component }

    fun measurementsFor(node: Node): List<Measurement> {
        val own = measurementsByComponent[node.id].orEmpty()
        if (node.content.contentIds.isEmpty() || measurementsByComponent.isEmpty()) return own
        return buildList {
            addAll(own)
            for (id in node.content.contentIds.distinct()) {
                if (id != node.id) addAll(measurementsByComponent[id].orEmpty())
            }
        }
    }
}

internal data class Binding(val id: Int, val type: Int)
internal data class RootBehavior(val scroll: Int, val alignment: Int, val sizing: Int, val mode: Int)
internal enum class Layout {
    Root, Box, Row, Column, Flow, Canvas, Text, Image, Custom, Nested,
    State, FitBox, CollapsibleRow, CollapsibleColumn, TextInput
}

internal data class Group(
    val modifiers: List<Attribute>,
    val children: List<Node>,
    val drawing: List<DrawOp>,
    val areas: List<ClickArea>,
    val edits: List<ListEdit> = emptyList(),
    val effects: List<Action> = emptyList(),
    val contentIds: List<Int> = emptyList(),
    val canvas: Group? = null,
    val legacyCanvas: Group? = null,
    val deferred: Map<Int, Any> = emptyMap(),
    val bindings: List<Measurement> = emptyList()
)

internal data class Node(
    val layout: Layout,
    val id: Int,
    val content: Group,
    val horizontal: Int = 1,
    val vertical: Int = 4,
    val gap: Scalar = Scalar.Zero,
    val maxItems: Int = Int.MAX_VALUE,
    val maxLines: Int = Int.MAX_VALUE,
    val dataId: Int = -1,
    val text: Map<Int, Int> = emptyMap(),
    val scale: Int = 0,
    val alpha: Scalar = Scalar.One,
    val properties: List<CustomValue> = emptyList(),
    val input: InputOptions? = null,
    val animationId: Int = -1,
    val program: Program? = null
)

internal data class CustomValue(val key: Int, val type: Int, val bits: Int)
internal data class Measurement(val kind: Int, val component: Int, val id: Int)
internal class ImageSource(
    val width: Int, val height: Int,
    val url: String? = null, val bytes: ByteArray? = null, val rawType: Int = 0,
    val componentSized: Boolean = false,
    val componentId: Int = 0,
    val file: Boolean = false,
    val alphaOnly: Boolean = false
)
internal data class ColorSpec(val id: Int?, val rgba: List<Scalar>)
internal data class ClickArea(
    val id: Int,
    val description: Int,
    val bounds: List<Scalar>,
    val metadata: Int
)

internal sealed interface Attribute {
    class Compute(val type: Int, val bounds: Int, val animate: Boolean, val program: Program) : Attribute
    data object ContentDrawing : Attribute
    data object Ripple : Attribute
    data class Size(val width: Boolean, val type: Int, val value: Scalar) : Attribute
    data class Bounds(val type: Int, val min: Scalar, val max: Scalar) : Attribute
    data class Padding(val edges: List<Scalar>) : Attribute
    data class Offset(val x: Scalar, val y: Scalar) : Attribute
    data class ZIndex(val z: Scalar) : Attribute
    data class Graphics(val properties: Map<Int, Scalar>, val integers: Map<Int, Int>) : Attribute
    data class Clip(val radii: List<Scalar>?) : Attribute
    data class Surface(
        val color: ColorSpec,
        val shape: Int,
        val stroke: Scalar?,
        val radius: Scalar
    ) : Attribute
    data class Click(val actions: List<Action>, val trigger: Int = 0) : Attribute
    data class Touch(val event: Op, val actions: List<Action>) : Attribute
    data class Drag(val id: Int, val spec: TouchSpec) : Attribute
    data class PathClip(val id: Int) : Attribute
    data class Animation(
        val millis: Int, val easing: Int, val enter: Int, val exit: Int,
        val motionMillis: Int = millis, val motionEasing: Int = easing, val id: Int = -1,
        val enterSequence: Int = 0, val exitSequence: Int = 0,
        val enterFunction: Int = -1, val exitFunction: Int = -1
    ) : Attribute
    data class Priority(val vertical: Boolean, val value: Scalar) : Attribute
    data class Marquee(
        val iterations: Int, val focused: Boolean, val repeat: Int, val initial: Int,
        val spacing: Scalar, val velocity: Float
    ) : Attribute
    data class Scroll(
        val horizontal: Boolean, val position: Scalar, val maximum: Scalar, val notch: Scalar, val body: Program
    ) : Attribute
    data class AlignBy(val line: Scalar) : Attribute
    data class Visibility(val id: Int) : Attribute
    data class Semantics(
        val description: Int,
        val role: Int,
        val text: Int,
        val state: Int,
        val mode: Int,
        val enabled: Boolean,
        val clickable: Boolean
    ) : Attribute
}

internal sealed interface Action {
    class Haptic(val type: Int) : Action
    class Play(val id: Int) : Action
    class Message(val id: Int, val value: Scalar, val flags: Int) : Action
    class Controlled(
        val rule: Control, val body: List<Action>, val locals: Map<Int, Any> = emptyMap()
    ) : Action
    class Edit(val change: ListEdit) : Action
    data class Host(val id: Int, val metadata: Int?) : Action
    data class Named(val name: Int, val type: Int, val value: Int) : Action
    data class SetInt(val id: Int, val value: Int) : Action
    data class SetFloat(val id: Int, val value: Scalar) : Action
    data class Evaluate(val id: Int, val source: Int, val integer: Boolean) : Action
    data class SetText(val id: Int, val source: Int) : Action
}

internal sealed interface DrawOp {
    class Run(val program: Program) : DrawOp
    class Mesh(val id: Int, val mode: Int, val image: Int, val matrix: Pair<Scalar, Scalar>? = null) : DrawOp
    class Compare(val rule: ParticleRule, val body: Group) : DrawOp
    class Simulate(val step: ParticleStep, val body: Group) : DrawOp
    class Measure(val id: Int, val text: Int, val type: Int, val font: Int = -1, val spacing: Scalar = Scalar.Zero) : DrawOp
    class Along(
        val text: Int, val path: Int, val vertical: Scalar, val horizontal: Scalar,
        val circle: CircleText? = null
    ) : DrawOp
    class PathMatrix(val path: Int, val percent: Scalar, val offset: Scalar, val flags: Int) : DrawOp
    class Glyphs(
        val text: Int, val font: Int, val start: Scalar, val end: Scalar,
        val x: Scalar, val y: Scalar, val spacing: Scalar,
        val anchor: Anchor? = null, val path: Int? = null
    ) : DrawOp
    class Target(val id: Int, val mode: Int, val color: Int) : DrawOp
    data object Content : DrawOp
    data class Transform(val kind: Op, val values: List<Scalar>) : DrawOp
    data class Path(val id: Int, val tween: Tween? = null) : DrawOp
    data class Clip(val id: Int, val difference: Boolean) : DrawOp
    data class Bitmap(
        val id: Int, val src: List<Scalar>?, val dst: List<Scalar>, val description: Int,
        val scale: Int = 6, val factor: Scalar = Scalar.One
    ) : DrawOp
    data class Paint(val changes: List<PaintChange>) : DrawOp
    data class Shape(val kind: Op, val values: List<Scalar>) : DrawOp
    data class Theme(val value: Int) : DrawOp
    data class Text(
        val id: Int,
        val start: Int,
        val end: Int,
        val x: Scalar,
        val y: Scalar,
        val rtl: Boolean,
        val anchor: Anchor? = null,
        val contextStart: Int = start,
        val contextEnd: Int = end
    ) : DrawOp
}

internal data class Anchor(val x: Scalar, val y: Scalar, val baselineRelative: Boolean)
internal data class PaintChange(val kind: Int, val value: Int, val gradient: Gradient? = null, val words: List<Int> = emptyList())
internal data class Gradient(
    val type: Int, val mask: Int, val colors: List<Int>, val stops: List<Scalar>,
    val geometry: List<Scalar>, val tile: Int
)
