package io.github.deanalvero.peace.internal

internal class ParticleSource(val count: Int, val ids: List<Int>, val initial: List<FloatProgram>)
internal class ParticleStep(
    val source: Int,
    val restart: FloatProgram?,
    val updates: List<FloatProgram?>,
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
    val updates = List(count(int(), 64)) {
        val packed = int()
        val length = packed and 65535
        if (packed ushr 16 != 0) {
            if (byte() != 1) fail("Unsupported vector particle update")
            byte()
        }
        if (length > 0) program(length) else null
    }
    systemIds += 30
    return ParticleStep(source, restart, updates)
}

internal class ParticleState(private val source: ParticleSource) {
    private val states = arrayOfNulls<FloatArray>(source.count)

    fun advance(values: Variables, step: ParticleStep, draw: (Frame) -> Unit) {
        values.raw(30)
        for (index in states.indices) {
            val particle = Frame(values)
            val state = states[index] ?: FloatArray(source.ids.size).also { initial ->
                for ((n, id) in source.ids.withIndex()) {
                    initial[n] = source.initial[n].evaluate(Values(particle), index.toFloat())
                    particle.outputs[id] = initial[n]
                }
                states[index] = initial
            }
            for ((n, id) in source.ids.withIndex()) particle.outputs[id] = state[n]
            for ((n, equation) in step.updates.withIndex()) {
                if (n in state.indices && equation != null) {
                    state[n] = equation.evaluate(Values(particle), index.toFloat())
                    particle.outputs[source.ids[n]] = state[n]
                }
            }
            draw(particle)
            if ((step.restart?.evaluate(Values(particle)) ?: 0f) > 0f) states[index] = null
        }
    }
}
