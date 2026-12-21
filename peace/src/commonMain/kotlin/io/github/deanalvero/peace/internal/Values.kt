package io.github.deanalvero.peace.internal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun interface Formula {
    fun evaluate(values: Values): Any
}

internal class Values(val variables: Variables) {
    private val resolved = mutableMapOf<Int, Any?>()
    private var depth = 0
    private var remaining = 512

    fun invalidate() {
        resolved.clear()
    }

    fun get(id: Int): Any? {
        if (depth == 0) {
            if (resolved.size >= 512) invalidate()
            remaining = 512
        }
        if (id in resolved) return resolved[id]
        if (depth >= 32 || remaining == 0) return null
        val source = variables.raw(id)
        if (source !is Formula && source !is Scalar) return source
        resolved[id] = null
        remaining--
        depth++
        val result = when (source) {
            is Formula -> source.evaluate(this)
            is Scalar -> number(source)
            else -> null
        }
        depth--
        resolved[id] = result
        return result
    }

    fun int(id: Int) = (get(id) as? Number)?.toInt() ?: 0
    fun text(id: Int) = get(id) as? String ?: ""
    fun number(input: Scalar, fallback: Float = 0f): Float {
        val id = input.variable
        val result = if (id == null) Float.fromBits(input.bits) else (get(id) as? Number)?.toFloat()
        return result?.takeIf { it.isFinite() } ?: fallback
    }
}

internal fun Wire.formula(op: Op): Formula = when (op) {
    Op.FloatExpression -> {
        val sizes = int()
        val code = program(sizes and 0xffff)
        val motion = if (sizes ushr 16 == 0) null else motion(sizes ushr 16)
        FloatFormula(code, motion)
    }
    Op.IntegerExpression -> integerExpression()
    Op.ColorExpression -> colorExpression()
    Op.TextFromFloat -> {
        val source = scalar()
        val before = short()
        val after = short()
        val flags = int()
        if (flags and 4096 == 0 && (before > 128 || after > 32)) fail("Excessive number format")
        Formula { formatNumber(it.number(source), before, after, flags) }
    }
    Op.TextMerge -> {
        val first = id()
        val second = id()
        Formula { (it.text(first) + it.text(second)).take(16_384) }
    }
    Op.TextLength -> {
        val id = id()
        Formula { it.text(id).length.toFloat() }
    }
    Op.TextLookup, Op.TextLookupInt -> {
        val list = id()
        val index = if (op == Op.TextLookup) scalar() else Scalar.reference(id())
        Formula {
            val ids = it.get(list) as? IdList
            ids?.items?.getOrNull(it.number(index).toInt())?.let(it::text).orEmpty()
        }
    }
    Op.Subtext, Op.TextTransform -> {
        val id = id()
        val from = scalar()
        val length = scalar()
        val transform = if (op == Op.TextTransform) count(int(), 5) else 0
        Formula {
            val source = it.text(id)
            val start = it.number(from).toInt().coerceIn(0, source.length)
            val count = it.number(length).toInt()
            val end = if (count == -1) source.length else start + count.coerceIn(0, source.length - start)
            val part = source.substring(start, end)
            when (transform) {
                1 -> part.lowercase()
                2 -> part.uppercase()
                3 -> part.trim()
                4 -> part.split(' ').joinToString(" ") { word -> word.replaceFirstChar { ch -> ch.uppercase() } }
                5 -> part.replaceFirstChar { ch -> ch.uppercase() }
                else -> part
            }.take(16_384)
        }
    }
    Op.ColorAttribute -> {
        val source = id()
        val channel = count(short(), 6)
        Formula { colorChannel(it.int(source), channel) }
    }
    Op.ImageAttribute -> {
        val source = id()
        val attribute = count(short(), 1)
        if (short() != 0) fail("Unsupported image arguments")
        Formula {
            when (val image = it.get(source)) {
                is ImageBitmap -> if (attribute == 0) image.width else image.height
                is ImageSource -> if (attribute == 0) image.width else image.height
                else -> 0
            }.toFloat()
        }
    }
    else -> fail("Invalid expression $op")
}

