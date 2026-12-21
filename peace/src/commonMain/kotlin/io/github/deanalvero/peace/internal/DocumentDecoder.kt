package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.PlayerDiagnostic

internal class DocumentDecoder(bytes: ByteArray, private val allowTextOnCircle: Boolean) {
    private val wire = Wire(bytes)
    private val header = wire.header()
    private val notices = mutableListOf<PlayerDiagnostic>()
    private val warnedIds = mutableSetOf<Int>()
    private val warnedOps = mutableSetOf<Op>()

    private fun mutableId(id: Int, offset: Int = wire.position - 4): Int {
        if (id !in 0 until 10_000 && warnedIds.add(id)) {
            notices += PlayerDiagnostic(
                DiagnosticKind.Limit, "AndroidX ignores state updates for ID $id outside 0–9999", offset, id,
            )
        }
        return id
    }

    private val wakes = mutableListOf<Scalar>()
    private val sounds = mutableMapOf<Int, SoundSettings>()
    private val templates = mutableMapOf<Int, Template>()
    private val references = mutableMapOf<Int, Group>()
    private val transitionIds = mutableSetOf<Int>()
    private val functions = mutableMapOf<Int, FunctionBody>()
    private var blocks = emptyMap<Int, Group>()
    private var expanded = 0
    private var defaults = mutableMapOf<Int, Any>()
    private val names = mutableMapOf<String, MutableList<Binding>>()
    private val mappings = mutableMapOf<Int, MutableList<Mapping>>()
    private val styles = mutableMapOf<Int, Map<Int, Int>>()
    private val measurements = mutableListOf<Measurement>()
    private var bitmapPixels = 0L
    private var description: Int? = null
    private var behavior: RootBehavior? = null

    fun decode(): Scene {
        val root = group(0)
        for (key in listOf(15, 17, 18, 23, 24, 25, 28, 29, 33)) {
            if (header.fields[key] != null && header.fields[key] != 0) {
                notices += PlayerDiagnostic(DiagnosticKind.Unsupported, "Header feature $key uses player defaults", id = key)
            }
        }
        val owners = mutableMapOf<Int, Int>()
        val deferred = mutableMapOf<Int, Any>()
        var remaining = 20_000
        fun validate(group: Group, owner: Int?, depth: Int) {
            checkDepth(depth)
            remaining -= group.drawing.size + group.children.size + group.areas.size + group.modifiers.size + group.bindings.size + group.deferred.size
            if (remaining < 0) wire.fail("Expanded operation limit exceeded")
            if (owner != null) deferred.putAll(group.deferred)
            var targets = 0
            for (command in group.drawing) {
                when (command) {
                    is DrawOp.Target -> {
                        targets += if (command.id == 0) -1 else 1
                        if (targets !in 0..32) wire.fail("Invalid offscreen target nesting")
                        if (owner != null && command.id != 0) {
                            owners[command.id] = if (command.mode and 2 == 0) owner else command.color
                        }
                    }
                    is DrawOp.Run -> validate(command.program.body, owner, depth + 1)
                    is DrawOp.Compare -> validate(command.body, owner, depth + 1)
                    is DrawOp.Simulate -> validate(command.body, owner, depth + 1)
                    else -> Unit
                }
            }
            if (targets != 0) wire.fail("Unclosed offscreen target")
            if (owner != null) for (value in group.bindings) {
                measurements += if (owner == 0) value else value.copy(component = owner)
            }
            group.canvas?.let { validate(it, owner, depth + 1) }
            group.legacyCanvas?.let { validate(it, owner, depth + 1) }
            for (child in group.children) validate(child.content, owner?.let { child.id }, depth + 1)
        }
        validate(root, 0, 0)
        val transitions = transitionIds.mapNotNull { id -> functions[id]?.let { id to it } }.toMap()
        for (function in transitions.values) validate(function.program.body, null, 0)
        val definitions = if (deferred.isEmpty()) defaults else defaults + deferred
        for ((id, source) in definitions) {
            if (source is ImageSource && source.componentSized && source.componentId != 0) {
                owners[id] = source.componentId
            }
        }
        return Scene(
            header, root, defaults, names, styles, description,
            behavior, wire.systemIds, measurements, root.effects, notices, wakes, sounds, mappings, owners, wire.counts, definitions, transitions,
        )
    }

