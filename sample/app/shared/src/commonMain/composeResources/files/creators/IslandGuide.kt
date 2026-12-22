package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui

internal fun islandGuide() = document("Island field guide", layout = true, width = 720, height = 512) {
    navigation("walks") {
        component(Ui.NavigationSuiteScaffold, modifiers = { screen() }) {
            tab("walks", "Walks") {
                line(2, 19, 12, 4)
                line(12, 4, 22, 19)
                line(22, 19, 2, 19)
                line(8, 11, 16, 11)
            }
            tab("water", "Water") {
                for (y in 7..17 step 5) {
                    line(3, y, 9, y - 2)
                    line(9, y - 2, 15, y + 2)
                    line(15, y + 2, 21, y)
                }
            }
            tab("ferries", "Ferries") {
                rect(7, 5, 17, 12)
                line(3, 12, 21, 12)
                line(3, 12, 7, 19)
                line(21, 12, 17, 19)
                line(7, 19, 17, 19)
            }
            component(Ui.Scaffold) {
                component(Ui.TopAppBar)
                component(Ui.NavHost, modifiers = { screen() })
            }
        }
        destination("walks", "Island walks") {
            guidePage("01", "Beacon trail", "4.8 km round trip", "Follow the blue markers", mint)
        }
        destination("water", "Swimming spots") {
            guidePage("02", "Shell beach", "12 min from the pier", "Lifeguard on duty until 17:00", 0xffc1d7fc.toInt())
        }
        destination("ferries", "Return crossings") {
            guidePage("03", "West quay", "16:10   /   17:30   /   19:00", "Board at gate 2", amber)
        }
    }
}

private fun Creator.guidePage(number: String, name: String, detail: String, note: String, tint: Int) {
    container(Rc.Column, horizontal = 1, vertical = 4, gap = 14, modifiers = {
        page(tint)
        padding(22, 32)
    }) {
        label(text("ISLAND NOTES   /   $number"), 13, 700, ink, 3)
        label(text(name), 32, 800, ink)
        container(Rc.Column, horizontal = 1, gap = 10, modifiers = {
            fill()
            corners(16)
            background(cream)
            padding(18, 22)
        }) {
            label(text(detail), 18, 700, ink)
            label(text(note), 15, 500, ink)
        }
        drawing(248, 94) {
            color(0xfff5f1de)
            circle(190, 30, 24)
            color(0xff598b7e)
            oval(60, 42, 212, 88)
            color(0xff153d39)
            oval(0, 32, 134, 92)
            rect(56, 12, 66, 42)
            rect(53, 10, 69, 14)
            color(0xfffcaa4d)
            circle(61, 20, 3)
            color(0xff367571)
            rect(0, 62, 248, 94)
            color(0xffd2ece0)
            for (x in listOf(28, 94, 167, 193)) rect(x, 71, x + 16, 73)
            for (x in listOf(63, 139, 182)) rect(x, 82, x + 24, 84)
        }
    }
}
