package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.ComponentNode
import io.github.deanalvero.peace.core.ComponentSpec
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol

@PeaceDsl
public class PeaceScope internal constructor(
    internal val plan: Plan,
    private val path: List<String?>
) {
    private val nodes = mutableListOf<ComponentNode>()
    private val writes = mutableListOf<Write>()
    private var open = true

    internal fun close() {
        open = false
    }

    internal fun emit(output: OperationScope) {
        writes.forEach { it(output) }
    }

    private fun node(
        op: Op,
        modifier: Modifier,
        key: Int?,
        spec: ComponentSpec? = null,
        configId: Id? = null,
        propertyCount: Int = 0,
        strings: Map<Int, String> = emptyMap(),
        content: (PeaceScope.() -> Unit)?,
        fields: Write
    ) {
        check(open)
        val label = spec?.config ?: op.name
        val location = (path + label).joinToString(" / ") { it ?: "Layout" }
        require(2 * path.size + 4 <= Protocol.MaxDepth) { "Container too deep at $location" }
        val id = plan.reserve(key)
        val contentId = if (content == null) null else plan.reserve()
        val modifiers = modifier.prepare(plan)
        val child = PeaceScope(plan, path + spec?.config)
        content?.invoke(child)
        child.close()
        val tree = ComponentNode(spec?.config, strings, child.nodes.toList())
        if (spec != null) {
            require(tree.children.size in spec.childCount) { "Invalid children at $location" }
            try {
                spec.validate(tree, path)
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("$location: ${error.message}", error)
            }
        }
        nodes += tree
        writes += {
            if (configId == null) op(op, id.value, -1)
            else op(Op.Custom, id.value, -1, configId.value, propertyCount)
            fields()
            modifiers()
            if (contentId != null) {
                op(Op.Content, contentId.value)
                child.emit(this)
                end()
            }
            end()
        }
    }

    fun Column(
        modifier: Modifier = Modifier,
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Dp = 0.dp,
        key: Int? = null,
        content: PeaceScope.() -> Unit
    ) = node(Op.Column, modifier, key, content = content) {
        word(horizontal)
        word(vertical)
        word(gap.value.f)
    }

    fun Row(
        modifier: Modifier = Modifier,
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Dp = 0.dp,
        key: Int? = null,
        content: PeaceScope.() -> Unit
    ) = node(Op.Row, modifier, key, content = content) {
        word(horizontal)
        word(vertical)
        word(gap.value.f)
    }

    fun Box(
        modifier: Modifier = Modifier,
        horizontal: Int = 2,
        vertical: Int = 2,
        key: Int? = null,
        content: PeaceScope.() -> Unit
    ) = node(Op.Box, modifier, key, content = content) {
        word(horizontal)
        word(vertical)
    }

    fun StateLayout(
        state: IntRef,
        modifier: Modifier = Modifier,
        key: Int? = null,
        content: PeaceScope.() -> Unit
    ) {
        val index = plan.use(state)
        node(Op.State, modifier, key, content = content) {
            word(2)
            word(2)
            word(index.value)
        }
    }

    fun Text(
        value: String,
        size: Int = 16,
        weight: Int = 400,
        color: Int = 0xff000000.toInt(),
        family: Int = 1,
        modifier: Modifier = Modifier,
        key: Int? = null,
        maxLines: Int = 1,
        scaleWithFont: Boolean = false
    ) = textNode(plan.literal(value), size, weight, color, family, modifier, key, maxLines, scaleWithFont)

    fun Text(
        value: TextRef,
        size: Int = 16,
        weight: Int = 400,
        color: Int = 0xff000000.toInt(),
        family: Int = 1,
        modifier: Modifier = Modifier,
        key: Int? = null,
        maxLines: Int = 1,
        scaleWithFont: Boolean = false
    ) = textNode(plan.use(value), size, weight, color, family, modifier, key, maxLines, scaleWithFont)

    private fun textNode(
        id: Id, size: Int, weight: Int, color: Int, family: Int, modifier: Modifier,
        key: Int?, maxLines: Int, scaleWithFont: Boolean
    ) {
        require(size > 0 && weight in 1..1000 && maxLines > 0)
        val scaled = if (scaleWithFont) plan.scaledTextSize(size) else null
        node(Op.Text, modifier, key, content = null) {
            word(id.value)
            word(color)
            word(if (scaled == null) size.f else ref(scaled.value))
            word(0)
            word(weight.f)
            word(family)
            word(1)
            word(3)
            word(maxLines)
        }
    }

    fun TextInput(
        value: MutableTextRef,
        hint: String,
        maxLength: Int,
        modifier: Modifier = Modifier,
        options: TextInputOptions = TextInputOptions(),
        key: Int? = null
    ) {
        val binding = plan.use(value)
        val placeholder = plan.literal(hint)
        node(Op.TextInput, modifier, key, content = null) {
            word(binding.value)
            inputFields(placeholder.value, maxLength, options)
        }
    }

    fun Image(
        image: ImageRef,
        modifier: Modifier = Modifier,
        scale: Int = 4,
        alpha: Float = 1f,
        key: Int? = null
    ) {
        require(image.owner === plan.owner && scale in 0..7 && alpha in 0f..1f)
        node(Op.Image, modifier, key, content = null) {
            word(image.slot.value)
            word(scale)
            word(alpha.f)
        }
    }

    fun Canvas(
        width: Dp,
        height: Dp,
        key: Int? = null,
        draw: DrawScope.() -> Unit
    ) {
        val canvas = plan.reserve()
        val drawing = DrawScope().apply(draw).operations.toList()
        node(Op.Canvas, Modifier.width(width).height(height), key, content = {
            writes += {
                op(Op.CanvasContent, canvas.value)
                op(Op.Save)
                op(Op.Scale, ref(27), ref(27), 0.f, 0.f)
                drawing.forEach { it(this) }
                op(Op.Restore)
                end()
            }
        }) {}
    }

    fun CustomComponent(
        spec: ComponentSpec,
        modifier: Modifier = Modifier,
        key: Int? = null,
        properties: PropertyScope.() -> Unit = {},
        content: PeaceScope.() -> Unit = {}
    ) {
        require(plan.target.components[spec.config] === spec) {
            "Contract ${spec.config} v${spec.version} is not enabled for this target"
        }
        plan.required[spec.config] = spec.version
        val name = plan.literal(spec.config)
        val props = PropertyScope(plan, spec).apply(properties)
        val writes = props.finish()
        node(Op.Custom, modifier, key, spec, name, writes.size, props.strings.toMap(), content) {
            writes.forEach { it(this) }
        }
    }
}

@PeaceDsl
public class DrawScope internal constructor() {
    internal val operations = mutableListOf<Write>()

    fun color(argb: Long) {
        operations += { color(argb) }
    }

    fun stroke(width: Int) {
        require(width >= 0)
        operations += { stroke(width) }
    }

    fun line(x: Int, y: Int, x2: Int, y2: Int) {
        operations += { line(x, y, x2, y2) }
    }

    fun circle(x: Int, y: Int, radius: Int) {
        require(radius >= 0)
        operations += { circle(x, y, radius) }
    }

    fun rect(left: Int, top: Int, right: Int, bottom: Int) {
        operations += { rect(left, top, right, bottom) }
    }

    fun oval(left: Int, top: Int, right: Int, bottom: Int) {
        operations += { oval(left, top, right, bottom) }
    }
}
