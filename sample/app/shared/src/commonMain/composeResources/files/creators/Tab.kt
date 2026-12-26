package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun tabDemo() = peaceLayoutDocument("Train information tabs") {
    val tabs = listOf("Times", "Platform")
    val selected = choice("tab", tabs)
    val detail = lookup(selected.id, listOf("Departs at 09:20", "Platform 3 · Track A"))
    panel {
        tabStrip(selected, tabs)
        caption("TRAIN  601")
        Text(detail, 22, 700, ink)
    }
}
