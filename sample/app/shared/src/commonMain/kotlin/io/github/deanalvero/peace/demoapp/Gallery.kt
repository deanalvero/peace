package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.graphics.Color
import io.github.deanalvero.peace.CoreDocument

internal enum class Sample(
    override val title: String,
    override val feature: String,
    val hint: String,
    val accent: Color,
    val generate: suspend () -> ByteArray,
    val section: GallerySection = GallerySection.Peace,
    val integration: Integration = Integration.None
) : GalleryItem {
    Pass("Rail pass", "Actions and state", "Tap Check in to update the ticket through a named action.", Color(0xfff8d7a3), ::railPass, integration = Integration.Ticket),
    Light("Day and night", "Images and gestures", "Drag the divider to reveal one of two embedded images.", Color(0xffc1d7fc), ::light, integration = Integration.Divider),
    Orbit("Orbit", "Matrix animation", "A rotation and translation move the planet around the sun every eight seconds.", Color(0xffcbc8f2), ::orbit),
    TopBar("Top app bar", "Title and action slots", "Tap Save to bookmark the route. The action and the heading update together.", Color(0xffcbc8f2), ::topBar, GallerySection.Components, Integration.MaterialBar),
    BottomBar("Navigation bar", "Selection without a controller", "Choose a stop. The bar uses a text property to track your selection.", Color(0xfff8d7a3), ::bottomBar, GallerySection.Components, Integration.MaterialBar),
    Fares("Fares", "Custom passenger counter", "Change the passenger count or class. The child documents update the total.", Color(0xffb9e1cc), ::fares, GallerySection.Components, Integration.Fare),
    Lookout("Lookout", "Custom plugins and images", "Tap the view to change it, or like it. The app draws both controls with Material and reads the pictures from the document.", Color(0xffc1d7fc), ::lookout, GallerySection.Components, Integration.Lookout),
    Timetable("Rail timetable", "Scaffold and navigation bar", "Switch between departures, arrivals and the platform guide.", Color(0xfff8d7a3), ::timetable, GallerySection.Apps, Integration.Navigation),
    IslandGuide("Island guide", "Adaptive navigation", "Choose a place and resize the window. At 600 × 480 dp or larger the bar becomes a rail.", Color(0xffc1d7fc), ::islandGuide, GallerySection.Apps, Integration.Navigation),
    TicketOffice("Ticket office", "Navigation and Back", "Open your seat, check the baggage rules and use Back to retrace your steps.", Color(0xffb9e1cc), ::ticketOffice, GallerySection.Apps, Integration.Navigation),
    BarChart("Bar chart", "Named arrays and totals", "Switch weeks to update all seven bars and the total in one state edit. Orange marks weekends.", Color(0xfff8d7a3), ::barChart, integration = Integration.Week),
    LineChart("Line chart", "Pointer events and lookups", "Tap or drag along the route to inspect each station’s elevation.", Color(0xffb9e1cc), ::lineChart, integration = Integration.Cursor),
    FareTable("Fare table", "Sortable columns", "Tap a column heading to sort, then tap it again to reverse the order.", Color(0xffc1d7fc), ::fareTable),
    LuggageTag("Luggage tag", "Text input and transforms", "Edit the station name. The tag shows its first three letters, the full name in capitals and a live character count.", Color(0xfff8d7a3), ::luggageTag),
    StationClock("Station clock", "Live and manual time", "Pause the local clock, then resume it to catch up with the device time.", Color(0xffc1d7fc), ::stationClock, integration = Integration.Clock),
    Postmark("Polar postmark", "Circular text and arcs", "The upper and lower inscriptions follow opposite directions around the seal. This example opts into circular text.", Color(0xffffc7ad), ::postmark, integration = Integration.Seal),
    Wayfinding("Wayfinding", "Flow layout and themes", "Tap Day / Night to switch the palette. The heading fits its space, facility signs wrap and the announcement scrolls.", Color(0xffc7e3ae), ::wayfinding, integration = Integration.Theme),
    Semaphore("Semaphore", "Gestures and graphics layers", "Tap for clear, double tap for caution or hold to stop. With keyboard focus, use Right for clear and Left for stop.", Color(0xffffc7ad), ::semaphore, integration = Integration.Signal),
    Tide("Changing tide", "Path interpolation and clipping", "The lettering follows a blended curve. A second wave and the sun’s reflection are clipped to the moving waterline.", Color(0xfff8d7a3), ::tide),
    Snowfall("Snowfall", "Meshes and particles", "A colour mesh paints the sky. Each flake falls at a speed set by its size and the time since the previous frame.", Color(0xffc1d7fc), ::snowfall),
    Crystal("Quartz", "3D geometry and lighting", "An orthographic camera looks at twelve rotating triangles. The faces change colour as they turn under a light.", Color(0xffcbc8f2), ::crystal, integration = Integration.Geometry),
    Transit("Pixel transit", "Properties and bitmap fonts", "Choose a vehicle. A component property selects both a sprite and its pixel lettering, with haptic feedback on changes.", Color(0xffb9e1cc), ::transit, integration = Integration.Transport),
    Packing("Packing list", "Dynamic lists and payloads", "Tap each piece to pack or remove it. Weigh luggage sends the weight of each piece to the app.", Color(0xfff8d7a3), ::packing, integration = Integration.Luggage),
    Beacon("Harbour beacon", "Light sensor and shader host", "Try three simulated light readings. The app maps a known shader to a Compose brush, so the beacon glows more in dim light.", Color(0xfff8d7a3), ::beacon, integration = Integration.Sensor),
    Contours("Island contours", "Transforms and path formulas", "Pinch or twist with two fingers, or use the controls. A loop draws five contours from one polar equation.", Color(0xffb9e1cc), ::contours, integration = Integration.Map),
    Journey("Coastal route", "Measured canvas and expressions", "Advance a stop to move the train and recalculate time left. The track uses the measured width of a canvas inside the layout.", Color(0xffc1d7fc), ::journey),
    Chime("Station chime", "Sound requests and touch", "Hold a key, then release it to see the note, channel and WAV payload size. The example host is intentionally silent.", Color(0xffcbc8f2), ::chime, integration = Integration.Sound),
    Postcard("Postcard", "Images and layout priorities", "Toggle details to change the available height. The lower-priority caption gives way to the image when space is tight.", Color(0xffffc7ad), ::postcard),
    Charge("Battery level", "Custom drawing and placement", "Add or drain charge. A draw modifier paints behind the percentage and a layout calculation moves the indicator.", Color(0xffc7e3ae), ::charge),
    Planet("Ocean planet", "3D textures and primitives", "A generated texture wraps around a rotating spherical surface. A sphere primitive draws the moon.", Color(0xffc1d7fc), ::planet, integration = Integration.Geometry),
    Signals("Radio signals", "Loops and functions", "A loop calls a function for each bar. The tallest bars turn orange.", Color(0xffc7e3ae), ::signals),
    Sunset("Fjord sunset", "Canvas drawing", "The cabin and the landscape are drawn entirely with shapes.", Color(0xffffc7ad), ::sunset),
    Board("Departures", "Data maps", "Each departure time is a key that retrieves the destination from a map.", Color(0xffc1d7fc), ::board),
    Lettering("Type studies", "Text measurement", "The underline follows the measured width of each station name.", Color(0xffffd49f), ::lettering),
    Peaks("Peaks", "Path operations", "The darker shape is the intersection of the two mountain paths.", Color(0xffffc7ad), ::peaks),
    Stamps("Flower stamps", "Offscreen rendering", "The player draws one flower into a bitmap and reuses it fifteen times.", Color(0xffb9e1cc), ::stamps),
    Tiles("Patchwork", "Parameterized macros", "Each pair of coordinates expands the same two-circle pattern.", Color(0xffcbc8f2), ::tiles),
    Trail("Station guide", "Scrollable layouts", "Scroll inside the card to explore all eleven stations on the route.", Color(0xffc7e3ae), ::trail),
    ListItem(
        "List item", "Leading and trailing content",
        "Tap the station row to pin or unpin your next stop.",
        Color(0xffcbc8f2), ::listItemDemo, GallerySection.Remote
    ),
    Button(
        "Button", "Local click action",
        "Tap Reserve seat to confirm a reservation. Tap again to cancel.",
        Color(0xffb9e1cc), ::buttonDemo, GallerySection.Remote
    ),
    IconButton(
        "Icon button", "Drawn icon and toggle",
        "Tap the bookmark to save or remove the journey.",
        Color(0xfff8d7a3), ::iconButtonDemo, GallerySection.Remote
    ),
    TextField(
        "Text field", "Editable passenger name",
        "Edit the name on the ticket or clear the field to start again.",
        Color(0xffc1d7fc), ::textFieldDemo, GallerySection.Remote
    ),
    Checkbox(
        "Checkbox", "Two-state selection",
        "Tap the box or label to add bicycle storage.",
        Color(0xffffc7ad), ::checkboxDemo, GallerySection.Remote
    ),
    Switch(
        "Switch", "Animated state layout",
        "Tap the row to turn quiet mode on or off.",
        Color(0xffcbc8f2), ::switchDemo, GallerySection.Remote
    ),
    Card(
        "Card", "Grouped content",
        "Tap the ticket to reveal the platform and boarding time.",
        Color(0xffb9e1cc), ::cardDemo, GallerySection.Remote
    ),
    LinearProgressIndicator(
        "Linear progress indicator", "Track and fraction",
        "Advance by one stop at a time. Start over at the terminus.",
        Color(0xfff8d7a3), ::linearProgressIndicatorDemo, GallerySection.Remote
    ),
    CircularProgressIndicator(
        "Circular progress indicator", "Arc and percentage",
        "Tap Next step to update the ring and percentage together.",
        Color(0xffc1d7fc), ::circularProgressIndicatorDemo, GallerySection.Remote
    ),
    FloatingActionButton(
        "Floating action button", "Layered action",
        "Tap the floating plus to add stops. At Bergen, tap the cross to start over.",
        Color(0xffffc7ad), ::floatingActionButtonDemo, GallerySection.Remote
    ),
    Text(
        "Text", "Typography and alignment",
        "Compare weights, sizes and typefaces on a departures board.",
        Color(0xffcbc8f2), ::textDemo, GallerySection.Remote
    ),
    Icon(
        "Icon", "Vector drawing",
        "These travel symbols are drawn with lines, circles and rectangles.",
        Color(0xffb9e1cc), ::iconDemo, GallerySection.Remote
    ),
    RadioButton(
        "Radio button", "Exclusive choice",
        "Choose a seat preference. Only one option can be selected.",
        Color(0xfff8d7a3), ::radioButtonDemo, GallerySection.Remote
    ),
    FilterChip(
        "Filter chip", "Independent selections",
        "Toggle the filters to narrow the list of departures.",
        Color(0xffc1d7fc), ::filterChipDemo, GallerySection.Remote
    ),
    Tab(
        "Tab", "Selected content",
        "Select a tab to see times or platform information.",
        Color(0xffffc7ad), ::tabDemo, GallerySection.Remote
    ),
    Badge(
        "Badge", "Count overlay",
        "Open the inbox to clear the unread badge. Tap again to restore it.",
        Color(0xffcbc8f2), ::badgeDemo, GallerySection.Remote
    ),
    HorizontalDivider(
        "Horizontal divider", "Line between rows",
        "A thin horizontal rule separates two departures.",
        Color(0xffb9e1cc), ::horizontalDividerDemo, GallerySection.Remote
    ),
    VerticalDivider(
        "Vertical divider", "Line between columns",
        "Vertical rules separate the carriage, seat and platform.",
        Color(0xfff8d7a3), ::verticalDividerDemo, GallerySection.Remote
    ),
    SegmentedButton(
        "Segmented button", "Shared selection",
        "Choose a fare to update the ticket price.",
        Color(0xffc1d7fc), ::segmentedButtonDemo, GallerySection.Remote
    ),
    TriStateCheckbox(
        "Tri-state checkbox", "Mixed selection",
        "Tap the group to select or clear all alerts. Tap one alert to get a mixed state.",
        Color(0xffffc7ad), ::triStateCheckboxDemo, GallerySection.Remote
    ),
    InputChip(
        "Input chip", "Removable choices",
        "Remove a passenger with the close icon. Restore the original group with Add everyone.",
        Color(0xffcbc8f2), ::inputChipDemo, GallerySection.Remote
    ),
    AssistChip(
        "Assist chip", "Shortcut with an icon",
        "Tap the location chip to show or hide walking directions.",
        Color(0xffb9e1cc), ::assistChipDemo, GallerySection.Remote
    ),
    SuggestionChip(
        "Suggestion chip", "Suggested destinations",
        "Tap a city to use it as the destination.",
        Color(0xfff8d7a3), ::suggestionChipDemo, GallerySection.Remote
    ),
    ScrollableTabRow(
        "Scrollable tab row", "Horizontal scrolling",
        "Scroll sideways to reveal more stations. Choose one to see its departure time.",
        Color(0xffc1d7fc), ::scrollableTabRowDemo, GallerySection.Remote
    ),
    BottomAppBar(
        "Bottom app bar", "Actions along the bottom",
        "Use the bottom actions to view your ticket, stops or seat.",
        Color(0xffffc7ad), ::bottomAppBarDemo, GallerySection.Remote
    ),
    NavigationRail(
        "Navigation rail", "Vertical destinations",
        "Choose a destination on the left to change the content.",
        Color(0xffcbc8f2), ::navigationRailDemo, GallerySection.Remote
    ),
    ToggleButton(
        "Toggle button", "Persistent selection",
        "Tap Direct trains to change which journeys are shown.",
        Color(0xffb9e1cc), ::toggleButtonDemo, GallerySection.Remote
    ),
    SplitButtonLayout(
        "Split button layout", "Two adjoining actions",
        "Use the arrow to choose a ticket type, then tap the main button to confirm it.",
        Color(0xfff8d7a3), ::splitButtonLayoutDemo, GallerySection.Remote
    ),
    LoadingIndicator(
        "Loading indicator", "Time-driven animation",
        "The dots travel around the ring using the player clock.",
        Color(0xffc1d7fc), ::loadingIndicatorDemo, GallerySection.Remote
    ),
    PackingAssistant(
        "Packing assistant", "Checklist and live progress",
        "Check items as you pack. Scroll for the full list or reset to begin again.",
        Color(0xffffc7ad), ::packingAssistant, GallerySection.Apps
    )
}

internal const val SessionAnalyticsTitle = "Session analytics"

internal enum class GallerySection(val title: String, val description: String) {
    Remote("Basic components", "Explore UI controls built entirely with Remote Compose operations."),
    Components("Custom components", "Explore native Compose components integrated through Peace plugins."),
    Peace("Feature showcase", "Explore drawing, animations, gestures, expressions and 3D graphics."),
    Apps("Full-screen apps", "Experience navigation, adaptive layouts and interactive app flows.");

    val samples by lazy { Sample.entries.filter { it.section == this } }
}

internal val Sample.usesRemoteControls: Boolean
    get() = section == GallerySection.Remote || this == Sample.PackingAssistant

internal suspend fun Sample.decode(): CoreDocument = file().decode()
