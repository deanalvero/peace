package io.github.deanalvero.peace.demoapp

internal fun textFieldDemo() = document("Edit the passenger name", layout = true) {
    val name = text("Ada")
    val empty = text("")
    val hint = text("Passenger name")
    bind(name, 0, "passenger")
    panel(cream) {
        caption("PASSENGER NAME")
        container(Rc.Row, gap = 10) {
            op(Rc.TextInput, nodeId(), -1, name)
            short(5)
            field(2, 7)
            field(3, 17)
            field(4, 18)
            field(5, 3)
            field(6, hint)
            op(Rc.Width, 3, 1.f)
            height(52)
            surface(paperWhite, 12)
            padding(14, 12)
            op(Rc.Content, nodeId())
            op(Rc.CoreText, name)
            short(6)
            field(1, nodeId())
            field(3, ink)
            field(5, 18.f)
            field(7, 500.f)
            field(9, 1)
            field(11, 1)
            fill()
            end()
            end()
            end()
            actionButton(text("Clear")) { op(Rc.SetText, name, empty) }
        }
        container(Rc.Row, horizontal = 6, modifiers = {
            fill()
            height(66)
            surface(ink)
            padding(16, 0)
        }) {
            label(text("TICKET"), 13, 700, mint, 3)
            label(name, 18, 700, paperWhite)
        }
    }
}
