package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.components.PeaceComponents as Ui
import io.github.deanalvero.peace.components.PeaceNavController
import io.github.deanalvero.peace.components.peaceComponents
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationPlaybackTest {
    private class Preview(document: CoreDocument, observe: Boolean = true) : AutoCloseable {
        val state = RemotePlayerState(document)
        val width = mutableIntStateOf(document.width)
        val route get() = state.stringState("route").value
        val actions = mutableListOf<Int>()
        val controllers = mutableListOf<PeaceNavController>()
        private var time = 0L
        private val components = if (!observe) galleryComponents else peaceComponents { controller ->
            SideEffect { if (controller !in controllers) controllers += controller }
        }
        private val scene = ImageComposeScene(document.width, document.height) {
            RemoteDocumentPlayer(
                state, Modifier.width(width.intValue.dp).fillMaxSize(),
                customSupport = components, onAction = { id, _ -> actions += id }
            )
        }

        fun render() {
            repeat(6) { scene.render(++time * 100_000_000L).close() }
        }

        fun texts(): Map<String, SemanticsNode> = buildMap {
            fun visit(node: SemanticsNode) {
                for (text in node.config.getOrNull(SemanticsProperties.Text).orEmpty()) put(text.text, node)
                node.children.forEach(::visit)
            }
            scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }
        }

        fun tap(label: String) {
            val nodes = texts()
            val point = checkNotNull(nodes[label]) { "Missing $label in ${nodes.keys}" }.boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            render()
        }

        override fun close() = scene.close()
    }

    private fun show(bytes: ByteArray, test: Preview.() -> Unit) {
        val document = CoreDocument.decode(bytes)
        assertContentEquals(bytes, document.toByteArray())
        Preview(document).use {
            it.render()
            it.test()
        }
    }

    @Test
    fun standaloneAppBarUpdatesTheTitleAndAction() = show(topBar()) {
        assertTrue("Bergen line" in texts())
        tap("Save")
        assertTrue("Saved route" in texts())
        tap("Remove")
        assertTrue("Bergen line" in texts())
        assertTrue(controllers.isEmpty())
    }

    @Test
    fun standaloneNavigationBarWritesSelectionWithoutAGraph() = show(bottomBar()) {
        val selected = state.stringState("stop")
        assertEquals("Oslo", selected.value)
        tap("Bergen")
        assertEquals("Bergen", selected.value)
        tap("Voss")
        assertEquals("Voss", selected.value)
        assertTrue(controllers.isEmpty())
    }

    @Test
    fun scaffoldPadsBodyAndOnlyComposesTheSelectedPage() = show(timetable()) {
        assertEquals("departures", route)
        val nodes = texts()
        assertTrue(nodes.getValue("Leaving Bergen").boundsInRoot.bottom < nodes.getValue("TO").boundsInRoot.top)
        assertTrue(nodes.getValue("Myrdal").boundsInRoot.bottom < nodes.getValue("Departures").boundsInRoot.top)
        assertFalse("FROM" in nodes)
        tap("Arrivals")
        assertEquals("arrivals", route)
        assertTrue("FROM" in texts())
        assertFalse("TO" in texts())
        tap("Platforms")
        assertEquals("platforms", route)
        tap("Back")
        assertEquals("departures", route)
        assertFalse("Back" in texts())
        assertEquals(1, controllers.size)
    }

    @Test
    fun suiteUsesPlayerWidthAndRetainsSelectionAcrossResize() = show(islandGuide()) {
        assertTrue(texts().getValue("Water").boundsInRoot.right < 120f)
        tap("Water")
        assertEquals("water", route)
        width.intValue = 344
        render()

        assertTrue(texts().getValue("Water").boundsInRoot.top > 415f)
        assertTrue("Shell beach" in texts())
        tap("Ferries")
        width.intValue = 720
        render()
        assertEquals("ferries", route)
        assertTrue("West quay" in texts())
        assertEquals(1, controllers.size)
    }

    @Test
    fun buttonAndAppBarPopOneLevelAndPlayersAreIndependent() {
        val document = CoreDocument.decode(ticketOffice())
        Preview(document).use { first ->
            Preview(document, observe = false).use { second ->
                first.render()
                second.render()

                first.tap("View seat")
                first.tap("Baggage rules")
                assertEquals("rules", first.route)
                assertEquals("tickets", second.route)
                second.tap("View seat")
                assertEquals("seat", second.route)
                assertEquals("rules", first.route)
                first.tap("Return to seat")
                assertEquals("seat", first.route)
                first.tap("Back")
                assertEquals("tickets", first.route)
                assertTrue(first.controllers.single().navigate("seat"))
                first.render()
                assertEquals("seat", first.route)
                assertFalse(first.controllers.single().navigate("unknown"))
            }
        }
    }

    @Test
    fun invalidRoutesAreIgnoredAndActionsFireOnce() = show(document("Graph", layout = true) {
        navigation("missing") {
            component(Ui.Scaffold) {
                component(Ui.NavHost)
                component(Ui.NavigationBar) {
                    component(Ui.NavigationItem, Ui.Route to "bad", Ui.Label to "Missing",
                        modifiers = { click(text("Disabled")) { op(Rc.Host, 1) } })
                    component(Ui.NavigationItem, Ui.Route to "two", Ui.Label to "Second",
                        modifiers = { click(text("Second")) { op(Rc.Host, 2) } })
                }
            }
            destination("one", "First") { label(text("Primary"), 16, 600, ink) }
            destination("one", "Duplicate") { label(text("Ignored"), 16, 600, ink) }
            destination("two", "Second") {
                component(Ui.Back, Ui.Label to "Previous",
                    modifiers = { click(text("Go back")) { op(Rc.Host, 3) } })
            }
        }
    }) {
        assertEquals("one", route)
        assertTrue("Primary" in texts())
        assertFalse("Ignored" in texts())
        tap("Missing")
        assertTrue(actions.isEmpty())
        tap("Second")
        assertEquals("two", route)
        tap("Previous")
        assertEquals("one", route)
        assertEquals(listOf(2, 3), actions)
    }

    @Test
    fun disabledItemCannotChangeRouteOrRunDocumentActions() = show(document("Disabled", layout = true) {
        navigation("home") {
            component(Ui.Scaffold) {
                component(Ui.NavHost)
                component(Ui.NavigationBar) {
                    component(
                        Ui.NavigationItem,
                        Ui.Route to "settings",
                        Ui.Label to "Settings",
                        modifiers = { click(text("Settings"), enabled = false) { op(Rc.Host, 42) } }
                    )
                }
            }
            destination("home", "Home") { label(text("Welcome"), 16, 600, ink) }
            destination("settings", "Preferences") { label(text("Edit"), 16, 600, ink) }
        }
    }) {
        tap("Settings")
        assertTrue(actions.isEmpty())
        assertEquals("home", route)
        assertTrue("Welcome" in texts())
    }

    @Test
    fun slotsRenderOnceAndTitleUpdatesWithoutRecreatingTheGraph() = show(document("Slots", layout = true) {
        val headline = text("Pier")
        bind(headline, 0, "title")
        navigation("home") {
            component(Ui.Scaffold) {
                component(Ui.TopBar) {
                    component(Ui.TopAppBar, Ui.Title to "Ignored") {
                        component(Ui.TitleSlot) { label(headline, 18, 700, ink) }
                        component(Ui.Actions) { label(text("Info"), 14, 500, ink) }
                    }
                }
                component(Ui.NavHost)
                component(Ui.BottomBar) { label(text("Footer"), 14, 500, ink) }
                component(Ui.FloatingActionButton) { label(text("Add"), 14, 500, ink) }
            }
            destination("home", "Default") { label(text("Main"), 14, 500, ink) }
        }
    }) {
        assertTrue(texts().keys.containsAll(listOf("Pier", "Info", "Main", "Add", "Footer")))
        assertFalse("Ignored" in texts())
        state.stringState("title").value = "West pier"
        render()
        assertTrue("West pier" in texts())
        assertEquals(1, controllers.size)
    }

    @Test
    fun unselectedFitBoxProbeDoesNotInstallAControllerOrWriteTheRoute() = show(
        document("Probe", layout = true, width = 180) {
            val output = text("unchanged")
            bind(output, 0, "route")
            root {
                container(Rc.FitBox, modifiers = { screen() }) {
                    component(Ui.NavController, routeOutput = output) {
                        destination("unused", "Inactive") { label(text("Hidden"), 16, 500, ink) }
                    }
                    label(text("Fits"), 16, 500, ink)
                }
            }
        }
    ) {
        assertTrue("Fits" in texts())
        assertTrue(controllers.isEmpty())
        assertEquals("unchanged", route)
    }
}
