package io.github.deanalvero.peace.demoapp

internal fun switchDemo() = document("Quiet mode", layout = true) {
    val checked = choice("quietMode")
    val title = text("Quiet mode")
    panel(lavender) {
        container(Rc.Row, horizontal = 6, modifiers = {
            fill()
            height(88)
            surface(paperWhite)
            op(Rc.Ripple)
            click(title, role = ControlRole.Switch, state = checked.description) { advance(checked) }
            padding(20, 0)
        }) {
            container(Rc.Column, horizontal = 1, gap = 4) {
                label(title, 19, 700, ink)
                label(checked.description, 15, 500, sea)
            }
            container(Rc.State, state = checked.id, modifiers = {
                width(56)
                height(32)
                op(Rc.Animation, -1, 180.f, 1, 180.f, 1, 1, 1)
            }) {
                switchTrack(on = false)
                switchTrack(on = true)
            }
        }
    }
}

private fun Creator.switchTrack(on: Boolean) {
    container(Rc.Box, horizontal = if (on) 3 else 1, modifiers = {
        width(56)
        height(32)
        surface(if (on) ink else 0xff69807c.toInt(), 16)
        padding(4, 4)
    }) {
        container(Rc.Box, animation = 31, modifiers = {
            width(24)
            height(24)
            surface(paperWhite, 12)
        }) {}
    }
}
