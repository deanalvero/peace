package io.github.deanalvero.peace.internal

import kotlin.math.sqrt

internal class VectorProgram(
    private val tokens: List<Scalar>,
    val dimension: Int,
) {
    private val scalar = if (tokens.none { (it.variable ?: 0) - FLOAT_OP in 100..107 || (it.variable ?: 0) - FLOAT_OP in 64..65 }) {
        FloatProgram(tokens)
    } else null

    fun evaluate(values: Values, x: Float = 0f, y: Float = 0f, first: Frame? = null, second: Frame? = null): FloatArray {
        scalar?.let { return floatArrayOf(it.evaluate(values, x, y)) }
        val stack = mutableListOf<FloatArray>()
        val registers = Array(4) { floatArrayOf(0f) }
        var random: SeededRandom? = null
        fun nextRandom() = random?.next() ?: kotlin.random.Random.nextFloat()
        fun pop() = stack.removeAt(stack.lastIndex)
        fun FloatArray.lane(i: Int) = if (size == 1) first() else getOrElse(i) { 0f }
        for ((index, token) in tokens.withIndex()) {
            val op = (token.variable ?: 0) - FLOAT_OP
            when {
                op < 0 -> {
                    val source = when ((tokens.getOrNull(index + 1)?.variable ?: 0) - FLOAT_OP) {
                        64 -> first
                        65 -> second
                        else -> null
                    }
                    stack.add(floatArrayOf(source?.number(token) ?: values.number(token)))
                }
                op == 39 -> stack.add(floatArrayOf(nextRandom()))
                op == 40 -> random = pop()[0].takeUnless { it == 0f }?.let { SeededRandom(it.toRawBits()) }
                op == 42 -> {
                    val high = pop()
                    val low = pop()
                    stack.add(FloatArray(maxOf(high.size, low.size)) { i ->
                        low.lane(i) + nextRandom() * (high.lane(i) - low.lane(i))
                    })
                }
                op in 56..59 -> registers[op - 56] = pop()
                op in 60..63 -> stack.add(registers[op - 60])
                op == 64 || op == 65 || op == 55 -> Unit
                op == 70 || op == 71 -> stack.add(floatArrayOf(if (op == 70) x else y))
                op in 100..102 -> {
                    val n = op - 98
                    val vector = FloatArray(n)
                    for (i in n - 1 downTo 0) vector[i] = pop()[0]
                    stack.add(vector)
                }
                op == 103 || op == 104 -> {
                    val b = pop()
                    val a = pop()
                    if (op == 103) {
                        val dot = (0 until maxOf(a.size, b.size)).fold(0f) { sum, i -> sum + a.lane(i) * b.lane(i) }
                        stack.add(floatArrayOf(dot))
                    } else stack.add(FloatArray(3) { i ->
                        val j = (i + 1) % 3
                        val k = (i + 2) % 3
                        a.lane(j) * b.lane(k) - a.lane(k) * b.lane(j)
                    })
                }
                op in 105..107 -> {
                    val a = pop()
                    val squared = a.fold(0f) { sum, it -> sum + it * it }
                    stack.add(when (op) {
                        105 -> floatArrayOf(sqrt(squared))
                        106 -> floatArrayOf(squared)
                        else -> FloatArray(a.size) { a[it] / sqrt(squared).coerceAtLeast(1e-12f) }
                    })
                }
                op == 46 -> stack.add(stack.last())
                op == 48 -> {
                    val b = pop()
                    val a = pop()
                    stack.add(b)
                    stack.add(a)
                }
                else -> {
                    val inputs = List(arity(op)) { pop() }.asReversed()
                    stack.add(FloatArray(inputs.maxOfOrNull { it.size } ?: 1) { lane ->
                        val args = inputs.map { Scalar(it.lane(lane).toBits()) }
                        FloatProgram(args + token).evaluate(values)
                    })
                }
            }
        }
        return stack.single().map { if (it.isFinite()) it else 0f }.toFloatArray()
    }
}

internal fun Wire.vectorProgram(length: Int, dimension: Int): VectorProgram {
    if (dimension !in 1..4) fail("Invalid vector dimension")
    val words = scalars(count(length, 256))
    var depth = 0
    for (word in words) {
        val op = (word.variable ?: 0) - FLOAT_OP
        val inputs = when {
            op < 0 || op == 55 -> 0
            op in 64..65 || op in 105..107 -> 1
            op in 100..102 -> op - 98
            op in 103..104 -> 2
            else -> arity(op)
        }
        if (inputs < 0 || inputs > depth) fail("Invalid vector expression")
        depth += when (op) {
            46 -> 1
            48, 55 -> 0
            40, in 56..59 -> -1
            else -> 1 - inputs
        }
    }
    if (depth != 1) fail("Expected one vector")
    return VectorProgram(words, dimension)
}

internal fun Wire.vectorExpression(defaults: MutableMap<Int, Any>) {
    val base = int()
    val dimension = byte()
    byte()
    val program = vectorProgram(short(), dimension)
    if (base > Int.MAX_VALUE - dimension) fail("Invalid vector ID")
    repeat(dimension) { lane ->
        defaults[declaration(base + lane)] = Formula { program.evaluate(it).getOrElse(lane) { 0f } }
    }
}
