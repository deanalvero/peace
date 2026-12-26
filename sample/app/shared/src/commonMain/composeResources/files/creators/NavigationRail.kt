package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun navigationRailDemo() = peaceLayoutDocument("Journey navigation rail") {
    val pages = listOf("Trips", "Stops", "Saved")
    val page = choice("destination", pages)
    val detail = lookup(page.id, listOf("Bergen · 08:25", "6 stations", "Finse · Voss"))
    root {
        Row(horizontal = 1, modifiers = {
            screen()
            background(mist)
        }) {
            Column(gap = 8, modifiers = {
                width(94)
                height(248)
                background(paperWhite)
            }) {
                pages.forEachIndexed { index, title ->
                    StateLayout(state = selectedIndex(page, index)) {
                        for (selected in listOf(false, true)) {
                            chip(title, selected, ControlRole.Tab, text(if (selected) "Selected" else "Not selected")) {
                                setInt(page.id, index)
                            }
                        }
                    }
                }
            }
            Column(gap = 10, modifiers = { fill() }) {
                Text(page.description, 24, 700, ink)
                Text(detail, 17, 600, sea)
            }
        }
    }
}
