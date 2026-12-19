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
    val floats = mutableMapOf<Int, Scalar>()
    val integers = mutableMapOf<Int, Int>()
    repeat(count(int(), 22)) {
        val tag = int()
        val key = tag and 63
        if (key > 21 || tag and 0x3c0 != 0) fail("Unsupported graphics field $tag")
        when (tag ushr 10) {
            0 -> {
                integers[key] = if (key == 14 || key == 15) id() else int()
                floats.remove(key)
            }
            1 -> {
                floats[key] = scalar()
                integers.remove(key)
            }
            else -> fail("Unknown graphics value type")
        }
    }
    return Attribute.Graphics(floats, integers)
}

internal fun Wire.legacyStyle(): Map<Int, Int> {
    val color = int()
    val fields = mutableMapOf<Int, Int>()
    for (key in 5..8) fields[key] = if (key == 5 || key == 7) scalar().bits else int()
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
            5, 7, 12, 13, 14, 25, 26 -> scalar().bits
            20, 21 -> {
                val length = count(short(), 64)
                repeat(length) { index ->
                    fields[key * 100 + index] = if (key == 20) id() else scalar().bits
                }
                length
            }
            in 1..4, 6, in 8..11, in 15..17, in 23..24 -> int()
            18, 19, 22 -> if (boolean()) 1 else 0
            else -> fail("Unsupported text parameter $key")
        }
    }
    if (fields[20] != fields[21]) fail("Mismatched font axes")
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
            1, 5, 6, 12 -> changes += PaintChange(kind, observe(Scalar(word())).bits)
            4, 19 -> changes += PaintChange(kind, word())
            9, 22 -> changes += PaintChange(kind, word())
            23 -> changes += PaintChange(kind, argument, words = List(count(argument, 8) * 2) { index ->
                if (index % 2 == 0) word() else observe(Scalar(word())).bits
            })
            24 -> changes += PaintChange(kind, resolve(word()), words = listOf(word(), word()))
            25 -> changes += PaintChange(kind, argument, words = List(count(argument, 256)) {
                observe(Scalar(word())).bits
            })
            26 -> changes += PaintChange(kind, word(), words = listOf(argument))
            11 -> {
                val packed = word()
                val size = count(packed and 0xffff, 255)
                if (size == 0) {
                    changes += PaintChange(9, 0)
                    continue
                }
                if (size < 2 || argument > 2) fail("Unsupported gradient")
                val colors = List(size) { word() }
                val length = word()
                if (length != 0 && length != size) fail("Gradient stop count differs from color count")
                val stops = List(length) { observe(Scalar(word())) }
                val geometry = List(4 - argument) { observe(Scalar(word())) }
                val tile = if (argument == 2) 0 else count(word(), 3)
                val spec = Gradient(argument, packed ushr 16, colors, stops, geometry, tile)
                changes += PaintChange(kind, 0, spec)
            }
            13, 20 -> {
                changes += PaintChange(kind, word())
                changes += PaintChange(FILTER_MODE, argument)
            }
            7, 8, 15 -> changes += PaintChange(kind, count(argument, 2))
            16 -> {
                changes += PaintChange(kind, word())
                changes += PaintChange(TYPEFACE_STYLE, argument)
            }
            10, 14, 17, 21 -> changes += PaintChange(kind, argument)
            18 -> changes += PaintChange(kind, count(argument, 29))
            else -> fail("Unsupported paint command $kind")
        }
    }
    return DrawOp.Paint(changes)
}

internal const val FILTER_MODE = -2
internal const val TYPEFACE_STYLE = -1
