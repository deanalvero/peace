package io.github.deanalvero.peace.demoapp

internal fun railPass() = document("Oslo to Bergen rail pass", layout = true) {
    val action = text("checkIn")
    val ticket = text("F4")
    val caption = text("Check in")
    bind(caption, 0, "label")

    fun detail(name: String, value: String) {
        container(Rc.Column, 1, 4, gap = 4) {
            label(text(name), 12, 400, mint)
            label(text(value), 18, 600, cream, 3)
        }
    }

    root {
        container(Rc.Column, 1, 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(22, 20)
        }) {
            container(Rc.Row, 6, modifiers = { fill() }) {
                label(text("NORD  /  RAIL"), 13, 700, amber, 3)
                label(text("F4  ·  014"), 13, 500, mint, 3)
            }
            label(text("Oslo to Bergen"), 27, 600, cream)
            container(Rc.Row, 6, modifiers = { fill() }) {
                detail("Departs", "08:25")
                detail("Coach", "04")
                detail("Seat", "12A")
            }
            container(Rc.Box, modifiers = {
                fill()
                height(48)
                corners(12)
                background(amber)
                click(text("Toggle check-in")) {
                    op(Rc.HostMetadata, 7, ticket)
                    op(Rc.HostNamed, action, 2, ticket)
                    op(Rc.Haptic, 1)
                }
            }) {
                label(caption, 16, 700, ink)
            }
        }
    }
}
