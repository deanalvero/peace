package io.github.deanalvero.peace.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal class Spatial(
    val op: Op, val id: Int, val mode: Int = 0, val flags: Int = 0,
    val data: List<Scalar> = emptyList(), val indices: List<Int> = emptyList(),
    val uv: List<Scalar> = emptyList(), val expressions: List<List<FloatProgram?>> = emptyList(),
    val segments: Scalar = Scalar.Zero, val normals: List<Scalar> = emptyList(),
) : DrawOp

internal fun Wire.spatial(op: Op): Spatial {
    val id = int()
    fun values(max: Int = 256) = scalars(count(int(), max))
    return when (op) {
        Op.Mesh3D -> {
            val indices = List(count(int(), 98304)) { int() }
            val points = values(49152)
            val normals = values(49152)
            val uv = values(32768)
            if (points.size % 3 != 0 || indices.size % 3 != 0 || indices.any { it !in 0 until points.size / 3 } ||
                normals.isNotEmpty() && normals.size != points.size || uv.isNotEmpty() && uv.size != points.size / 3 * 2
            ) fail("Invalid 3D mesh")
            Spatial(op, id, data = points, indices = indices, uv = uv, normals = normals)
        }
        Op.Camera -> Spatial(op, id, data = values(16), uv = values(16))
        Op.Matrix3D, Op.Paint3D -> Spatial(op, id, data = values())
        Op.Lights -> {
            val lights = List(count(id, 64) * 2) { int() }
            Spatial(op, id, data = values(4096), indices = lights)
        }
        Op.Texture -> Spatial(op, id)
        Op.Draw3D -> Spatial(op, id, int())
        Op.Surface3D -> {
            val type = int()
            val flags = int()
            val params = values()
            val groups = List(3) {
                List(count(int(), 4)) { int().let { if (it == 0) null else program(it) } }
            }
            Spatial(op, id, type, flags, params, expressions = groups)
        }
        Op.Primitive -> {
            val type = int()
            val segments = scalar()
            val flags = int()
            val channels = List(count(int(), 64)) { values(16384) }
            Spatial(op, id, type, flags, channels.firstOrNull().orEmpty(), segments = segments)
        }
        else -> fail("Unknown 3D command")
    }
}

private data class Point3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(b: Point3) = Point3(x + b.x, y + b.y, z + b.z)
    operator fun minus(b: Point3) = Point3(x - b.x, y - b.y, z - b.z)
    operator fun times(s: Float) = Point3(x * s, y * s, z * s)
    infix fun dot(b: Point3) = x * b.x + y * b.y + z * b.z
    infix fun cross(b: Point3) = Point3(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x)
    fun unit() = this * (1f / sqrt(this dot this).coerceAtLeast(1e-8f))
}

private fun FloatArray.at(i: Int, fallback: Float = 0f) = getOrElse(i) { fallback }
private fun FloatArray.point(i: Int) = Point3(at(i), at(i + 1), at(i + 2))
private fun FloatArray.transform(p: Point3): Point3 {
    fun row(i: Int) = this[i] * p.x + this[i + 1] * p.y + this[i + 2] * p.z + this[i + 3]
    return Point3(row(0), row(4), row(8))
}

private class Geometry(
    val points: List<Point3>, val indices: List<Int>, val uv: List<Offset>, val normals: List<Point3> = emptyList(),
)

private const val Tau = 6.2831855f

