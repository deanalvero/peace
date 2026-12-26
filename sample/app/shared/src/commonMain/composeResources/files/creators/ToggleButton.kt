package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun toggleButtonDemo() = peaceLayoutDocument("Direct train preference") {
    val direct = choice("direct")
    val summary = lookup(direct.id, listOf("8 journeys", "3 direct journeys"))
    panel(lavender) {
        Text(summary, 23, 700, ink)
        StateLayout(state = direct.id) {
            for (selected in listOf(false, true)) {
                chip("Direct trains", selected, ControlRole.Checkbox, direct.description, leading = {
                    if (selected) strokeIcon(color = paperWhite) { tick() }
                }) { advance(direct) }
            }
        }
    }
}
