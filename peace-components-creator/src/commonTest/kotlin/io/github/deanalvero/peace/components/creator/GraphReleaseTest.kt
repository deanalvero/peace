package io.github.deanalvero.peace.components.creator

import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.peaceDocument
import kotlin.test.Test
import kotlin.test.assertFailsWith

class GraphReleaseTest {
    @Test
    fun shellWithoutAPlaceToRenderItsDestinationIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("Juniper", target = Targets.Peace8WithComponentsV1) {
                NavController("home") {
                    Scaffold { Text("Shell only") }
                    Destination("home") { Text("Invisible page") }
                }
            }
        }
    }

    @Test
    fun destinationsAloneKeepTheirImplicitHost() {
        peaceDocument("Juniper", target = Targets.Peace8WithComponentsV1) {
            NavController("home") { Destination("home") { Text("Visible page") } }
        }
    }

    @Test
    fun nestedControllerCannotSupplyTheOuterHost() {
        assertFailsWith<IllegalArgumentException> {
            peaceDocument("Nested", target = Targets.Peace8WithComponentsV1) {
                NavController("home") {
                    NavController("inner") {
                        NavHost()
                        Destination("inner") { Text("Nested page") }
                    }
                    Destination("home") { Text("Home") }
                }
            }
        }
    }
}