private fun Spatial.geometry(v: Variables): Geometry? {
    val p = FloatArray(data.size) { v.number(data[it]) }
    if (op == Op.Mesh3D) {
        val points = List(p.size / 3) { p.point(3 * it) }
        val coords = List(points.size) { i ->
            if (uv.isEmpty()) Offset.Zero else Offset(v.number(uv[2 * i]), v.number(uv[2 * i + 1]))
        }
        val normal = List(normals.size / 3) { i ->
            Point3(v.number(normals[3 * i]), v.number(normals[3 * i + 1]), v.number(normals[3 * i + 2]))
        }
        return Geometry(points, indices.ifEmpty { (0 until points.size - points.size % 3).toList() }, coords, normal)
    }
    val primitive = op == Op.Primitive
    if (primitive && mode == 3) {
        val points = List(8) { i ->
            fun axis(n: Int) = p.at(n) * (if (i and (1 shl n) == 0) -0.5f else 0.5f) + p.at(n + 3)
            Point3(axis(0), axis(1), axis(2))
        }
        val triangles = listOf(
            0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6, 0, 1, 5, 0, 5, 4,
            2, 6, 7, 2, 7, 3, 0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5,
        )
        return Geometry(points, triangles, List(8) { Offset((it and 1).toFloat(), (it shr 1 and 1).toFloat()) })
    }
    if (primitive && mode !in setOf(0, 1, 2, 10, 11)) return null
    if (!primitive && mode !in 0..3) return null
    val divisions = v.number(segments).toInt().takeIf { it >= 3 }?.coerceAtMost(96) ?: 24
    val cols = if (primitive) (if (mode == 11) 2 else divisions + 1)
    else p.at(if (mode == 2) 1 else 2).toInt().coerceIn(2, 96)
    val rows = when {
        primitive -> if (mode == 0 || mode == 10) divisions / 2 + 1 else 2
        mode == 2 || mode == 3 -> p.at(mode).toInt().coerceIn(2, 96)
        else -> p.at(5).toInt().coerceIn(2, 96)
    }
    val coords = ArrayList<Offset>(cols * rows)
    val variables = Values(v)
    val points = List(cols * rows) { i ->
        val u = (i % cols).toFloat() / (cols - 1)
        val w = (i / cols).toFloat() / (rows - 1)
        val a = if (primitive || mode >= 2) Tau * u else p.at(0) * (1 - u) + p.at(1) * u
        val b = when {
            primitive -> w * Tau / 2
            mode == 2 -> w * Tau / 2
            mode == 3 -> (w - 0.5f) * p.at(1)
            else -> p.at(3) * (1 - w) + p.at(4) * w
        }
        fun eval(group: Int, lane: Int, fallback: Float = 0f) =
            expressions.getOrNull(group)?.getOrNull(lane)?.evaluate(variables, a, b) ?: fallback
        coords.add(Offset(eval(2, 0, u), eval(2, 1, w)))
        val radius = p.at(0) + eval(0, 0)
        val radial = Point3(cos(a), 0f, sin(a))
        when {
            !primitive && mode == 0 -> Point3(eval(0, 0), eval(0, 1), eval(0, 2))
            !primitive && mode == 1 -> Point3(a, eval(0, 0).coerceIn(min(p.at(6), p.at(7)), max(p.at(6), p.at(7))), b)
            !primitive && mode == 3 -> radial * radius + Point3(0f, b, 0f)
            primitive && mode == 1 -> {
                val axis = p.point(4) - p.point(1)
                val dir = axis.unit()
                val across = (dir cross if (abs(dir.y) < 0.95f) Point3(0f, 1f, 0f) else Point3(1f, 0f, 0f)).unit()
                p.point(1) + axis * w + (across * cos(a) + (dir cross across) * sin(a)) * radius
            }
            primitive && mode == 2 -> p.point(2) + radial * (radius * (1 - w)) + Point3(0f, (w - 0.5f) * p.at(1), 0f)
            primitive && mode == 10 -> p.point(2) + radial * (radius + p.at(1) * cos(w * Tau)) + Point3(0f, p.at(1) * sin(w * Tau), 0f)
            primitive && mode == 11 -> p.point(2) + Point3((u - 0.5f) * p.at(0), (w - 0.5f) * p.at(1), 0f)
            else -> radial * (radius * sin(b)) + Point3(0f, radius * cos(b), 0f) +
                if (primitive) p.point(1) else Point3(0f, 0f, 0f)
        }
    }
    return Geometry(points, gridIndices(cols, rows), coords)
}

internal class Scene3D {
    private var model = identity()
    private val stack = mutableListOf<FloatArray>()
    private val shapes = mutableMapOf<Int, Spatial>()
    private var projection = 1
    private var camera = floatArrayOf()
    private var view = floatArrayOf()
    private var texture: ImageBitmap? = null
    private var lights = emptyList<Light>()
    private var strength = 0f
    private var shininess = 1f
    private var bias = 0f
    private class Light(val type: Int, val color: Color, val position: Point3, val intensity: Float)
    private class Face(val depth: Float, val indices: List<Int>)

    private fun project(point: Point3): Point3? {
        if (camera.isEmpty()) return point
        val eye = view.point(0)
        val forward = (view.point(3) - eye).unit()
        val right = (forward cross view.point(6)).unit()
        val p = point - eye
        val x = p dot right
        val y = p dot (right cross forward)
        val z = p dot forward
        val c = camera
        if (projection == 0) {
            if (z <= max(0.0001f, c.at(2)) || z > c.at(3)) return null
            val h = z * tan(c.at(0) * 0.5f)
            return Point3(x / (h * c.at(1)), y / h, z + bias)
        }
        if (z < c.at(4) || z > c.at(5)) return null
        return Point3(2 * (x - c.at(0)) / (c.at(1) - c.at(0)) - 1, 2 * (y - c.at(2)) / (c.at(3) - c.at(2)) - 1, z + bias)
    }

