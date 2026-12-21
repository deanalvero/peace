package io.github.deanalvero.peace.internal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

internal class FloatFormula(val code: FloatProgram, val motion: Motion?) : Formula {
    override fun evaluate(values: Values): Float = code.evaluate(values)
}

internal class Motion(
    val spec: FiniteAnimationSpec<Float>,
    val initial: Float? = null,
    val wrap: Float? = null,
    val snap: Int = 0,
) {
    fun nearest(from: Float, target: Float): Float =
        if (wrap == null) target else target + wrap * round((from - target) / wrap)
}

internal fun easing(type: Int): Easing = when (type) {
    2 -> CubicBezierEasing(0.4f, 0.05f, 0.8f, 0.7f)
    3 -> CubicBezierEasing(0f, 0f, 0.2f, 0.95f)
    4 -> LinearEasing
    5 -> CubicBezierEasing(0.36f, 0f, 0.66f, -0.56f)
    6 -> CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    13 -> Easing { x ->
        fun bounce(offset: Float, base: Float) = 7.5625f * (x - offset) * (x - offset) + base
        when {
            x < 1f / 2.75f -> bounce(0f, 0f)
            x < 2f / 2.75f -> bounce(1.5f / 2.75f, 0.75f)
            x < 2.5f / 2.75f -> bounce(2.25f / 2.75f, 0.9375f)
            else -> bounce(2.625f / 2.75f, 0.984375f)
        }
    }
    14 -> Easing { x ->
        if (x == 0f || x == 1f) x else 1f + kotlin.math.exp(-6.93147f * x) * sin((x - 0.075f) * 20.94395f)
    }
    else -> FastOutSlowInEasing
}

internal fun Wire.motion(length: Int): Motion {
    val words = IntArray(count(length, 200)) { int() }
    fun parameter(index: Int): Float = words.getOrNull(index)?.let { Float.fromBits(it) }
        ?.takeIf(Float::isFinite) ?: fail("Missing or invalid animation parameter")
    val duration = parameter(0)
    if (duration == 0f && length >= 5) {
        val stiffness = parameter(1)
        val damping = parameter(2)
        val threshold = parameter(3)
        if (stiffness !in 0.001f..1e6f || damping !in 0f..1e5f || threshold < 0) fail("Invalid spring")
        return Motion(spring(damping / (2 * sqrt(stiffness)), stiffness, threshold.coerceAtLeast(0.00001f)))
    }
    if (duration !in 0f..3600f) fail("Invalid tween duration")
    val flags = words.getOrNull(1) ?: 1
    val count = flags ushr 16
    if (count > 0 && count + 2 > length) fail("Truncated easing curve")
    var index = 2 + count
    val initial = if (flags and 512 != 0) parameter(index++) else null
    val wrap = if (flags and 256 != 0) parameter(index) else null
    if (wrap != null && wrap <= 0f) fail("Invalid animation wrap")
    val curve = when (val type = flags and 255) {
        11 -> {
            if (count != 4 || parameter(2) !in 0f..1f || parameter(4) !in 0f..1f) fail("Invalid cubic easing")
            CubicBezierEasing(parameter(2), parameter(3), parameter(4), parameter(5))
        }
        12 -> {
            if (count < 2) fail("Insufficient spline points")
            val points = List(count) { parameter(it + 2) }
            Easing { value -> spline(points, value, false) }
        }
        in 0..6, 13, 14 -> easing(type)
        else -> fail("Unsupported easing $type")
    }
    return Motion(tween((duration * 1000).toInt(), easing = curve), initial, wrap, flags ushr 10 and 3)
}

@Composable
internal fun Playback.Animations() {
    for ((id, formula) in scene.definitions) {
        if (formula !is FloatFormula || formula.motion == null || data(id) !== formula) continue
        key(id) {
            val motion = formula.motion
            val target by remember(this, formula) { derivedStateOf { formula.evaluate(Values(this)) } }
            val animation = remember(this, formula) { Animatable(motion.initial ?: target) }
            DisposableEffect(this, animation) {
                animate(id, animation.asState())
                onDispose { animate(id, null) }
            }
            LaunchedEffect(animation, target) {
                val end = motion.nearest(animation.value, target)
                val snap = if (end < animation.value) 1 else 2
                if (motion.snap == snap) animation.snapTo(end) else animation.animateTo(end, motion.spec)
                if (motion.wrap != null) animation.snapTo(target)
            }
        }
    }
}

