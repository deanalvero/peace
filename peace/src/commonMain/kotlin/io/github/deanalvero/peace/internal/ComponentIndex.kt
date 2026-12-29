package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.session.ComponentKey

internal class IndexedComponent(
    val source: Any,
    val key: ComponentKey,
    val order: Int,
    val responds: Boolean
)

internal class ComponentIndex(scene: Scene) {
    private val components = mutableMapOf<Int, MutableList<IndexedComponent>>()
    private val scrolls = mutableListOf<Attribute.Scroll>()
    private val inputs = mutableMapOf<Int, InputOptions>()
    val layoutVariables = mutableSetOf<Int>()
    val structure: String

    init {
        val outline = Fingerprint()
        var order = 0
        fun add(source: Any, id: Int, type: String, role: String?, path: String, responds: Boolean) {
            val component = IndexedComponent(source, ComponentKey(type, id, path, role), order++, responds)
            components.getOrPut(id) { mutableListOf() } += component
            outline.add("$type|$role|$responds")
        }
        fun visit(group: Group, parent: String) {
            for (item in group.modifiers) {
                if (item is Attribute.Scroll) scrolls += item
                if (item is Attribute.Visibility) layoutVariables += item.id
            }
            val positions = mutableMapOf<String, Int>()
            fun path(type: String): String {
                val position = positions[type] ?: 0
                positions[type] = position + 1
                return "$parent/$type[$position]"
            }
            outline.add("(")
            for (node in group.children) {
                if (node.layout == Layout.State) layoutVariables += node.dataId
                val type = scene.typeOf(node)
                val path = path(type)
                add(node, node.id, type, node.role(), path, node.responds())
                node.input?.let { options ->
                    if (inputs[node.dataId]?.sensitive != true) inputs[node.dataId] = options
                }
                visit(node.content, path)
            }
            for (area in group.areas) add(area, area.id, AreaType, null, path(AreaType), true)
            outline.add(")")
        }
        visit(scene.root, "")
        structure = outline.toString()
    }

    fun find(source: Any, id: Int): IndexedComponent? = components[id]?.firstOrNull { it.source === source }

    fun scrollId(scroll: Attribute.Scroll): Int = scrolls.indexOfFirst { it === scroll }

    fun input(variable: Int): InputOptions? = inputs[variable]

    private companion object {
        const val AreaType = "Area"
    }
}

private fun Scene.typeOf(node: Node): String =
    if (node.layout == Layout.Custom) defaults[node.dataId] as? String ?: node.layout.name else node.layout.name

private fun Node.role(): String? {
    val semantics = content.modifiers.lastOrNull { it is Attribute.Semantics } as? Attribute.Semantics
    return roleOf(semantics?.role)?.toString()
}

private fun Node.responds(): Boolean {
    val modifiers = content.modifiers
    if (modifiers.any { it is Attribute.Semantics && !it.enabled }) return false
    return layout == Layout.TextInput || modifiers.any {
        it is Attribute.Click || it is Attribute.Touch || it is Attribute.Drag || it is PropertyOp.Event && it.type == 1
    }
}

internal class Fingerprint {
    private var first = 0x811c9dc5.toInt()
    private var second = 0x9e3779b9.toInt()

    fun add(value: Int) {
        first = (first xor value) * 0x01000193
        second = (second + value) * 0x5bd1e995
        second = second xor (second ushr 15)
    }

    fun add(bytes: ByteArray): Fingerprint = apply { for (byte in bytes) add(byte.toInt()) }

    fun add(text: String) {
        for (char in text) add(char.code)
        add(0)
    }

    override fun toString(): String = first.hex() + second.hex()

    private fun Int.hex() = toUInt().toString(16).padStart(8, '0')
}
