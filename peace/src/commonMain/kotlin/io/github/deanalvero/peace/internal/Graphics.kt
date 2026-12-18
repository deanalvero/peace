package io.github.deanalvero.peace.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode

internal fun Canvas.transform(op: DrawOp.Transform, player: Variables) {
    fun v(index: Int) = player.number(op.values[index]).coerceIn(-1e6f, 1e6f)
    when (op.kind) {
        Op.Translate -> translate(v(0), v(1))
        Op.Skew -> skew(v(0), v(1))
        Op.ClipRect -> clipRect(v(0), v(1), v(2), v(3))
        Op.Scale -> {
            val x = v(2)
            val y = v(3)
            translate(x, y)
            scale(v(0), v(1))
            translate(-x, -y)
        }
        Op.Rotate -> {
            val x = v(1)
            val y = v(2)
            translate(x, y)
            rotate(v(0))
            translate(-x, -y)
        }
        else -> Unit
    }
}

internal fun Gradient.brush(player: Variables): Brush {
    var previous = 0f
    val pairs = Array(colors.size) { index ->
        val value = colors[index]
        val color = if (index < 16 && mask and (1 shl index) != 0) player.int(value) else value
        val stop = stops.getOrNull(index)?.let { player.number(it) } ?: index.toFloat() / colors.lastIndex
        previous = stop.coerceIn(previous, 1f)
        previous to Color(color)
    }
    val mode = when (tile) {
        1 -> TileMode.Repeated
        2 -> TileMode.Mirror
        3 -> TileMode.Decal
        else -> TileMode.Clamp
    }
    fun coordinate(index: Int) = player.number(geometry[index]).coerceIn(-1e6f, 1e6f)
    val start = Offset(coordinate(0), coordinate(1))
    return when (type) {
        0 -> Brush.linearGradient(*pairs, start = start, end = Offset(coordinate(2), coordinate(3)), tileMode = mode)
        1 -> Brush.radialGradient(*pairs, center = start, radius = coordinate(2).coerceAtLeast(0.01f), tileMode = mode)
        else -> Brush.sweepGradient(*pairs, center = start)
    }
}

private val blendModes = listOf(
    BlendMode.Clear, BlendMode.Src, BlendMode.Dst, BlendMode.SrcOver, BlendMode.DstOver,
    BlendMode.SrcIn, BlendMode.DstIn, BlendMode.SrcOut, BlendMode.DstOut, BlendMode.SrcAtop,
    BlendMode.DstAtop, BlendMode.Xor, BlendMode.Plus, BlendMode.Modulate, BlendMode.Screen,
    BlendMode.Overlay, BlendMode.Darken, BlendMode.Lighten, BlendMode.ColorDodge, BlendMode.ColorBurn,
    BlendMode.Hardlight, BlendMode.Softlight, BlendMode.Difference, BlendMode.Exclusion, BlendMode.Multiply,
    BlendMode.Hue, BlendMode.Saturation, BlendMode.Color, BlendMode.Luminosity,
)

internal fun blendMode(code: Int): BlendMode = blendModes.getOrElse(code) { BlendMode.SrcOver }
