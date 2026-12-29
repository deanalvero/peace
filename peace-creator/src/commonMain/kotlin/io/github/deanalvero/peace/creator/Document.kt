package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.ComponentSpec
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol

@DslMarker
public annotation class PeaceDsl

public class Target internal constructor(
    val api: Int,
    val profile: Int,
    internal val circularText: Boolean = false,
    internal val components: Map<String, ComponentSpec> = emptyMap()
) {
    fun withComponents(vararg specs: ComponentSpec): Target {
        val contracts = components.toMutableMap()
        for (spec in specs) {
            require(contracts.put(spec.config, spec) == null) { "Duplicate contract ${spec.config}" }
        }
        return Target(api, profile or 1, circularText, contracts.toMap())
    }
}

public object Targets {
    val Peace8 = Target(Protocol.ApiLevel, Protocol.AndroidX)
    val Peace8Experimental = Target(Protocol.ApiLevel, Protocol.AndroidX or 1)
    val Peace8Canvas = Target(Protocol.ApiLevel, Protocol.AndroidX or 3)
    val Peace8CircularText = Target(Protocol.ApiLevel, Protocol.AndroidX or 3, circularText = true)

    fun Peace8WithCustomComponents(vararg specs: ComponentSpec) = Peace8.withComponents(*specs)
}

public class CreatedDocument internal constructor(
    val bytes: ByteArray,
    val api: Int,
    val profile: Int,
    val operationCount: Int,
    val requiredComponents: Map<String, Int>,
    val numericActions: Set<Int>,
    val namedActions: Set<String>
) {
    val actions: Set<String> = namedActions + numericActions.map { it.toString() }
}

internal fun writer(
    target: Target,
    width: Int,
    height: Int,
    description: String,
    layout: Boolean
): OperationScope {
    require(width in 1..Protocol.MaxDimension && height in 1..Protocol.MaxDimension) {
        "Invalid document dimensions"
    }
    return OperationScope(target, width, height).apply {
        op(Op.Header, Protocol.HeaderMagic, target.api - 6, 0, 4)
        property(5, width)
        property(6, height)
        property(14, target.profile)
        property(27, if (layout) 2 else 0)
        if (!layout) op(Op.RootBehavior, 0, 34, 2, 6)
        op(Op.Description, text(description, Protocol.SystemIds + 1))
    }
}

public fun peaceCanvasDocument(
    description: String,
    width: Int = 344,
    height: Int = 248,
    target: Target = Targets.Peace8Canvas,
    draw: OperationScope.() -> Unit
): ByteArray = writer(target, width, height, description, false).apply(draw).finish(false)

public fun peaceLayoutDocument(
    description: String,
    width: Int = 344,
    height: Int = 248,
    target: Target = Targets.Peace8Experimental,
    content: OperationScope.() -> Unit
): ByteArray = writer(target, width, height, description, true).apply(content).finish(true)

public fun peaceDocument(
    description: String,
    width: Int = 344,
    height: Int = 248,
    target: Target = Targets.Peace8,
    content: PeaceScope.() -> Unit
): ByteArray = createPeaceDocument(description, width, height, target, content).bytes

public fun createPeaceDocument(
    description: String,
    width: Int = 344,
    height: Int = 248,
    target: Target = Targets.Peace8,
    content: PeaceScope.() -> Unit
): CreatedDocument {
    val plan = Plan(target)
    val root = PeaceScope(plan, emptyList())
    root.content()
    root.close()
    plan.allocate()
    val output = writer(target, width, height, description, true)
    plan.resources.forEach { it(output) }
    output.root { root.emit(this) }
    return CreatedDocument(
        output.finish(true), target.api, target.profile, output.operations,
        plan.required.toMap(), plan.numericActions.toSet(), plan.namedActions.toSet()
    )
}
