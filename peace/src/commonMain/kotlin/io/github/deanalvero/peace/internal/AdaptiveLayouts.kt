package io.github.deanalvero.peace.internal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.Layout as ComposeLayout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

internal fun Wire.marquee(): Attribute.Marquee {
    val iterations = int()
    if (iterations < -1) fail("Invalid marquee iteration count")
    val focused = count(int(), 1) == 1
    fun literal(): Float = Float.fromBits(int()).takeIf { it.isFinite() } ?: fail("Non-finite marquee parameter")
    val repeat = literal().toInt().coerceAtLeast(0)
    val initial = literal().toInt().coerceAtLeast(0)
    val spacing = scalar()
    val velocity = literal().coerceIn(-100_000f, 100_000f)
    return Attribute.Marquee(if (iterations == -1) Int.MAX_VALUE else iterations, focused, repeat, initial, spacing, velocity)
}

internal val Group.animation: Attribute.Animation?
    get() = modifiers.firstOrNull { it is Attribute.Animation } as? Attribute.Animation

internal fun Node.transitionSpec(inherited: Attribute.Animation?): Attribute.Animation? {
    val layoutSpec = content.animation ?: inherited
    if (layoutSpec != null) return layoutSpec.takeUnless { it.id == 0 }
    var longest: Attribute.Animation? = null
    fun visit(child: Node) {
        val spec = child.content.animation
        if (spec != null && spec.id != 0 && spec.motionMillis > (longest?.motionMillis ?: -1)) longest = spec
        if (child.layout != Layout.State && child.layout != Layout.FitBox) child.content.children.forEach(::visit)
    }
    content.children.forEach(::visit)
    return longest ?: Attribute.Animation(300, 0, 0, 1)
}

internal fun Playback.branch(node: Node): Int? {
    val last = node.content.children.lastIndex
    if (last < 0) return null
    return int(node.dataId).coerceIn(0, last)
}

@Composable
internal fun Renderer.StateLayout(node: Node, modifier: Modifier) {
    val selected = player.branch(node)
    val alignment = BiasAbsoluteAlignment(bias(node.horizontal, 3), bias(node.vertical, 5))
    Box(modifier, contentAlignment = alignment) {
        if (selected != null) Alternative(node, node.content.children[selected])
    }
}

@Composable
private fun Renderer.Alternative(container: Node, selected: Node) {
    val animation = remember(container, inheritedAnimation) { container.transitionSpec(inheritedAnimation) }
    if (probe || host.reduceMotion || animation == null || animation.motionMillis == 0 && animation.millis == 0) {
        key(selected) { Component(selected, Modifier) }
    } else {
        val duration = animation.motionMillis.takeIf { it > 0 } ?: animation.millis
        val spec = tween<Float>(duration, easing = easing(animation.motionEasing))
        val selection = updateTransition(selected, label = "Remote layout branch")
        val paired = remember(selection.currentState, selected) {
            if (selection.currentState === selected) emptySet()
            else selection.currentState.transitionIds().intersect(selected.transitionIds())
        }
        SharedTransitionLayout {
            val scope = this
            selection.AnimatedContent(
                transitionSpec = { fadeIn(spec) togetherWith fadeOut(spec) },
                contentAlignment = BiasAbsoluteAlignment(bias(container.horizontal, 3), bias(container.vertical, 5)),
            ) { child ->
                val branch = ElementTransition(scope, this, animation, child, paired)
                copy(transition = branch).Component(child, Modifier)
            }
        }
    }
}

internal fun chooseFit(
    sizes: List<IntSize>,
    maxWidth: Int,
    maxHeight: Int,
    minimums: List<IntSize> = emptyList(),
): Int? {
    val first = sizes.indices.indexOfFirst {
        val minimum = minimums.getOrNull(it) ?: IntSize.Zero
        sizes[it].width <= maxWidth && sizes[it].height <= maxHeight &&
            minimum.width <= maxWidth && minimum.height <= maxHeight
    }
    return if (first >= 0) first else sizes.indices.minByOrNull { sizes[it].width }
}

private fun Renderer.candidates(node: Node) = node.content.children.filter { child ->
    val rule = child.content.modifiers.lastOrNull { it is Attribute.Visibility } as? Attribute.Visibility
    rule == null || visibility(player.int(rule.id, 1)) != Visibility.Gone
}

