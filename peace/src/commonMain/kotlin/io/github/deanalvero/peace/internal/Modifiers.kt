package io.github.deanalvero.peace.internal

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

@Composable
internal fun Renderer.attributes(
    base: Modifier,
    group: Group,
    visible: Boolean,
    custom: Boolean = false,
    delegatesClick: Boolean = false
): Modifier {
    val modifiers = group.modifiers
    val enabled = !probe && interactive && visible && modifiers.none { it is Attribute.Semantics && !it.enabled }
    val clicks = if (delegatesClick || probe) emptyList() else {
        modifiers.filterIsInstance<Attribute.Click>().filter { player.acceptsClick(it.trigger) }
    }
    val ripple = if (enabled && !delegatesClick && Attribute.Ripple in modifiers) remember { MutableInteractionSource() } else null
    fun dispatch(trigger: Int) {
        clicks.forEach { if (it.trigger == trigger) player.dispatch(it.actions, callbacks.value) }
    }
    val activate = { dispatch(0) }
    var result = if (visible) base else base.clearAndSetSemantics {}.graphicsLayer { alpha = 0f }
    if (enabled) result = result.then(eventHandlers(group))
    var attached = false
    var leftPadding = 0
    var topPadding = 0
    for (item in modifiers) {
        result = result.inspectAttribute(player, item)
        result = when (item) {
            Attribute.ContentDrawing -> if (!attached && group.canvas != null) {
                attached = true
                result.then(drawContentModifier(group.canvas, leftPadding, topPadding))
            } else result
            is Attribute.Compute -> result.then(computedBounds(item))
            Attribute.Ripple -> if (ripple == null) result else result.indication(ripple, LocalIndication.current)
            is Attribute.Size -> if (custom && item.type in 4..5) result else result.then(size(item))
            is Attribute.Bounds -> result.then(bounds(item))
            is Attribute.Padding -> {
                val (left, top, right, bottom) = item.edges.map { dimension(it).coerceAtLeast(0.dp) }
                if (!attached) with(density) {
                    leftPadding += left.roundToPx()
                    topPadding += top.roundToPx()
                }
                result.absolutePadding(left, top, right, bottom)
            }
            is Attribute.Offset -> result.absoluteOffset {
                IntOffset(dimension(item.x).roundToPx(), dimension(item.y).roundToPx())
            }
            is Attribute.ZIndex -> result.zIndex(player.number(item.z))
            is Attribute.Visibility, is Attribute.AlignBy, is Attribute.Drag,
            is PropertyOp, is Attribute.Touch, is Attribute.Animation, is Attribute.Priority -> result
            is Attribute.Marquee -> if (probe || reduceMotion || item.velocity == 0f) result else result.basicMarquee(
                iterations = item.iterations,
                animationMode = if (item.focused) MarqueeAnimationMode.WhileFocused else MarqueeAnimationMode.Immediately,
                repeatDelayMillis = item.repeat,
                initialDelayMillis = item.initial,
                spacing = MarqueeSpacing(dimension(item.spacing).coerceAtLeast(0.dp)),
                velocity = item.velocity.dp
            )
            is Attribute.PathClip -> result.clip(object : Shape {
                override fun createOutline(
                    size: androidx.compose.ui.geometry.Size,
                    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                    density: androidx.compose.ui.unit.Density
                ): Outline = Outline.Generic(player.path(item.id) ?: androidx.compose.ui.graphics.Path())
            })
            is Attribute.Graphics -> result.then(layer(item))
            is Attribute.Clip -> {
                val corners = item.radii?.map { dimension(it).coerceAtLeast(0.dp) }
                val shape = if (corners == null) RectangleShape else {
                    RoundedCornerShape(corners[0], corners[1], corners[3], corners[2])
                }
                result.clip(shape)
            }
            is Attribute.Surface -> {
                val shape = when (item.shape) {
                    1 -> CircleShape
                    2 -> RoundedCornerShape(dimension(item.radius).coerceAtLeast(0.dp))
                    else -> RectangleShape
                }
                when {
                    item.stroke != null -> result.border(dimension(item.stroke).coerceAtLeast(0.dp), color(item.color), shape)
                    item.color.id == null && item.color.rgba.none { it.variable != null } -> result.background(color(item.color), shape)
                    else -> result.drawWithCache {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        onDrawBehind { drawOutline(outline, color(item.color)) }
                    }
                }
            }
            is Attribute.Scroll -> result.then(scrolling(item))
            is Attribute.Click -> if (item === clicks.firstOrNull()) {
                val semantics = modifiers.filterIsInstance<Attribute.Semantics>().lastOrNull()
                result.combinedClickable(
                    interactionSource = ripple,
                    indication = if (ripple == null) LocalIndication.current else null,
                    enabled = enabled,
                    role = roleOf(semantics?.role) ?: Role.Button,
                    onLongClick = if (clicks.any { it.trigger == 1 }) ({ dispatch(1) }) else null,
                    onDoubleClick = if (clicks.any { it.trigger == 2 }) ({ dispatch(2) }) else null,
                    onClick = activate
                )
            } else result
            is Attribute.Semantics -> if (probe) result else {
                val properties: SemanticsPropertyReceiver.() -> Unit = {
                    player.text(item.description)?.let { contentDescription = it }
                    player.text(item.state)?.let { stateDescription = it }
                    player.text(item.text)?.let { text = AnnotatedString(it) }
                    roleOf(item.role)?.let { role = it }
                    if (!enabled) disabled()
                    if (enabled && clicks.any { it.trigger == 0 } && (item.mode == 1 || item.clickable)) {
                        onClick {
                            activate()
                            true
                        }
                    }
                }
                if (item.mode == 1 && !delegatesClick) result.clearAndSetSemantics(properties)
                else result.semantics(mergeDescendants = item.mode == 2, properties = properties)
            }
        }
    }
    if (!attached && group.canvas != null) {
        result = result.then(drawContentModifier(group.canvas, leftPadding, topPadding))
    }
    return if (enabled) result.then(gestures(group, ripple.takeIf { clicks.isEmpty() })) else result
}