    private fun checkDepth(depth: Int) {
        if (depth > 48) wire.fail("Container nesting exceeds 48 levels")
    }

    private fun next(): Op {
        val op = wire.op()
        val profiles = header.profiles
        val family = profiles and 0x300
        val androidX = family == 0x200
        val experimental = header.api >= 7 && family != 0 && profiles and 1 != 0
        val allowed = when (op) {
            Op.ParticleCompare, Op.CoreText, Op.TextStyle, Op.AlignBy, Op.Subtext, Op.TextTransform, Op.MeasureBitmapText,
            Op.BitmapPath, Op.AnchorBitmapText, Op.DynamicList, Op.ListUpdate, Op.ThemeColor,
            Op.IdLookup, Op.MatrixPath, Op.PathExpression, Op.Wake, Op.Skip, Op.Offscreen ->
                header.api >= 7 && family != 0
            Op.CircleText -> header.api >= 7 && allowTextOnCircle
            Op.Shader -> header.api == 6 || androidX
            Op.Font -> header.api >= 7 && androidX
            Op.PropertyBundle, Op.PropertyLookup, Op.PropertyListener, Op.EventHandler,
            Op.Custom, Op.TextInput -> experimental && androidX
            Op.Mesh3D, Op.Camera, Op.Matrix3D, Op.Draw3D, Op.Paint3D, Op.Lights, Op.Surface3D, Op.Texture, Op.Primitive,
            Op.AddMesh, Op.DrawMesh, Op.MatrixMesh,
            Op.VectorExpression, Op.Constraints, Op.Nested, Op.Flow, Op.MultiClick, Op.PathClipModifier,
            Op.Compute, Op.Reference, Op.Include, Op.Define, Op.Expand, Op.Argument, Op.Block, Op.ForEach,
            Op.Sound, Op.SoundExpression, Op.PlaySound, Op.Binary, Op.MapVariable -> experimental
            Op.RootBehavior -> header.api == 6 || (family != 0 && profiles and 2 != 0)
            Op.Comment, Op.MatrixData, Op.MatrixExpression, Op.MatrixVector -> header.api >= 7
            else -> true
        }
        if (!allowed) throw DocumentException(
            wire.position - 1, "$op (${op.code}) outside declared profile 0x${profiles.toString(16)} for API ${header.api}",
        )
        if ((op == Op.CircleText || op == Op.PropertyListener) && warnedOps.add(op)) {
            val message = if (op == Op.CircleText) "Circular text (57) requires a custom AndroidX operation registry"
            else "AndroidX alpha25 cannot decode property listeners (98)"
            notices += PlayerDiagnostic(DiagnosticKind.Message, message, wire.position - 1)
        }
        return op
    }

    private fun program(rule: Control, depth: Int): Program {
        val outer = defaults
        defaults = mutableMapOf()
        val body = group(depth)
        return Program(rule, body, defaults).also { defaults = outer }
    }

    private fun Wire.effect(op: Op): Action = when (op) {
        Op.Haptic -> Action.Haptic(int())
        Op.PlaySound -> Action.Play(id())
        Op.Debug -> Action.Message(id(), scalar(), int())
        else -> fail("Invalid effect")
    }

    private fun Wire.skipSection() {
        val condition = count(int(), 6)
        val value = int()
        val length = int()
        if (length < 0 || condition == 0) fail("Invalid skip")
        val skip = when (condition) {
            1 -> PlayerApiLevel < value
            2 -> PlayerApiLevel > value
            3 -> PlayerApiLevel == value
            4 -> PlayerApiLevel != value
            5 -> PlayerProfile and value != 0
            else -> PlayerProfile and value == 0
        }
        if (skip) skip(length)
    }

    private fun expand(depth: Int): Group = with(wire) {
        val template = templates[id()] ?: fail("Undefined macro")
        val args = List(count(int(), 256)) { id() }
        if (args.size != template.parameters.size) fail("Macro argument count mismatch")
        val supplied = mutableMapOf<Int, Group>()
        while (true) {
            when (next()) {
                Op.End -> break
                Op.Block -> {
                    val index = count(int(), 255)
                    if (index in supplied) fail("Duplicate macro block")
                    supplied[index] = group(depth + 1)
                }
                else -> fail("Expected a macro block")
            }
        }
        val enclosing = blocks
        blocks = supplied
        val result = expand(template.bytes, template.parameters.zip(args).toMap()) {
            group(depth + 1, fragment = true)
        }
        blocks = enclosing
        result
    }

