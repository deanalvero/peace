package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun filterChipDemo() = peaceLayoutDocument("Filter train departures") {
    val direct = choice("direct")
    val morning = choice("morning")
    val filter = valueId()
    op(Op.IntegerExpression, filter, 0b11101, 5, morning.id, 2, 0x10003, direct.id, 0x10001)
    val departures = listOf("08:25 · Direct", "10:15 · One change", "14:05 · Direct")
    panel(lavender, gap = 12) {
        Row(gap = 10) {
            filterChip("Direct", direct)
            filterChip("Morning", morning)
        }
        StateLayout(state = filter, vertical = 4, modifiers = {
            fill()
            height(126)
            surface(paperWhite)
            padding(18, 12)
        }) {
            repeat(4) { flags ->
                Column(horizontal = 1, gap = 10, modifiers = { fill() }) {
                    departures.forEachIndexed { index, departure ->
                        val hidden = index == 1 && flags and 1 != 0 || index == 2 && flags and 2 != 0
                        if (!hidden) Text(departure, 16, 600, ink)
                    }
                }
            }
        }
    }
}

private fun OperationScope.filterChip(title: String, filter: Choice) {
    StateLayout(state = filter.id) {
        repeat(2) { value ->
            chip(title, value == 1, ControlRole.Checkbox, filter.description) { advance(filter) }
        }
    }
}
