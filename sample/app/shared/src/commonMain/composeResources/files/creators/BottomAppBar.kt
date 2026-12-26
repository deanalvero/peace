package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun bottomAppBarDemo() = peaceLayoutDocument("Ticket shortcuts") {
    val pages = listOf("Ticket", "Stops", "Seat")
    val current = choice("page", pages)
    val detail = lookup(current.id, listOf("Oslo to Bergen", "Finse and Voss", "Coach 3 · Seat 12"))
    root {
        Column(vertical = 5, modifiers = {
            screen()
            background(cream)
        }) {
            Column(gap = 8, modifiers = {
                fill()
                weightHeight()
            }) {
                Text(current.description, 15, 600, sea)
                Text(detail, 24, 700, ink)
            }
            Row(horizontal = 7, modifiers = {
                fill()
                height(72)
                background(ink)
            }) {
                pages.forEachIndexed { index, page ->
                    val name = text(page)
                    Box(modifiers = {
                        width(94)
                        height(48)
                        corners(16)
                        click(name) { setInt(current.id, index) }
                    }) {
                        Text(name, 16, 700, paperWhite)
                    }
                }
            }
        }
    }
}
