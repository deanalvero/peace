package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun listItemDemo() = peaceLayoutDocument("Pin a station") {
    val pinned = choice("pinned", listOf("Pin", "Pinned"))
    val name = text("Bergen station")
    panel(lavender) {
        caption("NEXT STOP")
        Row(horizontal = 6, modifiers = {
            fill()
            height(88)
            surface(paperWhite)
            ripple()
            click(name, state = pinned.description) { advance(pinned) }
            padding(16, 0)
        }) {
            Row(gap = 10) {
                strokeIcon { pin() }
                Column(horizontal = 1, gap = 4) {
                    Text(name, 17, 700, ink)
                    Text("09:25 · Platform 4", 14, 500, sea)
                }
            }
            Text(pinned.description, 14, 700, sea)
        }
    }
}
