package io.github.deanalvero.peace.demoapp

internal fun scrollableTabRowDemo() = document("Scrollable station tabs", layout = true) {
    val stations = listOf("Oslo", "Drammen", "Finse", "Myrdal", "Voss", "Bergen")
    val selected = choice("station", stations)
    val time = lookup(selected.id, listOf("08:25", "09:01", "12:43", "13:08", "13:54", "15:02"))
    panel {
        tabStrip(selected, stations, scrollable = true)
        label(selected.description, 18, 600, sea)
        label(time, 26, 700, ink, 3)
    }
}
