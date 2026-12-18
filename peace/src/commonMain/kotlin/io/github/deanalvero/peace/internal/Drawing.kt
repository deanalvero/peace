package io.github.deanalvero.peace.internal

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection

private class BrushState {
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
            9 -> gradient = null
            10 -> quality = when (value) {
                0 -> FilterQuality.None
                1 -> FilterQuality.Low
                2 -> FilterQuality.Medium
                else -> FilterQuality.High
            }
            11 -> gradient = change.gradient?.brush(player)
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

@Composable
internal fun Renderer.Background(group: Group, modifier: Modifier) {
    if (group.drawing.isEmpty()) return
    val measurer = if (group.drawing.any { it is DrawOp.Text }) rememberTextMeasurer() else null
    val descriptions = group.drawing.filterIsInstance<DrawOp.Bitmap>().mapNotNull { player.text(it.description) }
    val accessible = if (descriptions.isEmpty()) modifier else modifier.semantics {
        contentDescription = descriptions.joinToString()
    }
    Canvas(accessible) {
        val values = player.forCanvas(size.width, size.height)
        val brush = BrushState()
        val canvas = drawContext.canvas
        var depth = 0
        var active = true
        canvas.save()
        try {
            for (op in group.drawing) {
                if (op is DrawOp.Theme) {
                    active = when (op.value) {
                        -2 -> dark
                        -3 -> !dark
                        else -> true
                    }
                } else if (active) {
                    when (op) {
                        is DrawOp.Paint -> op.changes.forEach { brush.apply(it, values) }
                        is DrawOp.Shape -> shape(op, brush, values)
                        is DrawOp.Text -> if (measurer != null) label(op, brush, measurer, this@Background, values)
                        is DrawOp.Bitmap -> bitmap(op, values, brush.alpha, brush.filter, brush.blend, brush.quality)
                        is DrawOp.Path -> values.path(op.id, op.tween)?.let { path ->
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
                        is DrawOp.Theme -> Unit
                    }
                }
            }
        } finally {
            repeat(depth + 1) { canvas.restore() }
        }
    }
}

private inline fun BrushState.styles(draw: (DrawStyle) -> Unit) {
    if (style != 1) draw(Fill)
    if (style != 0) draw(Stroke(width, miter, cap, join))
}

private fun DrawScope.shape(op: DrawOp.Shape, brush: BrushState, player: Variables) {
    fun value(i: Int) = player.number(op.values[i]).coerceIn(-1_000_000f, 1_000_000f)
    val start = Offset(value(0), value(1))
    val paint = brush.paint
    if (op.kind == Op.Line) {
        drawLine(
            paint, start, Offset(value(2), value(3)), brush.width, brush.cap,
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
    renderer: Renderer,
    player: Variables,
) {
    val text = player.text(op.id) ?: return
    val start = op.start.coerceIn(0, text.length)
    val end = if (op.end == -1) text.length else op.end.coerceIn(start, text.length)
    val layout = measurer.measure(
        text.substring(start, end),
        style = TextStyle(
            color = brush.color,
            fontSize = brush.size.toSp(),
            fontWeight = FontWeight(brush.weight),
            fontStyle = if (brush.italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = renderer.font(brush.family, brush.weight, brush.italic),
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
    val position = Offset(x, y)
    drawText(layout, topLeft = position, alpha = brush.alpha)
}
