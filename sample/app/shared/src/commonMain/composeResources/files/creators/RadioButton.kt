package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun radioButtonDemo() = peaceLayoutDocument("Choose a seat") {
    val options = listOf("Window", "Aisle", "No preference")
    val preference = choice("preference", options)
    panel(gap = 8) {
        caption("SEAT PREFERENCE")
        options.forEachIndexed { index, title ->
            val selected = selectedIndex(preference, index)
            val state = lookup(selected, listOf("Not selected", "Selected"))
            val name = text(title)
            Row(horizontal = 1, gap = 12, modifiers = {
                fill()
                height(50)
                surface(paperWhite, 12)
                click(name, role = ControlRole.Radio, state = state) { setInt(preference.id, index) }
                padding(16, 0)
            }) {
                StateLayout(state = selected) {
                    repeat(2) { active ->
                        strokeIcon {
                            circle(12, 12, 10)
                            if (active == 1) {
                                solid()
                                circle(12, 12, 6)
                            }
                        }
                    }
                }
                Text(name, 16, 600, ink)
            }
        }
    }
}
