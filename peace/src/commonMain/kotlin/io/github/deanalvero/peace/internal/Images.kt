package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

internal fun Wire.imageSource(): ImageSource {
    val packedWidth = int()
    val packedHeight = int()
    val width = packedWidth and 0xffff
    val height = packedHeight and 0xffff
    val encoding = packedHeight ushr 16
    val reference = encoding == 1 || encoding == 2
    if (!(reference && width == 0 && height == 0) &&
        (width !in 1..4096 || height !in 1..4096 || width * height > 8_388_608)
    ) fail("Invalid bitmap dimensions")
    if (reference) return ImageSource(width, height, url = text(10_000))
    if (encoding != 0 || packedWidth ushr 16 !in listOf(0, 1, 4)) fail("Unsupported bitmap format")
    val data = buffer(4 * 1024 * 1024)
    fun word(start: Int): Int {
        var result = 0
        for (i in start until start + 4) result = (result shl 8) or (data[i].toInt() and 255)
        return result
    }
    if (data.size < 33 || word(0) != 0x89504e47.toInt() || word(4) != 0x0d0a1a0a ||
        word(8) != 13 || word(12) != 0x49484452 || word(16) != width || word(20) != height
    ) fail("Invalid PNG header or mismatched bitmap dimensions")
    return ImageSource(width, height, bytes = data)
}

@Composable
internal fun Renderer.Images() {
    for ((id, source) in player.scene.defaults) {
        if (source !is ImageSource) continue
        key(id) {
            LaunchedEffect(player, bitmapLoader, source) {
                player.publish(id, null)
                val loader = bitmapLoader ?: return@LaunchedEffect
                val image = try {
                    if (source.url != null) loader.loadBitmap(source.url)
                    else source.bytes?.let { loader.decodeBitmap(it.copyOf()) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (image != null) player.publish(id, image)
            }
        }
    }
}

internal fun DrawScope.bitmap(
    op: DrawOp.Bitmap,
    player: Variables,
    alpha: Float,
    filter: ColorFilter?,
    blend: BlendMode,
    quality: FilterQuality,
) {
    val image = player.value(op.id) as? ImageBitmap ?: return
    fun coord(v: Scalar) = player.number(v).coerceIn(-1e6f, 1e6f)
    val src = op.src?.map { coord(it).toInt() }
    val x = src?.get(0)?.coerceIn(0, image.width) ?: 0
    val y = src?.get(1)?.coerceIn(0, image.height) ?: 0
    val w = (src?.get(2)?.coerceAtMost(image.width) ?: image.width) - x
    val h = (src?.get(3)?.coerceAtMost(image.height) ?: image.height) - y
    val (left, top, right, bottom) = op.dst.map(::coord)
    if (w <= 0 || h <= 0 || right <= left || bottom <= top) return
    val sx = (right - left) / w
    val sy = (bottom - top) / h
    val factor = when (op.scale) {
        0 -> 1f
        1 -> minOf(1f, sx, sy)
        2 -> sx
        3 -> sy
        4 -> minOf(sx, sy)
        5 -> maxOf(sx, sy)
        7 -> player.number(op.factor)
        else -> 1f
    }
    val dw = if (op.scale == 6) right - left else w * factor
    val dh = if (op.scale == 6) bottom - top else h * factor
    if (dw !in 0.5f..2e6f || dh !in 0.5f..2e6f) return
    val origin = IntOffset(((left + right - dw) / 2).roundToInt(), ((top + bottom - dh) / 2).roundToInt())
    clipRect(left, top, right, bottom) {
        drawImage(
            image, IntOffset(x, y), IntSize(w, h), origin, IntSize(dw.roundToInt(), dh.roundToInt()),
            alpha = alpha, colorFilter = filter, blendMode = blend, filterQuality = quality,
        )
    }
}
