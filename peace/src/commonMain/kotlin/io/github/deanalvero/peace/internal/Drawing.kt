package io.github.deanalvero.peace.internal

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.RcFeatureDrawScope
import io.github.deanalvero.peace.RcFeatureOperation
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor

private class BrushState(renderer: Renderer) {
    val support = PaintSupport(renderer)
    var color = Color.Black
    var gradient: Brush? = null
    val paint: Brush get() = gradient ?: SolidColor(color)
    var blend = BlendMode.SrcOver
    var filter: ColorFilter? = null
    var tint = Color.Transparent
    var quality = FilterQuality.Low
    var alpha = 1f
    var width = 0f
    var miter = 4f
    var cap = StrokeCap.Butt
    var join = StrokeJoin.Miter
    var style = 0
    var size = 14f
    var weight = 400
    var italic = false
    var family = 0

    fun apply(change: PaintChange, player: Variables) {
        val value = change.value
        fun scalar(default: Float) = player.number(Scalar(value), default)
        when (change.kind) {
            1 -> size = scalar(14f).coerceIn(0.1f, 1024f)
            4 -> color = Color(value)
            5 -> width = scalar(0f).coerceIn(0f, 8192f)
            6 -> miter = scalar(4f).coerceAtLeast(0f)
            7 -> cap = when (value) {
                1 -> StrokeCap.Round
                2 -> StrokeCap.Square
                else -> StrokeCap.Butt
            }
            8 -> style = value
            9, 11, in 22..26 -> gradient = support.apply(change, player, gradient)
            10 -> quality = when (value) {
                0 -> FilterQuality.None
                1 -> FilterQuality.Low
                2 -> FilterQuality.Medium
                else -> FilterQuality.High
            }
            13 -> tint = Color(value)
            17 -> quality = if (value == 0) FilterQuality.None else FilterQuality.Low
            18 -> blend = blendMode(value)
            20 -> tint = Color(player.int(value))
            21 -> filter = null
            FILTER_MODE -> filter = ColorFilter.tint(tint, blendMode(value))
            12 -> alpha = scalar(1f).coerceIn(0f, 1f)
            15 -> join = when (value) {
                1 -> StrokeJoin.Round
                2 -> StrokeJoin.Bevel
                else -> StrokeJoin.Miter
            }
            16 -> family = value
            19 -> color = Color(player.int(value))
            TYPEFACE_STYLE -> {
                italic = value and 2048 != 0
                weight = (value and 1023).coerceIn(1, 1000)
            }
        }
    }
}

private class History(val inspection: DrawInspection? = null) {
    var reportedLimit = false
    var initialized = false

    fun prepare(renderer: Renderer, group: Group, size: Size): Frame {
        val player = renderer.player
        if (!initialized && !renderer.probe) {
            initialized = true
            player.activateCanvas(group)
        }
        return Frame(player.forCanvas(size.width, size.height)).apply { beginPass() }
    }
    val conditions = mutableMapOf<Program, Pair<Float, Float>>()
    val impulses = mutableSetOf<Program>()
    val particles = mutableMapOf<ParticleSource, ParticleState>()
}

