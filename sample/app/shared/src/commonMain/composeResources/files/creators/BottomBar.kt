package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui

internal fun bottomBar() = document("Choose a stop", layout = true, height = 80) {
    val stops = listOf("Oslo", "Voss", "Bergen")
    val selected = text(stops.first())
    bind(selected, 0, "stop")
    root {
        component(Ui.NavigationBar, textIds = mapOf(Ui.SelectedRoute to selected)) {
            for (stop in stops) {
                val name = text(stop)
                component(
                    Ui.NavigationItem,
                    Ui.Route to stop,
                    Ui.Label to stop,
                    modifiers = { click(name) { op(Rc.SetText, selected, name) } }
                )
            }
        }
    }
}
