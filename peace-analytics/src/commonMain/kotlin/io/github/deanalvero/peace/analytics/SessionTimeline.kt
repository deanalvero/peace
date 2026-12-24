package io.github.deanalvero.peace.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Duration

private val EdgePadding = 12.dp

@Composable
internal fun SessionTimeline(state: SessionReplayState, colors: SessionControlsColors, modifier: Modifier = Modifier) {
    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth()
                .height(48.dp)
                .semantics {
                    contentDescription = "Timeline"
                    stateDescription = "${state.position.label} of ${state.duration.label}"
                    progressBarRangeInfo = ProgressBarRangeInfo(state.fraction, 0f..1f)
                    setProgress {
                        state.seekToFraction(it)
                        true
                    }
                }
                .focusable()
                .pointerInput(state) { scrub(state) }
        ) {
            drawTimeline(state, colors)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = EdgePadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val style = TextStyle(color = colors.content, fontSize = 12.sp, fontFeatureSettings = "tnum")
            BasicText("${state.position.label} / ${state.duration.label}${state.rateLabel}", Modifier.widthIn(min = 88.dp), style)
            MarkerLegend(colors, style)
        }
    }
}

@Composable
private fun MarkerLegend(colors: SessionControlsColors, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((kind, label) in Legend) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(10.dp).marker(kind, colors.content))
                BasicText(label, style = style)
            }
        }
    }
}

private val Legend = listOf(
    ReplayMarkerKind.Tap to "Tap",
    ReplayMarkerKind.Scroll to "Scroll",
    ReplayMarkerKind.Navigation to "Screen"
)

internal fun Modifier.marker(kind: ReplayMarkerKind, color: Color): Modifier = drawBehind { drawMarker(kind, center, color) }

private fun DrawScope.drawTimeline(state: SessionReplayState, colors: SessionControlsColors) {
    val start = EdgePadding.toPx()
    val width = size.width - start * 2
    val y = size.height * 0.68f
    val stroke = 4.dp.toPx()
    val played = start + width * state.fraction
    drawLine(colors.track, Offset(start, y), Offset(start + width, y), stroke)
    drawLine(colors.accent, Offset(start, y), Offset(played, y), stroke)
    for (marker in state.markers) {
        val x = start + width * (marker.position.inWholeMilliseconds / state.durationMillis)
        drawMarker(marker.kind, Offset(x, size.height * 0.34f), colors.content)
    }
    drawCircle(colors.accent, 8.dp.toPx(), Offset(played, y))
}

private fun DrawScope.drawMarker(kind: ReplayMarkerKind, center: Offset, color: Color) {
    fun bar(width: Float, height: Float) = drawRoundRect(
        color, center - Offset(width / 2, height / 2), Size(width, height), CornerRadius(1.dp.toPx())
    )
    when (kind) {
        ReplayMarkerKind.Tap -> drawCircle(color, 3.dp.toPx(), center)
        ReplayMarkerKind.Scroll -> bar(8.dp.toPx(), 2.dp.toPx())
        ReplayMarkerKind.Navigation -> bar(2.dp.toPx(), 10.dp.toPx())
        ReplayMarkerKind.Opened -> Unit
    }
}

private suspend fun PointerInputScope.scrub(state: SessionReplayState) {
    fun seek(x: Float) {
        val start = EdgePadding.toPx()
        state.seekToFraction((x - start) / (size.width - start * 2))
    }
    awaitEachGesture {
        val down = awaitFirstDown()
        val resume = state.status == ReplayStatus.Playing
        state.pause()
        seek(down.position.x)
        down.consume()
        horizontalDrag(down.id) { change ->
            seek(change.position.x)
            change.consume()
        }
        if (resume) state.play()
    }
}

private val SessionReplayState.durationMillis: Float get() = duration.inWholeMilliseconds.coerceAtLeast(1).toFloat()

private val SessionReplayState.fraction: Float get() = (position.inWholeMilliseconds / durationMillis).coerceIn(0f, 1f)

private fun SessionReplayState.seekToFraction(fraction: Float) = seekTo(duration * fraction.coerceIn(0f, 1f).toDouble())

private val SessionReplayState.rateLabel: String
    get() = when (status) {
        ReplayStatus.Rewinding -> "  −${rate.label}×"
        ReplayStatus.FastForwarding -> "  ${rate.label}×"
        else -> ""
    }

private val Duration.label: String
    get() = toComponents { minutes, seconds, _ -> "$minutes:${seconds.toString().padStart(2, '0')}" }
