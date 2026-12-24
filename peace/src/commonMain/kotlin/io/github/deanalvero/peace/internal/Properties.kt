package io.github.deanalvero.peace.internal

import io.github.deanalvero.peace.session.StateKind

internal sealed interface PropertyOp : Attribute {
    class Bundle(val id: Int, val parent: Int, val entries: Map<Int, Int>) : PropertyOp
    class Lookup(val target: Int, val component: Int, val key: Int, val fallback: Int) : PropertyOp
    class Listener(val component: Int, val keys: Set<Int>, val actions: List<Action>) : PropertyOp
    class Event(
        val type: Int, val filter: Int, val flags: Int, val fields: List<Int>,
        val condition: FloatProgram?, val actions: List<Action>
    ) : PropertyOp
}

internal fun Wire.property(op: Op, actions: () -> List<Action>): PropertyOp {
    if (op == Op.PropertyListener) {
        count(short(), 1)
        val size = count(int(), 257)
        if (size < 2) fail("Missing property keys")
        return PropertyOp.Listener(id(), List(size - 1) { int() }.toSet(), actions())
    }
    if (int() != 0) fail("Unknown property or event version")
    return when (op) {
        Op.PropertyBundle -> PropertyOp.Bundle(int(), int(), buildMap {
            repeat(count(int(), 256)) { put(int(), int()) }
        })
        Op.PropertyLookup -> PropertyOp.Lookup(declare(), id(), int(), int())
        else -> {
            val type = int()
            val filter = int()
            val common = short()
            val flags = short()
            val fields = if (common and 2 != 0) emptyList() else List(count(int(), 64)) { id() }
            val condition = if (common and 1 == 0) program(int()) else null
            PropertyOp.Event(type, filter, flags, fields, condition, actions())
        }
    }
}

internal class ComponentProperties(private val player: Playback) {
    private val components = mutableMapOf<Int, Group>()
    private val owners = mutableMapOf<Int, Int>()
    private val initial = mutableMapOf<Pair<Int, Int>, Int>()
    private val overrides = StateSlots<Pair<Int, Int>, Int>()
    private val lookups = mutableMapOf<Pair<Int, Int>, MutableList<PropertyOp.Lookup>>()
    private val listeners = mutableMapOf<Int, MutableList<PropertyOp.Listener>>()
    var callbacks: Callbacks? = null
    private var depth = 0

    init {
        fun add(id: Int, group: Group) {
            components[id] = group
            for (alias in group.contentIds) owners[alias] = id
            for (child in group.children) add(child.id, child.content)
        }
        add(0, player.scene.root)
        for ((owner, group) in components) {
            fun target(id: Int) = if (id == -1) owner else owners[id] ?: id
            for (op in group.modifiers) when (op) {
                is PropertyOp.Bundle -> for ((key, value) in op.entries) initial[owner to key] = value
                is PropertyOp.Lookup -> lookups.getOrPut(target(op.component) to op.key) { mutableListOf() }.add(op)
                is PropertyOp.Listener -> listeners.getOrPut(target(op.component)) { mutableListOf() }.add(op)
                else -> Unit
            }
        }
        refresh()
    }

    private fun refresh() {
        for ((pair, bindings) in lookups) {
            for (op in bindings) player.publish(op.target, initial[pair] ?: op.fallback)
        }
    }

    fun reset() {
        overrides.clear()
        refresh()
    }

    fun forEach(action: (Int, Int, Int) -> Unit) {
        overrides.forEach { (id, key), value -> action(id, key, value) }
    }

    fun read(id: Int, key: Int): Int? {
        val pair = (owners[id] ?: id) to key
        return overrides[pair] ?: initial[pair]
    }

    fun restore(id: Int, key: Int, value: Int?) {
        val pair = id to key
        overrides[pair] = value
        for (lookup in lookups[pair].orEmpty()) player.publish(lookup.target, value ?: initial[pair] ?: lookup.fallback)
    }

    fun update(id: Int, key: Int, value: Int) {
        val owner = owners[id] ?: id
        if (player.replay != null || depth >= 16 || read(owner, key) == value) return
        val pair = owner to key
        overrides[pair] = value
        player.session?.changed(StateKind.Property, owner, value, key.toString())
        for (lookup in lookups[pair].orEmpty()) player.publish(lookup.target, value)
        val sink = callbacks ?: return
        depth++
        try {
            for (listener in listeners[owner].orEmpty()) if (key in listener.keys) player.dispatch(listener.actions, sink)
        } finally {
            depth--
        }
    }

    fun send(id: Int, type: Int, metadata: Int, data: FloatArray): Int {
        val group = components[owners[id] ?: id] ?: return 0
        return player.event(group, type, metadata, data, callbacks ?: return 0)
    }
}

internal fun Playback.event(group: Group, type: Int, metadata: Int, data: FloatArray, callbacks: Callbacks): Int {
    var flags = 0
    val bubble = type == 1 && metadata and 3 == 2 || type == 2 && metadata ushr 8 == 2
    val modifiers = group.modifiers
    var current = metadata
    for (index in modifiers.indices) {
        val handler = modifiers[if (bubble) modifiers.lastIndex - index else index] as? PropertyOp.Event ?: continue
        if (handler.type != type || handler.filter != current) continue
        for (i in 0 until minOf(data.size, handler.fields.size)) {
            if (handler.fields[i] != 0 && data[i].isFinite()) write(handler.fields[i], data[i])
        }
        if (handler.condition?.evaluate(Values(this)) == 0f) continue
        dispatch(handler.actions, callbacks)
        flags = flags or handler.flags
        if (handler.flags and 1 != 0) {
            if (type == 2) break
            if (type == 1) current = current or 128
        }
    }
    return flags
}
