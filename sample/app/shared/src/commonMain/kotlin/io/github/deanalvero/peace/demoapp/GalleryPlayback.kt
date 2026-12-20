package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.deanalvero.peace.PlayerDiagnostic
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.StateUpdater

internal class GalleryPlayback(
    private val item: GalleryItem,
    val player: RemotePlayerState,
    haptic: () -> Unit,
) {
    var night by mutableStateOf<Boolean?>(if (item == Sample.Wayfinding) false else null)
        private set
    var status by mutableStateOf<String?>(null)
        private set
    private var checkedIn = false

    val host: RemotePlayerHost = when (item) {
        Sample.Beacon -> BeaconHost()
        Sample.Chime -> ChimeHost(player)
        Sample.Contours -> ContourHost(player)
        else -> object : RemotePlayerHost {
            override fun haptic(type: Int) {
                if (item is Sample) haptic()
            }

            override fun diagnostic(event: PlayerDiagnostic) {
                status = event.message
            }
        }
    }

    fun action(id: Int, metadata: String?) {
        when {
            host is BeaconHost -> host.lux = id.toFloat()
            host is ContourHost -> host.control(id)
            item == Sample.Wayfinding -> night = night != true
            item == Sample.Transit -> player.selectTransport(id)
            item == Sample.BarChart -> player.selectWeek(id)
            item == Sample.StationClock -> player.toggleClock()
            else -> status = "Action $id · $metadata"
        }
    }

    fun namedAction(name: String, value: Any?, state: StateUpdater) {
        if (item == Sample.Packing && name == "weigh" && value is FloatArray) {
            val pieces = value.count { it > 0f }
            status = "Last weighing · $pieces of ${value.size} packed · ${value.sum().toInt()} kg"
        } else if (name == "checkIn") {
            checkedIn = !checkedIn
            state.setUserLocalString("label", if (checkedIn) "Checked in" else null)
        } else {
            status = "Action $name"
        }
    }
}
