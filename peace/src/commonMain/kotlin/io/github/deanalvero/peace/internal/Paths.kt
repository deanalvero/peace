package io.github.deanalvero.peace.internal

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure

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

internal fun Variables.path(id: Int, blend: Tween? = null): Path? {
    val source = scene.defaults[id]
    val first = if (source is PathBlend) scene.defaults[source.first] else source
    if (first !is PathData) return null
    val tween = blend ?: (source as? PathBlend)?.tween
    val other = tween?.let { scene.defaults[it.second] as? PathData }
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
                val xy = FloatArray(6) { p(it) }
                for (step in 1..24) {
                    val t = step / 24f
                    val a = (1 - t) * (1 - t)
                    val b = 2 * weight * t * (1 - t)
                    val c = t * t
                    fun coord(i: Int) = (a * xy[i] + b * xy[i + 2] + c * xy[i + 4]) / (a + b + c)
                    path.lineTo(coord(0), coord(1))
                }
            }
            14 -> path.cubicTo(p(2), p(3), p(4), p(5), p(6), p(7))
            15 -> path.close()
            17 -> path.reset()
        }
    }
    if (tween == null) return path
    val start = number(tween.start).coerceIn(0f, 1f)
    val stop = number(tween.stop).coerceIn(0f, 1f)
    if (start == 0f && stop == 1f) return path
    if (start >= stop) return Path()
    val measure = PathMeasure()
    measure.setPath(path, false)
    return Path().also { measure.getSegment(start * measure.length, stop * measure.length, it, true) }
}
