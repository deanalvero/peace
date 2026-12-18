package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DocumentException

internal class DocumentDecoder(bytes: ByteArray) {
    private val wire = Wire(bytes)
    private val header = wire.header()
    private val defaults = mutableMapOf<Int, Any>()
    private val names = mutableMapOf<String, Binding>()
    private val styles = mutableMapOf<Int, Map<Int, Int>>()
    private var description: Int? = null
    private var behavior: RootBehavior? = null

    fun decode(): Scene {
        val root = group(0)
        return Scene(header, root, defaults, names, styles, description, behavior)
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
            Op.Custom -> header.api >= 7 && family == 0x200 && profiles and 1 != 0
            Op.Constraints, Op.Nested, Op.Flow -> header.api >= 7 && family != 0 && profiles and 1 != 0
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
                Op.Image, Op.Custom, Op.Nested -> children += node(op, depth + 1)

                Op.Content, Op.CanvasContent, Op.CanvasOperations -> {
                    if (op != Op.CanvasOperations) int()
                    val inner = group(depth + 1)
                    modifiers += inner.modifiers
                    children += inner.children
                    drawing += inner.drawing
                    areas += inner.areas
                }
                Op.Click -> modifiers += Attribute.Click(actions(depth + 1))
                Op.ClickArea -> areas += ClickArea(int(), int(), scalars(4), int())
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
            Op.Row, Op.Column, Op.Flow, Op.Box -> {
                val horizontal = int()
                val vertical = int()
                val gap = if (op == Op.Box) Scalar.Zero else scalar()
                val layout = when (op) {
                    Op.Row -> Layout.Row
                    Op.Column -> Layout.Column
                    Op.Flow -> Layout.Flow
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
                val properties = List(count(int(), 256)) { CustomValue(short(), short(), int()) }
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
            Op.TextData -> defaults[int()] = text()
            Op.IntData, Op.Color -> defaults[int()] = int()
            Op.FloatData -> defaults[int()] = scalar()
            Op.LongData -> defaults[int()] = long()
            Op.BooleanData -> defaults[int()] = if (boolean()) 1 else 0
            Op.Named -> {
                val binding = Binding(int(), int())
                names[text()] = binding
            }
            Op.TextStyle -> {
                val fields = style()
                styles[fields[1] ?: fail("Missing style ID")] = fields
            }
            Op.Bitmap -> {
                val id = int()
                int()
                val encoding = int() ushr 16
                if (encoding != 1 && encoding != 2) fail("Only host-resolved image references are supported")
                defaults[id] = ImageSource(text(10_000))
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
