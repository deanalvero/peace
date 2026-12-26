package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun checkboxDemo() = peaceLayoutDocument("Bicycle reservation") {
    val bicycle = choice("bicycle", listOf("Not checked", "Checked"))
    val fare = lookup(bicycle.id, listOf("No extras", "Bicycle added · 60 NOK"))
    panel {
        caption("TRAVEL EXTRAS")
        checkboxRow("Bicycle storage", bicycle)
        Text(fare, 17, 600, ink)
    }
}
