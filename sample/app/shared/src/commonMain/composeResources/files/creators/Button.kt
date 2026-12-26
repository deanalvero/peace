package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun buttonDemo() = peaceLayoutDocument("Reserve or release a seat") {
    val seat = choice("reserved", listOf("Seat 12 is available", "Seat 12 is yours"))
    val action = lookup(seat.id, listOf("Reserve seat", "Cancel reservation"))
    panel(cream) {
        caption("CARRIAGE  03")
        Text(seat.description, 23, 700, ink)
        actionButton(action) { advance(seat) }
    }
}
