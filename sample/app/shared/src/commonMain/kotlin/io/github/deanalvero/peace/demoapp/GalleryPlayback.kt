package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.deanalvero.peace.DiagnosticKind
import io.github.deanalvero.peace.PlayerDiagnostic
import io.github.deanalvero.peace.RemotePlayerHost
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.StateUpdater

internal class GalleryPlayback(
    private val item: GalleryItem,
    val player: RemotePlayerState,
    haptic: () -> Unit
) {
    var night by mutableStateOf<Boolean?>(if (item == Sample.Wayfinding) false else null)
        private set
    var status by mutableStateOf<String?>(null)
        private set
    private var checkedIn = false

    val customSupport = when (item) {
        is ImportedDocument -> galleryComponents
        is Sample -> when (item.integration) {
            Integration.Lookout -> lookoutComponents
            Integration.Fare -> fareComponents
            Integration.MaterialBar, Integration.Navigation -> navigationComponents
            else -> null
        }
    }

    val host: RemotePlayerHost = when (item) {
        Sample.Beacon -> BeaconHost()
        Sample.Chime -> ChimeHost(player)
        Sample.Contours -> ContourHost(player)
        else -> object : RemotePlayerHost {
            override fun haptic(type: Int) {
                if (item is Sample) haptic()
            }

            override fun diagnostic(event: PlayerDiagnostic) {
                if (item !is Sample || event.kind != DiagnosticKind.Message) status = event.message
            }
        }
    }

    fun action(id: Int, metadata: String?) {
        when {
            host is BeaconHost -> host.lux = id.toFloat()
            host is ContourHost -> host.control(id)
            item == Sample.Packing && id in 9010..9012 -> Unit
            item == Sample.Wayfinding && id == 9001 -> night = night != true
            item == Sample.Transit -> player.selectTransport(id)
            item == Sample.BarChart -> player.selectWeek(id)
            item == Sample.StationClock -> player.toggleClock()
            else -> status = "Action $id · $metadata"
        }
    }

    fun namedAction(name: String, value: Any?, state: StateUpdater) {
        if (item == Sample.Chime && name == "inspectNote") return
        if (item == Sample.Packing && name == "weigh" && value is FloatArray) {
            status = weightSummary(value)
        } else if (name == "checkIn") {
            checkedIn = !checkedIn
            state.setUserLocalString("label", if (checkedIn) "Checked in" else "Check in")
        } else {
            status = "Action $name"
        }
    }
}
