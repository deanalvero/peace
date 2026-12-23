package io.github.deanalvero.peace.demoapp

internal fun checkboxDemo() = document("Bicycle reservation", layout = true) {
    val bicycle = choice("bicycle", listOf("Not checked", "Checked"))
    val fare = lookup(bicycle.id, listOf("No extras", "Bicycle added · 60 NOK"))
    panel {
        caption("TRAVEL EXTRAS")
        checkboxRow("Bicycle storage", bicycle)
        label(fare, 17, 600, ink)
    }
}
