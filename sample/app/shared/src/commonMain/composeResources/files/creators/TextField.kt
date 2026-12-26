package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun textFieldDemo() = peaceLayoutDocument("Edit the passenger name") {
    val name = text("Ada")
    val empty = text("")
    val hint = text("Passenger name")
    bind(name, 0, "passenger")
    panel(cream) {
        caption("PASSENGER NAME")
        Row(gap = 10) {
            TextInput(name, hint, maxLength = 18, color = ink) {
                weightWidth()
                height(52)
                surface(paperWhite, 12)
                padding(14, 12)
            }
            actionButton(text("Clear")) { setText(name, empty) }
        }
        Row(horizontal = 6, modifiers = {
            fill()
            height(66)
            surface(ink)
            padding(16, 0)
        }) {
            Text("TICKET", 13, 700, mint, 3)
            Text(name, 18, 700, paperWhite)
        }
    }
}
