package io.github.deanalvero.peace.demoapp

internal fun iconDemo() = document("Travel icons", layout = true) {
    panel(cream) {
        container(Rc.Row, horizontal = 6, modifiers = { fill() }) {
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

private fun Creator.travelIcon(title: String, draw: Creator.() -> Unit) {
    val name = text(title)
    container(Rc.Column, gap = 10, modifiers = {
        width(94)
        height(108)
        surface(paperWhite)
        semantics(name, ControlRole.Image)
    }) {
        strokeIcon(draw = draw)
        label(name, 14, 600, ink)
    }
}
