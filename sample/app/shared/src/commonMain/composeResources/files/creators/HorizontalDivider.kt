package io.github.deanalvero.peace.demoapp

internal fun horizontalDividerDemo() = document("Departures separated by a rule", layout = true) {
    panel {
        container(Rc.Column, gap = 18, modifiers = {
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

private fun Creator.departure(time: String, destination: String) {
    container(Rc.Row, horizontal = 6, modifiers = { fill() }) {
        label(text(destination), 19, 600, ink)
        label(text(time), 17, 700, sea, 3)
    }
}
