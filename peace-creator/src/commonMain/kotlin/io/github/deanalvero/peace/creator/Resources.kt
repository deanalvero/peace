package io.github.deanalvero.peace.creator

import io.github.deanalvero.peace.core.Argb
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol

internal typealias Write = OperationScope.() -> Unit

internal class Id(var value: Int = 0)

public sealed class ValueRef<T> private constructor() {
    internal abstract val owner: Any
    internal abstract val slot: Id

    internal class Derived<T>(override val owner: Any, override val slot: Id) : ValueRef<T>()

    public class Mutable<T> internal constructor(
        override val owner: Any,
        override val slot: Id
    ) : ValueRef<T>()
}

public typealias TextRef = ValueRef<String>
public typealias IntRef = ValueRef<Int>
public typealias FloatRef = ValueRef<Float>
public typealias ColorRef = ValueRef<Argb>
public typealias MutableTextRef = ValueRef.Mutable<String>
public typealias MutableIntRef = ValueRef.Mutable<Int>
public typealias MutableFloatRef = ValueRef.Mutable<Float>
public typealias MutableColorRef = ValueRef.Mutable<Argb>

public class ImageRef internal constructor(internal val owner: Any, internal val slot: Id)

internal class Plan(val target: Target) {
    val owner = Any()
    val resources = mutableListOf<Write>()
    val required = mutableMapOf<String, Int>()
    val namedActions = mutableSetOf<String>()
    val numericActions = mutableSetOf<Int>()
    private val automatic = mutableListOf<Id>()
    private val explicit = mutableSetOf<Int>()
    private val literals = mutableMapOf<String, Id>()
    private val textSizes = mutableMapOf<Int, Id>()
    private val names = mutableSetOf<String>()
    private var resourceBytes = 0
    private var pixels = 0L
    private var sealed = false

    fun reserve(key: Int? = null): Id {
        check(!sealed)
        require(automatic.size + explicit.size < Protocol.MaxStateIds - Protocol.SystemIds - 2) {
            "Document ID space exhausted"
        }
        if (key == null) return Id().also(automatic::add)
        require(key in (Protocol.SystemIds + 2) until Protocol.MaxStateIds && explicit.add(key)) {
            "Reserved or duplicate component ID $key"
        }
        return Id(key)
    }

    fun allocate() {
        sealed = true
        var next = Protocol.SystemIds + 2
        for (slot in automatic) {
            while (next in explicit) next++
            slot.value = next++
        }
    }

    fun use(value: ValueRef<*>): Id {
        require(value.owner === owner) { "Reference belongs to another document" }
        return value.slot
    }

    fun account(size: Int) {
        require(size in 0..Protocol.MaxBytes - resourceBytes) { "Resource budget exceeded" }
        resourceBytes += size
    }

    fun image(width: Int, height: Int): Id {
        require(Protocol.validBitmap(width, height)) { "Invalid bitmap dimensions" }
        pixels += width.toLong() * height
        require(pixels <= Protocol.MaxPixels)
        return reserve()
    }

    fun scaledTextSize(size: Int): Id = textSizes.getOrPut(size) {
        val id = reserve()
        resources += { expression(id.value, ref(33), (size / 14f).f, math(3)) }
        id
    }

    fun literal(value: String): Id = literals.getOrPut(value) {
        account(utf8(value).size)
        val id = reserve()
        resources += { text(value, id.value) }
        id
    }

    fun claimName(name: String) {
        require(name.isNotBlank() && ':' !in name && names.add(name)) {
            "Invalid or duplicate variable name $name"
        }
        account(utf8("USER:$name").size)
    }

    fun <T> named(
        name: String,
        type: Int,
        init: OperationScope.(Int) -> Unit
    ): ValueRef.Mutable<T> {
        claimName(name)
        val id = reserve()
        resources += {
            init(id.value)
            bind(id.value, type, name)
        }
        return ValueRef.Mutable(owner, id)
    }
}

public fun PeaceScope.namedText(name: String, initial: String): MutableTextRef {
    plan.account(utf8(initial).size)
    return plan.named(name, 0) { text(initial, it) }
}

