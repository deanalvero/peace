package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier as UiModifier
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.TypefaceResolver
import io.github.deanalvero.peace.analytics.HeatmapQuery
import io.github.deanalvero.peace.analytics.heatmap
import io.github.deanalvero.peace.analytics.readLogFile
import io.github.deanalvero.peace.components.PeaceNavController
import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.NavHost
import io.github.deanalvero.peace.components.creator.NavigationBar
import io.github.deanalvero.peace.components.creator.NavigationItem
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.components.creator.Scaffold
import io.github.deanalvero.peace.components.peaceComponents
import io.github.deanalvero.peace.creator.Modifier as WireModifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref
import io.github.deanalvero.peace.session.ActionPhase
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.RecorderOptions
import io.github.deanalvero.peace.session.toLogFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Rule

class StorefrontReleaseTest {
    @get:Rule
    val uiThread = UiThreadRule()

    private val tabs = listOf("Home", "Me", "Cart", "More", "AI")

    private fun store(accountLabel: String = "Account panel") = peaceDocument(
        description = "Juniper Market", width = 400, height = 720,
        target = Targets.Peace8WithComponentsV1
    ) {
        val route = namedText("route", "home")
        val summary = namedText("summary", "Cart is empty")
        NavController("home", route) {
            Scaffold(bottomBar = {
                NavigationBar {
                    for (tab in tabs) NavigationItem(tab.lowercase(), tab)
                }
            }) { NavHost() }
            Destination("home") {
                Text("Add mug", modifier = WireModifier.onClick { hostAction("cart.add", "mug") })
            }
            Destination("me") { Text(accountLabel) }
            Destination("cart") { Text(summary) }
            Destination("more") { Text("Support panel") }
            Destination("ai") { Text("Assistant panel") }
        }
    }

    @Test
    fun fiveTabsKeepACartUpdateAndRecordTheOriginOfTheTap() {
        SessionStage(store(), screen = "store").use { stage ->
            stage.settle()
            stage.tap("Add mug")
            assertEquals(listOf("cart.add"), stage.actions)

            stage.state.stringState("summary").value = "One mug"
            for (label in tabs.drop(1) + listOf("Home", "Cart")) {
                stage.tap(label)
                assertEquals(label.lowercase(), stage.state.stringState("route").value)
                assertEquals(label == "Cart", "One mug" in stage.nodes())
            }
            val sessions = readLogFile(stage.logger.sessions().toLogFile())
            val onCart = requireNotNull(sessions.heatmap(HeatmapQuery("store", "cart")))
            assertEquals(1, onCart.taps.size)
        }
    }

    @Test
    fun aMissingNavigationPluginDoesNotRenderInactiveDestinations() {
        SessionStage(store(), support = null, recorded = false).use { stage ->
            stage.settle()
            val visible = stage.nodes().keys
            assertFalse("Account panel" in visible)
            assertFalse("Cart is empty" in visible)
            assertFalse("Assistant panel" in visible)
        }
    }

    @Test
    fun disabledContainersBlockChildActions() {
        fun content(enabled: Boolean) = peaceDocument("Cart") {
            val available = enabled
            Box(modifier = WireModifier.semantics { this.enabled = available }) {
                Text("Add mug", modifier = WireModifier.onClick { hostAction("cart.add") })
            }
        }
        val at = SessionStage(content(true), recorded = false).use { stage ->
            stage.settle()
            val point = stage.point("Add mug")
            stage.tap(point)
            assertEquals(listOf("cart.add"), stage.actions)
            point
        }
        SessionStage(content(false), recorded = false).use { stage ->
            stage.settle()
            stage.tap(at)
            assertTrue(stage.actions.isEmpty())
        }
    }

    @Test
    fun resettingAMountedPlayerKeepsRouteAndScreenConsistent() {
        SessionStage(store()).use { stage ->
            stage.settle()
            stage.tap("Cart")
            assertTrue("Cart is empty" in stage.nodes())
            stage.state.reset()
            stage.settle()
            assertTrue("Add mug" in stage.nodes())
            assertFalse("Cart is empty" in stage.nodes())
            assertEquals("home", stage.state.stringState("route").value)
        }
    }

    @Test
    fun parentRecompositionWithInlineRegistryKeepsTheController() {
        val state = RemotePlayerState(CoreDocument.decode(store()))
        val tick = mutableIntStateOf(0)
        var current: PeaceNavController? = null
        val scene = ImageComposeScene(400, 720) {
            RemoteDocumentPlayer(
                state, UiModifier.fillMaxSize(), debugMode = tick.intValue,
                customSupport = peaceComponents { nav -> SideEffect { current = nav } }
            )
        }
        var time = 0L
        fun render() = repeat(12) { scene.render(++time * 25_000_000L).close() }
        try {
            render()
            val original = requireNotNull(current)
            assertTrue(original.select("cart"))
            render()
            assertEquals("cart", state.stringState("route").value)
            tick.intValue++
            render()
            assertSame(original, current)
            assertEquals("cart", state.stringState("route").value)
        } finally {
            scene.close()
        }
    }

