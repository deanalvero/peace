package io.github.deanalvero.peace.demoapp

internal fun verticalDividerDemo() = document("Ticket details in three columns", layout = true) {
    panel(lavender) {
        container(Rc.Row, horizontal = 7, modifiers = {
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

private fun Creator.ticketValue(name: String, value: String) {
    container(Rc.Column, gap = 6) {
        caption(name)
        label(text(value), 24, 700, ink)
    }
}
