package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun inputChipDemo() = peaceLayoutDocument("Edit passenger list") {
    val passengers = listOf("Ada", "Leo", "Mia")
    val included = passengers.mapIndexed { index, _ -> choice("passenger$index", initial = 1) }
    val count = sum(included)
    val summary = lookup(count, listOf("No passengers", "1 passenger", "2 passengers", "3 passengers"))
    panel {
        Text(summary, 21, 700, ink)
        Row(gap = 8, modifiers = { height(48) }) {
            passengers.forEachIndexed { index, passenger ->
                val selected = included[index]
                Row(gap = 6, modifiers = {
                    visibility(selected.id)
                    height(48)
                    surface(paperWhite, 16)
                    click(text("Remove $passenger")) { setInt(selected.id, 0) }
                    padding(12, 0)
                }) {
                    Text(passenger, 15, 600, ink)
                    strokeIcon(18) {
                        line(4, 4, 14, 14)
                        line(4, 14, 14, 4)
                    }
                }
            }
        }
        actionButton(text("Add everyone")) {
            for (passenger in included) setInt(passenger.id, 1)
        }
    }
}
