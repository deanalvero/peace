package io.github.deanalvero.peace.demoapp

internal fun inputChipDemo() = document("Edit passenger list", layout = true) {
    val passengers = listOf("Ada", "Leo", "Mia")
    val included = passengers.mapIndexed { index, _ -> choice("passenger$index", initial = 1) }
    val count = sum(included)
    val summary = lookup(count, listOf("No passengers", "1 passenger", "2 passengers", "3 passengers"))
    panel {
        label(summary, 21, 700, ink)
        container(Rc.Row, gap = 8, modifiers = { height(48) }) {
            passengers.forEachIndexed { index, passenger ->
                val selected = included[index]
                container(Rc.Row, gap = 6, modifiers = {
                    op(Rc.Visibility, selected.id)
                    height(48)
                    surface(paperWhite, 16)
                    click(text("Remove $passenger")) { op(Rc.SetInt, selected.id, 0) }
                    padding(12, 0)
                }) {
                    label(text(passenger), 15, 600, ink)
                    strokeIcon(18) {
                        line(4, 4, 14, 14)
                        line(4, 14, 14, 4)
                    }
                }
            }
        }
        actionButton(text("Add everyone")) {
            for (passenger in included) op(Rc.SetInt, passenger.id, 1)
        }
    }
}