    private fun group(depth: Int, fragment: Boolean = false): Group = with(wire) {
        checkDepth(depth)
        val modifiers = mutableListOf<Attribute>()
        val children = mutableListOf<Node>()
        val drawing = mutableListOf<DrawOp>()
        val areas = mutableListOf<ClickArea>()
        val edits = mutableListOf<ListEdit>()
        val effects = mutableListOf<Action>()
        val contentIds = mutableListOf<Int>()
        val bindings = mutableListOf<Measurement>()
        var canvas: Group? = null
        var legacyCanvas: Group? = null
        fun attach(stream: Group, legacy: Boolean) {
            if (legacy) {
                if (legacyCanvas != null) fail("Duplicate canvas content")
                legacyCanvas = stream
            } else {
                if (canvas != null) fail("Duplicate canvas operations")
                canvas = stream
            }
        }
        fun include(inner: Group) {
            expanded += inner.contentIds.size + inner.modifiers.size + inner.children.size + inner.drawing.size + inner.areas.size + inner.bindings.size + inner.edits.size + inner.effects.size
            if (expanded > 20_000) fail("Expanded operation limit exceeded")
            modifiers += inner.modifiers
            children += inner.children
            drawing += inner.drawing
            areas += inner.areas
            edits += inner.edits
            effects += inner.effects
            contentIds += inner.contentIds
            bindings += inner.bindings
            inner.canvas?.let { attach(it, false) }
            inner.legacyCanvas?.let { attach(it, true) }
        }
        fun runProgram(program: Program) {
            val body = program.body
            if (body.effects.isNotEmpty()) effects += Action.Controlled(program.rule, body.effects, program.locals)
            if (body.drawing.isNotEmpty()) drawing += DrawOp.Run(program)
            if (body.children.isNotEmpty() || body.areas.isNotEmpty()) {
                children += Node(Layout.Box, -1, body, program = program)
            }
            val outputs = program.locals.keys + body.edits.map { it.list }
            expanded += outputs.size
            if (expanded > 20_000) fail("Expanded state limit exceeded")
            for (id in outputs) {
                val result = ProgramResult(program, id, defaults[id])
                if (result.depth > 32) fail("Too many chained assignments")
                defaults[id] = result
            }
        }
        while (true) {
            if (exhausted) {
                if (depth != 0 && !fragment) fail("Unclosed container")
                break
            }
            val op = next()
            when (op) {
                Op.Header -> fail("Duplicate header")
                Op.End -> {
                    if (depth == 0 || fragment) fail("Unexpected container end")
                    break
                }
                Op.Skip -> skipSection()
                Op.Define -> {
                    val key = id()
                    val parameters = List(count(int(), 256)) { int() }
                    val template = Template(parameters, buffer(4 * 1024 * 1024))
                    if (next() != Op.End) fail("Missing macro end")
                    templates[key] = template
                }
                Op.Expand -> include(expand(depth))
                Op.Argument -> include(blocks[int()] ?: fail("Missing macro block"))
                Op.Reference -> references[declare()] = group(depth + 1)
                Op.Include -> include(references[id()] ?: fail("Unknown operation reference"))
                Op.ForEach -> runProgram(program(Control.Each(id(), id()), depth + 1))
                Op.Conditional -> runProgram(program(condition(), depth + 1))
                Op.Loop -> runProgram(program(loop(), depth + 1))
                Op.Impulse -> {
                    systemIds += 30
                    runProgram(program(Control.Impulse(scalar(), scalar()), depth + 1))
                }
                Op.Process -> runProgram(program(Control.Process, depth + 1))
                Op.Function -> {
                    val key = id()
                    val params = List(count(int(), 64)) { id() }
                    functions[key] = FunctionBody(params, program(Control.Once, depth + 1))
                }
                Op.Call -> {
                    val function = functions[id()] ?: fail("Undefined function")
                    val arguments = scalars(count(int(), 64))
                    if (arguments.size != function.arguments.size) fail("Function argument count mismatch")
                    val rule = Control.Call(function.arguments, arguments)
                    runProgram(Program(rule, function.program.body, function.program.locals))
                }
                Op.ListUpdate -> {
                    val edit = ListEdit(id(), scalar(), scalar())
                    edits += edit
                    val list = defaults[edit.list] as? DynamicFloats
                    list?.edits?.add(edit)
                }
                Op.Compute -> {
                    val type = count(int(), 1)
                    val bounds = id()
                    val animate = boolean()
                    modifiers += Attribute.Compute(type, bounds, animate, program(Control.Once, depth + 1))
                }
                Op.ContentDrawing -> modifiers += Attribute.ContentDrawing
                Op.DrawContent -> drawing += DrawOp.Content
                Op.Component -> {
                    int()
                    val key = id()
                    val width = scalar()
                    val height = scalar()
                    val body = group(depth + 1)
                    val sizes = listOf(Attribute.Size(true, 0, width), Attribute.Size(false, 0, height))
                    children += Node(Layout.Box, key, body.copy(modifiers = sizes + body.modifiers))
                }
                Op.MeasureText, Op.TextAttribute -> {
                    val target = declare()
                    val text = id()
                    val type = if (op == Op.TextAttribute) short().also { short() } else int()
                    if (type and 255 == 6) defaults[target] = Formula { it.text(text).length.toFloat() }
                    else {
                        count(type and 255, 5)
                        drawing += DrawOp.Measure(target, text, type)
                    }
                }
                Op.Mesh3D, Op.Camera, Op.Matrix3D, Op.Draw3D, Op.Paint3D, Op.Lights, Op.Surface3D, Op.Texture, Op.Primitive -> {
                    val command = spatial(op)
                    if (op == Op.Primitive && command.mode !in setOf(0, 1, 2, 3, 10, 11)) {
                        notices += PlayerDiagnostic(DiagnosticKind.Unsupported, "Unsupported 3D primitive ${command.mode}", id = command.id)
                    }
                    drawing += command
                }
                Op.DrawMesh -> drawing += DrawOp.Mesh(id(), int(), id())
                Op.MatrixMesh -> {
                    val mesh = id()
                    val position = scalar() to scalar()
                    drawing += DrawOp.Mesh(mesh, int(), 0, position)
                }
                Op.ParticleCompare -> drawing += DrawOp.Compare(particleRule(), group(depth + 1))
                Op.ParticleLoop -> drawing += DrawOp.Simulate(particleStep(), group(depth + 1))
                Op.CircleText -> {
                    val text = id()
                    val circle = CircleText(
                        scalar(), scalar(), scalar(), scalar(), scalar(), byte().takeIf { it <= 2 } ?: 0, byte() == 1,
                    )
                    drawing += DrawOp.Along(text, 0, Scalar.Zero, Scalar.Zero, circle)
                }
                Op.PathText -> drawing += DrawOp.Along(id(), paintId(), scalar(), scalar())
                Op.MatrixPath -> drawing += DrawOp.PathMatrix(id(), scalar(), scalar(), int())
                Op.BitmapText, Op.BitmapPath, Op.AnchorBitmapText, Op.MeasureBitmapText -> drawing += bitmapText(op)
                Op.Offscreen -> drawing += DrawOp.Target(id(), int(), int())
                Op.Haptic, Op.PlaySound, Op.Debug -> effects += effect(op)
                Op.Wake -> wakes += scalar()
                Op.Comment -> text()
                Op.Description -> description = id()
                Op.RootBehavior -> behavior = RootBehavior(int(), int(), int(), int())
                Op.Root, Op.Box, Op.Row, Op.Column, Op.Flow, Op.Canvas, Op.Text, Op.CoreText,
                Op.Image, Op.Custom, Op.Nested, Op.TextInput, Op.State, Op.FitBox,
                Op.CollapsibleRow, Op.CollapsibleColumn -> children += node(op, depth + 1)

                Op.Content -> {
                    contentIds += declare()
                    include(group(depth + 1))
                }
                Op.CanvasContent -> {
                    contentIds += declare()
                    val stream = group(depth + 1)
                    modifiers += stream.modifiers.filterIsInstance<PropertyOp>()
                    attach(stream, true)
                }
                Op.CanvasOperations -> {
                    val stream = if (header.fields[30] == 0) {
                        val program = program(Control.Once, depth + 1)
                        program.body.copy(deferred = program.locals)
                    } else group(depth + 1)
                    if (stream.children.isNotEmpty() || stream.canvas != null || stream.legacyCanvas != null) {
                        fail("Unexpected component in canvas operations")
                    }
                    modifiers += stream.modifiers.filterIsInstance<PropertyOp>()
                    attach(stream, false)
                }
                Op.ComponentValue -> bindings += Measurement(count(int(), 7), id(), id())
                Op.PropertyBundle, Op.PropertyLookup, Op.PropertyListener, Op.EventHandler ->
                    modifiers += property(op) { actions(depth + 1) }
                Op.TouchDown, Op.TouchUp, Op.TouchCancel -> modifiers += Attribute.Touch(op, actions(depth + 1))
                Op.TouchExpression -> {
                    val id = mutableId(id())
                    val spec = touch()
                    defaults[id] = spec
                    modifiers += Attribute.Drag(id, spec)
                }
                Op.Animation -> {
                    val animationId = id()
                    val motion = Float.fromBits(int())
                    if (motion !in 0f..3_600_000f) fail("Invalid motion duration")
                    val motionEasing = int()
                    val duration = Float.fromBits(int())
                    if (duration !in 0f..3_600_000f) fail("Invalid visibility duration")
                    val curve = int()
                    val packedEnter = int()
                    val packedExit = int()
                    val enter = packedEnter and 255
                    val exit = packedExit and 255
                    if (enter > 8 || exit > 8) fail("Invalid visibility transition")
                    val custom = enter == 8 || exit == 8
                    val enterFunction = if (custom) id() else -1
                    val exitFunction = if (custom) id() else -1
                    if (enter == 8 && enterFunction != -1) transitionIds += enterFunction
                    if (exit == 8 && exitFunction != -1) transitionIds += exitFunction
                    modifiers += Attribute.Animation(
                        duration.toInt(), curve, enter, exit, motion.toInt(), motionEasing, animationId,
                        packedEnter ushr 8 and 255, packedExit ushr 8 and 255, enterFunction, exitFunction,
                    )
                }
                Op.PathClipModifier -> modifiers += Attribute.PathClip(id())
                Op.MultiClick -> {
                    val trigger = count(int(), 2)
                    modifiers += Attribute.Click(actions(depth + 1), trigger)
                }
                Op.Ripple -> modifiers += Attribute.Ripple
                Op.Click -> modifiers += Attribute.Click(actions(depth + 1))
                Op.ClickArea -> areas += ClickArea(int(), int(), scalars(4), int())
                Op.Priority -> modifiers += Attribute.Priority(count(int(), 1) == 1, scalar())
                Op.Marquee -> modifiers += marquee()
                Op.Scroll -> {
                    val horizontal = int() != 0
                    val position = scalar()
                    val maximum = scalar()
                    val notch = scalar()
                    val body = program(Control.Once, depth + 1)
                    modifiers += Attribute.Scroll(horizontal, position, maximum, notch, body)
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
                Op.Graphics -> {
                    val layer = graphics()
                    if (9 in layer.properties || 9 in layer.integers) {
                        notices += PlayerDiagnostic(DiagnosticKind.Unsupported, "Layer Z translation is unavailable")
                    }
                    modifiers += layer
                }
                Op.Background, Op.Border -> modifiers += surface(op == Op.Border)
                Op.Visibility -> modifiers += Attribute.Visibility(id())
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
                    drawing += DrawOp.Clip(resolve(packed and 0xfffff), mode == 1)
                }
                Op.DrawPath -> drawing += DrawOp.Path(paintId())
                Op.DrawTweenPath -> drawing += DrawOp.Path(paintId(), Tween(paintId(), scalar(), scalar(), scalar()))
                Op.DrawBitmap -> drawing += DrawOp.Bitmap(paintId(), null, scalars(4), int())
                Op.DrawBitmapInt -> {
                    val id = paintId()
                    val src = List(4) { Scalar.literal(int()) }
                    drawing += DrawOp.Bitmap(id, src, List(4) { Scalar.literal(int()) }, int())
                }
                Op.DrawBitmapScaled -> {
                    val source = paintId()
                    val src = scalars(4)
                    val dst = scalars(4)
                    val packed = int()
                    if (packed and 0x107.inv() != 0) fail("Invalid bitmap scale flags")
                    val mode = packed and 255
                    val id = if (packed and 256 != 0) source or IndirectId else source
                    val factor = scalar()
                    drawing += DrawOp.Bitmap(id, src, dst, int(), mode, factor)
                }
                Op.Theme -> drawing += DrawOp.Theme(int())
                Op.Paint -> drawing += paint()
                Op.Rect, Op.Oval, Op.Line -> drawing += DrawOp.Shape(op, scalars(4))
                Op.RoundRect, Op.Arc, Op.Sector -> drawing += DrawOp.Shape(op, scalars(6))
                Op.Circle -> drawing += DrawOp.Shape(op, scalars(3))
                Op.AnchoredText -> {
                    val id = id()
                    val x = scalar()
                    val y = scalar()
                    val panX = scalar()
                    val panY = scalar()
                    val flags = int()
                    val anchor = Anchor(panX, panY, flags and 8 != 0)
                    drawing += DrawOp.Text(id, 0, -1, x, y, flags and 1 != 0, anchor)
                }
                Op.DrawText -> {
                    val id = id()
                    val start = int()
                    val end = int()
                    val contextStart = int()
                    val contextEnd = int()
                    drawing += DrawOp.Text(
                        id, start, end, scalar(), scalar(), boolean(),
                        contextStart = contextStart, contextEnd = contextEnd,
                    )
                }
                else -> if (!data(op)) fail("Unexpected $op outside an action container")
            }
            if (modifiers.size > 96) fail("Too many modifiers on one component")
        }
        Group(modifiers, children, drawing, areas, edits, effects, contentIds, canvas, legacyCanvas, bindings = bindings)
    }

