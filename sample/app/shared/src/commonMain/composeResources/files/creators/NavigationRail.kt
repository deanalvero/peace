package io.github.deanalvero.peace.demoapp

internal fun navigationRailDemo() = document("Journey navigation rail", layout = true) {
    val pages = listOf("Trips", "Stops", "Saved")
    val page = choice("destination", pages)
    val detail = lookup(page.id, listOf("Bergen · 08:25", "6 stations", "Finse · Voss"))
    root {
        container(Rc.Row, horizontal = 1, modifiers = {
            screen()
            background(mist)
        }) {
            container(Rc.Column, gap = 8, modifiers = {
                width(94)
                height(248)
                background(paperWhite)
            }) {
                pages.forEachIndexed { index, title ->
                    container(Rc.State, state = selectedIndex(page, index)) {
                        for (selected in listOf(false, true)) {
                            chip(title, selected, ControlRole.Tab, text(if (selected) "Selected" else "Not selected")) {
                                op(Rc.SetInt, page.id, index)
                            }
                        }
                    }
                }
            }
            container(Rc.Column, gap = 10, modifiers = { fill() }) {
                label(page.description, 24, 700, ink)
                label(detail, 17, 600, sea)
            }
        }
    }
}
