package io.github.deanalvero.peace.internal

internal fun Wire.surface(border: Boolean): Attribute.Surface {
    val flags = int()
    val colorId = int()
    long()
    val stroke = if (border) scalar() else null
    val radius = if (border) scalar() else Scalar.Zero
    val color = ColorSpec(colorId.takeIf { flags and 2 != 0 }, scalars(4))
    return Attribute.Surface(color, count(int(), 2), stroke, radius)
}

internal fun Wire.graphics(): Attribute.Graphics {
    val fields = mutableMapOf<Int, Scalar>()
    repeat(count(int(), 22)) {
        val tag = int()
        val key = tag and 63
        if (tag ushr 10 != 1 || key !in 0..12 || key == 9) fail("Unsupported graphics field $tag")
        fields[key] = scalar()
    }
    return Attribute.Graphics(fields)
}

internal fun Wire.legacyStyle(): Map<Int, Int> {
    val color = int()
    val fields = mutableMapOf<Int, Int>()
    for (key in 5..8) fields[key] = int()
    val packed = int()
    fields[if (packed and 0x10000 != 0) 4 else 3] = color
    fields[9] = packed and 0xffff
    fields[10] = int()
    fields[11] = int()
    return fields
}

internal fun Wire.style(): Map<Int, Int> {
    val fields = mutableMapOf<Int, Int>()
    repeat(count(short(), 26)) {
        val key = byte()
        if (key in fields) fail("Duplicate text parameter $key")
        fields[key] = when (key) {
            in 1..17, in 23..26 -> int()
            18, 19, 22 -> if (boolean()) 1 else 0
            else -> fail("Unsupported text parameter $key")
        }
    }
    if (fields[22] == 1) fail("Auto-sized text is unsupported")
    return fields
}

internal fun Wire.paint(): DrawOp.Paint {
    var remaining = count(int(), 1024)
    fun word(): Int {
        if (remaining-- <= 0) fail("Truncated paint command")
        return int()
    }
    val changes = mutableListOf<PaintChange>()
    while (remaining > 0) {
        val command = word()
        val kind = command and 0xffff
        val argument = command ushr 16
        when (kind) {
            1, 4, 5, 6, 12, 19 -> changes += PaintChange(kind, word())
            7, 8, 15 -> changes += PaintChange(kind, count(argument, 2))
            16 -> {
                changes += PaintChange(kind, word())
                changes += PaintChange(TYPEFACE_STYLE, argument)
            }
            10, 14, 17, 21 -> Unit
            18 -> if (argument != 3 && argument != 29) fail("Unsupported blend mode $argument")
            else -> fail("Unsupported paint command $kind")
        }
    }
    return DrawOp.Paint(changes)
}

internal const val TYPEFACE_STYLE = -1
