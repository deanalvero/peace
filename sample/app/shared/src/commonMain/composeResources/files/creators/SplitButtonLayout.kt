package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun splitButtonLayoutDemo() = peaceLayoutDocument("Confirm ticket type") {
    val types = listOf("Single", "Return", "Day pass")
    val type = choice("type", types)
    val action = lookup(type.id, types.map { "Confirm $it" })
    val pending = text("Choose a ticket")
    val status = text("Choose a ticket")
    val confirmed = lookup(type.id, types.map { "$it confirmed" })
    bind(status, 0, "confirmation")
    panel(cream) {
        Text(status, 20, 700, ink)
        Row(gap = 2, modifiers = { corners(26) }) {
            Box(modifiers = {
                width(190)
                height(52)
                background(ink)
                click(action) { setText(status, confirmed) }
            }) {
                Text(action, 16, 600, paperWhite)
            }
            Box(modifiers = {
                width(56)
                height(52)
                background(sea)
                click(text("Next ticket type"), state = type.description) {
                    advance(type)
                    setText(status, pending)
                }
            }) {
                strokeIcon(color = paperWhite) {
                    line(5, 9, 12, 16)
                    line(12, 16, 19, 9)
                }
            }
        }
    }
}
