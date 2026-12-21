package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomComposablePlugin
import io.github.deanalvero.peace.CustomContent
import io.github.deanalvero.peace.CustomPluginRegistry
import io.github.deanalvero.peace.IntProperty
import io.github.deanalvero.peace.IntReturnProperty
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.StringProperty
import io.github.deanalvero.peace.customComponents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomPluginTest {
    private fun Creator.custom(id: Int, config: Int, modifiers: Creator.() -> Unit = {}, children: Creator.() -> Unit = {}) {
        op(Rc.Custom, id, -1, config, 0)
        modifiers()
        op(Rc.Content, id + 100)
        children()
        end()
        end()
    }

    @Test
    fun typedPluginCanInspectSlotsAndOwnOneClick() {
        val bytes = document("Plugin", layout = true) {
            val page = text("page")
            val title = text("title")
            val label = text("Tap")
            op(Rc.IntData, 60, 1)
            bind(60, 4, "value")
            root {
                op(Rc.Custom, 10, -1, page, 2)
                short(1)
                short(9)
                word(60)
                short(2)
                short(5)
                word(60)
                fill()
                height(248)
                click(label) { op(Rc.Host, 31) }
                op(Rc.Content, 110)
                custom(11, title) { custom(12, label) }
                label(label, 12, 500, ink)
                end()
                end()
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val actions = mutableListOf<Int>()
        var titleShown = false
        var observed = -1
        val plugin = object : CustomComposablePlugin<State<Int>> {
            override val name = "page"
            override val handlesClick = true

            @Composable
            override fun extract(component: CustomComponentScope): State<Int> {
                assertTrue(component.hasProperty(IntProperty(1)))
                assertFalse(component.hasProperty(StringProperty(1)))
                assertEquals("default", component.textState(StringProperty(1, "default")).value)
                return component.intState(IntProperty(1))
            }

            @Composable
            override fun Content(data: State<Int>, component: CustomComponentScope, modifier: Modifier) {
                val tap = assertNotNull(component.onClick)
                assertNull(component.onDoubleClick)
                assertNull(component.onLongClick)
                val update = component.returnIntHandler(IntReturnProperty(2))
                val value = data.value
                SideEffect { observed = value }
                assertEquals(2, component.childCount)
                assertNull(component.customChild(-1))
                assertNull(component.customChild(1))
                assertNull(component.customChild(2))
                assertNull(component.customChild("missing"))
                val title = assertNotNull(component.customChild("title"))
                assertEquals(11, title.componentId)
                Box(modifier.clickable {
                    update(value + 1)
                    tap()
                }) {
                    title.Children()
                    component.Child(1)
                }
            }
        }
        val label: CustomContent = { modifier, _ ->
            SideEffect { titleShown = true }
            Box(modifier)
        }
        val registry = CustomPluginRegistry(listOf(plugin), customComponents(mapOf("Tap" to label)))
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = registry, onAction = { id, _ -> actions += id })
        }
        try {
            repeat(4) { scene.render(it * 50_000_000L).close() }
            assertTrue(titleShown)
            assertEquals(1, observed)
            val point = Offset(120f, 100f)
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            repeat(5) { scene.render((it + 4) * 50_000_000L).close() }
            assertEquals(listOf(31), actions)
            assertEquals(2, observed)
            assertEquals(2, state.intState("value").value)
            val activations = mutableListOf<() -> Boolean>()
            fun visit(node: SemanticsNode) {
                node.config.getOrNull(SemanticsActions.OnClick)?.action?.let { activations.add(it) }
                node.children.forEach(::visit)
            }
            scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }
            assertTrue(activations.single().invoke())
            assertEquals(listOf(31, 31), actions)
            assertEquals(3, state.intState("value").value)
        } finally {
            scene.close()
        }
    }

    @Test
    fun fitBoxMeasuresPluginsOnLiveResizeAndSuppressesProbeActions() {
        val bytes = document("Alternatives", true, 680, 100) {
            val config = text("candidate")
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    custom(10, config, modifiers = { click(config) { op(Rc.Host, 10) } })
                    custom(11, config, modifiers = { click(config) { op(Rc.Host, 11) } })
                }
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val width = mutableIntStateOf(220)
        var selected = 0
        var probes = 0
        var clicks = 0
        val candidate: CustomContent = { modifier, _ ->
            SideEffect {
                if (isMeasureProbe) {
                    probes++
                    click()
                } else selected = componentId
            }
            Box(modifier.width(if (componentId == 10) 480.dp else 120.dp).height(48.dp))
        }
        val registry = customComponents(mapOf("candidate" to candidate))
        val scene = ImageComposeScene(680, 100) {
            RemoteDocumentPlayer(state, Modifier.width(width.intValue.dp), customSupport = registry, onAction = { _, _ -> clicks++ })
        }
        var time = 0L
        try {
            for ((size, expected) in listOf(220 to 11, 680 to 10, 220 to 11, 80 to 11)) {
                width.intValue = size
                repeat(10) { scene.render(++time * 100_000_000L).close() }
                assertEquals(expected, selected, "width=$size")
            }
            assertTrue(probes >= 2)
            assertEquals(0, clicks)
        } finally {
            scene.close()
        }
    }

    @Test
    fun declaredProbeSizeAvoidsComposingAScaffoldForMeasurement() {
        val bytes = document("Bounded custom content", layout = true) {
            val page = text("page")
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    custom(10, page, modifiers = { op(Rc.Height, 4, 0.f) })
                }
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        var rendered = false
        val page = object : CustomComposablePlugin<Unit> {
            override val name = "page"
            override val probeSize = DpSize(200.dp, 100.dp)

            @Composable
            override fun extract(component: CustomComponentScope) {
                assertFalse(component.isMeasureProbe)
            }

            @Composable
            override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
                Scaffold(modifier) {
                    SideEffect { rendered = true }
                    Box(Modifier.padding(it))
                }
            }
        }
        val registry = CustomPluginRegistry(page)
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = registry)
        }
        try {
            repeat(6) { scene.render(it * 100_000_000L).close() }
            assertTrue(rendered)
        } finally {
            scene.close()
        }
    }

    @Test
    fun collapsibleCandidateMustFitItsLastRequiredChild() {
        val bytes = document("Collapsible", true, 344, 300) {
            val config = text("tier")
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    container(Rc.CollapsibleColumn) {
                        custom(10, config, modifiers = { height(250) })
                    }
                    custom(11, config, modifiers = { height(80) })
                }
            }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        val viewport = mutableIntStateOf(300)
        var selected = 0
        val tier: CustomContent = { modifier, _ ->
            if (!isMeasureProbe) SideEffect { selected = componentId }
            Box(modifier.width(100.dp))
        }
        val registry = customComponents(mapOf("tier" to tier))
        val scene = ImageComposeScene(344, 300) {
            RemoteDocumentPlayer(state, documentHeight = viewport.intValue, customSupport = registry)
        }
        var time = 0L
        try {
            for ((size, expected) in listOf(300 to 10, 150 to 11, 300 to 10)) {
                viewport.intValue = size
                repeat(10) { scene.render(++time * 100_000_000L).close() }
                assertEquals(expected, selected)
            }
        } finally {
            scene.close()
        }
    }
}
