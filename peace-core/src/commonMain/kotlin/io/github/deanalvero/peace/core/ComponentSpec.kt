package io.github.deanalvero.peace.core

public object PropertyCode {
    const val IntValue = 0
    const val FloatValue = 1
    const val Text = 2
    const val FloatReturn = 3
    const val TextReturn = 4
    const val IntReturn = 5
    const val ColorReturn = 6
    const val ColorId = 7
    const val ColorValue = 8
    const val IntId = 9
}

public data class Argb(val value: Int)

public sealed class Property<T>(val id: Int, val required: Boolean, val code: Int)

public class Input<T> internal constructor(id: Int, required: Boolean, code: Int) :
    Property<T>(id, required, code)

public class Output<T> internal constructor(id: Int, required: Boolean, code: Int) :
    Property<T>(id, required, code)

public class ComponentNode(
    val config: String?,
    val strings: Map<Int, String>,
    val children: List<ComponentNode>
)

public abstract class ComponentSpec(
    val config: String,
    val version: Int = 1,
    val childCount: IntRange = 0..Int.MAX_VALUE
) {
    private val keys = mutableMapOf<Int, Property<*>>()
    val properties: Collection<Property<*>> get() = keys.values.toList()

    init {
        require(config.isNotBlank() && version > 0)
        require(childCount.first >= 0 && !childCount.isEmpty())
    }

    private fun <K : Property<*>> declare(key: K): K {
        require(key.id in Short.MIN_VALUE..Short.MAX_VALUE && key.id !in keys) {
            "$config: invalid or duplicate property ${key.id}"
        }
        require(keys.size < Protocol.MaxProperties)
        keys[key.id] = key
        return key
    }

    protected fun intInput(id: Int, required: Boolean = true) = declare(Input<Int>(id, required, PropertyCode.IntValue))
    protected fun textInput(id: Int, required: Boolean = true) = declare(Input<String>(id, required, PropertyCode.Text))
    protected fun colorInput(id: Int, required: Boolean = true) = declare(Input<Argb>(id, required, PropertyCode.ColorValue))
    protected fun floatInput(id: Int, required: Boolean = true) = declare(Input<Float>(id, required, PropertyCode.FloatValue))
    protected fun intReturn(id: Int, required: Boolean = true) = declare(Output<Int>(id, required, PropertyCode.IntReturn))
    protected fun textReturn(id: Int, required: Boolean = true) = declare(Output<String>(id, required, PropertyCode.TextReturn))
    protected fun colorReturn(id: Int, required: Boolean = true) = declare(Output<Argb>(id, required, PropertyCode.ColorReturn))
    protected fun floatReturn(id: Int, required: Boolean = true) = declare(Output<Float>(id, required, PropertyCode.FloatReturn))

    open fun validate(node: ComponentNode, ancestors: List<String?>) = Unit
}
