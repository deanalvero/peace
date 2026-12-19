package io.github.deanalvero.peace.internal

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.font.FontFamily
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemoteShader

internal class ShaderSpec(
    val source: Int,
    val floats: Map<String, List<Scalar>>,
    val integers: Map<String, IntArray>,
    val images: Map<String, Int>,
) {
    fun brush(values: Variables, host: RemotePlayerHost, trusted: Boolean): Brush? {
        if (!trusted) return null
        val code = values.text(source) ?: return null
        return host.shader(
            RemoteShader(
                code,
                floats.mapValues { (_, items) -> FloatArray(items.size) { values.number(items[it]) } },
                integers.mapValues { it.value.copyOf() },
                images.mapNotNull { (name, id) -> (values.value(id) as? ImageBitmap)?.let { name to it } }.toMap(),
            ),
        )
    }
}

internal fun Wire.shader(): ShaderSpec {
    val source = id()
    val counts = int()
    fun <T> uniforms(shift: Int, read: () -> T): Map<String, T> = buildMap {
        repeat(counts ushr shift and 255) { put(text(256), read()) }
    }
    val floats = uniforms(0) { scalars(count(int(), 1024)) }
    val integers = uniforms(8) { IntArray(count(int(), 1024)) { int() } }
    return ShaderSpec(source, floats, integers, uniforms(16) { id() })
}

internal class PaintSupport(private val renderer: Renderer) {
    private var axes = emptyMap<String, Float>()
    private var fallback: Pair<Int, Int>? = null
    private var matrix: Matrix? = null
    var effect: PathEffect? = null
        private set

    fun font(family: Int, weight: Int, italic: Boolean): FontFamily {
        if (axes.isNotEmpty()) renderer.host.variableFont(family, axes)?.let { return it }
        val alternative = fallback
        if (alternative != null && family > 3 && renderer.player.raw(family) == null) {
            return renderer.font(alternative.first, alternative.second and 1023, alternative.second and 2048 != 0)
        }
        return renderer.font(family, weight, italic)
    }

    fun apply(change: PaintChange, player: Variables, brush: Brush?): Brush? {
        val value = change.value
        val words = change.words
        var result = brush
        when (change.kind) {
            9 -> result = (player.value(value) as? ShaderSpec)?.brush(player, renderer.host, renderer.trustedContent)
            11 -> result = change.gradient?.brush(player)
            22 -> matrix = (player.value(Scalar(value).variable ?: value) as? FloatArray)
                ?.takeIf { it.size == 16 && it.all(Float::isFinite) }?.let { Matrix(it.copyOf()) }
            23 -> axes = words.chunked(2).associate { (tag, bits) ->
                val name = buildString { for (shift in 3 downTo 0) append(((tag ushr (shift * 8)) and 255).toChar()) }
                name to player.number(Scalar(bits))
            }
            24 -> {
                val bitmap = player.value(value) as? ImageBitmap
                fun tile(mode: Int) = when (mode and 65535) {
                    1 -> TileMode.Repeated
                    2 -> TileMode.Mirror
                    3 -> TileMode.Decal
                    else -> TileMode.Clamp
                }
                result = bitmap?.let { ShaderBrush(ImageShader(it, tile(words[0]), tile(words[0] ushr 16))) }
            }
            25 -> {
                val intervals = words.drop(3).map { player.number(Scalar(it)) }
                effect = when {
                    words.isEmpty() -> null
                    words.first() == 1 && intervals.size >= 2 && intervals.size % 2 == 0 &&
                        intervals.size == words[2] && intervals.all { it > 0f && it <= 1e6f } ->
                        PathEffect.dashPathEffect(intervals.toFloatArray(), player.number(Scalar(words[1])))
                    else -> renderer.host.pathEffect(FloatArray(words.size) { Float.fromBits(words[it]) })
                }
            }
            26 -> fallback = value to words.first()
        }
        if (change.kind == 9 || change.kind == 11 || change.kind == 22 || change.kind == 24) {
            (result as? ShaderBrush)?.transform = matrix
        }
        return result
    }
}