internal enum class Visibility { Visible, Invisible, Gone }

internal fun visibility(value: Int): Visibility = when {
    value == 1 || value >= 16 && value and 32 != 0 -> Visibility.Visible
    value == 0 || value >= 16 && value and 16 != 0 -> Visibility.Gone
    else -> Visibility.Invisible
}

internal fun Attribute.Animation.delay(entering: Boolean, motion: Boolean): Int {
    val sequence = if (entering) enterSequence else exitSequence
    return when {
        motion && sequence == 1 -> millis
        !motion && sequence == 2 -> motionMillis
        else -> 0
    }
}

private fun <T> Attribute.Animation.visual(entering: Boolean): FiniteAnimationSpec<T> {
    val delay = delay(entering, false)
    return if (millis == 0 && delay == 0) snap() else tween(millis, delay, easing(easing))
}

internal fun Attribute.Animation.enterTransition(branch: Boolean = false): EnterTransition {
    val visual = when (enter) {
        0, 1 -> if (branch) EnterTransition.None else fadeIn(visual(true))
        2, 3 -> slideInHorizontally(visual(true)) { if (enter == 2) -it else it }
        4, 5 -> slideInVertically(visual(true)) { if (enter == 4) -it else it }
        else -> EnterTransition.None
    }
    val delay = delay(true, true)
    if (branch || motionMillis == 0 && delay == 0) return visual
    return visual + expandIn(
        tween(motionMillis, delay, easing(motionEasing)), expandFrom = Alignment.TopStart, clip = false,
    )
}

internal fun Attribute.Animation.exitTransition(branch: Boolean = false): ExitTransition {
    val visual = when (exit) {
        0, 1 -> if (branch) ExitTransition.None else fadeOut(visual(false))
        2, 3 -> slideOutHorizontally(visual(false)) { if (exit == 2) -it else it }
        4, 5 -> slideOutVertically(visual(false)) { if (exit == 4) -it else it }
        else -> ExitTransition.None
    }
    val delay = delay(false, true)
    if (branch || motionMillis == 0 && delay == 0) return visual
    return visual + shrinkOut(
        tween(motionMillis, delay, easing(motionEasing)), shrinkTowards = Alignment.TopStart, clip = false,
    )
}

@Composable
internal fun Renderer.visibilityDraw(
    node: Node,
    spec: Attribute.Animation,
    transition: Transition<EnterExitState>,
): Modifier {
    val progress = transition.animateFloat(
        transitionSpec = { spec.visual(targetState == EnterExitState.Visible) },
        label = "Visibility progress",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    if (transition.currentState == transition.targetState) return Modifier
    val entering = transition.targetState == EnterExitState.Visible
    return when (if (entering) spec.enter else spec.exit) {
        6 -> Modifier.graphicsLayer {
            alpha = progress.value.coerceIn(0f, 1f)
            rotationZ = (1f - alpha) * if (entering) 360f else -360f
        }
        8 -> {
            val id = if (entering) spec.enterFunction else spec.exitFunction
            val function = player.scene.functions[id] ?: return Modifier
            customVisibility(node, function, entering, progress)
        }
        else -> Modifier
    }
}

@Composable
internal fun Renderer.AnimatedComponent(
    node: Node,
    spec: Attribute.Animation,
    state: Visibility,
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val visibility = updateTransition(state, label = "Component visibility")
    val opacity = visibility.animateFloat(
        transitionSpec = { spec.visual(targetState == Visibility.Visible) },
        label = "Component opacity",
    ) { if (it == Visibility.Visible) 1f else 0f }
    val invisible = visibility.currentState == Visibility.Invisible || state == Visibility.Invisible
    visibility.AnimatedVisibility(
        visible = { it != Visibility.Gone },
        modifier = modifier,
        enter = remember(spec) { spec.enterTransition() },
        exit = remember(spec) { spec.exitTransition() },
    ) {
        val drawing = visibilityDraw(node, spec, transition)
        val effect = if (invisible) drawing.graphicsLayer { alpha = opacity.value.coerceIn(0f, 1f) } else drawing
        content(if (state == Visibility.Visible) effect else effect.clearAndSetSemantics {})
    }
}
