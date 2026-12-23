package io.github.deanalvero.peace.demoapp

internal fun suggestionChipDemo() = document("Choose a destination", layout = true) {
    val destination = text("Where to?")
    bind(destination, 0, "destination")
    panel(lavender) {
        caption("FROM OSLO")
        label(destination, 26, 700, ink)
        container(Rc.Row, gap = 8) {
            for (station in listOf("Finse", "Voss", "Bergen")) {
                val result = text(station)
                chip(station) { op(Rc.SetText, destination, result) }
            }
        }
    }
}
