package io.github.deanalvero.peace.demoapp

internal fun bottomAppBarDemo() = document("Ticket shortcuts", layout = true) {
    val pages = listOf("Ticket", "Stops", "Seat")
    val current = choice("page", pages)
    val detail = lookup(current.id, listOf("Oslo to Bergen", "Finse and Voss", "Coach 3 · Seat 12"))
    root {
        container(Rc.Column, vertical = 5, modifiers = {
            screen()
            background(cream)
        }) {
            container(Rc.Column, gap = 8, modifiers = {
                fill()
                op(Rc.Height, 3, 1.f)
            }) {
                label(current.description, 15, 600, sea)
                label(detail, 24, 700, ink)
            }
            container(Rc.Row, horizontal = 7, modifiers = {
                fill()
                height(72)
                background(ink)
            }) {
                pages.forEachIndexed { index, page ->
                    val name = text(page)
                    container(Rc.Box, modifiers = {
                        width(94)
                        height(48)
                        corners(16)
                        click(name) { op(Rc.SetInt, current.id, index) }
                    }) {
                        label(name, 16, 700, paperWhite)
                    }
                }
            }
        }
    }
}
