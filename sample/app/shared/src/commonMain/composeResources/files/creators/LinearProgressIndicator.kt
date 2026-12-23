package io.github.deanalvero.peace.demoapp

internal fun linearProgressIndicatorDemo() = document("Track the journey", layout = true) {
    val stops = listOf("Oslo", "Drammen", "Finse", "Voss", "Bergen")
    val step = choice("stop", stops, initial = 1)
    val action = lookup(step.id, stops.dropLast(1).map { "Next stop" } + "Start over")
    panel {
        caption("OSLO  /  BERGEN")
        label(step.description, 24, 700, ink)
        linearProgress(step.id, stops.lastIndex)
        actionButton(action) { advance(step) }
    }
}
