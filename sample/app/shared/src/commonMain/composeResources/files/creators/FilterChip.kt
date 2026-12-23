package io.github.deanalvero.peace.demoapp

internal fun filterChipDemo() = document("Filter train departures", layout = true) {
    val direct = choice("direct")
    val morning = choice("morning")
    val filter = valueId()
    op(Rc.IntegerExpression, filter, 0b11101, 5, morning.id, 2, 0x10003, direct.id, 0x10001)
    val departures = listOf("08:25 · Direct", "10:15 · One change", "14:05 · Direct")
    panel(lavender, gap = 12) {
        container(Rc.Row, gap = 10) {
            filterChip("Direct", direct)
            filterChip("Morning", morning)
        }
        container(Rc.State, state = filter, vertical = 4, modifiers = {
            fill()
            height(126)
            surface(paperWhite)
            padding(18, 12)
        }) {
            repeat(4) { flags ->
                container(Rc.Column, horizontal = 1, gap = 10, modifiers = { fill() }) {
                    departures.forEachIndexed { index, departure ->
                        val hidden = index == 1 && flags and 1 != 0 || index == 2 && flags and 2 != 0
                        if (!hidden) label(text(departure), 16, 600, ink)
                    }
                }
            }
        }
    }
}

private fun Creator.filterChip(title: String, filter: Choice) {
    container(Rc.State, state = filter.id) {
        repeat(2) { value ->
            chip(title, value == 1, ControlRole.Checkbox, filter.description) { advance(filter) }
        }
    }
}
