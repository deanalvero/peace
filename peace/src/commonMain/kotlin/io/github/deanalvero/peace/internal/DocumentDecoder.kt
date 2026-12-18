package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException

internal class DocumentDecoder(bytes: ByteArray) {
    private val wire = Wire(bytes)
    private val header = wire.header()
    private val defaults = mutableMapOf<Int, Any>()
    private val names = mutableMapOf<String, MutableList<Binding>>()
    private val mappings = mutableMapOf<Int, MutableList<Mapping>>()
    private val styles = mutableMapOf<Int, Map<Int, Int>>()
    private val measurements = mutableListOf<Measurement>()
    private var bitmapPixels = 0L
    private var description: Int? = null
    private var behavior: RootBehavior? = null

    fun decode(): Scene {
        val root = group(0)
        return Scene(
            header, root, defaults, names, styles, description,
            behavior, wire.systemIds, measurements, mappings,
        )
    }

    private fun checkDepth(depth: Int) {
        if (depth > 48) wire.fail("Container nesting exceeds 48 levels")
    }

    private fun next(): Op {
        val op = wire.op()
        val profiles = header.profiles
        val family = profiles and 0x300
        val allowed = when (op) {
            Op.CoreText, Op.TextStyle, Op.AlignBy -> header.api >= 7 && family != 0
            Op.Custom, Op.TextInput -> header.api >= 7 && family == 0x200 && profiles and 1 != 0
            Op.Constraints, Op.Nested, Op.Flow, Op.MultiClick, Op.PathClipModifier,
            Op.Binary, Op.MapVariable -> header.api >= 7 && family != 0 && profiles and 1 != 0
            Op.RootBehavior -> header.api == 6 || (family != 0 && profiles and 2 != 0)
            Op.Comment -> header.api >= 7
            else -> true
        }
        if (!allowed) throw DocumentException(wire.position - 1, "$op outside declared profile")
        return op
    }