private fun Renderer.priority(node: Node, column: Boolean): Float {
    val item = node.content.modifiers.lastOrNull { it is Attribute.Priority && it.vertical == column }
    return (item as? Attribute.Priority)?.let { player.number(it.value) } ?: Float.MAX_VALUE
}

private fun Renderer.minimumExtent(node: Node, width: Boolean): Int = with(density) {
    var padding = 0
    var minimum = 0
    for (item in node.content.modifiers) {
        when {
            item is Attribute.Padding -> {
                val start = if (width) 0 else 1
                padding += dimension(item.edges[start]).roundToPx().coerceAtLeast(0)
                padding += dimension(item.edges[start + 2]).roundToPx().coerceAtLeast(0)
            }
            item is Attribute.Bounds && (item.type % 2 == 0) == width -> {
                minimum = maxOf(minimum, dimension(item.min, player.scene.header.densityMode != 1).roundToPx())
            }
            item is Attribute.Size && item.width == width -> {
                if (item.type == 0 || item.type == 6) {
                    val dp = item.type == 6 || player.scene.header.densityMode == 2
                    return padding + maxOf(minimum, dimension(item.value, dp).roundToPx())
                }
                break
            }
        }
    }
    val column = node.layout == Layout.CollapsibleColumn
    if (column || node.layout == Layout.CollapsibleRow) {
        val children = candidates(node)
        val survivor = if (player.scene.header.fields[23] == 1) {
            children.maxByOrNull { priority(it, column) }
        } else children.firstOrNull()
        if (survivor != null) minimum = maxOf(minimum, minimumExtent(survivor, width))
    }
    padding + minimum
}

@Composable
internal fun Renderer.FitBox(node: Node, modifier: Modifier) {
    val children = candidates(node)
    val preview = remember(this) { copy(probe = true) }
    val measureOnly = Modifier.clearAndSetSemantics {}.focusProperties {
        canFocus = false
        onEnter = { cancelFocusChange() }
    }.focusGroup()
    val alignment = BiasAbsoluteAlignment(bias(node.horizontal, 3), bias(node.vertical, 5))
    SubcomposeLayout(modifier) { constraints ->
        val measured = children.mapIndexed { index, child ->
            val bounds = when (child.layout) {
                Layout.CollapsibleRow -> Constraints(maxWidth = constraints.maxWidth)
                Layout.CollapsibleColumn -> Constraints(maxHeight = constraints.maxHeight)
                else -> Constraints()
            }
            subcompose(index) {
                Box(measureOnly) { preview.Component(child, Modifier) }
            }.single().measure(bounds)
        }
        val sizes = measured.map { IntSize(it.width, it.height) }
        val minimums = children.map { IntSize(minimumExtent(it, true), minimumExtent(it, false)) }
        val choice = chooseFit(sizes, constraints.maxWidth, constraints.maxHeight, minimums)
            ?: return@SubcomposeLayout layout(constraints.minWidth, constraints.minHeight) {}
        fun fits(size: IntSize) = size.width <= constraints.maxWidth && size.height <= constraints.maxHeight
        val fits = fits(sizes[choice]) && fits(minimums[choice])
        val child = if (probe) measured[choice] else {
            val bounds = if (fits) constraints.copy(minWidth = 0, minHeight = 0) else Constraints()
            subcompose("content") {
                Box(contentAlignment = alignment) { Alternative(node, children[choice]) }
            }.single().measure(bounds)
        }
        val width = constraints.constrainWidth(child.width)
        val height = constraints.constrainHeight(child.height)
        val offset = alignment.align(IntSize(child.width, child.height), IntSize(width, height), layoutDirection)
        layout(width, height) { child.place(offset.x, offset.y) }
    }
}

internal fun retainedChildren(sizes: IntArray, priorities: FloatArray, available: Int, gap: Int): List<Int> {
    val order = sizes.indices.sortedByDescending { priorities[it] }
    var remaining = available
    val retained = BooleanArray(sizes.size)
    for ((rank, index) in order.withIndex()) {
        val space = if (rank == 0) 0 else gap
        if (remaining < space || remaining - space < sizes[index]) break
        remaining -= space + sizes[index]
        retained[index] = true
    }
    return sizes.indices.filter { retained[it] }
}

