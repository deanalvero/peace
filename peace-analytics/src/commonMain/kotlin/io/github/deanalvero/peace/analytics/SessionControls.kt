package io.github.deanalvero.peace.analytics

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.deanalvero.peace.analytics.internal.ReplayIcons
import kotlin.time.Duration.Companion.seconds

@Immutable
public data class SessionControlsColors(
    val content: Color,
    val accent: Color,
    val track: Color
)

public object SessionControlsDefaults {
    public fun colors(
        content: Color = Color(0xff1d1d1b),
        accent: Color = Color(0xfff47230),
        track: Color = Color(0xffd9d8d2)
    ): SessionControlsColors = SessionControlsColors(content, accent, track)
}

private val SkipStep = 10.seconds
private val Speeds = listOf(0.5f, 1f, 1.5f, 2f)
private val Rates = listOf(2f, 4f, 8f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun SessionControls(
    state: SessionReplayState,
    modifier: Modifier = Modifier,
    colors: SessionControlsColors = SessionControlsDefaults.colors()
) {
    Column(modifier.onKeyEvent { state.handleKey(it) }, horizontalAlignment = Alignment.CenterHorizontally) {
        SessionTimeline(state, colors, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconControl(ReplayIcons.Stop, "Stop", colors.content, onClick = state::stop)
            TextControl("−10 s", "Back 10 seconds", colors.content) { state.skip(-SkipStep) }
            IconControl(ReplayIcons.Rewind, "Rewind", state.tint(ReplayStatus.Rewinding, colors), onClick = state::cycleRewind)
            if (state.isMoving) {
                IconControl(ReplayIcons.Pause, "Pause", colors.content, large = true, onClick = state::pause)
            } else {
                IconControl(ReplayIcons.Play, "Play", colors.content, large = true, onClick = state::play)
            }
            IconControl(
                ReplayIcons.FastForward, "Fast forward", state.tint(ReplayStatus.FastForwarding, colors),
                onClick = state::cycleFastForward
            )
            TextControl("+10 s", "Forward 10 seconds", colors.content) { state.skip(SkipStep) }
        }
        FlowRow(
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            IconControl(ReplayIcons.PreviousEvent, "Previous event", colors.content, onClick = state::previousEvent)
            IconControl(ReplayIcons.NextEvent, "Next event", colors.content, onClick = state::nextEvent)
            TextControl("${state.speed.label}×", "Speed ${state.speed.label}×", colors.content, onClick = state::cycleSpeed)
            ToggleControl("Skip idle", state.skipIdle, colors) { state.skipIdle = it }
            ToggleControl("Loop", state.loop, colors) { state.loop = it }
        }
    }
}

@Composable
private fun IconControl(
    icon: ImageVector,
    label: String,
    tint: Color,
    large: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(if (large) 56.dp else 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Image(icon, contentDescription = null, Modifier.size(if (large) 36.dp else 26.dp), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
private fun TextControl(text: String, label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text, Modifier.padding(horizontal = 8.dp),
            TextStyle(color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
private fun ToggleControl(text: String, checked: Boolean, colors: SessionControlsColors, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp)
            .clip(CircleShape)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Spacer(Modifier.size(10.dp).marker(ReplayMarkerKind.Tap, if (checked) colors.accent else colors.track))
        BasicText(text, style = TextStyle(color = colors.content, fontSize = 14.sp))
    }
}

internal val Float.label: String get() = if (this % 1f == 0f) toInt().toString() else toString()

private fun SessionReplayState.tint(status: ReplayStatus, colors: SessionControlsColors): Color =
    if (this.status == status) colors.accent else colors.content

private fun <T> List<T>.after(item: T): T = this[(indexOf(item) + 1) % size]

private fun SessionReplayState.cycleSpeed() {
    speed = Speeds.after(speed)
}

private fun SessionReplayState.cycleRewind() =
    rewind(if (status == ReplayStatus.Rewinding) Rates.after(rate) else Rates.first())

private fun SessionReplayState.cycleFastForward() =
    fastForward(if (status == ReplayStatus.FastForwarding) Rates.after(rate) else Rates.first())

private fun SessionReplayState.handleKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    when (event.key) {
        Key.Spacebar -> if (isMoving) pause() else play()
        Key.MoveHome -> stop()
        Key.J -> cycleRewind()
        Key.L -> cycleFastForward()
        Key.DirectionLeft -> skip(-SkipStep)
        Key.DirectionRight -> skip(SkipStep)
        Key.Comma -> previousEvent()
        Key.Period -> nextEvent()
        else -> return false
    }
    return true
}