internal fun roleOf(value: Int?): Role? = when (value) {
    0 -> Role.Button
    1 -> Role.Checkbox
    2 -> Role.Switch
    3 -> Role.RadioButton
    4 -> Role.Tab
    5 -> Role.Image
    6 -> Role.DropdownList
    7, 8 -> Role.Button
    else -> null
}

private fun Renderer.color(spec: ColorSpec): Color {
    if (spec.id != null) return Color(player.int(spec.id))
    val (r, g, b, a) = spec.rgba.map { player.number(it).coerceIn(0f, 1f) }
    return Color(r, g, b, a)
}

private fun Renderer.size(item: Attribute.Size): Modifier {
    val width = item.width
    if (item.value.variable != null && (item.type in 0..1 || item.type in 6..8)) {
        return Modifier.layout { measurable, constraints ->
            val exact = item.type == 0 || item.type == 6
            val bounded = if (width) constraints.hasBoundedWidth else constraints.hasBoundedHeight
            val bounds = if (!exact && !bounded) constraints else {
                val size = if (exact) {
                    val dp = item.type == 6 || player.scene.header.densityMode == 2
                    dimension(item.value, dp).roundToPx()
                } else {
                    val maximum = if (width) constraints.maxWidth else constraints.maxHeight
                    (player.number(item.value, 1f).coerceIn(0f, 1f) * maximum).roundToInt()
                }
                if (width) {
                    val pixels = constraints.constrainWidth(size)
                    constraints.copy(minWidth = pixels, maxWidth = pixels)
                } else {
                    val pixels = constraints.constrainHeight(size)
                    constraints.copy(minHeight = pixels, maxHeight = pixels)
                }
            }
            val child = measurable.measure(bounds)
            layout(child.width, child.height) { child.place(0, 0) }
        }
    }
    return when (item.type) {
        0, 6 -> {
            val inDp = item.type == 6 || player.scene.header.densityMode == 2
            val value = dimension(item.value, inDp).coerceAtLeast(0.dp)
            if (width) Modifier.width(value) else Modifier.height(value)
        }
        1, 7, 8 -> {
            val fraction = player.number(item.value, 1f).coerceIn(0f, 1f)
            if (width) Modifier.fillMaxWidth(fraction) else Modifier.fillMaxHeight(fraction)
        }
        4, 5 -> {
            val intrinsic = if (item.type == 4) IntrinsicSize.Min else IntrinsicSize.Max
            if (width) Modifier.width(intrinsic) else Modifier.height(intrinsic)
        }
        else -> Modifier
    }
}

