package io.github.deanalvero.peace.demoapp

internal fun cardDemo() = document("Boarding card", layout = true) {
    val details = choice("expanded", listOf("Show boarding details", "Platform 5 · Board at 07:50"))
    panel(cream) {
        container(Rc.Column, horizontal = 1, gap = 12, modifiers = {
            fill()
            surface(ink, 22)
            op(Rc.Ripple)
            click(text("Boarding details"), state = details.description) { advance(details) }
            padding(20, 20)
        }) {
            container(Rc.Row, horizontal = 6, modifiers = { fill() }) {
                caption("TRAIN  601", amber)
                caption("08:05", mint)
            }
            label(text("Oslo to Bergen"), 26, 700, paperWhite)
            separator()
            label(details.description, 16, 600, mint)
        }
    }
}
