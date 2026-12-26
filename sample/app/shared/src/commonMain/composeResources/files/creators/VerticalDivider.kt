package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun verticalDividerDemo() = peaceLayoutDocument("Ticket details in three columns") {
    panel(lavender) {
        Row(horizontal = 7, modifiers = {
            fill()
            height(112)
            surface(paperWhite)
        }) {
            ticketValue("Coach", "03")
            separator(vertical = true)
            ticketValue("Seat", "17A")
            separator(vertical = true)
            ticketValue("Platform", "04")
        }
    }
}

private fun OperationScope.ticketValue(name: String, value: String) {
    Column(gap = 6) {
        caption(name)
        Text(value, 24, 700, ink)
    }
}
