package io.github.deanalvero.peace.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.core.Protocol
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal fun Wire.imageSource(): ImageSource {
    val packedWidth = int()
    val packedHeight = int()
    val width = packedWidth and 0xffff
    val height = packedHeight and 0xffff
    val encoding = packedHeight ushr 16
    val reference = encoding == 1 || encoding == 2
    if (!(reference && width == 0 && height == 0) &&
        !Protocol.validBitmap(width, height)
    ) fail("Invalid bitmap dimensions")
    if (reference) return ImageSource(width, height, url = text(10_000), file = encoding == 2)
    val type = packedWidth ushr 16
    if (encoding !in 0..4 || type !in 0..4 || encoding == 0 && type == 1) {
        fail("Unsupported bitmap format")
    }
    val data = buffer(4 * 1024 * 1024)
    if (encoding == 0 && (type == 2 || type == 3)) {
        val stride = if (type == 2) 1 else 4
        if (data.size != width * height * stride) fail("Invalid raw image length")
        return ImageSource(width, height, bytes = data, rawType = type)
    }
    fun word(start: Int): Int {
        var result = 0
        for (i in start until start + 4) result = (result shl 8) or (data[i].toInt() and 255)
        return result
    }
    if (encoding == 3 || encoding == 4) {
        if (data.isNotEmpty() && (encoding != 4 || data.size != 4)) fail("Invalid offscreen bitmap payload")
        val owner = if (data.isEmpty()) 0 else word(0)
        return ImageSource(width, height, rawType = -1, componentSized = encoding == 4, componentId = owner)
    }
    if (data.size < 33 || word(0) != 0x89504e47.toInt() || word(4) != 0x0d0a1a0a ||
        word(8) != 13 || word(12) != 0x49484452 || word(16) != width || word(20) != height
    ) fail("Invalid PNG header or mismatched bitmap dimensions")
    return ImageSource(width, height, bytes = data, alphaOnly = type == 4)
}

internal fun ImageSource.pixel(index: Int): Int {
    val data = checkNotNull(bytes)
    if (rawType == 2) return 0xff000000.toInt() or ((data[index].toInt() and 255) * 0x10101)
    var argb = 0
    for (offset in 0..3) argb = argb shl 8 or (data[index * 4 + offset].toInt() and 255)
    return argb
}

private suspend fun ImageSource.rawBitmap(width: Int, height: Int): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    if (rawType == -1) return bitmap
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = false }
    for (y in 0 until height) {
        if (y % 32 == 0) coroutineContext.ensureActive()
        var x = 0
        while (x < width) {
            val from = x
            val argb = pixel(y * width + x++)
            while (x < width && pixel(y * width + x) == argb) x++
            paint.color = Color(argb)
            canvas.drawRect(from.toFloat(), y.toFloat(), x.toFloat(), y + 1f, paint)
        }
    }
    bitmap.prepareToDraw()
    return bitmap
}

@Composable
internal fun Renderer.Images() {
    for ((id, request) in player.imageRequests) {
        if (request.collectAsState().value && player.data(id) is ImageSource) key(id) {
            val source = player.scene.definitions.getValue(id) as ImageSource
            val size = if (source.componentSized) {
                val owner = player.scene.bufferOwners[id] ?: 0
                val component = player.int(owner).takeIf { it != 0 } ?: owner
                player.componentSizes[component]
            } else null
            LaunchedEffect(player, bitmapLoader, source, host, size) {
                player.publish(id, null)
                val image = try {
                    when {
                        source.rawType != 0 -> {
                            val width = size?.width ?: source.width
                            val height = size?.height ?: source.height
                            when {
                                !player.reserveImage(id, width, height) -> null
                                width * height <= 16_384 -> source.rawBitmap(width, height)
                                else -> withContext(Dispatchers.Default) { source.rawBitmap(width, height) }
                            }
                        }
                        source.url != null && source.file -> bitmapLoader?.loadFile(source.url)
                        source.url != null -> bitmapLoader?.loadBitmap(source.url)
                        else -> source.bytes?.let { bytes ->
                            bitmapLoader?.decodeBitmap(bytes.copyOf()) ?: withContext(Dispatchers.Default) {
                                bytes.decodeToImageBitmap()
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                when {
                    image == null -> host.report(DiagnosticKind.Resource, "Bitmap unavailable", id)
                    source.rawType == 0 && source.url == null &&
                        (image.width != source.width || image.height != source.height) ->
                        host.report(DiagnosticKind.Resource, "Decoded PNG dimensions do not match", id)
                    !player.reserveImage(id, image.width, image.height) ->
                        host.report(DiagnosticKind.Limit, "Decoded bitmap exceeds the pixel budget", id)
                    else -> player.publish(id, image)
                }
            }
        }
    }
}

internal fun DrawScope.bitmap(
    op: DrawOp.Bitmap,
    imageId: Int,
    player: Variables,
    alpha: Float,
    filter: ColorFilter?,
    blend: BlendMode,
    quality: FilterQuality
) {
    val image = player.value(imageId) as? ImageBitmap ?: return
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
            alpha = alpha, colorFilter = filter, blendMode = blend, filterQuality = quality
        )
    }
}
