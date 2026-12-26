package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun segmentedButtonDemo() = peaceLayoutDocument("Choose a fare") {
    val fares = listOf("Saver", "Flex", "First")
    val selection = choice("fare", fares)
    val price = lookup(selection.id, listOf("199 NOK", "299 NOK", "449 NOK"))
    panel(cream) {
        caption("TICKET CLASS")
        Row(gap = 4, modifiers = {
            fill()
            surface(paperWhite, 26)
            padding(4, 4)
        }) {
            fares.forEachIndexed { index, title ->
                val name = text(title)
                val selected = selectedIndex(selection, index)
                StateLayout(state = selected, modifiers = { weightWidth() }) {
                    repeat(2) { active ->
                        Box(modifiers = {
                            fill()
                            height(48)
                            if (active == 1) surface(ink, 24)
                            click(name, role = ControlRole.Radio, state = text(if (active == 1) "Selected" else "Not selected")) {
                                setInt(selection.id, index)
                            }
                        }) {
                            Text(name, 15, 600, if (active == 1) paperWhite else ink)
                        }
                    }
                }
            }
        }
        Text(price, 26, 700, ink)
    }
}
