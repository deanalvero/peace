package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun iconDemo() = peaceLayoutDocument("Travel icons") {
    panel(cream) {
        Row(horizontal = 6, modifiers = { fill() }) {
            travelIcon("Station") { pin() }
            travelIcon("Time") {
                circle(12, 12, 10)
                line(12, 5, 12, 12)
                line(12, 12, 17, 15)
            }
            travelIcon("Baggage") {
                rect(2, 7, 22, 20)
                rect(8, 3, 16, 7)
                line(7, 7, 7, 20)
                line(17, 7, 17, 20)
            }
        }
    }
}

private fun OperationScope.travelIcon(title: String, draw: OperationScope.() -> Unit) {
    val name = text(title)
    Column(gap = 10, modifiers = {
        width(94)
        height(108)
        surface(paperWhite)
        semantics(name, ControlRole.Image)
    }) {
        strokeIcon(draw = draw)
        Text(name, 14, 600, ink)
    }
}