    private fun group(depth: Int): Group = with(wire) {
        checkDepth(depth)
        val modifiers = mutableListOf<Attribute>()
        val children = mutableListOf<Node>()
        val drawing = mutableListOf<DrawOp>()
        val areas = mutableListOf<ClickArea>()
        while (true) {
            if (exhausted) {
                if (depth != 0) fail("Unclosed container")
                break
            }
            val op = next()
            when (op) {
                Op.Header -> fail("Duplicate header")
                Op.End -> {
                    if (depth == 0) fail("Unexpected container end")
                    break
                }
                Op.Comment -> text()
                Op.Description -> description = int()
                Op.RootBehavior -> behavior = RootBehavior(int(), int(), int(), int())
                Op.Root, Op.Box, Op.Row, Op.Column, Op.Flow, Op.Canvas, Op.Text, Op.CoreText,
                Op.Image, Op.Custom, Op.Nested, Op.TextInput, Op.State, Op.FitBox,
                Op.CollapsibleRow, Op.CollapsibleColumn -> children += node(op, depth + 1)

                Op.Content, Op.CanvasContent, Op.CanvasOperations -> {
                    if (op != Op.CanvasOperations) int()
                    val inner = group(depth + 1)
                    modifiers += inner.modifiers
                    children += inner.children
                    drawing += inner.drawing
                    areas += inner.areas
                }
                Op.TouchDown, Op.TouchUp, Op.TouchCancel -> modifiers += Attribute.Touch(op, actions(depth + 1))
                Op.TouchExpression -> {
                    val id = int()
                    val spec = touch()
                    defaults[id] = spec
                    modifiers += Attribute.Drag(id, spec)
                }
                Op.Animation -> {
                    int()
                    long()
                    val duration = Float.fromBits(int())
                    if (duration !in 0f..3_600_000f) fail("Invalid visibility duration")
                    val curve = int()
                    val enter = int() and 255
                    val exit = int() and 255
                    if (enter > 5 || exit > 5) fail("Unsupported visibility transition")
                    modifiers += Attribute.Animation(duration.toInt(), curve, enter, exit)
                }
                Op.PathClipModifier -> modifiers += Attribute.PathClip(int())
                Op.MultiClick -> {
                    val trigger = count(int(), 2)
                    modifiers += Attribute.Click(actions(depth + 1), trigger)
                }
                Op.Ripple -> Unit
                Op.Click -> modifiers += Attribute.Click(actions(depth + 1))
                Op.ClickArea -> areas += ClickArea(int(), int(), scalars(4), int())
                Op.Priority -> modifiers += Attribute.Priority(count(int(), 1) == 1, scalar())
                Op.Marquee -> modifiers += marquee()
                Op.Scroll -> {
                    val horizontal = int() != 0
                    val position = scalar()
                    long()
                    if (next() != Op.End) fail("Scroll expressions are unsupported")
                    modifiers += Attribute.Scroll(horizontal, position)
                }
                Op.AlignBy -> {
                    modifiers += Attribute.AlignBy(scalar())
                    int()
                }
                Op.Width, Op.Height -> {
                    val type = count(int(), 8)
                    modifiers += Attribute.Size(op == Op.Width, type, scalar())
                }
                Op.WidthIn, Op.HeightIn, Op.Constraints -> {
                    val type = when (op) {
                        Op.WidthIn -> 0
                        Op.HeightIn -> 1
                        else -> count(byte(), 3)
                    }
                    modifiers += Attribute.Bounds(type, scalar(), scalar())
                }
                Op.Padding -> modifiers += Attribute.Padding(scalars(4))
                Op.Offset -> modifiers += Attribute.Offset(scalar(), scalar())
                Op.ZIndex -> modifiers += Attribute.ZIndex(scalar())
                Op.Clip -> modifiers += Attribute.Clip(null)
                Op.RoundedClip -> modifiers += Attribute.Clip(scalars(4))
                Op.Graphics -> modifiers += graphics()
                Op.Background, Op.Border -> modifiers += surface(op == Op.Border)
                Op.Visibility -> modifiers += Attribute.Visibility(int())
                Op.Semantics -> modifiers += Attribute.Semantics(
                    int(), byte(), int(), int(), byte(), boolean(), boolean(),
                )
                Op.Save, Op.Restore -> drawing += DrawOp.Transform(op, emptyList())
                Op.Translate, Op.Skew -> drawing += DrawOp.Transform(op, scalars(2))
                Op.Rotate -> drawing += DrawOp.Transform(op, scalars(3))
                Op.Scale, Op.ClipRect -> drawing += DrawOp.Transform(op, scalars(4))
                Op.ClipPath -> {
                    val packed = int()
                    val mode = count(packed ushr 24, 2)
                    drawing += DrawOp.Clip(packed and 0xfffff, mode == 1)
                }
                Op.DrawPath -> drawing += DrawOp.Path(int())
                Op.DrawTweenPath -> drawing += DrawOp.Path(int(), Tween(int(), scalar(), scalar(), scalar()))
                Op.DrawBitmap -> drawing += DrawOp.Bitmap(int(), null, scalars(4), int())
                Op.DrawBitmapInt -> {
                    val id = int()
                    val src = List(4) { Scalar.literal(int()) }
                    drawing += DrawOp.Bitmap(id, src, List(4) { Scalar.literal(int()) }, int())
                }
                Op.DrawBitmapScaled -> {
                    val id = int()
                    val src = scalars(4)
                    val dst = scalars(4)
                    val mode = count(int(), 7)
                    val factor = scalar()
                    drawing += DrawOp.Bitmap(id, src, dst, int(), mode, factor)
                }
                Op.Theme -> drawing += DrawOp.Theme(int())
                Op.Paint -> drawing += paint()
                Op.Rect, Op.Oval, Op.Line -> drawing += DrawOp.Shape(op, scalars(4))
                Op.RoundRect, Op.Arc, Op.Sector -> drawing += DrawOp.Shape(op, scalars(6))
                Op.Circle -> drawing += DrawOp.Shape(op, scalars(3))
                Op.AnchoredText -> {
                    val id = int()
                    val x = scalar()
                    val y = scalar()
                    val panX = scalar()
                    val panY = scalar()
                    val flags = int()
                    val anchor = Anchor(panX, panY, flags and 8 != 0)
                    drawing += DrawOp.Text(id, 0, -1, x, y, flags and 1 != 0, anchor)
                }
                Op.DrawText -> {
                    val id = int()
                    val start = int()
                    val end = int()
                    int()
                    int()
                    drawing += DrawOp.Text(id, start, end, scalar(), scalar(), boolean())
                }
                else -> if (!data(op)) fail("Unexpected $op outside an action container")
            }
            if (modifiers.size > 96) fail("Too many modifiers on one component")
        }
        Group(modifiers, children, drawing, areas)
    }

    private fun node(op: Op, depth: Int): Node = with(wire) {
        if (op == Op.CoreText) {
            val textId = int()
            val fields = style()
            return Node(Layout.Text, fields[1] ?: -1, group(depth), dataId = textId, text = fields)
        }
        val id = int()
        if (op == Op.Root) return Node(Layout.Root, id, group(depth))
        int()
        when (op) {
            Op.State -> {
                val horizontal = int()
                val vertical = int()
                val indexId = int()
                Node(Layout.State, id, group(depth), horizontal, vertical, dataId = indexId)
            }
            Op.TextInput -> {
                val textId = int()
                val options = inputOptions()
                Node(Layout.TextInput, id, group(depth), dataId = textId, input = options)
            }
            Op.Row, Op.Column, Op.Flow, Op.Box, Op.FitBox, Op.CollapsibleRow, Op.CollapsibleColumn -> {
                val horizontal = int()
                val vertical = int()
                val gap = if (op == Op.Box || op == Op.FitBox) Scalar.Zero else scalar()
                val layout = when (op) {
                    Op.Row -> Layout.Row
                    Op.Column -> Layout.Column
                    Op.Flow -> Layout.Flow
                    Op.FitBox -> Layout.FitBox
                    Op.CollapsibleColumn -> Layout.CollapsibleColumn
                    Op.CollapsibleRow -> Layout.CollapsibleRow
                    else -> Layout.Box
                }
                val items = if (op == Op.Flow) int().coerceAtLeast(1) else Int.MAX_VALUE
                val lines = if (op == Op.Flow) int().coerceAtLeast(1) else Int.MAX_VALUE
                Node(layout, id, group(depth), horizontal, vertical, gap, items, lines)
            }
            Op.Text -> {
                val textId = int()
                val fields = legacyStyle()
                Node(Layout.Text, id, group(depth), dataId = textId, text = fields)
            }
            Op.Canvas -> Node(Layout.Canvas, id, group(depth))
            Op.Image -> {
                val bitmapId = int()
                val scale = int()
                val alpha = scalar()
                Node(Layout.Image, id, group(depth), dataId = bitmapId, scale = scale, alpha = alpha)
            }
            Op.Custom -> {
                val config = int()
                val properties = List(count(int(), 256)) {
                    val key = short().toShort().toInt()
                    val type = short()
                    val bits = if (type == 1) scalar().bits else int()
                    CustomValue(key, type, bits)
                }
                Node(Layout.Custom, id, group(depth), dataId = config, properties = properties)
            }
            Op.Nested -> {
                val url = int()
                Node(Layout.Nested, id, group(depth), dataId = url)
            }
            else -> fail("Expected a layout")
        }
    }

