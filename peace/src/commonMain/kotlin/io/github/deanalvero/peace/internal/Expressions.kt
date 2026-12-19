package io.github.deanalvero.peace.internal

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.*

internal class FloatProgram(private val tokens: List<Scalar>) {
    fun reads(id: Int): Boolean = tokens.any { it.variable == id }

    fun hasContinuousInput(continuous: (Int) -> Boolean): Boolean = tokens.any {
        val id = it.variable ?: return@any false
        if (id >= FLOAT_OP) id == FLOAT_OP + 39 || id == FLOAT_OP + 42 else continuous(id)
    }

    fun evaluate(values: Values, x: Float = 0f, y: Float = 0f, z: Float = 0f): Float {
        val stack = FloatArray(tokens.size + 1)
        val registers = FloatArray(4)
        var random: SeededRandom? = null
        fun nextRandom() = random?.next() ?: kotlin.random.Random.nextFloat()
        var depth = 0
        fun pop() = stack[--depth]
        for (token in tokens) {
            val id = token.variable
            if (id == null || id < FLOAT_OP) {
                stack[depth++] = if (id != null && id ushr 20 == 2) id.toFloat() else values.number(token)
                continue
            }
            val code = id - FLOAT_OP
            when (code) {
                39 -> stack[depth++] = nextRandom()
                40 -> random = pop().takeUnless { it == 0f }?.let { SeededRandom(it.toRawBits()) }
                46 -> {
                    stack[depth] = stack[depth - 1]
                    depth++
                }
                48 -> {
                    val top = stack[depth - 1]
                    stack[depth - 1] = stack[depth - 2]
                    stack[depth - 2] = top
                }
                70 -> stack[depth++] = x
                71 -> stack[depth++] = y
                72 -> stack[depth++] = z
                55 -> Unit
                in 56..59 -> registers[code - 56] = pop()
                in 60..63 -> stack[depth++] = registers[code - 60]
                else -> {
                    val n = arity(code)
                    val a = stack[depth - n]
                    val b = if (n >= 2) stack[depth - n + 1] else 0f
                    val c = if (n >= 3) stack[depth - n + 2] else 0f
                    val result = when (code) {
                        1 -> a + b
                        2 -> a - b
                        3 -> a * b
                        4 -> a / b
                        5 -> a % b
                        6 -> min(a, b)
                        7 -> max(a, b)
                        8 -> a.pow(b)
                        9 -> sqrt(a)
                        10 -> abs(a)
                        11 -> sign(a)
                        12 -> a.withSign(b)
                        13 -> exp(a)
                        14 -> floor(a)
                        15 -> log10(a)
                        16 -> ln(a)
                        17 -> floor(a + 0.5f)
                        18 -> sin(a)
                        19 -> cos(a)
                        20 -> tan(a)
                        21 -> asin(a)
                        22 -> acos(a)
                        23 -> atan(a)
                        24 -> atan2(a, b)
                        25 -> a * b + c
                        26 -> if (c > 0) b else a
                        27 -> min(max(a, c), b)
                        28 -> cbrt(a)
                        29 -> a * 57.29578f
                        30 -> a * 0.017453292f
                        31 -> ceil(a)
                        in 32..38, in 75..79 -> values.arrayOp(code, a.toInt(), b)
                        41 -> {
                            val x = (a.toBits() shl 13) xor a.toBits()
                            1f - ((x * (x * x * 15731 + 789221) + 1376312589) and Int.MAX_VALUE) / 1073741824f
                        }
                        42 -> a + nextRandom() * (b - a)
                        43 -> a * a + b * b
                        44 -> if (a > b) 1f else 0f
                        45 -> a * a
                        47 -> hypot(a, b)
                        49 -> a + (b - a) * c
                        50 -> {
                            val t = ((a - c) / (b - c)).coerceIn(0f, 1f)
                            t * t * (3f - 2f * t)
                        }
                        51 -> log2(a)
                        52 -> 1f / a
                        53 -> a - a.toInt()
                        54 -> b - abs(a % (2 * b) - b)
                        73 -> -a
                        74 -> if (a in 0f..1f && c in 0f..1f && b.isFinite() && stack[depth - 2].isFinite()) {
                            CubicBezierEasing(a, b, c, stack[depth - 2]).transform(stack[depth - 1].coerceIn(0f, 1f))
                        } else 0f
                        else -> error("Invalid program")
                    }
                    depth -= n
                    stack[depth++] = result.takeIf { it.isFinite() } ?: 0f
                }
            }
        }
        return stack[0]
    }
}

internal class SeededRandom(seed: Int) {
    private var state = seed.toLong() xor 0x5deece66dL

    fun next(): Float {
        state = (state * 0x5deece66dL + 11) and 0xffffffffffffL
        return (state ushr 24).toFloat() / 16777216f
    }
}

internal const val FLOAT_OP = 0x310000

internal fun arity(op: Int) = when (op) {
    in 1..8, 12, 24, 32, 38, 42, 43, 44, 47, 48, 54, 75, 76, 77, 79 -> 2
    in 9..11, in 13..23, in 28..31, in 33..37, 40, 41, 45, 46, in 51..53, in 56..59, 73, 78 -> 1
    in 25..27, 49, 50 -> 3
    39, 55, in 60..63, in 70..72 -> 0
    74 -> 5
    else -> -1
}

