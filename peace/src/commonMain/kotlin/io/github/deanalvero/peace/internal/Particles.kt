package io.github.deanalvero.peace.internal

internal class ParticleSource(val count: Int, val ids: List<Int>, val initial: List<FloatProgram>)
internal class ParticleStep(
    val source: Int,
    val restart: FloatProgram?,
    val updates: List<VectorProgram?>,
)

internal fun Wire.particles(): ParticleSource {
    val size = count(int(), 2048)
    val ids = mutableListOf<Int>()
    val initial = List(count(int(), 64)) {
        ids += id()
        program(int())
    }
    if (size * ids.size > 32_768) fail("Too many particle variables")
    return ParticleSource(size, ids, initial)
}

internal fun Wire.particleStep(): ParticleStep {
    val source = id()
    val restart = count(int(), 32).let { if (it > 0) program(it) else null }
    val updates = particleEquations()
    systemIds += 30
    return ParticleStep(source, restart, updates)
}

internal class ParticleRule(
    val source: Int, val min: Scalar, val max: Scalar, val test: VectorProgram?,
    val first: List<VectorProgram?>, val second: List<VectorProgram?>,
)

private fun Wire.particleEquations(): List<VectorProgram?> = List(count(int(), 64)) {
    val packed = int()
    val length = packed and 65535
    val dimension = if (packed ushr 16 == 0) 1 else byte().also { byte() }
    if (length > 0) vectorProgram(length, dimension) else null
}

internal fun Wire.particleRule(): ParticleRule {
    val source = id()
    short()
    val min = scalar()
    val max = scalar()
    val expression = count(int(), 256).let { if (it > 0) vectorProgram(it, 1) else null }
    systemIds += 30
    return ParticleRule(source, min, max, expression, particleEquations(), particleEquations())
}

internal class ParticleState(private val source: ParticleSource) {
    private val states = arrayOfNulls<FloatArray>(source.count)

    private fun frame(values: Variables, index: Int): Frame {
        val particle = Frame(values)
        val state = states[index] ?: FloatArray(source.ids.size).also { initial ->
            for ((n, id) in source.ids.withIndex()) {
                initial[n] = source.initial[n].evaluate(Values(particle), index.toFloat())
                particle.outputs[id] = initial[n]
            }
            states[index] = initial
        }
        for ((n, id) in source.ids.withIndex()) particle.outputs[id] = state[n]
        return particle
    }

    private fun change(
        index: Int, frame: Frame, equations: List<VectorProgram?>, first: Frame = frame, second: Frame = frame,
    ) {
        val state = states[index] ?: return
        var slot = 0
        for (equation in equations) {
            if (slot >= state.size) break
            if (equation == null) {
                slot++
                continue
            }
            val result = equation.evaluate(Values(frame), index.toFloat(), first = first, second = second)
            repeat(minOf(equation.dimension, state.size - slot)) { lane ->
                state[slot] = result.getOrElse(lane) { 0f }
                frame.outputs[source.ids[slot]] = state[slot]
                slot++
            }
        }
    }

    fun compare(values: Variables, rule: ParticleRule, budget: () -> Boolean, draw: (Frame) -> Unit) {
        values.raw(30)
        val start = values.number(rule.min).toInt().coerceIn(0, states.size)
        val end = values.number(rule.max).let { if (it < 0f) states.size else it.toInt().coerceAtMost(states.size) }
        val test = rule.test ?: return
        for (k in start until end) {
            val paired = rule.second.isNotEmpty()
            val range = if (paired) k + 1 until end else k..k
            for (index in range) {
                if (!budget()) return
                val a = frame(values, index)
                val b = if (paired) frame(values, k) else a
                if (test.evaluate(Values(a), first = a, second = b)[0] <= 0f) continue
                val snapshot = Frame(a, a.outputs.toMap())
                change(index, a, rule.first, snapshot, b)
                draw(a)
                if (paired) {
                    change(k, b, rule.second, snapshot, b)
                    draw(b)
                }
            }
        }
    }

    fun advance(values: Variables, step: ParticleStep, budget: () -> Boolean, draw: (Frame) -> Unit) {
        values.raw(30)
        for (index in states.indices) {
            if (!budget()) return
            val particle = frame(values, index)
            change(index, particle, step.updates)
            draw(particle)
            if ((step.restart?.evaluate(Values(particle)) ?: 0f) > 0f) states[index] = null
        }
    }
}