    private fun data(op: Op): Boolean = with(wire) {
        when (op) {
            Op.Binary -> {
                val id = int()
                val type = int()
                int()
                val bytes = buffer(100_000)
                if (type == 1) defaults[id] = EmbeddedDocument(bytes)
            }
            Op.MapVariable -> {
                val target = int()
                val mode = MappingMode.entries.getOrNull(byte()) ?: fail("Invalid document mapping")
                val list = mappings.getOrPut(target) { mutableListOf() }
                if (list.size >= 256) fail("Too many mappings for one child")
                list += Mapping(mode, int(), int())
            }
            Op.TextData -> defaults[int()] = text()
            Op.IntData, Op.Color -> defaults[int()] = int()
            Op.FloatExpression, Op.IntegerExpression, Op.ColorExpression,
            Op.TextFromFloat, Op.TextMerge, Op.TextLength, Op.Subtext, Op.TextTransform, Op.ColorAttribute,
            Op.TextLookup, Op.TextLookupInt, Op.ImageAttribute -> defaults[int()] = formula(op)
            Op.FloatList -> defaults[int()] = FloatList(scalars(count(int(), 4096)))
            Op.IdList -> defaults[int()] = IdList(List(count(int(), 4096)) { int() })
            Op.ComponentValue -> measurements += Measurement(count(int(), 7), int(), int())
            Op.PathData -> {
                val packed = int()
                defaults[packed and 0xffffff] = PathData(packed ushr 24, segments())
            }
            Op.PathCreate -> defaults[int()] = PathData(0, mutableListOf(Segment(10, scalars(2))))
            Op.PathAppend -> {
                val path = defaults[int()] as? PathData ?: fail("Append to unknown path")
                path.segments += segments()
                if (path.segments.size > 20_000) fail("Too many path segments")
            }
            Op.PathTween -> defaults[int()] = PathBlend(int(), Tween(int(), scalar()))
            Op.FloatData -> defaults[int()] = scalar()
            Op.LongData -> defaults[int()] = long()
            Op.BooleanData -> defaults[int()] = if (boolean()) 1 else 0
            Op.Named -> {
                val binding = Binding(int(), int())
                val bindings = names.getOrPut(text()) { mutableListOf() }
                if (bindings.size >= 256) fail("Too many bindings for one name")
                bindings += binding
            }
            Op.TextStyle -> {
                val fields = style()
                styles[fields[1] ?: fail("Missing style ID")] = fields
            }
            Op.Bitmap -> {
                val id = int()
                val source = imageSource()
                bitmapPixels += source.width.toLong() * source.height
                if (bitmapPixels > 16_777_216) fail("Total bitmap pixel limit exceeded")
                defaults[id] = source
            }
            else -> return false
        }
        if (defaults.size + names.size + styles.size > 10_000) fail("State limit exceeded")
        true
    }

    private fun actions(depth: Int): List<Action> = with(wire) {
        checkDepth(depth)
        val result = mutableListOf<Action>()
        while (true) {
            when (val op = next()) {
                Op.End -> break
                Op.Host -> result += Action.Host(int(), null)
                Op.HostMetadata -> result += Action.Host(int(), int())
                Op.HostNamed -> {
                    val name = int()
                    val type = int()
                    if (type !in -1..2) fail("Unsupported named action value type $type")
                    result += Action.Named(name, type, int())
                }
                Op.SetFloatExpression, Op.SetIntExpression ->
                    result += Action.Evaluate(int(), int(), op == Op.SetIntExpression)
                Op.SetText -> result += Action.SetText(int(), int())
                Op.SetInt -> result += Action.SetInt(int(), int())
                Op.SetFloat -> result += Action.SetFloat(int(), scalar())
                Op.RunActions -> result += actions(depth + 1)
                else -> if (!data(op)) fail("Unexpected $op in click actions")
            }
            if (result.size > 256) fail("Too many actions")
        }
        result
    }
}