@Composable
internal fun Renderer.Collapsible(node: Node, modifier: Modifier, gap: Dp) {
    val column = node.layout == Layout.CollapsibleColumn
    val children = candidates(node)
    val across = rowArrangement(node.horizontal, gap)
    val down = columnArrangement(node.vertical, gap)
    ComposeLayout(
        modifier = modifier,
        content = {
            for (child in children) {
                key(child) {
                    Box(propagateMinConstraints = true) { Component(child, Modifier) }
                }
            }
        },
    ) { measurables, constraints ->
        val max = if (column) constraints.maxHeight else constraints.maxWidth
        val bounded = max != Constraints.Infinity
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val n = children.size
        val weights = FloatArray(n) { if (bounded) weight(children[it], !column).coerceAtLeast(0f) else 0f }
        val priorities = FloatArray(n) { priority(children[it], column) }
        val items = arrayOfNulls<Placeable>(n)
        fun main(index: Int): Int = items[index]?.let { if (column) it.height else it.width } ?: 0
        fun cross(index: Int): Int = items[index]?.let { if (column) it.width else it.height } ?: 0
        for (i in 0 until n) if (weights[i] == 0f) items[i] = measurables[i].measure(loose)
        val spacing = gap.roundToPx()
        val indices = retainedChildren(IntArray(n, ::main), priorities, max, spacing)
        val gaps = (indices.size - 1).coerceAtLeast(0) * spacing
        var remaining = max - gaps - indices.sumOf(::main)
        var weightLeft = indices.sumOf { weights[it].toDouble() }
        for (index in indices) {
            if (weights[index] <= 0f) continue
            val share = (remaining * (weights[index] / weightLeft)).toInt().coerceIn(0, remaining)
            val bounds = if (column) loose.copy(minHeight = share, maxHeight = share)
            else loose.copy(minWidth = share, maxWidth = share)
            items[index] = measurables[index].measure(bounds)
            remaining -= share
            weightLeft -= weights[index]
        }
        val length = indices.sumOf(::main) + gaps
        val breadth = indices.maxOfOrNull(::cross) ?: 0
        val width = constraints.constrainWidth(if (column) breadth else length)
        val height = constraints.constrainHeight(if (column) length else breadth)
        val sizes = IntArray(indices.size) { main(indices[it]) }
        val positions = IntArray(indices.size)
        if (column) with(down) { arrange(height, sizes, positions) }
        else with(across) { arrange(width, sizes, layoutDirection, positions) }
        layout(width, height) {
            indices.forEachIndexed { order, index ->
                val item = checkNotNull(items[index])
                val x = if (column) horizontal(node.horizontal).align(item.width, width, layoutDirection) else positions[order]
                val y = if (column) positions[order] else vertical(node.vertical).align(item.height, height)
                item.place(x, y)
            }
        }
    }
}

private fun Node.transitionIds(): Set<Int> = buildSet {
    fun visit(node: Node) {
        val id = node.transitionId
        if (id != null) add(id)
        if (node.layout != Layout.State && node.layout != Layout.FitBox) node.content.children.forEach(::visit)
    }
    visit(this@transitionIds)
}

internal val Node.transitionId: Int?
    get() = animationId.takeUnless { it == -1 || it == 0 }
        ?: content.animation?.id?.takeUnless { it == -1 || it == 0 }

internal class ElementTransition(
    private val shared: SharedTransitionScope,
    private val visibility: AnimatedVisibilityScope,
    private val spec: Attribute.Animation,
    private val root: Node,
    private val paired: Set<Int>,
) {
    @Composable
    fun decoration(renderer: Renderer, node: Node): Modifier {
        val id = node.transitionId
        val sharedBounds = if (id == null) Modifier else modifier(id)
        val own = node.content.animation ?: return sharedBounds
        if (own.id == 0 || own.enter <= 1 && own.exit <= 1 || id in paired) return sharedBounds
        if (node !== root && node.content.modifiers.any { it is Attribute.Visibility }) return sharedBounds
        val enter = remember(own) { own.enterTransition(branch = true) }
        val exit = remember(own) { own.exitTransition(branch = true) }
        val visual = renderer.visibilityDraw(node, own, visibility.transition)
        return with(visibility) { sharedBounds.animateEnterExit(enter, exit).then(visual) }
    }

    @Composable
    private fun modifier(id: Int): Modifier = with(shared) {
        Modifier.sharedBounds(
            rememberSharedContentState(id), visibility,
            boundsTransform = { _, _ -> tween(spec.motionMillis, easing = easing(spec.motionEasing)) },
        )
    }
}
