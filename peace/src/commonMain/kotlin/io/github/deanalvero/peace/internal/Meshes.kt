package io.github.deanalvero.peace.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal class Mesh2D(
    val kind: Int,
    val layout: Int,
    val columns: Int,
    val rows: Int,
    val source: Int,
    val indices: List<Int>,
    val points: List<Scalar>,
    val uv: List<Scalar>,
    val colors: List<Int>,
    val expressions: List<FloatProgram?>,
    val widths: List<Scalar>,
    val stops: List<Scalar>,
)

private fun Wire.half(): Scalar {
    val word = short()
    val sign = (word and 32768) shl 16
    val exponent = (word ushr 10) and 31
    val mantissa = word and 1023
    if (exponent == 31) fail("Non-finite mesh coordinate")
    val bits = if (exponent == 0) (mantissa / 16777216f).toBits()
    else ((exponent + 112) shl 23) or (mantissa shl 13)
    return Scalar(sign or bits)
}

internal fun Wire.mesh2D(): Mesh2D {
    val type = count(int(), 4)
    val layout = count(int(), 5)
    val columns = count(int(), 16384)
    val rows = count(int(), 16384)
    val flags = int()
    val source = id()
    if (columns * rows > 16384) fail("Mesh grid exceeds 16384 vertices")
    var indices = emptyList<Int>()
    var points = emptyList<Scalar>()
    var uv = emptyList<Scalar>()
    var colors = emptyList<Int>()
    var expressions = emptyList<FloatProgram?>()
    var widths = emptyList<Scalar>()
    var stops = emptyList<Scalar>()
    if (type in 3..4) {
        widths = scalars(count(int(), 1024))
        stops = scalars(count(int(), 1024))
        if (stops.isNotEmpty() && stops.size != widths.size) fail("Mesh width stops mismatch")
    } else if (type == 0) {
        expressions = List(9) { int().let { if (it == 0) null else program(it) } }
    } else {
        indices = List(count(int(), 98304)) { short() }
        val n = count(int(), 32768)
        val t = count(int(), 32768)
        val c = count(int(), 16384)
        if (n % 2 != 0 || t != 0 && t != n || c != 0 && c != n / 2 ||
            indices.size % 3 != 0 || indices.any { it >= n / 2 }
        ) fail("Invalid mesh data")
        fun coord() = if (type == 2) half() else scalar()
        points = List(n) { coord() }
        uv = List(t) { coord() }
        colors = List(c) { int() }
    }
    if (flags and 256 != 0) scalar()
    return Mesh2D(type, layout, columns, rows, source, indices, points, uv, colors, expressions, widths, stops)
}

internal fun gridIndices(columns: Int, rows: Int, wrap: Boolean = false): List<Int> = buildList {
    for (j in 0 until rows - 1) for (i in 0 until (if (wrap) columns else columns - 1)) {
        val a = j * columns + i
        val b = j * columns + (i + 1) % columns
        add(a)
        add(b)
        add(a + columns)
        add(b)
        add(b + columns)
        add(a + columns)
    }
}

internal fun DrawScope.triangles(
    positions: List<Offset>, uv: List<Offset>, colors: List<Color>, indices: List<Int>,
    bitmap: ImageBitmap?, mode: BlendMode, alpha: Float,
) {
    if (indices.size < 3 || positions.size < 3) return
    val paint = Paint().apply {
        this.alpha = alpha
        if (bitmap != null) shader = ImageShader(bitmap)
    }
    val coords = if (bitmap == null) positions else uv.map { Offset(it.x * bitmap.width, it.y * bitmap.height) }
    drawContext.canvas.drawVertices(Vertices(VertexMode.Triangles, positions, coords, colors, indices), mode, paint)
}

