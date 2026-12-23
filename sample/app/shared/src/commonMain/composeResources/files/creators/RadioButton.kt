package io.github.deanalvero.peace.demoapp

internal fun radioButtonDemo() = document("Choose a seat", layout = true) {
    val options = listOf("Window", "Aisle", "No preference")
    val preference = choice("preference", options)
    panel(gap = 8) {
        caption("SEAT PREFERENCE")
        options.forEachIndexed { index, title ->
            val selected = selectedIndex(preference, index)
            val state = lookup(selected, listOf("Not selected", "Selected"))
            val name = text(title)
            container(Rc.Row, horizontal = 1, gap = 12, modifiers = {
                fill()
                height(50)
                surface(paperWhite, 12)
                click(name, role = ControlRole.Radio, state = state) { op(Rc.SetInt, preference.id, index) }
                padding(16, 0)
            }) {
                container(Rc.State, state = selected) {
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
                label(name, 16, 600, ink)
            }
        }
    }
}
