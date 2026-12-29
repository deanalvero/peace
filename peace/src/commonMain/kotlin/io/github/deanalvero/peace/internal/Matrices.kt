package io.github.deanalvero.peace.internal

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val MATRIX_OP = 0x320000

internal fun identity() = FloatArray(16) { if (it % 5 == 0) 1f else 0f }

internal fun product(a: FloatArray, b: FloatArray) = FloatArray(16) { index ->
    var total = 0f
    for (k in 0..3) total += a[index / 4 * 4 + k] * b[index % 4 + k * 4]
    total
}

internal fun translation(x: Float, y: Float, z: Float = 0f) = identity().apply {
    this[3] = x
    this[7] = y
    this[11] = z
}

internal fun rotation(degrees: Float, x: Float, y: Float, z: Float): FloatArray {
    val angle = (degrees * PI / 180).toFloat()
    val c = cos(angle)
    val s = sin(angle)
    val v = 1 - c
    return floatArrayOf(
        c + x*x*v, x*y*v - z*s, x*z*v + y*s, 0f,
        y*x*v + z*s, c + y*y*v, y*z*v - x*s, 0f,
        z*x*v - y*s, z*y*v + x*s, c + z*z*v, 0f,
        0f, 0f, 0f, 1f
    )
}

internal fun Wire.matrix(expression: Boolean): Formula {
    int()
    val tokens = scalars(count(int(), if (expression) 32 else 16))
    if (!expression) return Formula { values ->
        val matrix = identity()
        tokens.forEachIndexed { i, token -> matrix[i] = values.number(token) }
        matrix
    }
    var matrices = 1
    var available = 0
    val sizes = intArrayOf(0, 0, 1, 1, 1, 1, 1, 1, 2, 3, 1, 1, 1, 2, 3, 0, 3, 4, 4)
    for (token in tokens) {
        val code = (token.variable ?: 0) - MATRIX_OP
        if (code < 0) {
            available++
            continue
        }
        if (code !in 1..18 || available < sizes[code]) fail("Invalid matrix expression")
        if (code == 1) matrices++
        if (code == 15 && --matrices <= 0) fail("Matrix stack underflow")
        available = 0
    }
    return Formula { values ->
        if (!values.variables.matrixEnabled) return@Formula 0f
        val stack = mutableListOf(identity())
        for ((index, token) in tokens.withIndex()) {
            val code = (token.variable ?: 0) - MATRIX_OP
            if (code < 0) continue
            fun arg(offset: Int) = values.number(tokens[index - sizes[code] + offset])
            val transform = when (code) {
                1 -> {
                    stack.add(identity())
                    continue
                }
                2, 3, 4 -> rotation(arg(0), if (code == 2) 1f else 0f, if (code == 3) 1f else 0f, if (code == 4) 1f else 0f)
                5 -> translation(arg(0), 0f)
                6 -> translation(0f, arg(0))
                7 -> translation(0f, 0f, arg(0))
                8 -> translation(arg(0), arg(1))
                9 -> translation(arg(0), arg(1), arg(2))
                in 10..14 -> {
                    val axes = if (code <= 12) (code - 10)..(code - 10) else 0 until sizes[code]
                    identity().apply {
                        for ((j, axis) in axes.withIndex()) this[axis * 5] = arg(j)
                    }
                }
                15 -> stack.removeAt(stack.lastIndex)
                16 -> product(
                    product(translation(arg(1), arg(2)), rotation(arg(0), 0f, 0f, 1f)),
                    translation(-arg(1), -arg(2))
                )
                17 -> {
                    val length = sqrt(arg(1)*arg(1) + arg(2)*arg(2) + arg(3)*arg(3))
                    if (length == 0f) continue
                    rotation(arg(0), arg(1) / length, arg(2) / length, arg(3) / length)
                }
                else -> {
                    val f = 1f / tan((arg(0) * PI / 360).toFloat())
                    val range = arg(2) - arg(3)
                    FloatArray(16).apply {
                        this[0] = f / arg(1)
                        this[5] = f
                        this[10] = (arg(2) + arg(3)) / range
                        this[11] = 2f * arg(2) * arg(3) / range
                        this[14] = -1f
                    }
                }
            }
            stack[stack.lastIndex] = product(stack.last(), transform)
        }
        stack.first()
    }
}

internal fun Wire.vector(defaults: MutableMap<Int, Any>) {
    val perspective = short() != 0
    val matrix = id()
    val targets = List(count(int(), 4)) { declare() }
    val inputs = scalars(count(int(), 4))
    if (inputs.isEmpty() || targets.isEmpty()) fail("Empty vector")
    for ((row, target) in targets.withIndex()) {
        defaults[target] = Formula { values ->
            if (!values.variables.matrixEnabled) return@Formula 0f
            val a = values.get(matrix) as? FloatArray ?: return@Formula 0f
            fun dot(r: Int): Float {
                var sum = if (inputs.size < 4 || !perspective) a[r * 4 + 3] else 0f
                for (i in inputs.indices) sum += a[r * 4 + i] * values.number(inputs[i])
                return sum
            }
            val result = if (perspective) dot(row) / dot(3) else dot(row)
            if (result.isFinite()) result else 0f
        }
    }
}
