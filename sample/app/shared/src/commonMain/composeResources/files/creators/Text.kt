package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun textDemo() = peaceLayoutDocument("Departure typography") {
    panel(ink, gap = 10) {
        caption("DEPARTURE   /   08:25", amber)
        Text("Bergen", 42, 700, paperWhite, 2)
        Text("Via Voss and Finse", 18, 500, mint)
        Text("Platform 4 · On time", 14, 700, paperWhite)
    }
}
