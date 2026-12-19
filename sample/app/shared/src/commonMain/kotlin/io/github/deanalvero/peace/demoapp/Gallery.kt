package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.graphics.Color

internal enum class Sample(
    override val title: String,
    override val feature: String,
    val hint: String,
    val accent: Color,
    val generate: suspend () -> ByteArray,
) : GalleryItem {
    Pass("Rail pass", "Actions and state", "Tap Check in to update the ticket through a named action.", Color(0xfff8d7a3), ::railPass),
    Light("Day and night", "Images and gestures", "Drag the divider to reveal one of two embedded images.", Color(0xffc1d7fc), ::light),
    Orbit("Orbit", "Matrix animation", "A rotation and translation move the planet around the sun every eight seconds.", Color(0xffcbc8f2), ::orbit),
    Fares("Fares", "Nested documents", "Change the passenger count or class. The child documents update the total.", Color(0xffb9e1cc), ::fares),
    Signals("Radio signals", "Loops and functions", "A loop calls a function for each bar. The tallest bars turn orange.", Color(0xffc7e3ae), ::signals),
    Sunset("Fjord sunset", "Canvas drawing", "The cabin and the landscape are drawn entirely with shapes.", Color(0xffffc7ad), ::sunset),
    Board("Departures", "Data maps", "Each departure time is a key that retrieves the destination from a map.", Color(0xffc1d7fc), ::board),
    Lettering("Type studies", "Text measurement", "The underline follows the measured width of each station name.", Color(0xffffd49f), ::lettering),
    Peaks("Peaks", "Path operations", "The darker shape is the intersection of the two mountain paths.", Color(0xffffc7ad), ::peaks),
    Stamps("Flower stamps", "Offscreen rendering", "The player draws one flower into a bitmap and reuses it fifteen times.", Color(0xffb9e1cc), ::stamps),
    Tiles("Patchwork", "Parameterized macros", "Each pair of coordinates expands the same two-circle pattern.", Color(0xffcbc8f2), ::tiles),
    Trail("Station guide", "Scrollable layouts", "Scroll inside the card to explore all eleven stations on the route.", Color(0xffc7e3ae), ::trail),
}
