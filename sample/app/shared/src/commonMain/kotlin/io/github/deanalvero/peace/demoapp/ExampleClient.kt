package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Integration(val requirement: String, val official: String? = null) {
    None("No client code needed."),
    Ticket("Handle the checkIn named action and update USER:label. Haptics are optional."),
    Divider("No client code needed for players with standalone touch expressions.",
        "The app forwards drags to the divider because alpha25 does not register standalone touch expressions."),
    Fare("Register the travellers custom component, return the passenger count and resolve sample:coach to the ticket class document."),
    Lookout(
        "Register ${LookoutComponents.Photo} and ${LookoutComponents.Like} to display the document’s images, caption and like count.",
        "The app renders both controls and forwards taps to the document with performClick."
    ),
    MaterialBar(
        "Register peaceComponents() with the player. The document handles the actions without a navigation controller.",
        "The comparison uses the embedded AndroidX Compose player with the same Material components."
    ),
    Navigation(
        "Register peaceComponents() with the player. The current route is available as USER:route.",
        "The comparison uses the embedded AndroidX Compose player with the same Material components."
    ),
    Week("Handle click areas 0 and 1 and supply the selected week’s riders array and week index."),
    Cursor("No client code needed for players that dispatch pointer events.",
        "The app forwards pointer positions to the chart’s event handlers."),
    Clock("Handle click area 1 to pause or resume the player clock and update USER:button."),
    Seal("No client callbacks needed. Enable circular text when opening this trusted example.",
        "AndroidX alpha25 excludes circular text (57) from this profile."),
    Theme("Handle action 9001 and switch the document between light and dark themes."),
    Signal("No client code needed for players with multi-click and keyboard input.",
        "The app forwards single taps, double taps, long presses and arrow keys to AndroidX Core."),
    Transport("Handle click areas 0–2 by setting property 7 on the root. Haptics are optional.",
        "AndroidX alpha25 cannot decode property listeners (98)."),
    Luggage("Handle the weigh named action to display the weight array and total outside the document.",
        "The app also handles actions 9010–9012 to update the dynamic list on alpha25."),
    Sensor("Supply the light sensor and handle the three lux buttons. Peace uses a trusted shader adapter for the glow.",
        "The app supplies simulated lux readings. Shader rendering depends on the official player."),
    Map("Handle click areas 1–3 and pinch or twist gestures to update USER:scale and USER:heading."),
    Sound("Handle sound requests and write the frequency, channel and byte count to USER:request. This gallery is silent.",
        "The app handles inspectNote and uses the embedded WAV data for the readout."),
    Geometry("No client code needed on a player with 3D support.",
        "The alpha25 Compose canvas skips the 3D geometry.");

    val usesMaterialComponents: Boolean get() = this == MaterialBar || this == Navigation
}

internal val Sample.integration: Integration
    get() = when (this) {
        Sample.Pass -> Integration.Ticket
        Sample.Light -> Integration.Divider
        Sample.Fares -> Integration.Fare
        Sample.Lookout -> Integration.Lookout
        Sample.TopBar, Sample.BottomBar -> Integration.MaterialBar
        Sample.Timetable, Sample.IslandGuide, Sample.TicketOffice -> Integration.Navigation
        Sample.BarChart -> Integration.Week
        Sample.LineChart -> Integration.Cursor
        Sample.StationClock -> Integration.Clock
        Sample.Postmark -> Integration.Seal
        Sample.Wayfinding -> Integration.Theme
        Sample.Semaphore -> Integration.Signal
        Sample.Transit -> Integration.Transport
        Sample.Packing -> Integration.Luggage
        Sample.Beacon -> Integration.Sensor
        Sample.Contours -> Integration.Map
        Sample.Chime -> Integration.Sound
        Sample.Crystal, Sample.Planet -> Integration.Geometry
        Sample.Orbit, Sample.FareTable, Sample.LuggageTag, Sample.Tide, Sample.Snowfall,
        Sample.Journey, Sample.Postcard, Sample.Charge, Sample.Signals, Sample.Sunset,
        Sample.Board, Sample.Lettering, Sample.Peaks, Sample.Stamps, Sample.Tiles, Sample.Trail -> Integration.None
    }

class ExampleClient internal constructor(val integration: Integration) {
    var status by mutableStateOf<String?>(null)
        private set

    fun showWeights(weights: FloatArray) {
        status = weightSummary(weights)
    }

    fun riders(index: Int): FloatArray? = weeks.getOrNull(index)?.copyOf()
}

internal fun weightSummary(weights: FloatArray): String {
    val pieces = weights.count { it > 0f }
    return "Last weighing · $pieces of ${weights.size} packed · ${weights.sum().toInt()} kg"
}
