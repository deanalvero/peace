package io.github.deanalvero.peace.components.creator

import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.createPeaceDocument
import io.github.deanalvero.peace.creator.namedText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NavigationTest {
    private fun make(block: PeaceScope.() -> Unit) =
        createPeaceDocument("Graph", target = Targets.Peace8WithComponentsV1, content = block)

    @Test
    fun forwardReferencesAndAllSlots() {
        val doc = make {
            val route = namedText("route", "home")
            NavController("home", route) {
                NavigationSuiteScaffold {
                    NavigationItem("home", "Home")
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                navigationIcon = { Text("Up") },
                                titleSlot = { Text("Example") },
                                actions = { Text("Save") }
                            )
                        },
                        bottomBar = { NavigationBar { NavigationItem("details", "Details") } },
                        floatingActionButton = { Text("Add") },
                        snackbarHost = { Text("Saved") }
                    ) { NavHost() }
                }
                Destination("home") { Navigate("details") }
                Destination("details") { Back() }
            }
        }
        assertEquals(17, doc.requiredComponents.size)
        assertTrue(doc.requiredComponents.values.all { it == 1 })
        assertEquals(0x201, doc.profile)
    }

    @Test
    fun rejectsUnknownRoutesAndInvalidParents() {
        assertFailsWith<IllegalArgumentException> { make { Destination("home") {} } }
        assertFailsWith<IllegalArgumentException> { make { NavigationItem("one", "One") } }
        assertFailsWith<IllegalArgumentException> {
            make { NavController("bad") { Destination("home") {} } }
        }
        assertFailsWith<IllegalArgumentException> {
            make { NavController("home") { repeat(2) { Destination("home") {} } } }
        }
        val error = assertFailsWith<IllegalArgumentException> {
            make { NavController("home") { Destination("home") { Navigate("missing") } } }
        }
        assertTrue(error.message.orEmpty().contains("unknown route missing"))
        assertFailsWith<IllegalArgumentException> {
            make { Scaffold(topBar = { Text("A") }) { TopAppBar(title = "B") } }
        }
        assertFailsWith<IllegalArgumentException> {
            make { NavigationBar { repeat(2) { NavigationItem("same", "Same") } } }
        }
        assertFailsWith<IllegalArgumentException> {
            make { NavController("home") { Box { Destination("home") {} } } }
        }
    }
}
