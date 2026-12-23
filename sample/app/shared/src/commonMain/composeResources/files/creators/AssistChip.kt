package io.github.deanalvero.peace.demoapp

internal fun assistChipDemo() = document("Station directions", layout = true) {
    val directions = choice("directions", listOf("8 min walk", "Follow the quay to Pier 4"))
    panel(cream) {
        caption("FERRY TERMINAL")
        label(directions.description, 20, 700, ink)
        chip("Directions", description = directions.description, leading = { strokeIcon { pin() } }) {
            advance(directions)
        }
    }
}
