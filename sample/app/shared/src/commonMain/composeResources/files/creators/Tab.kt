package io.github.deanalvero.peace.demoapp

internal fun tabDemo() = document("Train information tabs", layout = true) {
    val tabs = listOf("Times", "Platform")
    val selected = choice("tab", tabs)
    val detail = lookup(selected.id, listOf("Departs at 09:20", "Platform 3 · Track A"))
    panel {
        tabStrip(selected, tabs)
        caption("TRAIN  601")
        label(detail, 22, 700, ink)
    }
}
