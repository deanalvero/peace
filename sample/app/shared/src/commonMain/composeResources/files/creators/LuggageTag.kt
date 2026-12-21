package io.github.deanalvero.peace.demoapp

internal fun luggageTag() = document("Personalise a luggage tag with a station name", layout = true) {
    val destination = text("Bergen")
    val empty = text("")
    val hint = text("Station name")
    bind(destination, 0, "destination")
    op(Rc.TextTransform, 60, destination, 0.f, (-1).f, 2)
    op(Rc.TextLength, 62, destination)
    expression(65, ref(62), 3.f, math(6))
    op(Rc.Subtext, 61, 60, 0.f, ref(65))
    number(63, 62, " / 12")
    bind(61, 0, "code")
    bind(63, 0, "length")
    root {
        container(Rc.Column, 1, 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(20, 16)
        }) {
            container(Rc.Row, 6, modifiers = { fill() }) {
                label(text("LUGGAGE   /   017"), 12, 700, mint, 3)
                label(63, 12, 500, mint, 3)
            }
            container(Rc.Row, 1, gap = 8, modifiers = { fill() }) {
                op(Rc.TextInput, 70, -1, destination)
                short(5)
                for ((key, value) in listOf(2 to 7, 3 to 17, 4 to 12, 5 to 3, 6 to hint)) {
                    field(key, value)
                }
                width(222)
                height(48)
                corners(10)
                background(cream)
                padding(12, 11)
                op(Rc.Content, 71)
                op(Rc.CoreText, destination)
                short(6)
                field(1, 72)
                field(3, ink)
                field(5, 18.f)
                field(7, 500.f)
                field(9, 1)
                field(11, 1)
                fill()
                end()
                end()
                end()
                container(Rc.Box, modifiers = {
                    width(74)
                    height(48)
                    corners(10)
                    background(mint)
                    click(text("Clear destination")) { op(Rc.SetText, destination, empty) }
                }) { label(text("Clear"), 14, 600, ink) }
            }
            container(Rc.Row, 6, modifiers = {
                fill()
                height(110)
                corners(14)
                background(amber)
                padding(16, 8)
            }) {
                container(Rc.Column, 1, gap = 4) {
                    label(61, 36, 700, ink, 3)
                    label(60, 14, 700, ink, 3)
                }
                container(Rc.Row, 1, gap = 3) {
                    for (bar in listOf(2, 5, 1, 3, 4, 2, 6, 1, 4, 2)) {
                        container(Rc.Box, modifiers = {
                            width(bar)
                            height(59)
                            background(ink)
                        }) {}
                    }
                }
            }
        }
    }
}
