package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol

public data class Dp(val value: Int) {
    init {
        require(value >= 0)
    }
}

public val Int.dp: Dp get() = Dp(this)

@PeaceDsl
public class ActionScope internal constructor() {
    internal val actions = mutableListOf<(Plan) -> Write>()

    fun hostAction(id: Int, metadata: String? = null) {
        actions += { plan ->
            plan.numericActions += id
            val data = metadata?.let(plan::literal)
            val write: Write = {
                if (data == null) op(Op.Host, id) else op(Op.HostMetadata, id, data.value)
            }
            write
        }
    }

    fun hostAction(name: String, value: String? = null) {
        require(name.isNotBlank())
        actions += { plan ->
            plan.namedActions += name
            val action = plan.literal(name)
            val data = value?.let(plan::literal)
            val write: Write = { op(Op.HostNamed, action.value, if (data == null) -1 else 2, data?.value ?: 0) }
            write
        }
    }

    fun hostAction(name: String, value: TextRef) {
        require(name.isNotBlank())
        actions += { plan ->
            plan.namedActions += name
            val action = plan.literal(name)
            val source = plan.use(value)
            val write: Write = { op(Op.HostNamed, action.value, 2, source.value) }
            write
        }
    }

    fun haptic(type: Int) {
        actions += { { op(Op.Haptic, type) } }
    }

    fun setText(target: MutableTextRef, value: String) {
        actions += { plan ->
            val dest = plan.use(target)
            val source = plan.literal(value)
            val write: Write = { op(Op.SetText, dest.value, source.value) }
            write
        }
    }

    fun setInt(target: MutableIntRef, value: Int) {
        actions += { plan ->
            val dest = plan.use(target)
            val write: Write = { op(Op.SetInt, dest.value, value) }
            write
        }
    }

    fun setInt(target: MutableIntRef, expression: IntRef) {
        actions += { plan ->
            val dest = plan.use(target)
            val source = plan.use(expression)
            val write: Write = { op(Op.SetIntExpression, 0, dest.value, 0, source.value) }
            write
        }
    }

    fun setFloat(target: MutableFloatRef, value: Float) {
        require(value.isFinite())
        actions += { plan ->
            val dest = plan.use(target)
            val write: Write = { op(Op.SetFloat, dest.value, value.toRawBits()) }
            write
        }
    }
}

@PeaceDsl
public class SemanticsScope internal constructor() {
    var role: Int = 0
    var enabled: Boolean = true
    var stateDescription: TextRef? = null
    internal var label: String? = null
    internal var dynamic: TextRef? = null

    fun contentDescription(value: String) {
        label = value
        dynamic = null
    }

    fun contentDescription(value: TextRef) {
        dynamic = value
        label = null
    }
}

public open class Modifier private constructor(
    private val steps: List<(Plan, Boolean) -> Write>,
    private val semantics: Boolean,
    private val clickable: Boolean
) {
    public companion object : Modifier(emptyList(), false, false)

    private fun append(
        click: Boolean = false,
        step: (Plan) -> Write
    ): Modifier {
        require(steps.size < Protocol.MaxModifiers) { "Too many modifiers" }
        require(!click || !clickable) { "Duplicate click handler" }
        return Modifier(steps + { plan, _ -> step(plan) }, semantics, clickable || click)
    }

    internal fun prepare(plan: Plan): Write {
        val writes = steps.map { it(plan, clickable) }
        return { writes.forEach { it(this) } }
    }

    fun fillMaxWidth() = append { { fill() } }
    fun fillMaxWidth(fraction: FloatRef) = append { plan ->
        val id = plan.use(fraction)
        val write: Write = { op(Op.Width, 1, ref(id.value)) }
        write
    }

    fun widthIn(min: Dp = 0.dp, max: Dp): Modifier {
        require(min.value <= max.value)
        return append { { op(Op.WidthIn, min.value.f, max.value.f) } }
    }

    fun weightHeight() = append { { weightHeight() } }
    fun fillMaxHeight() = append { { fillHeight() } }
    fun fillMaxSize() = fillMaxWidth().fillMaxHeight()
    fun width(size: Dp) = append { { width(size.value) } }
    fun height(size: Dp) = append { { height(size.value) } }
    fun padding(horizontal: Dp, vertical: Dp = horizontal) =
        append { { padding(horizontal.value, vertical.value) } }
    fun background(argb: Int) = append { { background(argb) } }
    fun corners(radius: Dp) = append { { corners(radius.value) } }
    fun ripple() = append { { ripple() } }

    fun verticalScroll() = append { plan ->
        val max = plan.reserve()
        val notch = plan.reserve()
        val write: Write = {
            op(Op.Scroll, 0, 0.f, ref(max.value), ref(notch.value))
            end()
        }
        write
    }

    fun semantics(block: SemanticsScope.() -> Unit): Modifier {
        val scope = SemanticsScope().apply(block)
        require(scope.role in 0..255)
        val role = scope.role
        val enabled = scope.enabled
        val label = scope.label
        val reference = scope.dynamic
        val state = scope.stateDescription
        require(!semantics && steps.size < Protocol.MaxModifiers)
        val step: (Plan, Boolean) -> Write = { plan, hasClick ->
            val stateId = state?.let(plan::use)
            val description = label?.let(plan::literal) ?: reference?.let(plan::use)
            val write: Write = {
                semantics(description?.value ?: 0, role, stateId?.value ?: 0, enabled, hasClick)
            }
            write
        }
        return Modifier(steps + step, true, clickable)
    }

    fun onClick(block: ActionScope.() -> Unit): Modifier {
        val actions = ActionScope().apply(block).actions.toList()
        require(actions.size in 1..256)
        return append(click = true) { plan ->
            val prepared = actions.map { it(plan) }
            val write: Write = {
                op(Op.Click)
                prepared.forEach { it(this) }
                end()
            }
            write
        }
    }
}
