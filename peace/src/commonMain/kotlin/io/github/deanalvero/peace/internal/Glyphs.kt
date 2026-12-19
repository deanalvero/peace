package io.github.deanalvero.peace.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.atan2

internal data class Glyph(
    val chars: String, val image: Int, val left: Int, val top: Int,
    val right: Int, val bottom: Int, val width: Int, val height: Int,
)

internal class GlyphFont(val glyphs: Map<String, Glyph>, val kerning: Map<String, Int>) {
    val longest = glyphs.keys.maxOfOrNull { it.length } ?: 1
}

internal fun Wire.bitmapFont(): GlyphFont {
    val version = short()
    val glyphs = mutableMapOf<String, Glyph>()
    fun signed() = short().toShort().toInt()
    repeat(count(short(), 16384)) {
        val chars = text(128)
        if (chars.isEmpty()) fail("Empty glyph")
        glyphs[chars] = Glyph(chars, id(), signed(), signed(), signed(), signed(), short(), short())
    }
    val pairs = mutableMapOf<String, Int>()
    if (version >= 1) repeat(short()) { pairs[text(256)] = signed() }
    return GlyphFont(glyphs, pairs)
}

internal fun Wire.bitmapText(op: Op): DrawOp {
    val packed = int()
    val text = resolve(packed and if (op == Op.AnchorBitmapText && packed < 0) 65535 else Int.MAX_VALUE)
    val gap = if (packed < 0) scalar() else Scalar.Zero
    if (op == Op.MeasureBitmapText) {
        val target = id()
        val font = id()
        return DrawOp.Measure(text, target, int(), font, gap)
    }
    val font = id()
    if (op == Op.AnchorBitmapText) {
        return DrawOp.Glyphs(text, font, scalar(), scalar(), scalar(), scalar(), gap, Anchor(scalar(), scalar(), false))
    }
    val path = if (op == Op.BitmapPath) paintId() else null
    val start = Scalar.literal(int())
    val end = Scalar.literal(int())
    val x = if (path == null) scalar() else Scalar.Zero
    return DrawOp.Glyphs(text, font, start, end, x, scalar(), gap, path = path)
}

internal class GlyphRun(font: GlyphFont, text: String, spacing: Float) {
    val items = mutableListOf<Pair<Float, Glyph>>()
    var width = 0f
    var height = 0f

    init {
        var offset = 0
        var last = ""
        while (offset < text.length) {
            val max = minOf(font.longest, text.length - offset)
            var glyph: Glyph? = null
            for (n in max downTo 1) {
                glyph = font.glyphs[text.substring(offset, offset + n)]
                if (glyph != null) break
            }
            if (glyph == null) {
                offset++
                continue
            }
            if (last.isNotEmpty()) width += spacing + (font.kerning[last + glyph.chars] ?: 0)
            items += width + glyph.left to glyph
            width += glyph.left + glyph.width + glyph.right
            height = maxOf(height, (glyph.top + glyph.height + glyph.bottom).toFloat())
            last = glyph.chars
            offset += glyph.chars.length
        }
    }
}

internal class CircleText(
    val x: Scalar, val y: Scalar, val radius: Scalar, val angle: Scalar, val offset: Scalar,
    val alignment: Int, val inside: Boolean,
) {
    fun sweep(width: Float, radius: Float): Float =
        (width / radius * (180f / PI.toFloat())).coerceIn(0f, 360f) * if (inside) -1f else 1f

    fun curve(values: Variables, width: Float): PathMeasure? {
        val r = values.number(radius) + values.number(offset)
        if (r !in 0.001f..1e6f || width <= 0f) return null
        val center = Offset(values.number(x), values.number(y))
        if (center.x !in -1e6f..1e6f || center.y !in -1e6f..1e6f) return null
        val sweep = sweep(width, r)
        val start = values.number(angle) % 360f - sweep * alignment / 2f
        val arc = Path().apply { addArc(Rect(center, r), start, sweep) }
        return PathMeasure().apply { setPath(arc, false) }.takeIf { it.length > 0f }
    }
}

internal fun Variables.measurePath(id: Int): PathMeasure? {
    val path = path(id) ?: return null
    return PathMeasure().apply { setPath(path, false) }.takeIf { it.length > 0f }
}

internal inline fun DrawScope.onCurve(path: PathMeasure, distance: Float, block: DrawScope.(Offset) -> Unit) {
    if (distance !in 0f..path.length) return
    val point = path.getPosition(distance)
    val direction = path.getTangent(distance)
    val angle = atan2(direction.y, direction.x) * (180f / PI.toFloat())
    if (point.x.isFinite() && point.y.isFinite() && angle.isFinite()) rotate(angle, point) { block(point) }
}

internal fun DrawScope.glyphs(op: DrawOp.Glyphs, values: Variables, alpha: Float) {
    val font = values.value(op.font) as? GlyphFont ?: return
    val text = values.text(op.text) ?: return
    val start = values.number(op.start).toInt().coerceIn(0, text.length)
    val end = values.number(op.end).toInt().let { if (it < 0) text.length else it.coerceIn(start, text.length) }
    val run = GlyphRun(font, text.substring(start, end), values.number(op.spacing))
    var x = values.number(op.x)
    var y = values.number(op.y)
    op.anchor?.let {
        x -= run.width * (values.number(it.x) + 1) / 2
        y += run.height * (values.number(it.y) + 1) / 2
    }
    val curve = op.path?.let { values.measurePath(values.paintTarget(it)) ?: return }
    for ((advance, glyph) in run.items) {
        val image = values.value(glyph.image) as? ImageBitmap ?: continue
        val top = y - run.height + glyph.top
        if (curve == null) drawImage(image, Offset(x + advance, top), alpha)
        else onCurve(curve, advance) { point -> drawImage(image, point + Offset(0f, top), alpha) }
    }
}
