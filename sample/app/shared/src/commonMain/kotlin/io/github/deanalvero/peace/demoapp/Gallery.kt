package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.graphics.Color
import io.github.deanalvero.peace.CoreDocument

internal enum class Sample(
    override val title: String,
    override val feature: String,
    val hint: String,
    val accent: Color,
    val generate: suspend () -> ByteArray
) : GalleryItem {
    Pass("Rail pass", "Actions and state", "Tap Check in to update the ticket through a named action.", Color(0xfff8d7a3), ::railPass),
    Light("Day and night", "Images and gestures", "Drag the divider to reveal one of two embedded images.", Color(0xffc1d7fc), ::light),
    Orbit("Orbit", "Matrix animation", "A rotation and translation move the planet around the sun every eight seconds.", Color(0xffcbc8f2), ::orbit),
    TopBar("Top app bar", "Title and action slots", "Tap Save to bookmark the route. The action and the heading update together.", Color(0xffcbc8f2), ::topBar),
    BottomBar("Navigation bar", "Selection without a controller", "Choose a stop. The bar uses a text property to track your selection.", Color(0xfff8d7a3), ::bottomBar),
    Fares("Fares", "Custom passenger counter", "Change the passenger count or class. The child documents update the total.", Color(0xffb9e1cc), ::fares),
    Lookout("Lookout", "Custom plugins and images", "Tap the view to change it, or like it. The app draws both controls with Material and reads the pictures from the document.", Color(0xffc1d7fc), ::lookout),
    Timetable("Rail timetable", "Scaffold and navigation bar", "Switch between departures, arrivals and the platform guide.", Color(0xfff8d7a3), ::timetable),
    IslandGuide("Island guide", "Adaptive navigation", "Choose a place and resize the window. At 600 × 480 dp or larger the bar becomes a rail.", Color(0xffc1d7fc), ::islandGuide),
    TicketOffice("Ticket office", "Navigation and Back", "Open your seat, check the baggage rules and use Back to retrace your steps.", Color(0xffb9e1cc), ::ticketOffice),
    BarChart("Bar chart", "Named arrays and totals", "Switch weeks to update all seven bars and the total in one state edit. Orange marks weekends.", Color(0xfff8d7a3), ::barChart),
    LineChart("Line chart", "Pointer events and lookups", "Tap or drag along the route to inspect each station’s elevation.", Color(0xffb9e1cc), ::lineChart),
    FareTable("Fare table", "Sortable columns", "Tap a column heading to sort, then tap it again to reverse the order.", Color(0xffc1d7fc), ::fareTable),
    LuggageTag("Luggage tag", "Text input and transforms", "Edit the station name. The tag shows its first three letters, the full name in capitals and a live character count.", Color(0xfff8d7a3), ::luggageTag),
    StationClock("Station clock", "Live and manual time", "Pause the local clock, then resume it to catch up with the device time.", Color(0xffc1d7fc), ::stationClock),
    Postmark("Polar postmark", "Circular text and arcs", "The upper and lower inscriptions follow opposite directions around the seal. This example opts into circular text.", Color(0xffffc7ad), ::postmark),
    Wayfinding("Wayfinding", "Flow layout and themes", "Tap Day / Night to switch the palette. The heading fits its space, facility signs wrap and the announcement scrolls.", Color(0xffc7e3ae), ::wayfinding),
    Semaphore("Semaphore", "Gestures and graphics layers", "Tap for clear, double tap for caution or hold to stop. With keyboard focus, use Right for clear and Left for stop.", Color(0xffffc7ad), ::semaphore),
    Tide("Changing tide", "Path interpolation and clipping", "The lettering follows a blended curve. A second wave and the sun’s reflection are clipped to the moving waterline.", Color(0xfff8d7a3), ::tide),
    Snowfall("Snowfall", "Meshes and particles", "A colour mesh paints the sky. Each flake falls at a speed set by its size and the time since the previous frame.", Color(0xffc1d7fc), ::snowfall),
    Crystal("Quartz", "3D geometry and lighting", "An orthographic camera looks at twelve rotating triangles. The faces change colour as they turn under a light.", Color(0xffcbc8f2), ::crystal),
    Transit("Pixel transit", "Properties and bitmap fonts", "Choose a vehicle. A component property selects both a sprite and its pixel lettering, with haptic feedback on changes.", Color(0xffb9e1cc), ::transit),
    Packing("Packing list", "Dynamic lists and payloads", "Tap each piece to pack or remove it. Weigh luggage sends the weight of each piece to the app.", Color(0xfff8d7a3), ::packing),
    Beacon("Harbour beacon", "Light sensor and shader host", "Try three simulated light readings. The app maps a known shader to a Compose brush, so the beacon glows more in dim light.", Color(0xfff8d7a3), ::beacon),
    Contours("Island contours", "Transforms and path formulas", "Pinch or twist with two fingers, or use the controls. A loop draws five contours from one polar equation.", Color(0xffb9e1cc), ::contours),
    Journey("Coastal route", "Measured canvas and expressions", "Advance a stop to move the train and recalculate time left. The track uses the measured width of a canvas inside the layout.", Color(0xffc1d7fc), ::journey),
    Chime("Station chime", "Sound requests and touch", "Hold a key, then release it to see the note, channel and WAV payload size. The example host is intentionally silent.", Color(0xffcbc8f2), ::chime),
    Postcard("Postcard", "Images and layout priorities", "Toggle details to change the available height. The lower-priority caption gives way to the image when space is tight.", Color(0xffffc7ad), ::postcard),
    Charge("Battery level", "Custom drawing and placement", "Add or drain charge. A draw modifier paints behind the percentage and a layout calculation moves the indicator.", Color(0xffc7e3ae), ::charge),
    Planet("Ocean planet", "3D textures and primitives", "A generated texture wraps around a rotating spherical surface. A sphere primitive draws the moon.", Color(0xffc1d7fc), ::planet),
    Signals("Radio signals", "Loops and functions", "A loop calls a function for each bar. The tallest bars turn orange.", Color(0xffc7e3ae), ::signals),
    Sunset("Fjord sunset", "Canvas drawing", "The cabin and the landscape are drawn entirely with shapes.", Color(0xffffc7ad), ::sunset),
    Board("Departures", "Data maps", "Each departure time is a key that retrieves the destination from a map.", Color(0xffc1d7fc), ::board),
    Lettering("Type studies", "Text measurement", "The underline follows the measured width of each station name.", Color(0xffffd49f), ::lettering),
    Peaks("Peaks", "Path operations", "The darker shape is the intersection of the two mountain paths.", Color(0xffffc7ad), ::peaks),
    Stamps("Flower stamps", "Offscreen rendering", "The player draws one flower into a bitmap and reuses it fifteen times.", Color(0xffb9e1cc), ::stamps),
    Tiles("Patchwork", "Parameterized macros", "Each pair of coordinates expands the same two-circle pattern.", Color(0xffcbc8f2), ::tiles),
    Trail("Station guide", "Scrollable layouts", "Scroll inside the card to explore all eleven stations on the route.", Color(0xffc7e3ae), ::trail)
}

internal enum class GallerySection(val title: String, val description: String) {
    Peace("Peace examples", "Explore drawing, layouts and gestures with the base player."),
    Components("Custom components", "Try individual controls built with Compose plugins."),
    Apps("Full-screen apps", "Explore navigation and adaptive layouts in three apps.");

    val samples by lazy { Sample.entries.filter { it.section == this } }
}

internal val Sample.section: GallerySection
    get() = when (integration) {
        Integration.Fare, Integration.Lookout, Integration.MaterialBar -> GallerySection.Components
        Integration.Navigation -> GallerySection.Apps
        else -> GallerySection.Peace
    }

internal suspend fun Sample.decode(): CoreDocument = file().decode()