@Composable
internal fun Renderer.Background(group: Group, modifier: Modifier) {
    if (group.drawing.isEmpty() && group.deferred.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val inspection = player.inspectDraw(group)
    val history = remember(player, player.revision, group, inspection) { History(inspection) }
    if (!probe && group.drawing.any { it is DrawOp.Measure }) {
        val brush = BrushState(this)
        val frame = Frame(player).apply { beginPass() }
        for (operation in group.drawing) {
            when (operation) {
                is DrawOp.Paint -> operation.changes.forEach { brush.apply(it, frame) }
                is DrawOp.Measure -> frame[operation.id] = density.measure(operation, frame, brush, measurer)
                else -> Unit
            }
        }
        SideEffect { frame.outputs.forEach { (id, value) -> player.publish(id, value) } }
    }
    val descriptions = group.drawing.filterIsInstance<DrawOp.Bitmap>().mapNotNull { player.text(it.description) }
    val accessible = if (descriptions.isEmpty()) modifier else modifier.semantics {
        contentDescription = descriptions.joinToString()
    }
    Canvas(accessible) {
        val frame = history.prepare(this@Background, group, size)
        Painter(this@Background, history, measurer).render(this, group.drawing, frame)
    }
}

@Composable
internal fun Renderer.drawContentModifier(group: Group, left: Int, top: Int): Modifier {
    val measurer = rememberTextMeasurer()
    val inspection = player.inspectDraw(group)
    val history = remember(player, player.revision, group, inspection) { History(inspection) }
    return Modifier.drawWithContent {
        val frame = history.prepare(this@drawContentModifier, group, size)
        val x = left.toFloat()
        val y = top.toFloat()
        translate(-x, -y) {
            Painter(this@drawContentModifier, history, measurer) {
                translate(x, y) { this@drawWithContent.drawContent() }
            }.render(this, group.drawing, frame)
        }
    }
}

private class VisibilityBuffers(private val player: Playback) {
    private val targets = mutableMapOf<Int, ImageBitmap>()

    fun target(id: Int, source: ImageSource, size: Size): ImageBitmap? {
        val width = if (source.componentSized) size.width.toInt() else source.width
        val height = if (source.componentSized) size.height.toInt() else source.height
        val previous = targets[id]
        if (previous != null && previous.width == width && previous.height == height) return previous
        val pixels = previous?.let { it.width * it.height } ?: 0
        if (!player.reserveBuffer(width, height, pixels)) return null
        return ImageBitmap(width, height).also { targets[id] = it }
    }

    fun release() {
        for (image in targets.values) player.releaseBuffer(image.width * image.height)
        targets.clear()
    }
}

@Composable
internal fun Renderer.customVisibility(
    node: Node,
    function: FunctionBody,
    entering: Boolean,
    progress: State<Float>,
): Modifier {
    val program = function.program
    val measurer = rememberTextMeasurer()
    val history = remember(player, player.revision, node, function) { History() }
    val position = remember(node) { mutableStateOf(Offset.Zero) }
    val buffers = remember(history) { VisibilityBuffers(player) }
    DisposableEffect(buffers) { onDispose { buffers.release() } }
    return Modifier.onPlaced { position.value = it.positionInParent() }.drawWithContent {
        val visible = progress.value.coerceIn(0f, 1f)
        if (visible <= 0.0001f) return@drawWithContent
        val origin = position.value
        val x = floor(origin.x)
        val y = floor(origin.y)
        val width = ceil(origin.x - x + size.width)
        val height = ceil(origin.y - y + size.height)
        val arguments = listOf(if (entering) visible else 1f - visible, width, height, x, y, node.id)
        val frame = program.bind(player.forCanvas(width, height), function.arguments.zip(arguments).toMap())
        val painter = Painter(this@customVisibility, history, measurer, buffers, Size(width, height)) { offscreen ->
            val offset = if (offscreen) origin - Offset(x, y) else origin
            translate(offset.x, offset.y) { this@drawWithContent.drawContent() }
        }
        translate(-origin.x, -origin.y) {
            painter.render(this, program.body.drawing, frame)
        }
    }
}

private class Painter(
    val renderer: Renderer,
    val history: History,
    val measurer: TextMeasurer,
    private val buffers: VisibilityBuffers? = null,
    private val bounds: Size = Size.Zero,
    val content: DrawScope.(Boolean) -> Unit = {},
) {
    private var remaining = 40_000
    private val brush = BrushState(renderer)
    private val spatial by lazy { Scene3D() }
    private var active = true
    private val targets = mutableSetOf<Int>()

    private fun DrawScope.feature(op: Op, id: Int, values: Frame, paint: () -> Unit) {
        val scope = RcFeatureDrawScope(this, renderer.player, values, paint)
        renderer.features.paint(RcFeatureOperation(op.code, id), scope)
    }

    private fun reportLimit() {
        if (!history.reportedLimit) {
            history.reportedLimit = true
            renderer.host.report(DiagnosticKind.Limit, "Drawing budget exceeded")
        }
    }

    fun render(scope: DrawScope, commands: List<DrawOp>, values: Frame, level: Int = 0): Unit = with(scope) {
        if (level >= 32 || remaining <= 0) return@with reportLimit()
        val executed = history.inspection?.executed
        if (level == 0) executed?.clear()
        var depth = 0
        val canvas = drawContext.canvas
        canvas.save()
        try {
            var cursor = 0
            while (cursor < commands.size && --remaining >= 0) {
                val op = commands[cursor++]
                if (op is DrawOp.Theme) {
                    active = when (op.value) {
                        -2 -> renderer.dark
                        -3 -> !renderer.dark
                        else -> true
                    }
                    continue
                }
                if (op is DrawOp.Target && op.id != 0) {
                    val start = cursor
                    var nested = 1
                    while (cursor < commands.size && nested > 0) {
                        val item = commands[cursor++]
                        if (item is DrawOp.Target) nested += if (item.id == 0) -1 else 1
                    }
                    if (!active || nested != 0 || op.id in targets) continue
                    val definition = values.imageSource(op.id) ?: continue
                    if (definition.rawType != -1) continue
                    val target = if (buffers == null) {
                        values.value(op.id) as? ImageBitmap ?: continue
                    } else {
                        val image = buffers.target(op.id, definition, bounds)
                        if (image == null) {
                            reportLimit()
                            continue
                        }
                        values[op.id] = image
                        image
                    }
                    executed?.add(op)
                    targets += op.id
                    scope.draw(
                        this, layoutDirection, androidx.compose.ui.graphics.Canvas(target),
                        Size(target.width.toFloat(), target.height.toFloat()),
                    ) {
                        if (op.mode and 1 == 0) drawRect(if (op.mode and 2 != 0) Color.Transparent else Color(op.color), blendMode = BlendMode.Src)
                        render(this, commands.subList(start, cursor - 1), values, level + 1)
                    }
                    targets -= op.id
                    continue
                }
                if (!active) continue
                if (executed != null && op !is DrawOp.Target) executed.add(op)
                when (op) {
                    is DrawOp.Target, is DrawOp.Theme -> Unit
                    DrawOp.Content -> content(targets.isNotEmpty())
                    is DrawOp.Run -> run(scope, op.program, values, level)
                    is Spatial -> spatial.apply(op, values, scope, brush.color, brush.alpha) { cost ->
                        remaining -= cost
                        remaining >= 0
                    }
                    is DrawOp.Mesh -> {
                        val code = if (op.matrix == null) Op.DrawMesh else Op.MatrixMesh
                        feature(code, op.id, values) {
                            mesh2D(op, values, brush.color, brush.alpha) { cost ->
                                remaining -= cost
                                remaining >= 0
                            }
                        }
                    }
                    is DrawOp.Compare -> feature(Op.ParticleCompare, op.rule.source, values) {
                        val source = values.value(op.rule.source) as? ParticleSource ?: return@feature
                        val state = history.particles.getOrPut(source) { ParticleState(source) }
                        state.compare(values, op.rule, { --remaining >= 0 }) { frame ->
                            render(scope, op.body.drawing, frame, level + 1)
                        }
                    }
                    is DrawOp.Simulate -> feature(Op.ParticleLoop, op.step.source, values) {
                        val source = values.value(op.step.source) as? ParticleSource ?: return@feature
                        val state = history.particles.getOrPut(source) { ParticleState(source) }
                        state.advance(values, op.step, { --remaining >= 0 }) { frame ->
                            render(scope, op.body.drawing, frame, level + 1)
                        }
                    }
                    is DrawOp.Paint -> op.changes.forEach { brush.apply(it, values) }
                    is DrawOp.Shape -> shape(op, brush, values)
                    is DrawOp.Text -> label(op, brush, measurer, values)
                    is DrawOp.Glyphs -> glyphs(op, values, brush.alpha)
                    is DrawOp.Measure -> values[op.id] = measure(op, values, brush, measurer)
                    is DrawOp.Along -> {
                        val text = values.text(op.text) ?: continue
                        val horizontal = values.number(op.horizontal)
                        val vertical = values.number(op.vertical)
                        if (text.length > 1024) reportLimit()
                        val layout = measurer.measure(
                            text.take(1024), brush.textStyle(this), softWrap = false, maxLines = 1,
                        )
                        val origin = layout.getLineLeft(0)
                        val curve = if (op.circle == null) values.measurePath(values.paintTarget(op.path))
                            else op.circle.curve(values, layout.getLineRight(0) - origin)
                        if (curve == null) continue
                        val seen = mutableSetOf<Pair<Float, Float>>()
                        for (index in 0 until layout.getLineEnd(0, visibleEnd = true)) {
                            if (--remaining <= 0) break
                            val box = layout.getBoundingBox(index)
                            if (box.width <= 0f || !seen.add(box.left to box.right)) continue
                            val center = box.center.x
                            onCurve(curve, horizontal + center - origin) { point ->
                                val left = point.x - center
                                val top = point.y + vertical - layout.firstBaseline
                                clipRect(left + box.left, top, left + box.right, top + layout.size.height) {
                                    drawText(layout, topLeft = Offset(left, top), alpha = brush.alpha)
                                }
                            }
                        }
                    }
                    is DrawOp.PathMatrix -> feature(Op.MatrixPath, op.path, values) {
                        val curve = values.measurePath(op.path) ?: return@feature
                        val distance = values.number(op.percent).coerceIn(0f, 1f) * curve.length
                        val tangent = curve.getTangent(distance)
                        val point = curve.getPosition(distance)
                        if (op.flags and 1 != 0) canvas.translate(point.x, point.y)
                        if (op.flags and 2 != 0) canvas.rotate(atan2(tangent.y, tangent.x) * 57.29578f)
                        canvas.translate(0f, values.number(op.offset))
                    }
                    is DrawOp.Bitmap -> {
                        val id = values.paintTarget(op.id)
                        if (id in targets) continue
                        val mask = (values.scene.definitions[id] as? ImageSource)?.alphaOnly == true
                        val filter = if (mask && brush.filter == null) ColorFilter.tint(brush.color) else brush.filter
                        bitmap(op, id, values, brush.alpha, filter, brush.blend, brush.quality)
                    }
                    is DrawOp.Path -> values.path(values.paintTarget(op.id), op.tween)?.let { path ->
                        brush.styles { style ->
                            drawPath(path, brush.paint, brush.alpha, style, brush.filter, brush.blend)
                        }
                    }
                    is DrawOp.Clip -> values.path(op.id)?.let {
                        canvas.clipPath(it, if (op.difference) ClipOp.Difference else ClipOp.Intersect)
                    }
                    is DrawOp.Transform -> when (op.kind) {
                        Op.Save -> {
                            canvas.save()
                            depth++
                        }
                        Op.Restore -> if (depth > 0) {
                            canvas.restore()
                            depth--
                        }
                        else -> canvas.transform(op, values)
                    }
                }
            }
        } finally {
            repeat(depth + 1) { canvas.restore() }
            if (remaining < 0) reportLimit()
        }
    }

    private fun run(scope: DrawScope, program: Program, values: Frame, depth: Int) {
        val rule = program.rule
        if (rule is Control.If && rule.type == 6) {
            val pair = values.number(rule.left) to values.number(rule.right)
            if (history.conditions.put(program, pair) == pair) return
        }
        val sequence = values.iterations(rule)
        if (rule is Control.Impulse) {
            if (sequence.none()) {
                history.impulses.remove(program)
                return
            }
            val first = history.impulses.add(program)
            val operations = program.body.drawing.filter {
                (it is DrawOp.Run && it.program.rule == Control.Process) != first
            }
            render(scope, operations, program.bind(values, emptyMap()), depth + 1)
            return
        }
        for (arguments in sequence) {
            if (--remaining < 0) break
            val local = program.bind(values, arguments)
            render(scope, program.body.drawing, local, depth + 1)
            for ((id, value) in local.outputs) values[id] = value
            for (id in program.locals.keys) local.value(id)?.let { values[id] = it }
        }
    }
}

private fun BrushState.textStyle(density: Density) = TextStyle(
    color = color,
    fontSize = with(density) { size.toSp() },
    fontWeight = FontWeight(weight),
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontFamily = support.font(family, weight, italic),
)

private fun Density.measure(
    op: DrawOp.Measure, values: Variables, paint: BrushState, measurer: TextMeasurer,
): Float {
    val text = values.text(op.text).orEmpty()
    val width: Float
    val height: Float
    val baseline: Float
    if (op.font >= 0) {
        val font = values.value(op.font) as? GlyphFont ?: return 0f
        val run = GlyphRun(font, text, values.number(op.spacing))
        width = run.width
        height = run.height
        baseline = height
    } else {
        val layout = measurer.measure(text, paint.textStyle(this), softWrap = false, maxLines = 1)
        width = layout.size.width.toFloat()
        height = layout.size.height.toFloat()
        baseline = layout.firstBaseline
    }
    return when (op.type and 255) {
        0, 3 -> width
        1 -> height
        4 -> -baseline
        5 -> height - baseline
        else -> 0f
    }
}

private inline fun BrushState.styles(draw: (DrawStyle) -> Unit) {
    if (style != 1) draw(Fill)
    if (style != 0) draw(Stroke(width, miter, cap, join, support.effect))
}

private fun DrawScope.shape(op: DrawOp.Shape, brush: BrushState, player: Variables) {
    fun value(i: Int) = player.number(op.values[i]).coerceIn(-1_000_000f, 1_000_000f)
    val start = Offset(value(0), value(1))
    val paint = brush.paint
    if (op.kind == Op.Line) {
        drawLine(
            paint, start, Offset(value(2), value(3)), brush.width, brush.cap, pathEffect = brush.support.effect,
            alpha = brush.alpha, colorFilter = brush.filter, blendMode = brush.blend,
        )
        return
    }
    brush.styles { style ->
        if (op.kind == Op.Circle) {
            drawCircle(paint, value(2).coerceAtLeast(0f), start, brush.alpha, style, brush.filter, brush.blend)
            return@styles
        }
        val bounds = Size(value(2) - start.x, value(3) - start.y)
        if (bounds.width <= 0 || bounds.height <= 0) return
        when (op.kind) {
            Op.Rect -> drawRect(paint, start, bounds, brush.alpha, style, brush.filter, brush.blend)
            Op.Oval -> drawOval(paint, start, bounds, brush.alpha, style, brush.filter, brush.blend)
            Op.RoundRect -> drawRoundRect(
                paint, start, bounds,
                CornerRadius(value(4).coerceAtLeast(0f), value(5).coerceAtLeast(0f)),
                brush.alpha, style, brush.filter, brush.blend,
            )
            Op.Arc, Op.Sector -> drawArc(
                paint, value(4), value(5), op.kind == Op.Sector, start, bounds,
                brush.alpha, style, brush.filter, brush.blend,
            )
            else -> Unit
        }
    }
}

private fun DrawScope.label(
    op: DrawOp.Text,
    brush: BrushState,
    measurer: TextMeasurer,
    player: Variables,
) {
    val text = player.text(op.id) ?: return
    val start = op.start.coerceIn(0, text.length)
    val end = if (op.end == -1) text.length else op.end.coerceIn(start, text.length)
    if (start == end) return
    val from = op.contextStart.takeIf { it in 0..start } ?: start
    val to = if (op.contextEnd == -1) text.length else op.contextEnd.coerceIn(end, text.length)
    val layout = measurer.measure(
        text.substring(from, to),
        style = TextStyle(
            color = brush.color,
            fontSize = brush.size.toSp(),
            fontWeight = FontWeight(brush.weight),
            fontStyle = if (brush.italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = brush.support.font(brush.family, brush.weight, brush.italic),
            textDirection = if (op.rtl) TextDirection.Rtl else TextDirection.Ltr,
        ),
        softWrap = false,
        maxLines = 1,
    )
    var x = player.number(op.x)
    var y = player.number(op.y) - layout.firstBaseline
    op.anchor?.let { anchor ->
        x -= layout.size.width * (1f + player.number(anchor.x)) / 2f
        val panY = player.number(anchor.y, Float.NaN)
        if (panY.isFinite()) {
            y += if (anchor.baselineRelative) layout.size.height / 2f else layout.firstBaseline
            y -= layout.size.height * (1f - panY) / 2f
        }
    }
    if (start == from && end == to) {
        drawText(layout, topLeft = Offset(x, y), alpha = brush.alpha, blendMode = brush.blend)
    } else {
        val a = layout.getHorizontalPosition(start - from, true)
        val b = layout.getHorizontalPosition(end - from, true)
        val left = minOf(a, b)
        val width = kotlin.math.abs(a - b)
        clipRect(x, y, x + width, y + layout.size.height) {
            drawText(layout, topLeft = Offset(x - left, y), alpha = brush.alpha, blendMode = brush.blend)
        }
    }
}
