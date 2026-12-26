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
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

internal fun Route.ticketOfficeRoute() {
    get("/v1/ui/ticket-office.rc") {
        val headers = call.request.headers
        call.response.header(HttpHeaders.Vary, "X-Peace-Api, X-Peace-Components")
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        val api = headers["X-Peace-Api"]
        if (api != null && (api.toIntOrNull() ?: 0) < Targets.Peace8.api) {
            call.respond(HttpStatusCode.NotAcceptable)
            return@get
        }
        val components = headers["X-Peace-Components"] == "1"
        val bytes = ticketOffice("Seat 12 A", components)
        call.respondBytes(bytes, ContentType.Application.OctetStream)
    }
}

internal fun ticketOffice(seat: String, components: Boolean): ByteArray = peaceDocument(
    description = "Ticket office",
    height = 496,
    target = if (components) Targets.Peace8WithComponentsV1 else Targets.Peace8
) {
    val panel = Modifier.fillMaxWidth().padding(16.dp)
    if (components) {
        val route = namedText("route", "tickets")
        NavController("tickets", route) {
            Scaffold(topBar = { TopAppBar(backLabel = "Back") }) { NavHost() }
            Destination("tickets", "My tickets") {
                Column(panel) {
                    Text("Mountain express")
                    Navigate("seat", "View seat")
                }
            }
            Destination("seat", "Seat reservation") {
                Column(panel) {
                    Text(seat)
                    Back("Return to tickets")
                }
            }
        }
    } else {
        Column(panel) {
            Text("Mountain express")
            Text(seat)
        }
    }
}
