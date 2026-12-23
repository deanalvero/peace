package io.github.deanalvero.peace.demoapp

internal fun listItemDemo() = document("Pin a station", layout = true) {
    val pinned = choice("pinned", listOf("Pin", "Pinned"))
    val name = text("Bergen station")
    panel(lavender) {
        caption("NEXT STOP")
        container(Rc.Row, horizontal = 6, modifiers = {
            fill()
            height(88)
            surface(paperWhite)
            op(Rc.Ripple)
            click(name, state = pinned.description) { advance(pinned) }
            padding(16, 0)
        }) {
            container(Rc.Row, gap = 10) {
                strokeIcon { pin() }
                container(Rc.Column, horizontal = 1, gap = 4) {
                    label(name, 17, 700, ink)
                    label(text("09:25 · Platform 4"), 14, 500, sea)
                }
            }
            label(pinned.description, 14, 700, sea)
        }
    }
}
