package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun badgeDemo() = peaceLayoutDocument("Inbox badge") {
    val unread = choice("unread", listOf("All caught up", "3 unread messages"), initial = 1)
    panel(cream) {
        Box(modifiers = {
            width(76)
            height(76)
            surface(paperWhite, 22)
            click(text("Inbox"), state = unread.description) { advance(unread) }
        }) {
            strokeIcon(36) {
                rect(2, 6, 34, 30)
                line(2, 6, 18, 20)
                line(18, 20, 34, 6)
            }
            Box(modifiers = {
                visibility(unread.id)
                offset(18, -17)
                width(24)
                height(24)
                surface(0xffad403e.toInt(), 12)
            }) {
                Text("3", 13, 700, paperWhite)
            }
        }
        Text(unread.description, 18, 600, ink)
    }
}
