package io.github.deanalvero.peace.analytics.internal

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.deanalvero.peace.session.PlayerEnvironment
import kotlin.math.roundToInt

@Composable
internal fun RecordedScreen(
    environment: PlayerEnvironment,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!environment.isRenderable) return
    val density = remember(environment) { Density(environment.density, environment.fontScale) }
    val direction = if (environment.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    Box(
        modifier
            .fit(environment)
            .clipToBounds()
            .consumeWindowInsets(WindowInsets.safeContent)
            .clearAndSetSemantics { contentDescription = description }
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup()
    ) {
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
            content = content
        )
    }
}

private fun Modifier.fit(environment: PlayerEnvironment): Modifier = layout { measurable, constraints ->
    val scale = minOf(
        density / environment.density,
        constraints.maxWidth.toFloat() / environment.width,
        constraints.maxHeight.toFloat() / environment.height
    )
    val placeable = measurable.measure(Constraints.fixed(environment.width, environment.height))
    val width = (environment.width * scale).roundToInt()
    val height = (environment.height * scale).roundToInt()
    layout(width, height) {
        placeable.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}
