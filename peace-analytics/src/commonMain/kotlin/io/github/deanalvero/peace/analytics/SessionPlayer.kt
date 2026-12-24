package io.github.deanalvero.peace.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.ComposeCustomSupport
import io.github.deanalvero.peace.RcResolver
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.TypefaceResolver
import io.github.deanalvero.peace.analytics.internal.RecordedScreen
import io.github.deanalvero.peace.analytics.internal.ReplayTouch

public object SessionPlayerDefaults {
    public val TouchColor: Color = Color(0xfff47230)
}

@Composable
public fun SessionPlayer(
    state: SessionReplayState,
    modifier: Modifier = Modifier,
    customSupport: ComposeCustomSupport? = null,
    bitmapLoader: BitmapLoader? = null,
    typefaceResolver: TypefaceResolver? = null,
    rcResolver: RcResolver? = null,
    touchColor: Color = SessionPlayerDefaults.TouchColor
) {
    val segment = state.segment
    val environment = state.environment
    RecordedScreen(environment, "Session replay", modifier) {
        key(segment) {
            RemoteDocumentPlayer(
                state = segment.replay.state,
                modifier = Modifier.fillMaxSize(),
                bitmapLoader = bitmapLoader,
                typefaceResolver = typefaceResolver,
                customSupport = customSupport,
                rcResolver = rcResolver,
                darkTheme = environment.dark
            )
        }
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {}) {
            for (touch in state.touches) drawTouch(touch, touchColor)
        }
    }
}

private fun DrawScope.drawTouch(touch: ReplayTouch, color: Color) {
    val center = Offset(touch.x, touch.y)
    val radius = 18.dp.toPx() * (1.4f - 0.4f * touch.fade)
    val alpha = color.alpha * touch.fade
    drawCircle(color.copy(alpha = 0.3f * alpha), radius, center)
    drawCircle(color.copy(alpha = alpha), radius, center, style = Stroke(2.dp.toPx()))
}