private fun Renderer.bounds(item: Attribute.Bounds): Modifier {
    fun resolve(value: Scalar): Dp = if (player.number(value) < 0) Dp.Unspecified
    else dimension(value, player.scene.header.densityMode != 1)

    val min = resolve(item.min)
    val max = resolve(item.max)
    return when (item.type) {
        0 -> Modifier.widthIn(min, max)
        1 -> Modifier.heightIn(min, max)
        2 -> Modifier.requiredWidthIn(min, max)
        else -> Modifier.requiredHeightIn(min, max)
    }
}

internal fun Scene.animateLayerValue(id: Int): Boolean {
    val visited = mutableSetOf<Int>()
    fun continuous(key: Int): Boolean {
        if (key <= 35 || key in scrollVariables || visited.size >= 512 || measurements.any { it.id == key }) return true
        if (!visited.add(key)) return false
        return when (val source = definitions[key]) {
            is FloatFormula -> source.motion != null || source.code.hasContinuousInput(::continuous)
            is Scalar -> source.variable?.let(::continuous) ?: false
            is Int, is Float, null -> false
            else -> true
        }
    }
    return !continuous(id)
}

@Composable
private fun Renderer.layer(layer: Attribute.Graphics): Modifier {
    val fields = layer.properties
    val integers = layer.integers
    val animated = mutableMapOf<Int, State<Float>>()
    if (!probe && !host.reduceMotion && !player.manual) {
        for ((index, scalar) in fields) {
            val id = scalar.variable ?: continue
            if (id <= 35 || index > 12 || index == 9) continue
            val animate = remember(player, id) { player.scene.animateLayerValue(id) }
            if (animate) key(index, id) {
                animated[index] = animateFloatAsState(player.number(scalar), tween(300, easing = easing(1)))
            }
        }
    }
    return Modifier.graphicsLayer {
        fun field(key: Int, default: Float = 0f): Float = animated[key]?.value
            ?: fields[key]?.let { player.number(it, default) } ?: integers[key]?.toFloat() ?: default
        fun code(key: Int): Int = integers[key] ?: field(key).toInt()
        scaleX = field(0, 1f)
        scaleY = field(1, 1f)
        rotationX = field(2)
        rotationY = field(3)
        rotationZ = field(4)
        transformOrigin = TransformOrigin(field(5), field(6))
        translationX = field(7)
        translationY = field(8)
        shadowElevation = field(10).coerceAtLeast(0f)
        alpha = field(11, 1f).coerceIn(0f, 1f)
        cameraDistance = field(12, 8f).coerceAtLeast(0.01f)
        compositingStrategy = when (code(13)) {
            1 -> CompositingStrategy.Offscreen
            2 -> CompositingStrategy.ModulateAlpha
            else -> CompositingStrategy.Auto
        }
        if (code(14) != 0) spotShadowColor = Color(player.int(code(14), Color.Black.toArgb()))
        if (code(15) != 0) ambientShadowColor = Color(player.int(code(15), Color.Black.toArgb()))
        val rx = field(17).coerceIn(0f, 512f)
        val ry = field(18).coerceIn(0f, 512f)
        if (rx > 0f || ry > 0f) {
            val tile = when (code(19)) {
                1 -> TileMode.Repeated
                2 -> TileMode.Mirror
                3 -> TileMode.Decal
                else -> TileMode.Clamp
            }
            renderEffect = BlurEffect(rx, ry, tile).takeIf { it.isSupported() }
        }
        shape = when (code(20)) {
            1 -> RoundedCornerShape(field(21).coerceIn(0f, 8192f))
            2 -> CircleShape
            else -> RectangleShape
        }
    }
}
