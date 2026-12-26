package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun suggestionChipDemo() = peaceLayoutDocument("Choose a destination") {
    val destination = text("Where to?")
    bind(destination, 0, "destination")
    panel(lavender) {
        caption("FROM OSLO")
        Text(destination, 26, 700, ink)
        Row(gap = 8) {
            for (station in listOf("Finse", "Voss", "Bergen")) {
                val result = text(station)
                chip(station) { setText(destination, result) }
            }
        }
    }
}
