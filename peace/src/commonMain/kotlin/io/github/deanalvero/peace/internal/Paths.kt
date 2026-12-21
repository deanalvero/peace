package io.github.deanalvero.peace.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import kotlin.math.cos
import kotlin.math.sin

internal class Segment(val kind: Int, val points: List<Scalar>)
internal class PathData(val winding: Int, val segments: MutableList<Segment>)
internal class PathBlend(val first: Int, val tween: Tween)
internal class Tween(
    val second: Int,
    val fraction: Scalar,
    val start: Scalar = Scalar.Zero,
    val stop: Scalar = Scalar.One,
)

internal fun Wire.segments(): MutableList<Segment> {
    val words = count(int(), 20_000)
    val end = position + words * 4
    val result = mutableListOf<Segment>()
    while (position < end) {
        val kind = Scalar(int()).variable ?: fail("Expected path verb")
        val size = when (kind) {
            10 -> 2
            11 -> 4
            12 -> 6
            13 -> 7
            14 -> 8
            15, 16, 17 -> 0
            else -> fail("Unknown path verb $kind")
        }
        if (position + size * 4 > end) fail("Truncated path segment")
        val coordinates = scalars(size)
        if (kind != 16) result += Segment(kind, coordinates)
    }
    return result
}

internal class CombinedPath(val first: Int, val second: Int, val operation: Int)

internal fun Wire.pathFormula(): Formula {
    val flags = int()
    val start = scalar()
    val stop = scalar()
    val count = scalar()
    val x = program(int())
    val polar = flags and 8 != 0
    val y = if (polar) null else program(int())
    val center = if (polar) {
        val length = count(int(), 32)
        if (length < 2) fail("A polar path requires a centre X and Y")
        scalars(length)
    } else null
    return PathFormula(flags) { values ->
        val loop = flags and 1 != 0
        val samples = values.number(count).toInt().coerceIn(2, 4096)
        val low = values.number(start)
        val step = (values.number(stop) - low) / if (loop) samples else samples - 1
        val cx = center?.let { values.number(it[0]) } ?: 0f
        val cy = center?.let { values.number(it[1]) } ?: 0f
        List(samples) { index ->
            val t = low + index * step
            val a = x.evaluate(values, t)
            if (y != null) a to y.evaluate(values, t) else (cx + a * cos(t)) to (cy + a * sin(t))
        }
    }
}

internal class PathFormula(
    private val flags: Int,
    val points: (Values) -> List<Pair<Float, Float>>,
) : Formula {
    override fun evaluate(values: Values): Path {
        val points = points(values)
        val samples = points.size
        val loop = flags and 1 != 0
        return Path().apply {
            if (flags ushr 24 and 3 == 1) fillType = PathFillType.EvenOdd
            moveTo(points.first().first, points.first().second)
            fun at(i: Int) = points[if (loop) i.mod(samples) else i.coerceIn(0, samples - 1)]
            for (i in 1..(if (loop) samples else samples - 1)) {
                val (endX, endY) = at(i)
                if (flags and 4 != 0) lineTo(endX, endY)
                else {
                    val (x0, y0) = at(i - 2)
                    val (x1, y1) = at(i - 1)
                    val (x3, y3) = at(i + 1)
                    fun control(value: Float, from: Float, to: Float): Float =
                        if (flags and 2 == 0) value else value.coerceIn(minOf(from, to), maxOf(from, to))
                    cubicTo(
                        control(x1 + (endX - x0) / 6, x1, endX),
                        control(y1 + (endY - y0) / 6, y1, endY),
                        control(endX - (x3 - x1) / 6, x1, endX),
                        control(endY - (y3 - y1) / 6, y1, endY),
                        endX, endY,
                    )
                }
            }
            if (loop) close()
        }
    }
}

private fun Path.conic(start: Offset, control: Offset, end: Offset, weight: Float) {
    fun subdivide(a: Offset, b: Offset, c: Offset, w: Float, depth: Int) {
        val ab = (a + b * w) / (1f + w)
        val bc = (c + b * w) / (1f + w)
        val mid = (ab + bc) * 0.5f
        val error = mid - (a + c) * 0.5f
        if (depth == 0 || error.getDistanceSquared() <= 0.0625f) {
            lineTo(c.x, c.y)
            return
        }
        val subWeight = kotlin.math.sqrt((1f + w) * 0.5f)
        subdivide(a, ab, mid, subWeight, depth - 1)
        subdivide(mid, bc, c, subWeight, depth - 1)
    }
    subdivide(start, control, end, weight, 7)
}

internal fun Variables.path(id: Int, blend: Tween? = null): Path? =
    resolvePath(id, blend, mutableMapOf(), 0)

private fun Variables.resolvePath(id: Int, blend: Tween?, cache: MutableMap<Int, Path?>, depth: Int): Path? {
    if (id in cache) return cache[id]
    if (depth >= 24 || cache.size >= 128) return null
    cache[id] = null
    val source = value(id)
    if (source is Path) return source.also { cache[id] = it }
    if (source is CombinedPath) {
        val left = resolvePath(source.first, null, cache, depth + 1) ?: return null
        val right = resolvePath(source.second, null, cache, depth + 1) ?: return null
        val op = when (source.operation) {
            0 -> PathOperation.Difference
            1 -> PathOperation.Intersect
            2 -> PathOperation.ReverseDifference
            3 -> PathOperation.Union
            else -> PathOperation.Xor
        }
        val result = Path()
        if (!result.op(left, right, op)) return null
        cache[id] = result
        return result
    }
    val first = if (source is PathBlend) raw(source.first) else source
    if (first !is PathData) return null
    val tween = blend ?: (source as? PathBlend)?.tween
    val other = tween?.let { raw(paintTarget(it.second)) as? PathData }
    if (tween != null && other?.segments?.size != first.segments.size) return null
    val amount = tween?.let { number(it.fraction).coerceIn(0f, 1f) } ?: 0f
    val path = Path()
    if (first.winding == 1) path.fillType = PathFillType.EvenOdd
    for ((index, segment) in first.segments.withIndex()) {
        val target = other?.segments?.get(index)
        if (target != null && target.kind != segment.kind) return null
        fun p(i: Int): Float {
            val from = number(segment.points[i]).coerceIn(-1e6f, 1e6f)
            return if (target == null) from
            else from + (number(target.points[i]).coerceIn(-1e6f, 1e6f) - from) * amount
        }
        when (segment.kind) {
            10 -> path.moveTo(p(0), p(1))
            11 -> path.lineTo(p(2), p(3))
            12 -> path.quadraticTo(p(2), p(3), p(4), p(5))
            13 -> {
                val weight = p(6).coerceAtLeast(0f)
                if (weight == 1f) {
                    path.quadraticTo(p(2), p(3), p(4), p(5))
                } else {
                    path.conic(Offset(p(0), p(1)), Offset(p(2), p(3)), Offset(p(4), p(5)), weight)
                }
            }
            14 -> path.cubicTo(p(2), p(3), p(4), p(5), p(6), p(7))
            15 -> path.close()
            17 -> path.reset()
        }
    }
    cache[id] = path
    if (tween == null) return path
    val start = number(tween.start).coerceIn(0f, 1f)
    val stop = number(tween.stop).coerceIn(0f, 1f)
    if (start == 0f && stop == 1f) return path
    if (start >= stop) return Path()
    val measure = PathMeasure()
    measure.setPath(path, false)
    return Path().also { measure.getSegment(start * measure.length, stop * measure.length, it, true) }
}
