package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui

internal fun timetable() = document("Bergen rail timetable", layout = true, height = 496) {
    navigation("departures") {
        component(Ui.Scaffold) {
            component(Ui.TopAppBar)
            component(Ui.NavHost, modifiers = { screen() })
            component(Ui.NavigationBar) {
                tab("departures", "Departures") {
                    line(5, 19, 19, 5)
                    line(5, 5, 19, 5)
                    line(19, 5, 19, 19)
                }
                tab("arrivals", "Arrivals") {
                    line(5, 19, 19, 5)
                    line(5, 5, 5, 19)
                    line(5, 19, 19, 19)
                }
                tab("platforms", "Platforms") {
                    for (y in 6..18 step 6) {
                        line(4, y, 5, y)
                        line(10, y, 20, y)
                    }
                }
            }
        }
        destination("departures", "Leaving Bergen") {
            trains("TO", listOf("08:25" to "Oslo S", "08:41" to "Voss", "09:17" to "Myrdal"))
        }
        destination("arrivals", "Arriving in Bergen") {
            trains("FROM", listOf("08:12" to "Arna", "08:38" to "Voss", "09:05" to "Oslo S"))
        }
        destination("platforms", "Station guide") {
            trains("PLATFORM", listOf("01" to "Oslo services", "02" to "Local trains", "03" to "Mountain line"))
        }
    }
}

private fun Creator.trains(heading: String, rows: List<Pair<String, String>>) {
    container(Rc.Column, horizontal = 1, vertical = 4, gap = 12, modifiers = {
        page(ink)
        padding(18, 24)
    }) {
        label(text(heading), 13, 700, amber, 3)
        for ((time, place) in rows) {
            container(Rc.Row, horizontal = 1, gap = 20, modifiers = {
                fill()
                height(62)
                corners(12)
                background(0xff285552.toInt())
                padding(16, 0)
            }) {
                label(text(time), 18, 700, amber, 3)
                label(text(place), 17, 600, cream)
            }
        }
    }
}
