package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol

public val Number.f: Int get() = toFloat().toRawBits()
public fun ref(id: Int): Int = Protocol.reference(id)
public fun math(code: Int): Int = ref(0x310000 + code)

internal fun utf8(value: String): ByteArray {
    require(value.length <= Protocol.MaxTextBytes)
    return value.encodeToByteArray(throwOnInvalidSequence = true).also {
        require(it.size <= Protocol.MaxTextBytes) { "Text exceeds the UTF-8 resource limit" }
    }
}

@PeaceDsl
public class OperationScope internal constructor(
    private val target: Target,
    private val documentWidth: Int,
    private val documentHeight: Int
) {
    private var buffer = ByteArray(512)
    private var length = 0
    private var pixels = 0L
    private var roots = 0
    private var depth = 0
    private val modifiers = IntArray(Protocol.MaxDepth + 1)
    private var targetDepth = 0
    private val macros = mutableMapOf<Int, Pair<Int, Int>>()
    private var expansionBytes = 0
    private var saves = 0
    internal var operations = 0
        private set

    internal fun finish(layout: Boolean): ByteArray {
        require((roots == 1) == layout) { "Unexpected root count $roots" }
        require(depth == 0) { "Missing container end" }
        require(targetDepth == 0) { "Unbalanced offscreen targets" }
        require(saves == 0) { "Unbalanced canvas save" }
        return bytes()
    }

    private var nextText = 4000
    private var nextNode = 1000
    private var nextValue = 100

    fun valueId(): Int {
        check(nextValue < 1000)
        return nextValue++
    }

    fun nodeId(): Int {
        check(nextNode < 4000)
        return nextNode++
    }

    internal fun bytes() = buffer.copyOf(length)

    private fun reserve(count: Int) {
        require(count in 0..Protocol.MaxBytes - length) { "Document exceeds 4 MiB" }
        if (length + count > buffer.size) {
            buffer = buffer.copyOf(minOf(Protocol.MaxBytes, (length + count) * 2))
        }
    }

    fun byte(value: Int) {
        reserve(1)
        buffer[length++] = value.toByte()
    }

    fun short(value: Int) {
        byte(value ushr 8)
        byte(value)
    }

    fun word(value: Int) {
        short(value ushr 16)
        short(value)
    }

    fun field(key: Int, value: Int) {
        byte(key)
        word(value)
    }

    internal fun property(tag: Int, value: Int) {
        short(tag)
        short(4)
        word(value)
    }

    fun opProperty(key: Int, type: Int, value: Int) {
        require(key in Short.MIN_VALUE..Short.MAX_VALUE && type in 0..9)
        short(key)
        short(type)
        word(value)
    }

    private fun track(code: Op) {
        when (code) {
            Op.End -> require(--depth >= 0) { "Unexpected container end" }
            Op.Root, Op.Component, Op.Box, Op.Row, Op.Column, Op.State, Op.FitBox, Op.Flow,
            Op.CollapsibleRow, Op.CollapsibleColumn, Op.Custom, Op.Text, Op.CoreText,
            Op.TextInput, Op.Image, Op.Canvas, Op.CanvasOperations, Op.CanvasContent, Op.Content,
            Op.Nested, Op.Click, Op.MultiClick, Op.TouchDown, Op.TouchUp, Op.TouchCancel,
            Op.Scroll, Op.RunActions, Op.Conditional, Op.Loop, Op.ParticleLoop, Op.ForEach,
            Op.Compute, Op.Define, Op.Expand, Op.Reference, Op.Function, Op.EventHandler,
            Op.PropertyListener -> {
                require(++depth <= Protocol.MaxDepth) { "Container depth exceeded" }
                modifiers[depth] = 0
            }
            else -> Unit
        }
    }

    private fun countModifier(code: Op) {
        when (code) {
            Op.Width, Op.Height, Op.WidthIn, Op.HeightIn, Op.Padding, Op.Offset, Op.Background,
            Op.Border, Op.Visibility, Op.Clip, Op.RoundedClip, Op.Graphics, Op.Scroll,
            Op.Ripple, Op.Priority, Op.Semantics, Op.Click, Op.ZIndex, Op.Marquee, Op.AlignBy,
            Op.PathClipModifier, Op.ContentDrawing, Op.TouchDown, Op.TouchUp, Op.TouchCancel -> {
                require(++modifiers[depth] <= Protocol.MaxModifiers) { "Modifier limit exceeded" }
            }
            else -> Unit
        }
    }

    fun op(code: Op, vararg values: Int) {
        require(++operations <= Protocol.MaxOperations) { "Operation limit exceeded" }
        require(Protocol.permits(code, target.api, target.profile, target.circularText)) {
            "$code is unavailable in profile ${target.profile}"
        }
        countModifier(code)
        track(code)
        if (code == Op.Offscreen) {
            targetDepth += if (values.first() == 0) -1 else 1
            require(targetDepth in 0..32) { "Invalid offscreen target nesting" }
        }
        if (code == Op.Bitmap) {
            require(values.size >= 3)
            val w = values[1] and 0xffff
            val h = values[2] and 0xffff
            pixels += w.toLong() * h
            require(w > 0 && h > 0 && pixels <= Protocol.MaxPixels) { "Invalid bitmap size" }
        }
        if (code == Op.Root) require(++roots == 1) { "Only one layout root is allowed" }
        if (code == Op.Custom) require(values.size == 4 && values[3] in 0..Protocol.MaxProperties)
        if (code == Op.Save) saves++
        if (code == Op.Restore) require(--saves >= 0) { "Restore without save" }
        byte(code.code)
        values.forEach(::word)
    }

    fun data(bytes: ByteArray) {
        word(bytes.size)
        reserve(bytes.size)
        bytes.copyInto(buffer, length)
        length += bytes.size
    }

    fun text(value: String, id: Int = nextText++): Int {
        require(id in Protocol.SystemIds + 1 until Protocol.MaxStateIds)
        val encoded = utf8(value)
        op(Op.TextData, id)
        data(encoded)
        return id
    }

    fun bind(id: Int, type: Int, name: String) {
        op(Op.Named, id, type)
        data(utf8("USER:$name"))
    }

    fun transformPoint(matrix: Int, x: Int, y: Int, outX: Int, outY: Int) {
        op(Op.MatrixVector)
        short(0)
        word(matrix)
        word(2)
        word(outX)
        word(outY)
        word(2)
        word(x.f)
        word(y.f)
    }

    fun loop(index: Int, from: Int, until: Int, block: OperationScope.() -> Unit) {
        op(Op.Loop, index, from.f, 1.f, until.f)
        block()
        end()
    }

    fun whenLessThan(a: Int, b: Int, block: OperationScope.() -> Unit) {
        op(Op.Conditional)
        byte(2)
        word(a)
        word(b)
        block()
        end()
    }

    fun function(id: Int, vararg parameters: Int, block: OperationScope.() -> Unit) {
        op(Op.Function, id, parameters.size, *parameters)
        block()
        end()
    }

    fun call(id: Int, vararg inputs: Int) = op(Op.Call, id, inputs.size, *inputs)

    fun expression(id: Int, vararg tokens: Int) = op(Op.FloatExpression, id, tokens.size, *tokens)

    fun number(id: Int, source: Int, suffix: String) {
        op(Op.TextFromFloat, id + 1, ref(source), 5 shl 16, 5)
        op(Op.TextMerge, id, id + 1, text(suffix))
    }

    fun color(argb: Long) = op(Op.Paint, 2, 4, argb.toInt())
    fun rect(x: Int, y: Int, right: Int, bottom: Int) = op(Op.Rect, x.f, y.f, right.f, bottom.f)
    fun circle(x: Int, y: Int, radius: Int) = op(Op.Circle, x.f, y.f, radius.f)
    fun oval(x: Int, y: Int, right: Int, bottom: Int) = op(Op.Oval, x.f, y.f, right.f, bottom.f)

    fun pill(x: Int, y: Int, w: Int, h: Int) =
        op(Op.RoundRect, x.f, y.f, (x + w).f, (y + h).f, (h / 2f).f, (h / 2f).f)

    fun paper(argb: Long) {
        color(argb)
        rect(0, 0, documentWidth, documentHeight)
    }

    fun font(size: Int, color: Int, family: Int = 1, weight: Int = 600) =
        op(Op.Paint, 6, 4, color, 1, size.f, (weight shl 16) or 16, family)

    fun drawText(id: Int, x: Int, y: Int, centered: Boolean = false) =
        op(Op.AnchoredText, id, x.f, y.f, if (centered) 0.f else (-1).f, Float.NaN.toBits(), 0)

    fun bitmap(id: Int, x: Int = 0, y: Int = 0, w: Int = documentWidth, h: Int = documentHeight) =
        op(Op.DrawBitmap, id, x.f, y.f, (x + w).f, (y + h).f, 0)

    fun line(x1: Int, y1: Int, x2: Int, y2: Int) = op(Op.Line, x1.f, y1.f, x2.f, y2.f)

    fun stroke(width: Int) = op(Op.Paint, 4, 5, width.f, (1 shl 16) or 7, (1 shl 16) or 8)
    fun solid() = op(Op.Paint, 1, 8)

    fun area(action: Int, label: String, x: Int, y: Int, w: Int, h: Int) {
        val description = text(label)
        op(Op.ClickArea, action, description, x.f, y.f, (x + w).f, (y + h).f, description)
    }

    fun strings(id: Int, labels: List<String>) {
        val ids = labels.map { text(it) }.toIntArray()
        op(Op.IdList, id, ids.size, *ids)
    }

    fun end() = op(Op.End)
    fun root(content: OperationScope.() -> Unit) {
        op(Op.Root, 1)
        content()
        end()
    }

    fun screen() {
        fill()
        op(Op.Height, 1, 1.f)
    }

    fun drawing(width: Int, height: Int, draw: OperationScope.() -> Unit) {
        op(Op.Canvas, nodeId(), -1)
        width(width)
        height(height)
        op(Op.Content, nodeId())
        op(Op.CanvasContent, nodeId())
        op(Op.Save)
        op(Op.Scale, ref(27), ref(27), 0.f, 0.f)
        draw()
        op(Op.Restore)
        end()
        end()
        end()
    }

    fun macro(id: Int, vararg parameters: Int, body: OperationScope.() -> Unit) {
        require(id !in macros && parameters.size <= 256 && parameters.distinct().size == parameters.size)
        val scope = OperationScope(target, documentWidth, documentHeight)
        scope.body()
        op(Op.Define, id, parameters.size, *parameters)
        val bytes = scope.finish(false)
        macros[id] = parameters.size to bytes.size
        data(bytes)
        end()
    }

    fun expand(id: Int, vararg arguments: Int) {
        val (arity, size) = requireNotNull(macros[id]) { "Unknown macro $id" }
        require(arguments.size == arity) { "Expected $arity arguments for macro $id" }
        require(size <= Protocol.MaxExpansionBytes - expansionBytes) { "Expansion limit exceeded" }
        expansionBytes += size
        op(Op.Expand, id, arguments.size, *arguments)
        end()
    }

    fun setInt(id: Int, value: Int) = op(Op.SetInt, id, value)

    fun setIntExpression(id: Int, expression: Int) = op(Op.SetIntExpression, 0, id, 0, expression)

    fun setFloatExpression(id: Int, expression: Int) = op(Op.SetFloatExpression, id, expression)

    fun setText(id: Int, text: Int) = op(Op.SetText, id, text)

    fun hostAction(id: Int, metadata: Int? = null) {
        if (metadata == null) op(Op.Host, id) else op(Op.HostMetadata, id, metadata)
    }

    fun haptic(type: Int) = op(Op.Haptic, type)

    fun visibility(id: Int) = op(Op.Visibility, id)

    fun offset(x: Int, y: Int) = op(Op.Offset, x.f, y.f)

    fun horizontalScroll() {
        op(Op.Scroll, 1, 0.f, ref(valueId()), ref(valueId()))
        end()
    }

    fun TextInput(
        value: Int,
        hint: Int,
        maxLength: Int,
        color: Int,
        size: Int = 18,
        weight: Int = 500,
        modifiers: OperationScope.() -> Unit = {}
    ) {
        require(maxLength > 0 && size > 0 && weight in 1..1000)
        op(Op.TextInput, nodeId(), -1, value)
        short(5)
        field(2, 7)
        field(3, 17)
        field(4, maxLength)
        field(5, 3)
        field(6, hint)
        modifiers()
        op(Op.Content, nodeId())
        op(Op.CoreText, value)
        short(6)
        field(1, nodeId())
        field(3, color)
        field(5, size.f)
        field(7, weight.f)
        field(9, 1)
        field(11, 1)
        fill()
        end()
        end()
        end()
    }

    fun verticalScroll() {
        op(Op.Scroll, 0, 0.f, ref(valueId()), ref(valueId()))
        end()
    }

    fun fillHeight() = op(Op.Height, 1, 1.f)

    fun weightWidth() = op(Op.Width, 3, 1.f)

    fun weightHeight() = op(Op.Height, 3, 1.f)

    fun ripple() = op(Op.Ripple)

    fun Text(value: String, size: Int, weight: Int, color: Int, family: Int = 1) =
        label(text(value), size, weight, color, family)

    fun Text(id: Int, size: Int, weight: Int, color: Int, family: Int = 1) =
        label(id, size, weight, color, family)

    fun Box(
        horizontal: Int = 2,
        vertical: Int = 2,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.Box, horizontal, vertical,
        animation = animation, modifiers = modifiers, content = content
    )

    fun Column(
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.Column, horizontal, vertical, gap,
        animation = animation, modifiers = modifiers, content = content
    )

    fun Row(
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.Row, horizontal, vertical, gap,
        animation = animation, modifiers = modifiers, content = content
    )

    fun FitBox(
        horizontal: Int = 2,
        vertical: Int = 2,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.FitBox, horizontal, vertical,
        animation = animation, modifiers = modifiers, content = content
    )

    fun CollapsibleColumn(
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.CollapsibleColumn, horizontal, vertical, gap,
        animation = animation, modifiers = modifiers, content = content
    )

    fun CollapsibleRow(
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.CollapsibleRow, horizontal, vertical, gap,
        animation = animation, modifiers = modifiers, content = content
    )

    fun StateLayout(
        horizontal: Int = 2,
        vertical: Int = 2,
        state: Int,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) = container(
        Op.State, horizontal, vertical, state = state,
        animation = animation, modifiers = modifiers, content = content
    )

    fun container(
        kind: Op,
        horizontal: Int = 2,
        vertical: Int = 2,
        gap: Int = 0,
        state: Int = 0,
        animation: Int = -1,
        modifiers: OperationScope.() -> Unit = {},
        content: OperationScope.() -> Unit
    ) {
        op(kind, nodeId(), animation, horizontal, vertical)
        if (kind in listOf(Op.Row, Op.Column, Op.CollapsibleRow, Op.CollapsibleColumn)) word(gap.f)
        if (kind == Op.State) word(state)
        modifiers()
        op(Op.Content, nodeId())
        content()
        end()
        end()
    }

    fun width(size: Int) = op(Op.Width, 6, size.f)
    fun height(size: Int) = op(Op.Height, 6, size.f)
    fun fill() = op(Op.Width, 1, 1.f)
    fun corners(radius: Int) = op(Op.RoundedClip, radius.f, radius.f, radius.f, radius.f)
    fun padding(x: Int, y: Int) = op(Op.Padding, x.f, y.f, x.f, y.f)

    fun background(color: Int) {
        fun channel(shift: Int) = (((color ushr shift) and 255) / 255f).f
        op(Op.Background, 0, 0, 0, 0, channel(16), channel(8), channel(0), channel(24), 0)
    }

    fun semantics(
        description: Int,
        role: Int,
        state: Int = 0,
        enabled: Boolean = true,
        clickable: Boolean = false
    ) {
        op(Op.Semantics, description)
        byte(role)
        word(0)
        word(state)
        byte(2)
        byte(if (enabled) 1 else 0)
        byte(if (clickable) 1 else 0)
    }

    fun click(
        description: Int,
        enabled: Boolean = true,
        role: Int = 0,
        state: Int = 0,
        actions: OperationScope.() -> Unit
    ) {
        semantics(description, role, state, enabled, clickable = true)
        op(Op.Click)
        actions()
        end()
    }

    fun label(id: Int, size: Int, weight: Int, color: Int, family: Int = 1) {
        op(Op.Text, nodeId(), -1, id, color, size.f, 0, weight.f, family, 1, 3, 1)
        end()
    }
}