public fun PeaceScope.namedInt(name: String, initial: Int): MutableIntRef =
    plan.named(name, 4) { op(Op.IntData, it, initial) }

public fun PeaceScope.namedFloat(name: String, initial: Float): MutableFloatRef {
    require(initial.isFinite())
    return plan.named(name, 1) { op(Op.FloatData, it, initial.toRawBits()) }
}

public fun PeaceScope.namedColor(name: String, initial: Argb): MutableColorRef =
    plan.named(name, 2) { op(Op.Color, it, initial.value) }

public fun PeaceScope.color(value: Argb): ColorRef {
    val slot = plan.reserve()
    plan.resources += { op(Op.Color, slot.value, value.value) }
    return ValueRef.Derived(plan.owner, slot)
}

public fun PeaceScope.add(value: IntRef, amount: Int): IntRef {
    val input = plan.use(value)
    val out = plan.reserve()
    plan.resources += { op(Op.IntegerExpression, out.value, 0b101, 3, input.value, amount, 0x10001) }
    return ValueRef.Derived(plan.owner, out)
}

public fun PeaceScope.toggle(value: IntRef): IntRef {
    val input = plan.use(value)
    val out = plan.reserve()
    plan.resources += { op(Op.IntegerExpression, out.value, 0b110, 3, 1, input.value, 0x10002) }
    return ValueRef.Derived(plan.owner, out)
}

public fun PeaceScope.lookup(index: IntRef, labels: List<String>): TextRef {
    require(labels.size in 1..4096)
    val input = plan.use(index)
    val table = plan.reserve()
    val out = plan.reserve()
    val ids = labels.map(plan::literal)
    plan.resources += {
        op(Op.IdList, table.value or 0x200000, ids.size)
        ids.forEach { word(it.value) }
        op(Op.TextLookupInt, out.value, table.value or 0x200000, input.value)
    }
    return ValueRef.Derived(plan.owner, out)
}

public fun PeaceScope.bitmap(width: Int, height: Int, pixels: IntArray): ImageRef {
    require(pixels.size.toLong() == width.toLong() * height)
    val id = plan.image(width, height)
    plan.account(pixels.size * 4)
    val snapshot = pixels.copyOf()
    plan.resources += {
        op(Op.Bitmap, id.value, (3 shl 16) or width, height, snapshot.size * 4)
        snapshot.forEach(::word)
    }
    return ImageRef(plan.owner, id)
}

public fun PeaceScope.selectImage(index: IntRef, images: List<ImageRef>): IntRef {
    require(images.size in 1..4096 && images.all { it.owner === plan.owner })
    val input = plan.use(index)
    val slots = images.map { it.slot }
    val table = plan.reserve()
    val out = plan.reserve()
    plan.resources += {
        op(Op.IdList, table.value or 0x200000, slots.size)
        slots.forEach { word(it.value) }
        op(Op.IdLookup, out.value, table.value or 0x200000, ref(input.value))
    }
    return ValueRef.Derived(plan.owner, out)
}

public fun PeaceScope.exposeText(name: String, value: TextRef) {
    plan.claimName(name)
    val id = plan.use(value)
    plan.resources += { bind(id.value, 0, name) }
}

public fun PeaceScope.sum(values: Collection<IntRef>): IntRef {
    require(values.size in 1..16)
    val inputs = values.map(plan::use)
    val out = plan.reserve()
    plan.resources += {
        val size = inputs.size * 2 - 1
        op(Op.IntegerExpression, out.value, (1 shl size) - 1, size)
        inputs.forEachIndexed { index, input ->
            word(input.value)
            if (index > 0) word(0x10001)
        }
    }
    return ValueRef.Derived(plan.owner, out)
}

public fun PeaceScope.fraction(value: IntRef, maximum: Int): FloatRef {
    require(maximum > 0)
    val input = plan.use(value)
    val out = plan.reserve()
    plan.resources += { expression(out.value, ref(input.value), maximum.f, math(4)) }
    return ValueRef.Derived(plan.owner, out)
}
