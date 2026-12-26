package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun linearProgressIndicatorDemo() = peaceLayoutDocument("Track the journey") {
    val stops = listOf("Oslo", "Drammen", "Finse", "Voss", "Bergen")
    val step = choice("stop", stops, initial = 1)
    val action = lookup(step.id, stops.dropLast(1).map { "Next stop" } + "Start over")
    panel {
        caption("OSLO  /  BERGEN")
        Text(step.description, 24, 700, ink)
        linearProgress(step.id, stops.lastIndex)
        actionButton(action) { advance(step) }
    }
}
