package io.github.deanalvero.peace.demoapp

internal fun buttonDemo() = document("Reserve or release a seat", layout = true) {
    val seat = choice("reserved", listOf("Seat 12 is available", "Seat 12 is yours"))
    val action = lookup(seat.id, listOf("Reserve seat", "Cancel reservation"))
    panel(cream) {
        caption("CARRIAGE  03")
        label(seat.description, 23, 700, ink)
        actionButton(action) { advance(seat) }
    }
}
