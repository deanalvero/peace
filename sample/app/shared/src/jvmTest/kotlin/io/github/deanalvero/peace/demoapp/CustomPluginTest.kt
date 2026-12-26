package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.BitmapLoader
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.CustomComponentScope
import io.github.deanalvero.peace.CustomComposablePlugin
import io.github.deanalvero.peace.CustomContent
import io.github.deanalvero.peace.CustomPluginRegistry
import io.github.deanalvero.peace.IntProperty
import io.github.deanalvero.peace.IntReturnProperty
import io.github.deanalvero.peace.LocalCustomComponent
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.StringProperty
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.customComponents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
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
            override fun supports(component: CustomComponentScope) = true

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

    private class TapPlugin(
        private val seen: MutableList<Pair<String, Boolean>>,
        private val label: String,
        private val accepts: Boolean = true,
        override val name: String = "tap",
        override val handlesClick: Boolean = true
    ) : CustomComposablePlugin<Unit> {
        @Composable
        override fun extract(component: CustomComponentScope): Unit? = if (accepts) Unit else null

        @Composable
        override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
            val click = component.onClick
            assertSame(component, LocalCustomComponent.current)
            SideEffect { seen += label to (click != null) }
            if (click == null) Box(modifier) else Box(modifier.clickable(onClick = click))
        }
    }

    private fun ImageComposeScene.tap(x: Int, y: Int) {
        val point = Offset(x.toFloat(), y.toFloat())
        sendPointerEvent(PointerEventType.Press, point)
        sendPointerEvent(PointerEventType.Release, point)
    }

    private fun ImageComposeScene.clickActions(): Int {
        fun count(node: SemanticsNode): Int =
            (if (SemanticsActions.OnClick in node.config) 1 else 0) + node.children.sumOf { count(it) }
        return semanticsOwners.sumOf { count(it.rootSemanticsNode) }
    }

    @Test
    fun clicksReachThePluginThatRendersInEveryRegistryArrangement() {
        val document = CoreDocument.decode(document("Tap", layout = true) {
            val config = text("tap")
            root {
                custom(10, config, modifiers = {
                    fill()
                    height(248)
                    click(config) { op(Rc.Host, 31) }
                })
            }
        })
        val seen = mutableListOf<Pair<String, Boolean>>()
        val plugin = TapPlugin(seen, "plugin")
        val declining = TapPlugin(seen, "declining", accepts = false)
        val passive = TapPlugin(seen, "passive", handlesClick = false)
        val other = TapPlugin(seen, "other", name = "other")
        val plain = customComponents(mapOf("tap" to { modifier, _ ->
            val owned = onClick != null
            SideEffect { seen += "plain" to owned }
            Box(modifier)
        }))
        val inner = CustomPluginRegistry(plugin)
        val arrangements = listOf(
            "direct" to inner to ("plugin" to true),
            "last registered" to CustomPluginRegistry(passive, plugin) to ("plugin" to true),
            "declined in one registry" to CustomPluginRegistry(plugin, declining) to ("plugin" to true),
            "fallback" to CustomPluginRegistry(listOf(other), inner) to ("plugin" to true),
            "nested twice" to CustomPluginRegistry(listOf(other), CustomPluginRegistry(emptyList(), inner)) to ("plugin" to true),
            "merged left" to inner + CustomPluginRegistry(other) to ("plugin" to true),
            "merged right" to CustomPluginRegistry(other) + inner to ("plugin" to true),
            "right wins" to CustomPluginRegistry(passive) + inner to ("plugin" to true),
            "declined to fallback" to CustomPluginRegistry(listOf(declining), inner) to ("plugin" to true),
            "declined to merged" to inner + CustomPluginRegistry(declining) to ("plugin" to true),
            "declined to passive" to CustomPluginRegistry(listOf(declining), CustomPluginRegistry(passive)) to ("passive" to false),
            "declined to plain" to CustomPluginRegistry(listOf(declining), plain) to ("plain" to false),
            "merged fallback" to CustomPluginRegistry(listOf(declining), plain) + CustomPluginRegistry(other) to ("plain" to false),
            "nothing registered" to CustomPluginRegistry(other) + CustomPluginRegistry(declining) to null
        )
        for ((arrangement, expected) in arrangements) {
            val (name, registry) = arrangement
            seen.clear()
            val actions = mutableListOf<Int>()
            val scene = ImageComposeScene(344, 248) {
                RemoteDocumentPlayer(
                    RemotePlayerState(document), Modifier.fillMaxSize(),
                    customSupport = registry, onAction = { id, _ -> actions += id }
                )
            }
            try {
                repeat(4) { scene.render(it * 50_000_000L).close() }
                assertEquals(listOfNotNull(expected), seen.distinct(), name)
                assertEquals(1, scene.clickActions(), name)
                scene.tap(120, 100)
                repeat(4) { scene.render((it + 4) * 50_000_000L).close() }
                assertEquals(listOf(31), actions, name)
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun probeSizeAppliesInsideAFallbackRegistry() {
        val document = CoreDocument.decode(document("Bounded fallback", layout = true) {
            val page = text("page")
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    custom(10, page, modifiers = { op(Rc.Height, 4, 0.f) })
                }
            }
        })
        var rendered = false
        val page = object : CustomComposablePlugin<Unit> {
            override val name = "page"
            override val probeSize = DpSize(200.dp, 100.dp)
            override fun supports(component: CustomComponentScope) = true

            @Composable
            override fun extract(component: CustomComponentScope) = assertFalse(component.isMeasureProbe)

            @Composable
            override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
                SideEffect { rendered = true }
                Box(modifier)
            }
        }
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(
                RemotePlayerState(document), Modifier.fillMaxSize(),
                customSupport = CustomPluginRegistry(emptyList(), CustomPluginRegistry(page))
            )
        }
        try {
            repeat(6) { scene.render(it * 100_000_000L).close() }
            assertTrue(rendered)
        } finally {
            scene.close()
        }
    }

    @Test
    fun fitBoxUsesTheAcceptedPluginSizeWhenAnOverrideDeclines() {
        val document = CoreDocument.decode(document("Alternatives", layout = true) {
            val first = text("first")
            val second = text("second")
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    custom(10, first)
                    custom(11, second)
                }
            }
        })
        var selected = 0
        fun plugin(config: String, width: Int, accepts: Boolean) = object : CustomComposablePlugin<Unit> {
            override val name = config
            override val probeSize = DpSize(width.dp, 40.dp)

            @Composable
            override fun extract(component: CustomComponentScope): Unit? = if (accepts) Unit else null

            @Composable
            override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
                assertFalse(component.isMeasureProbe)
                SideEffect { selected = component.componentId }
                Box(modifier.size(probeSize))
            }
        }
        val base = CustomPluginRegistry(plugin("first", 100, true), plugin("second", 60, true))
        val registry = base + CustomPluginRegistry(plugin("first", 500, false))
        val viewport = mutableIntStateOf(344)
        val state = RemotePlayerState(document)
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.width(viewport.intValue.dp), customSupport = registry)
        }
        var time = 0L
        try {
            for ((width, expected) in listOf(344 to 10, 80 to 11, 344 to 10)) {
                viewport.intValue = width
                repeat(8) { scene.render(++time * 50_000_000L).close() }
                assertEquals(expected, selected)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun declinedPluginsAndMeasureProbesDoNotLoadImages() {
        val state = RemotePlayerState(CoreDocument.decode(document("Images", layout = true) {
            val candidate = text("candidate")
            for (id in 60..62) {
                op(Rc.Bitmap, id, 1, (1 shl 16) or 1)
                data("sample:$id".encodeToByteArray())
            }
            root {
                container(Rc.FitBox, modifiers = { fill() }) {
                    custom(10, candidate)
                    custom(11, candidate)
                }
            }
        }))
        val requests = mutableListOf<String>()
        val loader = BitmapLoader { url ->
            requests += url
            ImageBitmap(1, 1)
        }
        val plugin = object : CustomComposablePlugin<Unit> {
            override val name = "candidate"

            @Composable
            override fun extract(component: CustomComponentScope) = Unit

            @Composable
            override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) {
                val first = component.componentId == 10
                component.imageState(if (first) 60 else 61).value
                Box(modifier.width(if (first) 500.dp else 100.dp).height(40.dp))
            }
        }
        val declining = object : CustomComposablePlugin<Unit> {
            override val name = "candidate"

            @Composable
            override fun extract(component: CustomComponentScope): Unit? {
                component.imageState(62)
                return null
            }

            @Composable
            override fun Content(data: Unit, component: CustomComponentScope, modifier: Modifier) = error("Declined")
        }
        val registry = CustomPluginRegistry(plugin, declining)
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), bitmapLoader = loader, customSupport = registry)
        }
        try {
            repeat(10) { scene.render(it * 50_000_000L).close() }
            assertEquals(listOf("sample:61"), requests)
        } finally {
            scene.close()
        }
    }

    @Test
    fun imagesLoadAndSwapWithoutRecomposingExtraction() {
        val colors = listOf(0xffff0000.toInt(), 0xff0000ff.toInt())
        val state = RemotePlayerState(CoreDocument.decode(document("Images", layout = true) {
            colors.forEachIndexed { index, color -> op(Rc.Bitmap, 60 + index, (3 shl 16) or 1, 1, 4, color) }
            op(Rc.IntData, 70, 60)
            bind(70, 4, "picture")
            root {
                op(Rc.Custom, 10, -1, text("image"), 1)
                opProperty(1, 9, 70)
                fill()
                height(248)
                op(Rc.Content, 110)
                end()
                end()
            }
        }))
        val placeholder by lazy { ImageBitmap(2, 2) }
        val shown = mutableListOf<ImageBitmap?>()
        var extractions = 0
        val plugin = object : CustomComposablePlugin<State<Int>> {
            override val name = "image"

            @Composable
            override fun extract(component: CustomComponentScope): State<Int> {
                SideEffect { extractions++ }
                return component.intState(IntProperty(1, -1))
            }

            @Composable
            override fun Content(data: State<Int>, component: CustomComponentScope, modifier: Modifier) {
                val image = component.imageState(data.value).value ?: placeholder
                SideEffect { if (shown.lastOrNull() !== image) shown += image }
                Box(modifier)
            }
        }
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = CustomPluginRegistry(plugin))
        }
        fun pixel() = assertNotNull(shown.last()).toPixelMap()[0, 0].toArgb()
        var time = 0L
        try {
            repeat(6) { scene.render(++time * 50_000_000L).close() }
            assertSame(placeholder, shown.first())
            assertEquals(colors[0], pixel())
            val initial = extractions
            state.intState("picture").value = 61
            repeat(12) { scene.render(++time * 50_000_000L).close() }
            assertEquals(colors[1], pixel())
            state.intState("picture").value = -1
            repeat(4) { scene.render(++time * 50_000_000L).close() }
            assertSame(placeholder, shown.last())
            assertEquals(initial, extractions)
        } finally {
            scene.close()
        }
    }

    @Test
    fun lookoutRequiresTypedPropertiesAndDisablesLikesWithoutAnAction() {
        fun render(tintType: Int): Boolean {
            val state = RemotePlayerState(CoreDocument.decode(document("Like", layout = true) {
                val config = text(LookoutComponents.Like)
                root {
                    op(Rc.Custom, 10, -1, config, 2)
                    opProperty(LookoutComponents.Count, 0, 12)
                    opProperty(LookoutComponents.Tint, tintType, amber)
                    fill()
                    height(48)
                    op(Rc.Content, 110)
                    end()
                    end()
                }
            }))
            val scene = ImageComposeScene(344, 248) {
                RemoteDocumentPlayer(state, Modifier.fillMaxSize(), customSupport = galleryComponents)
            }
            fun disabled(node: SemanticsNode): Boolean =
                SemanticsProperties.Disabled in node.config || node.children.any(::disabled)
            return try {
                repeat(4) { scene.render(it * 50_000_000L).close() }
                scene.semanticsOwners.any { disabled(it.rootSemanticsNode) }
            } finally {
                scene.close()
            }
        }
        assertTrue(render(8))
        assertFalse(render(0))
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
