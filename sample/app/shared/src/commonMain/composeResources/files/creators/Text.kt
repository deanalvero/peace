package io.github.deanalvero.peace.demoapp

internal fun textDemo() = document("Departure typography", layout = true) {
    panel(ink, gap = 10) {
        caption("DEPARTURE   /   08:25", amber)
        label(text("Bergen"), 42, 700, paperWhite, 2)
        label(text("Via Voss and Finse"), 18, 500, mint)
        label(text("Platform 4 · On time"), 14, 700, paperWhite)
    }
}