    private fun node(op: Op, depth: Int): Node = with(wire) {
        if (op == Op.CoreText) {
            val textId = id()
            val fields = style()
            return Node(Layout.Text, fields[1] ?: -1, group(depth), dataId = textId, text = fields, animationId = fields[2] ?: -1)
        }
        val id = declare()
        if (op == Op.Root) return Node(Layout.Root, id, group(depth))
        val animationId = int()
        when (op) {
            Op.State -> {
                val horizontal = int()
                val vertical = int()
                val indexId = id()
                Node(Layout.State, id, group(depth), horizontal, vertical, dataId = indexId)
            }
            Op.TextInput -> {
                val textId = id()
                mutableId(textId)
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
                val textId = id()
                val fields = legacyStyle()
                Node(Layout.Text, id, group(depth), dataId = textId, text = fields)
            }
            Op.Canvas -> Node(Layout.Canvas, id, group(depth))
            Op.Image -> {
                val bitmapId = id()
                val scale = int()
                val alpha = scalar()
                Node(Layout.Image, id, group(depth), dataId = bitmapId, scale = scale, alpha = alpha)
            }
            Op.Custom -> {
                val config = id()
                val properties = List(count(int(), 256)) {
                    val key = short().toShort().toInt()
                    val type = short()
                    val bits = if (type == 1) scalar().bits else int()
                    CustomValue(key, type, bits)
                }
                Node(Layout.Custom, id, group(depth), dataId = config, properties = properties)
            }
            Op.Nested -> {
                val url = id()
                Node(Layout.Nested, id, group(depth), dataId = url)
            }
            else -> fail("Expected a layout")
        }.copy(animationId = animationId)
    }