    @Test
    fun staticSansLabelDoesNotReadAnUnrelatedClock() {
        val bytes = peaceLayoutDocument("Clock dependency") {
            expression(valueId(), ref(1))
            val label = text("Static label")
            root { Text(label, 16, 400, 0xff000000.toInt(), family = 1) }
        }
        val state = RemotePlayerState(CoreDocument.decode(bytes))
        state.updateTime(0f)
        var resolves = 0
        val resolver = TypefaceResolver { name, _, _ ->
            if (name == "sans-serif") resolves++
            null
        }
        val scene = ImageComposeScene(344, 248) {
            RemoteDocumentPlayer(state, UiModifier.fillMaxSize(), typefaceResolver = resolver)
        }
        var time = 0L
        fun frame() = scene.render(++time * 25_000_000L).close()
        try {
            repeat(10) { frame() }
            assertTrue(resolves > 0)
            resolves = 0
            repeat(8) {
                state.updateTime((it + 1) * 25f)
                frame()
            }
            assertEquals(0, resolves)
        } finally {
            scene.close()
        }
    }

    @Test
    fun aFailedEditMustNotReachTheRecorder() {
        SessionStage(store()).use { stage ->
            stage.settle()
            val summary = stage.state.stringState("summary")
            val before = summary.value
            assertFailsWith<IllegalStateException> {
                stage.state.edit {
                    edit { summary.value = "Cancelled change" }
                    error("Roll back this edit")
                }
            }
            assertEquals(before, summary.value)
            assertFalse(stage.entries.filterIsInstance<LogEntry.State>().any {
                it.value == LogValue.TextValue("Cancelled change")
            })
            stage.state.edit {
                summary.value = "Intermediate"
                summary.value = "Cancelled change"
            }
            val changes = stage.entries.filterIsInstance<LogEntry.State>()
            assertEquals(1, changes.count { it.value == LogValue.TextValue("Cancelled change") })
            assertFalse(changes.any { it.value == LogValue.TextValue("Intermediate") })
        }
    }

    @Test
    fun strictRecordingPolicyDoesNotExportPersonalizedContent() {
        val marker = "TEST-PRIVATE-ACCOUNT-881"
        val bytes = store(accountLabel = marker)
        SessionStage(bytes, options = RecorderOptions(maskText = true)).use { stage ->
            stage.settle()
            assertTrue("Add mug" in stage.nodes())
            assertFalse(marker in stage.nodes())
            assertTrue(stage.entries.isEmpty())
            val imported = readLogFile(stage.logger.sessions().toLogFile())
            val entries = imported.flatMap { log -> log.records.map { it.entry } }

            assertFalse(entries.filterIsInstance<LogEntry.Payload>().any { marker in it.bytes.decodeToString() })
        }
    }

    @Test
    fun recorderDoesNotGiveLoggersWriteAccessToTheDocument() {
        val bytes = store()
        SessionStage(bytes).use { stage ->
            stage.settle()
            val exposed = stage.entries.filterIsInstance<LogEntry.Payload>().first().bytes
            val initial = stage.state.document.toByteArray()
            exposed[0] = (exposed[0].toInt() xor 1).toByte()
            assertTrue(initial.contentEquals(stage.state.document.toByteArray()))
        }
    }

    @Test
    fun hostOutcomesAreCorrelatedWithoutLeakingActionValues() {
        val options = publicFixtureOptions.copy(allowAction = { it == "cart.add" })
        SessionStage(store(), options = options).use { stage ->
            stage.settle()
            assertEquals(null, stage.state.beginAction("unapproved"))
            val action = requireNotNull(stage.state.beginAction("cart.add"))
            action.accepted()
            action.finish(false)
            action.finish(true)
            val log = readLogFile(stage.logger.sessions().toLogFile()).single()
            val events = log.records.map { it.entry }.filterIsInstance<LogEntry.Action>()
            assertEquals(listOf(ActionPhase.Dispatched, ActionPhase.Accepted, ActionPhase.Failed), events.map { it.phase })
            assertEquals(1, events.map { it.correlation }.distinct().size)
        }
    }

    @Test
    fun stateAndPayloadAreFilteredIndependently() {
        val document = CoreDocument.decode(store())
        val options = RecorderOptions(allowDocument = { it === document })
        SessionStage(document.toByteArray(), options = options, document = document).use { stage ->
            stage.settle()
            stage.state.stringState("summary").value = "Private"
            assertEquals(1, stage.entries.filterIsInstance<LogEntry.Payload>().size)
            assertTrue(stage.entries.filterIsInstance<LogEntry.State>().isEmpty())
        }
    }
}
