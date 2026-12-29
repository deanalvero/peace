package io.github.deanalvero.peace.internal

internal sealed interface Control {
    class If(val type: Int, val left: Scalar, val right: Scalar) : Control
    class Loop(val index: Int, val start: Scalar, val step: Scalar, val end: Scalar) : Control
    class Call(val parameters: List<Int>, val inputs: List<Scalar>) : Control
    class Each(val collection: Int, val item: Int) : Control
    class Impulse(val duration: Scalar, val start: Scalar) : Control
    data object Once : Control
    data object Process : Control
}

internal class Program(
    val rule: Control,
    val body: Group,
    val locals: Map<Int, Any>
)

internal class ListEdit(val list: Int, val index: Scalar, val value: Scalar)

internal fun Wire.condition(): Control.If = Control.If(count(byte(), 6), scalar(), scalar())

internal fun Wire.loop(): Control.Loop {
    val rule = Control.Loop(id(), scalar(), scalar(), scalar())
    if (rule.step.variable == null && Float.fromBits(rule.step.bits) == 0f) fail("Zero loop step")
    return rule
}

internal fun Variables.iterations(rule: Control, limit: Int = 1024): Sequence<Map<Int, Any>> = sequence {
    when (rule) {
        is Control.If -> {
            val a = number(rule.left)
            val b = number(rule.right)
            val matches = when (rule.type) {
                0 -> a == b
                1 -> a != b
                2 -> a < b
                3 -> a <= b
                4 -> a > b
                5 -> a >= b
                else -> true
            }
            if (matches) yield(emptyMap())
        }
        is Control.Loop -> {
            val start = number(rule.start)
            val end = number(rule.end)
            val step = number(rule.step)
            if (step == 0f) return@sequence
            for (i in 0 until limit) {
                val current = start + step * i
                if (!current.isFinite() || if (step > 0f) current >= end else current <= end) break
                yield(if (rule.index != 0) mapOf(rule.index to current) else emptyMap())
            }
        }
        is Control.Call -> yield(rule.parameters.zip(rule.inputs.map { number(it) }).toMap())
        is Control.Each -> {
            when (val list = value(rule.collection)) {
                is IdList -> for (id in list.items.take(limit)) yield(mapOf(rule.item to (value(id) ?: 0)))
                is FloatList -> for (item in list.items.take(limit)) yield(mapOf(rule.item to number(item)))
            }
        }
        is Control.Impulse -> {
            val start = number(rule.start)
            val duration = number(rule.duration)
            if (!impulseExpired(start + duration)) {
                val elapsed = number(Scalar.reference(30)) - start
                if (elapsed in 0f..duration) yield(emptyMap())
            }
        }
        Control.Once, Control.Process -> yield(emptyMap())
    }
}

internal class Frame(private val base: Variables, private val local: Map<Int, Any> = emptyMap()) : Variables() {
    override val scene get() = base.scene
    override val replaying get() = base.replaying
    override val matrixEnabled get() = base.matrixEnabled
    override fun impulseExpired(end: Float) = base.impulseExpired(end)
    private val written = mutableMapOf<Int, Any>()
    val outputs: Map<Int, Any> get() = written
    private var pass: Values? = null

    override fun evaluation(): Values = pass ?: super.evaluation()

    fun beginPass() {
        pass = Values(this)
    }

    operator fun set(id: Int, value: Any) {
        written[id] = value
        pass?.invalidate()
    }

    override fun raw(id: Int): Any? = outputs[id] ?: local[id] ?: base.raw(id)

    fun imageSource(id: Int): ImageSource? = local[id] as? ImageSource
        ?: (base as? Frame)?.imageSource(id) ?: scene.definitions[id] as? ImageSource

    fun update(edit: ListEdit) {
        val list = value(edit.list) as? FloatList ?: return
        val index = number(edit.index).toInt()
        if (index !in list.items.indices) return
        val copy = list.items.toMutableList()
        copy[index] = Scalar(number(edit.value).toBits())
        this[edit.list] = FloatList(copy)
    }
}

internal fun Program.bind(values: Variables, arguments: Map<Int, Any>): Frame {
    val frame = Frame(values, locals + arguments).apply { beginPass() }
    for (edit in body.edits) frame.update(edit)
    return frame
}

internal class FunctionBody(val arguments: List<Int>, val program: Program)
internal class Template(val parameters: List<Int>, val bytes: ByteArray)

internal class ProgramResult(
    private val program: Program,
    private val id: Int,
    private val previous: Any?
) : Formula {
    val depth: Int = ((previous as? ProgramResult)?.depth ?: 0) + 1

    override fun evaluate(values: Values): Any {
        val fallback by lazy(LazyThreadSafetyMode.NONE) {
            when (previous) {
                is Formula -> previous.evaluate(values)
                is Scalar -> values.number(previous)
                else -> previous ?: 0f
            }
        }
        var carried: Float? = null
        val scope = object : Variables() {
            override val scene get() = values.variables.scene
            override val replaying get() = values.variables.replaying
            override val matrixEnabled get() = values.variables.matrixEnabled
            override fun impulseExpired(end: Float) = values.variables.impulseExpired(end)
            override fun raw(id: Int) = if (id == this@ProgramResult.id) carried ?: fallback else values.get(id)
        }
        val iterations = scope.iterations(program.rule)
        val updates = program.body.edits.filter { it.list == id }
        if (updates.isNotEmpty()) {
            val source = program.locals[id] ?: fallback
            val list = if (source is Formula) source.evaluate(values) else source
            if (list !is FloatList) return fallback
            val items = list.items.toMutableList()
            val result = FloatList(items)
            var budget = 20_000
            for (args in iterations) {
                val frame = Frame(scope, program.locals + args)
                frame[id] = result
                for (edit in updates) {
                    if (--budget < 0) return result
                    val index = frame.number(edit.index).toInt()
                    if (index in items.indices) items[index] = Scalar(frame.number(edit.value).toBits())
                }
            }
            return result
        }
        val result = program.locals[id]
        if ((program.rule is Control.Loop || program.rule is Control.Each) &&
            result is FloatFormula && result.code.reads(id)
        ) {
            val locals = program.locals - id
            for (args in iterations) {
                val frame = Frame(scope, locals + args)
                carried = result.evaluate(Values(frame))
            }
            return carried ?: fallback
        }
        val args = iterations.lastOrNull() ?: return fallback
        val frame = Frame(scope, (program.locals - id) + args)
        return when (val output = program.locals[id]) {
            is Formula -> output.evaluate(Values(frame))
            is Scalar -> frame.number(output)
            else -> output ?: fallback
        }
    }
}