    private fun data(op: Op): Boolean = with(wire) {
        when (op) {
            Op.AddMesh -> defaults[declare()] = mesh2D()
            Op.VectorExpression -> vectorExpression(defaults)
            Op.Shader -> defaults[declare()] = shader()
            Op.Particles -> defaults[declare()] = particles()
            Op.DataMap -> {
                val target = declare()
                val entries = mutableMapOf<String, Pair<Int, Int>>()
                repeat(count(int(), 4096)) { entries[text()] = count(byte(), 4) to id() }
                defaults[target] = DataMap(entries)
            }
            Op.MapLookup, Op.IdLookup -> defaults[declare()] = lookup(op)
            Op.MatrixData, Op.MatrixExpression -> defaults[declare()] = matrix(op == Op.MatrixExpression)
            Op.MatrixVector -> vector(defaults)
            Op.TimeAttribute -> defaults[declare()] = timeFormula()
            Op.DynamicList -> defaults[declare()] = DynamicFloats(scalar())
            Op.CombinePath -> defaults[declare()] = CombinedPath(id(), id(), count(byte(), 4))
            Op.PathExpression -> {
                val target = declare()
                defaults[target and 0xffffff] = pathFormula()
            }
            Op.BitmapFont -> defaults[declare()] = bitmapFont()
            Op.Font -> defaults[declare()] = FontResource(int(), buffer(4 * 1024 * 1024))
            Op.Sound -> defaults[declare()] = SoundResource(buffer(1024 * 1024))
            Op.SoundExpression -> sounds[id()] = SoundSettings(scalar(), scalar(), scalar(), scalars(count(int(), 64)))
            Op.ThemeColor -> defaults[declare()] = ThemeResource(id(), short(), short(), int(), int())
            Op.Binary -> {
                val id = id()
                val type = int()
                int()
                val bytes = buffer(100_000)
                if (type == 1) defaults[id] = EmbeddedDocument(bytes)
                else notices += PlayerDiagnostic(DiagnosticKind.Unsupported, "Unknown binary type $type", id = id)
            }
            Op.MapVariable -> {
                val target = int()
                val mode = MappingMode.entries.getOrNull(byte()) ?: fail("Invalid document mapping")
                val list = mappings.getOrPut(target) { mutableListOf() }
                if (list.size >= 256) fail("Too many mappings for one child")
                list += Mapping(mode, int(), int())
            }
            Op.TextData -> defaults[declare()] = text()
            Op.IntData, Op.Color -> defaults[declare()] = int()
            Op.FloatExpression, Op.IntegerExpression, Op.ColorExpression,
            Op.TextFromFloat, Op.TextMerge, Op.TextLength, Op.Subtext, Op.TextTransform, Op.ColorAttribute,
            Op.TextLookup, Op.TextLookupInt, Op.ImageAttribute -> defaults[declare()] = formula(op)
            Op.FloatList -> defaults[declare()] = FloatList(scalars(count(int(), 4096)))
            Op.IdList -> defaults[declare()] = IdList(List(count(int(), 4096)) { id() })
            Op.PathData -> {
                val packed = int()
                defaults[declaration(packed and 0xffffff)] = PathData(packed ushr 24, segments())
            }
            Op.PathCreate -> defaults[declare()] = PathData(0, mutableListOf(Segment(10, scalars(2))))
            Op.PathAppend -> {
                val path = defaults[id()] as? PathData ?: fail("Append to unknown path")
                path.segments += segments()
                if (path.segments.size > 20_000) fail("Too many path segments")
            }
            Op.PathTween -> defaults[declare()] = PathBlend(id(), Tween(id(), scalar()))
            Op.FloatData -> defaults[declare()] = scalar()
            Op.LongData -> defaults[declare()] = long()
            Op.BooleanData -> defaults[declare()] = if (boolean()) 1 else 0
            Op.Named -> {
                val binding = Binding(id(), int())
                if (binding.type == 0 || binding.type == 1 || binding.type == 4) mutableId(binding.id, position - 8)
                val bindings = names.getOrPut(text()) { mutableListOf() }
                if (bindings.size >= 256) fail("Too many bindings for one name")
                bindings += binding
            }
            Op.TextStyle -> {
                val fields = style()
                styles[fields[1] ?: fail("Missing style ID")] = fields
            }
            Op.Bitmap -> {
                val id = declare()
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
                Op.Haptic, Op.PlaySound, Op.Debug -> result += effect(op)
                Op.Conditional -> result += Action.Controlled(condition(), actions(depth + 1))
                Op.Loop -> result += Action.Controlled(loop(), actions(depth + 1))
                Op.ListUpdate -> result += Action.Edit(ListEdit(id(), scalar(), scalar()))
                Op.Host -> result += Action.Host(int(), null)
                Op.HostMetadata -> result += Action.Host(int(), id())
                Op.HostNamed -> {
                    val name = id()
                    val type = int()
                    if (type !in -1..3) fail("Unsupported named action value type $type")
                    result += Action.Named(name, type, id())
                }
                Op.SetIntExpression -> result += Action.Evaluate(mutableId(resolve(long().toInt())), resolve(long().toInt()), true)
                Op.SetFloatExpression -> result += Action.Evaluate(mutableId(id()), id(), false)
                Op.SetText -> result += Action.SetText(mutableId(id()), id())
                Op.SetInt -> result += Action.SetInt(mutableId(id()), int())
                Op.SetFloat -> result += Action.SetFloat(mutableId(id()), scalar())
                Op.RunActions -> result += actions(depth + 1)
                else -> if (!data(op)) fail("Unexpected $op in click actions")
            }
            if (result.size > 256) fail("Too many actions")
        }
        result
    }
}
