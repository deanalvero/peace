package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun horizontalDividerDemo() = peaceLayoutDocument("Departures separated by a rule") {
    panel {
        Column(gap = 18, modifiers = {
            fill()
            surface(paperWhite)
            padding(20, 20)
        }) {
            departure("08:25", "Bergen")
            separator()
            departure("09:17", "Myrdal")
        }
    }
}

private fun OperationScope.departure(time: String, destination: String) {
    Row(horizontal = 6, modifiers = { fill() }) {
        Text(destination, 19, 600, ink)
        Text(time, 17, 700, sea, 3)
    }
}
