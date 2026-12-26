package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.Argb
import io.github.deanalvero.peace.core.ComponentSpec
import io.github.deanalvero.peace.core.Input
import io.github.deanalvero.peace.core.Output
import io.github.deanalvero.peace.core.Property
import io.github.deanalvero.peace.core.PropertyCode as Code

@PeaceDsl
public class PropertyScope internal constructor(private val plan: Plan, private val spec: ComponentSpec) {
    private val values = mutableMapOf<Int, Write>()
    internal val strings = mutableMapOf<Int, String>()

    private fun put(key: Property<*>, code: Int = key.code, payload: () -> Int) {
        require(key in spec.properties && key.id !in values) {
            "${spec.config}: unknown or duplicate property ${key.id}"
        }
        values[key.id] = { opProperty(key.id, code, payload()) }
    }

    fun input(key: Input<Int>, value: Int) = put(key) { value }

    fun input(key: Input<Argb>, value: Argb) = put(key) { value.value }

    fun input(key: Input<Float>, value: Float) {
        require(value.isFinite())
        put(key) { value.toRawBits() }
    }

    fun input(key: Input<String>, value: String) {
        val id = plan.literal(value)
        put(key) { id.value }
        strings[key.id] = value
    }

    fun <T> input(key: Input<T>, value: ValueRef<T>) {
        val id = plan.use(value)
        val code = when (key.code) {
            Code.IntValue -> Code.IntId
            Code.ColorValue -> Code.ColorId
            else -> key.code
        }
        put(key, code) { if (code == Code.FloatValue) ref(id.value) else id.value }
    }

    fun <T> bindReturn(key: Output<T>, variable: ValueRef.Mutable<T>) {
        val id = plan.use(variable)
        put(key) { if (key.code == Code.FloatReturn) ref(id.value) else id.value }
    }

    internal fun finish(): List<Write> {
        for (key in spec.properties) {
            require(!key.required || key.id in values) { "${spec.config}: missing property ${key.id}" }
        }
        return values.values.toList()
    }
}
