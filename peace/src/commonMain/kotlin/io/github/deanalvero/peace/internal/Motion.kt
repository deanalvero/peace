package io.github.deanalvero.peace.internal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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

@Composable
internal fun Attribute.Animation.Transition(visible: Boolean, content: @Composable () -> Unit) {
    val curve = easing(easing)
    val enterTransition = when (enter) {
        2, 3 -> slideInHorizontally(tween(millis, easing = curve)) { if (enter == 2) it else -it }
        4, 5 -> slideInVertically(tween(millis, easing = curve)) { if (enter == 4) it else -it }
        7 -> scaleIn(tween(millis, easing = curve)) + fadeIn(tween(millis, easing = curve))
        else -> fadeIn(tween(millis, easing = curve))
    }
    val exitTransition = when (exit) {
        2, 3 -> slideOutHorizontally(tween(millis, easing = curve)) { if (exit == 2) -it else it }
        4, 5 -> slideOutVertically(tween(millis, easing = curve)) { if (exit == 4) -it else it }
        7 -> scaleOut(tween(millis, easing = curve)) + fadeOut(tween(millis, easing = curve))
        else -> fadeOut(tween(millis, easing = curve))
    }
    AnimatedVisibility(visible, enter = enterTransition, exit = exitTransition) {
        if (enter == 6 || exit == 6) {
            val angle by transition.animateFloat(transitionSpec = { tween(millis, easing = curve) }) {
                when (it) {
                    EnterExitState.PreEnter -> if (enter == 6) -90f else 0f
                    EnterExitState.PostExit -> if (exit == 6) 90f else 0f
                    EnterExitState.Visible -> 0f
                }
            }
            Box(Modifier.graphicsLayer { rotationZ = angle }) { content() }
        } else content()
    }
}
