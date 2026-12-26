package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemoteDocumentPlayer
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.inspect
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemoteControlsTest {
    private class Preview(document: CoreDocument, width: Int, height: Int) : AutoCloseable {
        val player = RemotePlayerState(document)
        private val scene = ImageComposeScene(width, height) {
            RemoteDocumentPlayer(player, Modifier.fillMaxSize())
        }
        private var frame = 0L

        fun render() {
            repeat(6) { scene.render(++frame * 100_000_000L).close() }
        }

        fun nodes() = buildMap<String, SemanticsNode> {
            fun visit(node: SemanticsNode) {
                for (text in node.config.getOrNull(SemanticsProperties.Text).orEmpty()) put(text.text, node)
                for (description in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()) {
                    put(description, node)
                }
                node.children.forEach(::visit)
            }
            scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }
        }

        fun tap(title: String) {
            val point = nodes().getValue(title).boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            render()
        }

        fun swipe(start: Offset, end: Offset) {
            fun send(type: PointerEventType, point: Offset) {
                scene.sendPointerEvent(type, point, type = PointerType.Touch, timeMillis = frame * 100)
                scene.render(++frame * 100_000_000L).close()
            }
            send(PointerEventType.Press, start)
            send(PointerEventType.Move, (start + end) / 2f)
            send(PointerEventType.Move, end)
            send(PointerEventType.Release, end)
            render()
        }

        override fun close() = scene.close()
    }

    private fun show(sample: Sample, width: Int = 344, height: Int = 248, test: Preview.() -> Unit) = runBlocking {
        Preview(sample.decode(), width, height).use {
            it.render()
            it.test()
        }
    }

    @Test
    fun controlsRoundTripAndPlayWithoutHostActionsOrPlugins() = runBlocking {
        val unsupported = setOf(Rc.Custom.code, Rc.Host.code, Rc.HostNamed.code, Rc.HostMetadata.code)
        for (sample in GallerySection.Remote.samples + Sample.PackingAssistant) {
            val file = sample.file()
            val document = file.decode()
            assertContentEquals(file.bytes, document.toByteArray(), sample.name)
            assertEquals(Integration.None, sample.integration)
            assertTrue(document.inspect().operations.keys.none { it in unsupported }, sample.name)
            Preview(document, document.width, document.height).use { it.render() }
        }
    }

    @Test
    fun switchHasOneActionAndAnnouncesChanges() = show(Sample.Switch) {
        val key = "Quiet mode"
        tap(key)
        val config = nodes().getValue(key).config
        assertEquals(Role.Switch, config[SemanticsProperties.Role])
        assertEquals("On", config[SemanticsProperties.StateDescription])
        assertTrue(config[SemanticsActions.OnClick].action!!.invoke())
        render()
        assertEquals(0, player.intState("quietMode").value)
        assertEquals("Off", nodes().getValue(key).config[SemanticsProperties.StateDescription])
    }

    @Test
    fun triStateSelectionWorksFromEitherMixedCombination() = show(Sample.TriStateCheckbox) {
        val all = "All alerts"
        fun status() = nodes().getValue(all).config[SemanticsProperties.StateDescription]
        assertEquals("Mixed", status())
        tap(all)
        assertEquals("On", status())
        tap("Platform changes")
        assertEquals("Mixed", status())
        tap(all)
        assertEquals("On", status())
        tap(all)
        assertEquals("Off", status())
    }

    @Test
    fun filtersCombineAndCanBeCleared() = show(Sample.FilterChip) {
        tap("Morning")
        tap("Direct")
        assertTrue("08:25 · Direct" in nodes())
        assertTrue("14:05 · Direct" !in nodes())
        assertTrue("10:15 · One change" !in nodes())
        tap("Direct")
        assertTrue("10:15 · One change" in nodes())
    }

    @Test
    fun railAndTabsChangeTheirOwnPages() {
        show(Sample.NavigationRail) {
            tap("Saved")
            assertTrue("Finse · Voss" in nodes())
        }
        show(Sample.Tab) {
            tap("Platform")
            assertTrue("Platform 3 · Track A" in nodes())
        }
        show(Sample.ScrollableTabRow) {
            tap("Drammen")
            assertTrue("09:01" in nodes())
        }
    }

    @Test
    fun compactListsScrollToTheLastItem() {
        show(Sample.PackingAssistant, 360, 640) {
            repeat(2) { swipe(Offset(160f, 533f), Offset(160f, 161f)) }
            tap("Book")
            assertEquals("1 of 10 packed", player.stringState("progress").value)
            tap("Reset list")
            assertEquals("0 of 10 packed", player.stringState("progress").value)
        }
        show(Sample.ScrollableTabRow) {
            val y = nodes().getValue("Drammen").boundsInRoot.center.y
            repeat(2) { swipe(Offset(294f, y), Offset(34f, y)) }
            tap("Bergen")
            assertTrue("15:02" in nodes())
        }
    }

    @Test
    fun standaloneButtonsAndFieldsUpdateTheirOwnContent() {
        fun check(sample: Sample, action: String, result: String) = show(sample) {
            tap(action)
            assertTrue(result in nodes(), sample.title)
        }
        check(Sample.ListItem, "Bergen station", "Pinned")
        check(Sample.Button, "Reserve seat", "Seat 12 is yours")
        check(Sample.IconButton, "Bookmark", "Journey saved")
        check(Sample.Checkbox, "Bicycle storage", "Bicycle added · 60 NOK")
        check(Sample.Card, "Boarding details", "Platform 5 · Board at 07:50")
        check(Sample.FloatingActionButton, "Add stop", "Drammen")
        check(Sample.LinearProgressIndicator, "Next stop", "Finse")
        check(Sample.CircularProgressIndicator, "Next step", "60%")
        check(Sample.Badge, "Inbox", "All caught up")
        check(Sample.SegmentedButton, "First", "449 NOK")
        check(Sample.AssistChip, "Directions", "Follow the quay to Pier 4")
        check(Sample.BottomAppBar, "Seat", "Coach 3 · Seat 12")
        check(Sample.ToggleButton, "Direct trains", "3 direct journeys")
        show(Sample.TextField) {
            player.stringState("passenger").value = "Alex"
            render()
            assertTrue("Alex" in nodes())
            tap("Clear")
            assertEquals("", player.stringState("passenger").value)
        }
        show(Sample.RadioButton) {
            tap("No preference")
            assertEquals(2, player.intState("preference").value)
            assertEquals("Not selected", nodes().getValue("Window").config[SemanticsProperties.StateDescription])
        }
        show(Sample.SuggestionChip) {
            tap("Finse")
            assertEquals("Finse", player.stringState("destination").value)
        }
        show(Sample.InputChip) {
            tap("Remove Ada")
            assertTrue("2 passengers" in nodes())
            tap("Add everyone")
            assertTrue("3 passengers" in nodes())
        }
        show(Sample.SplitButtonLayout) {
            tap("Next ticket type")
            tap("Confirm Return")
            assertEquals("Return confirmed", player.stringState("confirmation").value)
        }
    }

    @Test
    fun packingCountsEachItemOnceAndResetsEverything() = show(Sample.PackingAssistant, 800, 1024) {
        val progress = player.stringState("progress")
        val items = nodes().filterValues { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
        assertEquals(10, items.size)
        for ((index, name) in items.keys.withIndex()) {
            tap(name)
            assertEquals("${index + 1} of 10 packed", progress.value)
        }
        assertTrue("Ready to go!" in nodes())
        tap("Reset list")
        assertEquals("0 of 10 packed", progress.value)
        assertTrue("Bergen weekend" in nodes())
        for (item in items.keys) {
            assertEquals("Not packed", nodes().getValue(item).config[SemanticsProperties.StateDescription])
        }
    }
}