internal fun Wire.program(size: Int): FloatProgram {
    val tokens = scalars(count(size, 32))
    var depth = 0
    for (token in tokens) {
        val op = (token.variable ?: 0) - FLOAT_OP
        if (op < 0) {
            depth++
            continue
        }
        val n = arity(op)
        if (n < 0) fail("Unsupported float operator $op")
        if (depth < n) fail("Float expression stack underflow")
        depth += when (op) {
            46 -> 1
            48, 55 -> 0
            40, in 56..59 -> -1
            else -> 1 - n
        }
    }
    if (depth != 1) fail("Expected one float result")
    return FloatProgram(tokens)
}

internal class DynamicFloats(private val size: Scalar) : Formula {
    val edits = mutableListOf<ListEdit>()

    override fun evaluate(values: Values): Any {
        val result = MutableList(values.number(size).toInt().coerceIn(0, 2000)) { Scalar.Zero }
        for (edit in edits) {
            val index = values.number(edit.index).toInt()
            if (index in result.indices) result[index] = Scalar(values.number(edit.value).toBits())
        }
        return FloatList(result)
    }
}

internal class FloatList(val items: List<Scalar>)
internal class IdList(val items: List<Int>)

private fun Values.arrayOp(code: Int, id: Int, index: Float): Float {
    val items = (get(id) as? FloatList)?.items ?: return 0f
    fun at(i: Int) = items.getOrNull(i)?.let { number(it) } ?: 0f
    if (items.isEmpty()) return 0f
    return when (code) {
        32 -> at(index.toInt())
        33 -> items.maxOf { number(it) }
        34 -> items.minOf { number(it) }
        35 -> items.fold(0f) { total, v -> total + number(v) }
        36 -> items.fold(0f) { total, v -> total + number(v) } / items.size
        37 -> items.size.toFloat()
        38, 75 -> spline(items.map { number(it) }, index, code == 75)
        76 -> (0..index.toInt().coerceIn(-1, items.lastIndex)).fold(0f) { total, i -> total + at(i) }
        77 -> {
            val other = (get(index.toInt()) as? FloatList)?.items ?: return 0f
            if (other.size != items.size) return 0f
            items.indices.fold(0f) { sum, i -> sum + number(items[i]) * number(other[i]) }
        }
        78 -> items.fold(0f) { total, v -> total + number(v).let { it * it } }
        else -> {
            val x = index.coerceIn(0f, 1f) * items.lastIndex
            val i = x.toInt()
            at(i) + (at(i + 1) - at(i)) * (x - i)
        }
    }
}

private const val INT_OP = 0x10000

internal fun Wire.integerExpression(): Formula {
    val mask = int()
    var depth = 0
    val words = IntArray(count(int(), 32)) { index ->
        val word = int()
        val marked = mask and (1 shl index) != 0
        if (marked && word in INT_OP until 0x100000) {
            val inputs = when (word - INT_OP) {
                in 1..14 -> 2
                in 15..20 -> 1
                in 21..23 -> 3
                else -> fail("Unsupported integer operator")
            }
            if (depth < inputs) fail("Integer expression stack underflow")
            depth -= inputs - 1
        } else {
            if (marked && word in 1..35) systemIds += word
            depth++
        }
        word
    }
    if (depth != 1) fail("Expected one integer result")
    return Formula { values ->
        val stack = IntArray(words.size)
        var top = 0
        words.forEachIndexed { i, word ->
            if (mask and (1 shl i) == 0) {
                stack[top++] = word
            } else if (word !in INT_OP until 0x100000) {
                stack[top++] = values.int(word)
            } else {
                val op = word - INT_OP
                val c = if (op >= 21) stack[--top] else 0
                val b = if (op !in 15..20) stack[--top] else 0
                val a = stack[top - 1]
                stack[top - 1] = when (op) {
                    1 -> a + b
                    2 -> a - b
                    3 -> a * b
                    4 -> if (b == 0) 0 else (a.toLong() / b).toInt()
                    5 -> if (b == 0) 0 else a % b
                    6 -> a shl b
                    7 -> a shr b
                    8 -> a ushr b
                    9 -> a or b
                    10 -> a and b
                    11 -> a xor b
                    12 -> if (b < 0) -a else a
                    13 -> min(a, b)
                    14 -> max(a, b)
                    15 -> -a
                    16 -> abs(a)
                    17 -> a + 1
                    18 -> a - 1
                    19 -> a.inv()
                    20 -> a.sign
                    21 -> min(max(a, c), b)
                    22 -> if (c > 0) b else a
                    else -> a * b + c
                }
            }
        }
        stack[0]
    }
}

internal fun spline(points: List<Float>, fraction: Float, loop: Boolean): Float {
    if (points.size < 2) return points.firstOrNull() ?: 0f
    val scaled = if (loop) fraction.mod(1f) * points.size else fraction.coerceIn(0f, 1f) * points.lastIndex
    val i = scaled.toInt()
    val t = scaled - i
    fun point(index: Int) = points[if (loop) index.mod(points.size) else index.coerceIn(0, points.lastIndex)]
    fun slope(index: Int): Float {
        val a = point(index) - point(index - 1)
        val b = point(index + 1) - point(index)
        return when {
            !loop && index == 0 -> b
            !loop && index == points.lastIndex -> a
            a * b <= 0f -> 0f
            else -> 2 * a * b / (a + b)
        }
    }
    return point(i) + (point(i + 1) - point(i)) * t * t * (3 - 2 * t) +
        slope(i) * t * (1 - t) * (1 - t) - slope(i + 1) * t * t * (1 - t)
}