    private fun shade(p: Point3, n: Point3, color: Color): Color {
        if (lights.isEmpty()) return color
        var rgb = Point3(0f, 0f, 0f)
        val eye = (view.point(0) - p).unit()
        for (light in lights) {
            val l = (if (light.type == 1) light.position - p else light.position).unit()
            val k = if (light.type == 2) 1f else {
                val diffuse = max(0f, n dot l)
                val specular = max(0f, n dot (l + eye).unit()).pow(shininess)
                diffuse + strength * specular
            }
            val c = light.color
            rgb += Point3(c.red, c.green, c.blue) * (light.intensity * k)
        }
        fun component(c: Float) = if (c.isFinite()) c.coerceIn(0f, 1f) else 0f
        return Color(component(color.red * rgb.x), component(color.green * rgb.y), component(color.blue * rgb.z), color.alpha)
    }

    fun apply(op: Spatial, v: Variables, scope: DrawScope, color: Color, alpha: Float, charge: (Int) -> Boolean) {
        if (op.op == Op.Mesh3D || op.op == Op.Primitive || op.op == Op.Surface3D) {
            shapes[op.id] = op
            return
        }
        val p = FloatArray(op.data.size) { v.number(op.data[it]) }
        when (op.op) {
            Op.Camera -> {
                projection = op.id
                camera = p
                view = FloatArray(op.uv.size) { v.number(op.uv[it]) }
            }
            Op.Matrix3D -> when (op.id) {
                0 -> model = identity()
                1 -> model = product(model, translation(p.at(0), p.at(1), p.at(2)))
                2 -> model = product(model, identity().apply { for (i in 0..2) this[i * 5] = p.at(i, 1f) })
                3 -> {
                    val n = p.point(1).unit()
                    model = product(model, rotation(p.at(0) * 360 / Tau, n.x, n.y, n.z))
                }
                4 -> if (p.size == 16) model = product(model, FloatArray(16) { p[it % 4 * 4 + it / 4] })
                5 -> if (stack.size < 32) stack.add(model)
                6 -> if (stack.isNotEmpty()) model = stack.removeAt(stack.lastIndex)
            }
            Op.Texture -> texture = v.value(op.id) as? ImageBitmap
            Op.Lights -> {
                var index = 0
                lights = List(op.id) { i ->
                    val type = op.indices[2 * i]
                    val light = Light(type and 255, Color(op.indices[2 * i + 1]), p.point(index), p.at(index + 3))
                    index += 4 + (type ushr 8 and 255)
                    light
                }
            }
            Op.Paint3D -> when (op.id) {
                0 -> bias = 0f
                1 -> {
                    strength = p.at(0).coerceIn(0f, 1f)
                    shininess = p.at(1).coerceIn(1f, 1024f)
                }
                2 -> bias = p.at(0)
            }
            Op.Draw3D -> {
                val mesh = shapes[op.id]?.geometry(v) ?: return
                if (!charge(mesh.points.size + mesh.indices.size / 3)) return
                val world = mesh.points.map { model.transform(it) }
                val projected = world.map { project(it) }
                val screen = projected.map { point ->
                    point?.let { Offset((it.x + 1) * scope.size.width / 2, (1 - it.y) * scope.size.height / 2) }
                }
                val faces = mesh.indices.chunked(3).mapNotNull { tri ->
                    if (tri.any { screen[it]?.let { pt -> abs(pt.x) <= 1e6f && abs(pt.y) <= 1e6f } != true }) null
                    else Face(tri.sumOf { projected[it]!!.z.toDouble() }.toFloat(), tri)
                }.sortedByDescending { it.depth }
                val base = if (texture == null) color else Color.White
                for (batch in faces.chunked(4096)) {
                    val points = mutableListOf<Offset>()
                    val colors = mutableListOf<Color>()
                    val coords = mutableListOf<Offset>()
                    for (face in batch) {
                        val (a, b, c) = face.indices
                        val normal = ((world[b] - world[a]) cross (world[c] - world[a])).unit()
                        for ((j, index) in face.indices.withIndex()) {
                            val point = screen[index] ?: continue
                            val n = if (op.mode and 1 != 0) mesh.normals.getOrNull(index) ?: normal else normal
                            val tint = shade(world[index], n, base)
                            if (op.mode and 256 != 0) {
                                scope.drawLine(tint, point, screen[face.indices[(j + 1) % 3]]!!, alpha = alpha)
                            } else {
                                points += point
                                colors += tint
                                coords += mesh.uv[index]
                            }
                        }
                    }
                    scope.triangles(points, coords, colors, points.indices.toList(), texture,
                        if (texture == null) BlendMode.Dst else BlendMode.Modulate, alpha)
                }
            }
            else -> Unit
        }
    }
}