private fun Mesh2D.sampleWidth(u: Float, player: Variables): Float {
    if (widths.isEmpty()) return 1f
    if (widths.size == 1) return player.number(widths[0])
    fun at(i: Int) = stops.getOrNull(i)?.let { player.number(it) } ?: i.toFloat() / widths.lastIndex
    val b = (1..widths.lastIndex).firstOrNull { at(it) >= u } ?: widths.lastIndex
    val f = ((u - at(b - 1)) / (at(b) - at(b - 1)).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
    return player.number(widths[b - 1]) * (1 - f) + player.number(widths[b]) * f
}

internal fun DrawScope.mesh2D(
    op: DrawOp.Mesh, player: Variables, color: Color, alpha: Float, charge: (Int) -> Boolean,
) {
    val mesh = player.value(op.id) as? Mesh2D ?: return
    val cols = mesh.columns
    val rows = mesh.rows
    val fan = mesh.layout == 4
    val wrap = mesh.layout in 1..2 || fan
    val n = when {
        mesh.points.isNotEmpty() -> mesh.points.size / 2
        fan -> cols + 1
        else -> rows * cols
    }
    if (n < 2 || n > 16384 || !charge(n)) return
    val path = if (mesh.layout == 5) player.measurePath(mesh.source) else null
    val bitmap = player.value(op.image) as? ImageBitmap
    val points = ArrayList<Offset>(n)
    val colors = ArrayList<Color>(n)
    val uv = ArrayList<Offset>(n)
    val values = Values(player)
    for (i in 0 until n) {
        val u = when {
            fan -> (i - 1).coerceAtLeast(0).toFloat() / cols.coerceAtLeast(1)
            cols < 2 -> 0f
            else -> (i % cols).toFloat() / (if (wrap) cols else cols - 1)
        }
        val v = if (fan) minOf(1, i).toFloat()
        else (i / cols.coerceAtLeast(1)).toFloat() / (rows - 1).coerceAtLeast(1)
        fun exp(index: Int, default: Float) = mesh.expressions.getOrNull(index)?.evaluate(values, u, v) ?: default
        fun coordinate(data: List<Scalar>, fallback: Offset): Offset = if (data.isEmpty()) fallback
        else Offset(player.number(data[i * 2]), player.number(data[i * 2 + 1]))
        val base = when {
            path != null && path.length > 0f -> {
                val tangent = path.getTangent(u * path.length)
                path.getPosition(u * path.length) + Offset(-tangent.y, tangent.x) *
                    ((v - 0.5f) * exp(8, mesh.sampleWidth(u, player)))
            }
            wrap -> {
                val angle = u * (2 * PI).toFloat()
                Offset(cos(angle), sin(angle)) * (if (mesh.layout == 2) 1f + v else v)
            }
            else -> Offset(u, v)
        }
        val p = coordinate(mesh.points, Offset(exp(0, base.x), exp(1, base.y)))
        if (!p.x.isFinite() || !p.y.isFinite()) return
        points.add(p)
        uv.add(coordinate(mesh.uv, Offset(exp(2, u), exp(3, v))))
        fun channel(k: Int) = exp(k, 1f).coerceIn(0f, 1f)
        colors.add(when {
            mesh.colors.isNotEmpty() -> Color(mesh.colors[i])
            (4..7).any { mesh.expressions.getOrNull(it) != null } -> Color(channel(5), channel(6), channel(7), channel(4))
            bitmap != null -> Color.White
            else -> color
        })
    }
    if (op.matrix != null) {
        if (cols < 2 || rows < 2 || cols * rows != n) return
        val x = player.number(op.matrix.first).coerceIn(0f, 1f) * (cols - 1)
        val y = player.number(op.matrix.second).coerceIn(0f, 1f) * (rows - 1)
        val l = minOf(x.toInt(), cols - 2)
        val t = minOf(y.toInt(), rows - 2)
        val k = t * cols + l
        val dx = points[k + 1] - points[k]
        val dy = points[k + cols] - points[k]
        val origin = points[k] + dx * (x - l) + dy * (y - t)
        with(drawContext.canvas) {
            translate(origin.x, origin.y)
            if (op.mode and 1 != 0) rotate(atan2(dx.y, dx.x) * 57.29578f)
            if (op.mode and 2 != 0) scale(dx.getDistance() * (cols - 1), dy.getDistance() * (rows - 1))
        }
        return
    }
    val indices = when {
        mesh.indices.isNotEmpty() -> mesh.indices
        mesh.points.isNotEmpty() && n != cols * rows -> (0 until n - n % 3).toList()
        fan -> buildList {
            for (i in 1..cols) {
                add(0)
                add(i)
                add(i % cols + 1)
            }
        }
        else -> gridIndices(cols, rows, wrap)
    }
    if (indices.any { it !in points.indices }) return
    triangles(points, uv, colors, indices, bitmap, if (bitmap == null) BlendMode.Dst else blendMode(op.mode), alpha)
}
