package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.Back
import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.NavHost
import io.github.deanalvero.peace.components.creator.Navigate
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.components.creator.Scaffold
import io.github.deanalvero.peace.components.creator.TopAppBar
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument

internal fun ticketOffice() = peaceDocument(
    description = "Ticket office",
    target = Targets.Peace8WithComponentsV1,
    height = 496
) {
    val route = namedText("route", "tickets")
    NavController(startDestination = "tickets", currentRoute = route) {
        Scaffold(topBar = { TopAppBar(backLabel = "Back") }) { NavHost() }
        Destination("tickets", "My tickets") {
            ticket("BERGEN  /  VOSS", "Mountain express", "10:20 – 11:33") {
                Navigate("seat", "View seat")
            }
        }
        Destination("seat", "Seat reservation") {
            ticket("COACH  04", "Seat 12 A", "Window · Quiet carriage") {
                Navigate("rules", "Baggage rules")
            }
        }
        Destination("rules", "Baggage") {
            ticket("ON BOARD", "Two bags", "Maximum total weight 30 kg") {
                Back("Return to seat")
            }
        }
    }
}

private fun PeaceScope.ticket(code: String, title: String, info: String, button: PeaceScope.() -> Unit) {
    Column(Modifier.page(mint).padding(16.dp, 22.dp), gap = 18.dp) {
        Column(
            Modifier.fillMaxWidth().corners(18.dp).background(cream).padding(12.dp, 28.dp),
            gap = 12.dp
        ) {
            Text(code, 14, 700, ink, 3)
            Text(title, 24, 800, ink)
            Text(info, 16, 500, ink)
        }
        button()
    }
}
