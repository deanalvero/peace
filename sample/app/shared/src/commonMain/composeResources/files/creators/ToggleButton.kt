package io.github.deanalvero.peace.demoapp

internal fun toggleButtonDemo() = document("Direct train preference", layout = true) {
    val direct = choice("direct")
    val summary = lookup(direct.id, listOf("8 journeys", "3 direct journeys"))
    panel(lavender) {
        label(summary, 23, 700, ink)
        container(Rc.State, state = direct.id) {
            for (selected in listOf(false, true)) {
                chip("Direct trains", selected, ControlRole.Checkbox, direct.description, leading = {
                    if (selected) strokeIcon(color = paperWhite) { tick() }
                }) { advance(direct) }
            }
        }
    }
}