private fun colorChannel(argb: Int, channel: Int): Float {
    val color = Color(argb)
    val r = color.red
    val g = color.green
    val b = color.blue
    val peak = maxOf(r, g, b)
    val range = peak - minOf(r, g, b)
    return when (channel) {
        0 -> when {
            range == 0f -> 0f
            peak == r -> ((g - b) / range).mod(6f) / 6f
            peak == g -> ((b - r) / range + 2f) / 6f
            else -> ((r - g) / range + 4f) / 6f
        }
        1 -> if (peak > 0f) range / peak else 0f
        2 -> peak
        3 -> r
        4 -> g
        5 -> b
        else -> color.alpha
    }
}

private fun Wire.colorExpression(): Formula {
    val flags = int()
    val mode = count(flags and 255, 6)
    val alpha = flags ushr 16
    val first = int()
    val second = int()
    val last = scalar()
    if (mode >= 4) {
        val x = observe(Scalar(first))
        val y = observe(Scalar(second))
        return Formula { values ->
            fun channel(input: Scalar) = values.number(input).coerceIn(0f, 1f)
            if (mode == 4) {
                Color.hsv(360f * channel(x), channel(y), channel(last), (alpha / 255f).coerceIn(0f, 1f)).toArgb()
            } else {
                val a = if (mode == 5) (alpha / 1024f).coerceIn(0f, 1f) else channel(Scalar.reference(alpha))
                Color(channel(x), channel(y), channel(last), a).toArgb()
            }
        }
    }
    return Formula { values ->
        val left = if (mode and 1 == 0) first else values.int(first)
        val right = if (mode and 2 == 0) second else values.int(second)
        val t = values.number(last).coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (left ushr shift and 255) / 255f
            val b = (right ushr shift and 255) / 255f
            val value = if (shift == 24) a + (b - a) * t
            else (a.pow(2.2f) * (1 - t) + b.pow(2.2f) * t).pow(1f / 2.2f)
            return (value * 255f).roundToInt().coerceIn(0, 255) shl shift
        }
        channel(24) or channel(16) or channel(8) or channel(0)
    }
}

private fun formatNumber(value: Float, before: Int, after: Int, flags: Int): String {
    if (flags and 4096 != 0) return value.toString()
    val precision = after.coerceAtMost(9)
    val scale = 10.0.pow(precision)
    val magnitude = abs(value.toDouble()) * scale
    if (magnitude >= Long.MAX_VALUE.toDouble()) return value.toString()
    val digits = floor(magnitude + if (flags and 512 != 0 || flags and 1024 != 0) 0.5 else 0.0)
        .toLong().toString().padStart(precision + 1, '0')
    val separator = flags ushr 6 and 3
    val grouping = flags ushr 4 and 3
    val pad = flags ushr 2 and 3
    var whole = digits.dropLast(precision)
    if (before > 0) whole = whole.takeLast(before)
    if (pad != 1) whole = whole.padStart(before, if (pad == 3) '0' else ' ')
    if (grouping != 0) {
        whole = buildString {
            for ((index, char) in whole.withIndex()) {
                val left = whole.length - index
                val group = if (grouping == 2) 4 else 3
                val split = if (grouping == 3) left >= 3 && left % 2 == 1 else left % group == 0
                if (index > 0 && split && whole[index - 1] != ' ') append(",. _"[separator])
                append(char)
            }
        }
    }
    var fraction = digits.takeLast(precision).padEnd(after, '0')
    if (flags and 3 != 3) fraction = fraction.trimEnd('0')
    if (flags and 3 == 0) fraction = fraction.padEnd(after)
    val formatted = if (fraction.isEmpty()) whole else whole + ".,,."[separator] + fraction
    return when {
        value >= 0 -> formatted
        flags and 256 != 0 -> "($formatted)"
        else -> "-$formatted"
    }
}
