package io.github.deanalvero.peace.internal

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt

internal fun Attribute.Compute.bounds(values: Variables, width: Int, height: Int, maxWidth: Int, maxHeight: Int): IntArray {
    val initial = intArrayOf(0, 0, width, height, maxWidth, maxHeight)
    val frame = Frame(values, program.locals)
    frame[bounds] = FloatList(initial.map { Scalar.literal(it) })
    for (edit in program.body.edits) frame.update(edit)
    val result = (frame.value(bounds) as? FloatList)?.items ?: return initial
    return IntArray(4) { index ->
        frame.number(result[index]).coerceIn(-32767f, 32767f).roundToInt()
    }
}

internal fun Renderer.computedBounds(item: Attribute.Compute): Modifier {
    val base = if (item.animate && !probe) Modifier.animateContentSize() else Modifier
    return base.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val bounds = item.bounds(
            player, child.width, child.height,
            if (constraints.hasBoundedWidth) constraints.maxWidth else child.width,
            if (constraints.hasBoundedHeight) constraints.maxHeight else child.height,
        )
        if (item.type == 1) layout(child.width, child.height) { child.place(bounds[0], bounds[1]) }
        else layout(constraints.constrainWidth(bounds[2]), constraints.constrainHeight(bounds[3])) { child.place(0, 0) }
    }
}
