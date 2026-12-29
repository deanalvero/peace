package io.github.deanalvero.peace.analytics.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp
import kotlin.math.ceil
import kotlin.math.exp

internal class HeatGrid(private val width: Int, private val height: Int, points: List<Offset>, private val radius: Float) {
    private val cell = maxOf(1f, radius / CellsPerRadius, maxOf(width, height) / 1536f)
    val columns = ceil(width / cell).toInt().coerceAtLeast(1)
    val rows = ceil(height / cell).toInt().coerceAtLeast(1)
    private val values = FloatArray((columns.toLong() * rows).also {
        require(it <= 2_400_000)
    }.toInt())
    private val peak: Float

    init {
        for (point in points) add(point)
        peak = values.maxOrNull() ?: 0f
    }

    operator fun get(column: Int, row: Int): Float = if (peak > 0f) values[row * columns + column] / peak else 0f

    private fun add(point: Offset) {
        val reach = radius * 3
        val columnRange = range(point.x, reach, columns)
        val rowRange = range(point.y, reach, rows)
        for (row in rowRange) for (column in columnRange) {
            val distance = (Offset((column + 0.5f) * cell, (row + 0.5f) * cell) - point).getDistanceSquared()
            values[row * columns + column] += exp(-distance / (2 * radius * radius))
        }
    }

    private fun range(center: Float, reach: Float, size: Int): IntRange {
        val first = ((center - reach) / cell).toInt().coerceIn(0, size - 1)
        val last = ((center + reach) / cell).toInt().coerceIn(0, size - 1)
        return first..last
    }

    private companion object {
        const val CellsPerRadius = 4f
    }
}

internal fun HeatGrid.toImage(colors: List<Color>): ImageBitmap {
    val image = ImageBitmap(columns, rows)
    val canvas = Canvas(image)
    val paint = Paint().apply { isAntiAlias = false }
    for (row in 0 until rows) for (column in 0 until columns) {
        val value = this[column, row]
        if (value < 0.01f) continue
        paint.color = colors.at(value).copy(alpha = (value / 0.2f).coerceAtMost(1f) * 0.85f)
        canvas.drawRect(Rect(column.toFloat(), row.toFloat(), column + 1f, row + 1f), paint)
    }
    return image
}

internal fun List<Color>.at(fraction: Float): Color {
    val position = fraction.coerceIn(0f, 1f) * lastIndex
    val index = position.toInt().coerceAtMost(lastIndex - 1)
    return lerp(this[index], this[index + 1], position - index)
}
