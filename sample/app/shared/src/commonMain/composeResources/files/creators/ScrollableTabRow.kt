package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun scrollableTabRowDemo() = peaceLayoutDocument("Scrollable station tabs") {
    val stations = listOf("Oslo", "Drammen", "Finse", "Myrdal", "Voss", "Bergen")
    val selected = choice("station", stations)
    val time = lookup(selected.id, listOf("08:25", "09:01", "12:43", "13:08", "13:54", "15:02"))
    panel {
        tabStrip(selected, stations, scrollable = true)
        Text(selected.description, 18, 600, sea)
        Text(time, 26, 700, ink, 3)
    }
}
