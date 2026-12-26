package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.RemoteSensor
import io.github.deanalvero.peace.RemoteShader
import io.github.deanalvero.peace.StateUpdater

internal fun RemotePlayerState.selectWeek(index: Int) {
    if (index !in weeks.indices) return
    edit {
        floatArrayState("riders").value = weeks[index]
        intState("week").value = index
    }
}

internal class BeaconHost : RemotePlayerHost {
    override val trustedContent = true
    var lux by mutableFloatStateOf(100f)

    override fun sensor(sensor: RemoteSensor): Float? = if (sensor == RemoteSensor.Light) lux else null

    override fun shader(shader: RemoteShader): Brush? {
        if (shader.source != glow) return null
        val radius = shader.floats["radius"]?.singleOrNull() ?: return null
        return Brush.radialGradient(
            listOf(Color(0xffffcc59), Color(0x00ffcc59)),
            center = Offset(172f, 85f),
            radius = radius.coerceIn(1f, 110f)
        )
    }
}

internal class ChimeHost(private val player: RemotePlayerState) : RemotePlayerHost {
    override fun sound(id: Int, data: ByteArray, left: Float, right: Float, rate: Float, parameters: List<Float>) {
        val hz = parameters.singleOrNull()?.toInt() ?: return
        val channel = when {
            left > right -> "left"
            right > left -> "right"
            else -> "centre"
        }
        player.stringState("request").value = "$hz Hz   /   $channel   /   ${data.size} B"
    }
}

internal class ContourHost(private val player: RemotePlayerState) : RemotePlayerHost {
    override val observeTransforms = true

    fun adjust(zoom: Float, rotation: Float) {
        player.edit {
            val scale = floatState("scale")
            val heading = floatState("heading")
            scale.value = (scale.value * zoom).coerceIn(0.6f, 3f)
            heading.value = (heading.value + rotation) % 360f
        }
    }

    override fun transform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float, state: StateUpdater) {
        adjust(zoom, rotation)
    }

    fun control(id: Int) {
        when (id) {
            1 -> adjust(0.8f, 0f)
            2 -> adjust(1.25f, 0f)
            3 -> adjust(1f, 30f)
        }
    }
}

internal fun RemotePlayerState.toggleClock() {
    val button = stringState("button")
    if (button.value == "Pause") {
        updateTime(clock.now())
        button.value = "Resume"
    } else {
        resumeClock()
        button.value = "Pause"
    }
}

internal fun RemotePlayerState.selectTransport(index: Int) {
    if (index in 0..2) setProperty(0, modeKey, index)
}
