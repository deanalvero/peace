package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui

internal fun ticketOffice() = document("Ticket office", layout = true, height = 496) {
    navigation("tickets") {
        component(Ui.Scaffold) {
            component(Ui.TopAppBar, Ui.BackLabel to "Back")
            component(Ui.NavHost, modifiers = { screen() })
        }
        destination("tickets", "My tickets") {
            ticket("BERGEN  /  VOSS", "Mountain express", "10:20 – 11:33") {
                component(Ui.Navigate, Ui.Route to "seat", Ui.Label to "View seat")
            }
        }
        destination("seat", "Seat reservation") {
            ticket("COACH  04", "Seat 12 A", "Window · Quiet carriage") {
                component(Ui.Navigate, Ui.Route to "rules", Ui.Label to "Baggage rules")
            }
        }
        destination("rules", "Baggage") {
            ticket("ON BOARD", "Two bags", "Maximum total weight 30 kg") {
                component(Ui.Back, Ui.Label to "Return to seat")
            }
        }
    }
}

private fun Creator.ticket(code: String, title: String, info: String, button: Creator.() -> Unit) {
    container(Rc.Column, gap = 18, modifiers = {
        page(mint)
        padding(16, 22)
    }) {
        container(Rc.Column, gap = 12, modifiers = {
            fill()
            corners(18)
            background(cream)
            padding(12, 28)
        }) {
            label(text(code), 14, 700, ink, 3)
            label(text(title), 24, 800, ink)
            label(text(info), 16, 500, ink)
        }
        button()
    }
}
