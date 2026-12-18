package io.github.deanalvero.peace.internal

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt

internal fun Attribute.Compute.bounds(values: Variables, width: Int, height: Int, maxWidth: Int, maxHeight: Int): IntArray {
    val initial = intArrayOf(0, 0, width, height, maxWidth, maxHeight)
    val frame = Frame(values, program.locals)
    frame.outputs[bounds] = FloatList(initial.map { Scalar.literal(it) })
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

@Composable
internal fun Renderer.scrolling(item: Attribute.Scroll): Modifier {
    val variables = Frame(player, item.body.locals)
    val position = variables.number(item.position).toInt().coerceAtLeast(0)
    val state = rememberScrollState(position)
    if (!probe) {
        LaunchedEffect(state, position) {
            if (!state.isScrollInProgress && state.value != position) state.scrollTo(position)
        }
        LaunchedEffect(player, state, item) {
            snapshotFlow { Triple(state.value, state.maxValue, state.viewportSize) }.collect { (offset, max, viewport) ->
                if (max == Int.MAX_VALUE) return@collect
                item.maximum.variable?.let { player.publish(it, max.toFloat()) }
                item.notch.variable?.let { player.publish(it, max.toFloat() + viewport) }
                item.position.variable?.let { id ->
                    if (item.body.locals[id] !is Formula && player.raw(id) !is Formula) player.publish(id, offset.toFloat())
                }
            }
        }
    }
    val limit = with(density) { 8191f.toDp() }
    return if (item.horizontal) Modifier.widthIn(max = limit).horizontalScroll(state)
    else Modifier.heightIn(max = limit).verticalScroll(state)
}
