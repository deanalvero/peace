package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun assistChipDemo() = peaceLayoutDocument("Station directions") {
    val directions = choice("directions", listOf("8 min walk", "Follow the quay to Pier 4"))
    panel(cream) {
        caption("FERRY TERMINAL")
        Text(directions.description, 20, 700, ink)
        chip("Directions", description = directions.description, leading = { strokeIcon { pin() } }) {
            advance(directions)
        }
    }
}
