package io.github.deanalvero.peace.demoapp

internal fun badgeDemo() = document("Inbox badge", layout = true) {
    val unread = choice("unread", listOf("All caught up", "3 unread messages"), initial = 1)
    panel(cream) {
        container(Rc.Box, modifiers = {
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
            container(Rc.Box, modifiers = {
                op(Rc.Visibility, unread.id)
                op(Rc.Offset, 18.f, (-17).f)
                width(24)
                height(24)
                surface(0xffad403e.toInt(), 12)
            }) {
                label(text("3"), 13, 700, paperWhite)
            }
        }
        label(unread.description, 18, 600, ink)
    }
}
