package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun cardDemo() = peaceLayoutDocument("Boarding card") {
    val details = choice("expanded", listOf("Show boarding details", "Platform 5 · Board at 07:50"))
    panel(cream) {
        Column(horizontal = 1, gap = 12, modifiers = {
            fill()
            surface(ink, 22)
            ripple()
            click(text("Boarding details"), state = details.description) { advance(details) }
            padding(20, 20)
        }) {
            Row(horizontal = 6, modifiers = { fill() }) {
                caption("TRAIN  601", amber)
                caption("08:05", mint)
            }
            Text("Oslo to Bergen", 26, 700, paperWhite)
            separator()
            Text(details.description, 16, 600, mint)
        }
    }
}
