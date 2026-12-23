package io.github.deanalvero.peace.demoapp

internal fun segmentedButtonDemo() = document("Choose a fare", layout = true) {
    val fares = listOf("Saver", "Flex", "First")
    val selection = choice("fare", fares)
    val price = lookup(selection.id, listOf("199 NOK", "299 NOK", "449 NOK"))
    panel(cream) {
        caption("TICKET CLASS")
        container(Rc.Row, gap = 4, modifiers = {
            fill()
            surface(paperWhite, 26)
            padding(4, 4)
        }) {
            fares.forEachIndexed { index, title ->
                val name = text(title)
                val selected = selectedIndex(selection, index)
                container(Rc.State, state = selected, modifiers = { op(Rc.Width, 3, 1.f) }) {
                    repeat(2) { active ->
                        container(Rc.Box, modifiers = {
                            fill()
                            height(48)
                            if (active == 1) surface(ink, 24)
                            click(name, role = ControlRole.Radio, state = text(if (active == 1) "Selected" else "Not selected")) {
                                op(Rc.SetInt, selection.id, index)
                            }
                        }) {
                            label(name, 15, 600, if (active == 1) paperWhite else ink)
                        }
                    }
                }
            }
        }
        label(price, 26, 700, ink)
    }
}
