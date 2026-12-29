package io.github.deanalvero.peace.internal

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

internal fun Renderer.font(id: Int, weight: Int, italic: Boolean): FontFamily {
    if (id !in 0..3) (player.raw(id) as? FontFamily)?.let { return it }
    val name = when (id) {
        0 -> "default"
        1 -> "sans-serif"
        2 -> "serif"
        3 -> "monospace"
        else -> player.text(id)
    }
    return typefaceResolver?.resolve(name, weight, italic) ?: when (name) {
        "sans-serif" -> FontFamily.SansSerif
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.Default
    }
}

private val variationTags = setOf("wght", "wdth", "slnt", "opsz")

internal fun textLineLimit(lines: Int, overflow: Int): Int =
    if (lines == 1 || lines > 1 && overflow in 3..5) lines else Int.MAX_VALUE

internal fun validFontTag(tag: String): Boolean =
    tag.length == 4 && tag.first() != ' ' && tag.all { it in ' '..'~' && it !in "',\"" }

@Composable
internal fun Renderer.Label(node: Node, modifier: Modifier) {
    val fields = remember(node) {
        val parent = node.text[24]?.let(player.scene.styles::get)
        if (parent == null) node.text else parent + node.text
    }
    fun number(key: Int, default: Float): Float =
        fields[key]?.let { player.number(Scalar(it), default) } ?: default

    val size = number(5, 36f).coerceIn(0.1f, 1024f)
    val inDp = player.scene.header.densityMode == 2 && fields[5]?.let { Scalar(it).variable } == null
    val px = if (inDp) size * density.density else size
    val axes = mutableMapOf<String, Float>()
    val features = mutableListOf<String>()
    repeat(fields[20] ?: 0) { index ->
        val tag = fields[2000 + index]?.let(player::text) ?: return@repeat
        if (!validFontTag(tag)) return@repeat
        val scalar = fields[2100 + index]?.let(::Scalar) ?: return@repeat
        val value = player.number(scalar)
        val axis = tag in variationTags || tag == "ital" || tag.any { it in 'A'..'Z' }
        if (axis) axes[tag] = value
        if (!axis || tag !in variationTags && scalar.variable == null && value % 1f == 0f) {
            features += "'$tag' ${value.toInt().coerceAtLeast(0)}"
        }
    }
    val weight = (axes["wght"] ?: number(7, 400f)).toInt().coerceIn(1, 1000)
    val italic = fields[6] == 1 || (axes["ital"] ?: 0f) >= 0.5f
    val argb = fields[4]?.takeIf { it != -1 }?.let { player.int(it) } ?: fields[3] ?: 0xff000000.toInt()
    val alignment = when {
        (fields[17] ?: 0) != 0 -> TextAlign.Justify
        fields[9] == 3 -> TextAlign.Center
        fields[9] == 2 || fields[9] == 6 -> TextAlign.Right
        else -> TextAlign.Left
    }
    val overflow = when (fields[10]) {
        2 -> TextOverflow.Visible
        3 -> TextOverflow.Ellipsis
        4 -> TextOverflow.StartEllipsis
        5 -> TextOverflow.MiddleEllipsis
        else -> TextOverflow.Clip
    }
    val decoration = when {
        fields[18] == 1 && fields[19] == 1 -> TextDecoration.Underline + TextDecoration.LineThrough
        fields[18] == 1 -> TextDecoration.Underline
        fields[19] == 1 -> TextDecoration.LineThrough
        else -> TextDecoration.None
    }
    val extra = number(13, 0f)
    val multiplier = number(14, 1f)
    val autosize = fields[22] == 1
    val height = when {
        (autosize || extra == 0f) && multiplier == 1f -> TextUnit.Unspecified
        autosize -> multiplier.coerceIn(0.01f, 100f).em
        else -> with(density) { (px * multiplier + extra).coerceIn(1f, 4096f).toSp() }
    }
    val style = TextStyle(
        color = Color(argb),
        fontSize = with(density) { px.toSp() },
        fontWeight = FontWeight(weight),
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontFamily = if (axes.isEmpty()) font(fields[8] ?: -1, weight, italic)
        else host.variableFont(fields[8] ?: -1, axes) ?: font(fields[8] ?: -1, weight, italic),
        lineBreak = when (fields[15]) {
            1 -> LineBreak.Paragraph
            2 -> LineBreak.Heading
            else -> LineBreak.Simple
        },
        hyphens = if ((fields[16] ?: 0) > 0) Hyphens.Auto else Hyphens.None,
        textAlign = alignment,
        textDirection = TextDirection.ContentOrLtr,
        fontFeatureSettings = features.takeIf { it.isNotEmpty() }?.joinToString(),
        lineHeight = height,
        letterSpacing = number(12, 0f).coerceIn(-100f, 100f).em,
        textDecoration = decoration
    )
    if (input?.dataId == node.dataId) {
        Editor(node.dataId, modifier, style)
        return
    }
    val autoSize = if (autosize) with(density) {
        val maximum = number(26, 0f).takeIf { it > 0f }?.coerceAtMost(4096f)?.toSp() ?: 400.sp
        val minimum = number(25, 0f).takeIf { it > 0f }?.coerceAtMost(4096f)?.toSp() ?: 4.sp
        TextAutoSize.StepBased(if (minimum.value < maximum.value) minimum else maximum, maximum, 0.5.sp)
    } else null
    BasicText(
        autoSize = autoSize,
        text = player.text(node.dataId).orEmpty(),
        modifier = modifier,
        style = style,
        maxLines = textLineLimit(fields[11] ?: 0, fields[10] ?: 1),
        overflow = overflow
    )
}
