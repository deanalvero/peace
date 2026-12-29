package io.github.deanalvero.peace.session

import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.internal.Action
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.Fingerprint
import io.github.deanalvero.peace.internal.InputOptions
import io.github.deanalvero.peace.internal.Recording
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource

private val interactive = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAIABQAEAAAAoAAGAAQAAABQZgAQACoAAAADVGFwiQAQACoAAAAA" +
        "AAAAClVTRVI6bGFiZWxmABAAKwAAAAdjb25maXJtyP////7QAAAACv////8AEAAq/yVj60Hg" +
        "AAAAAAAAQ8gAAP////8AAAAAAAAAAAAAAAE70QAAAAfSABAAK///////////1tbW"
)

private val environment = PlayerEnvironment(160, 80, 1f, 1f)

private object FixedClock : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(5_000)
}

class RecordingTest {
    private val logger = MemoryLogger()
    private val time = TestTimeSource()
    private val state = RemotePlayerState(CoreDocument.decode(interactive), FixedClock) { 0 }
    private val label = StateTarget(StateKind.Variable, 1_048_618)

    private val publicFixture = RecorderOptions(maskText = false, allowDocument = { it === state.document }, allowState = { true })

    private fun recording(options: RecorderOptions = publicFixture, logger: SessionLogger = this.logger) =
        Recording(SessionRecorder(logger, options, FixedClock, time), state.player, "ticket")

    private val entries: List<LogEntry> get() = logger.sessions().flatMap { it.records }.map { it.entry }
    private val states: List<LogEntry.State> get() = entries.filterIsInstance<LogEntry.State>()

    @Test
    fun aSessionStartsWithItsPayloadThenTheCurrentValues() {
        state.stringState("label").value = "Before"
        val recording = recording()
        recording.start()
        assertTrue(entries.isEmpty())
        time += 40.milliseconds
        recording.resize(environment)
        val payload = assertIs<LogEntry.Payload>(entries[0])
        assertContentEquals(interactive, payload.bytes)
        assertEquals(
            LogEntry.Opened(payload.hash, "ticket", environment, clockMillis = 5_000),
            entries[1]
        )
        assertEquals(LogValue.TextValue("Before"), assertIs<LogEntry.State>(entries[2]).value)
        assertEquals(3, entries.size)
    }

    @Test
    fun payloadHashesAreTheSameOnEveryPlatform() {
        assertEquals("ff524384e4aed33d", Fingerprint().add(interactive).toString())
        assertEquals("182aa5102f229d23", state.document.scene.components.structure)
    }

    @Test
    fun onlyRealChangesAreLoggedWithTheirTime() {
        val recording = recording()
        recording.start()
        recording.resize(environment)
        time += 250.milliseconds
        state.stringState("label").value = "Next"
        state.stringState("label").value = "Next"
        recording.resize(environment)
        time += 50.milliseconds
        recording.resize(environment.copy(width = 200))
        state.clearOverride("label")
        recording.stop()
        state.stringState("label").value = "Later"
        assertEquals(listOf(LogValue.TextValue("Next"), LogValue.Cleared), states.map { it.value })
        assertEquals(LogEntry.Closed, entries.last())
        assertEquals(listOf(0L, 0L, 250L, 300L, 300L, 300L), logger.sessions().single().records.map { it.elapsedMillis })
        assertEquals(5_250L, logger.sessions().single().records[2].timestampMillis)
    }

    @Test
    fun invalidResizesPauseRecordingUntilTheViewportFitsAgain() {
        val recording = recording()
        recording.start()
        recording.resize(environment)
        recording.resize(environment.copy(width = 10000))
        recording.resize(environment.copy(height = 10000))
        state.stringState("label").value = "Updated"
        assertEquals(1, entries.count { it == LogEntry.Closed })
        assertTrue(states.isEmpty())
        recording.resize(environment)
        assertEquals(2, entries.count { it is LogEntry.Opened })
        assertEquals(LogValue.TextValue("Updated"), states.single().value)
    }

    @Test
    fun resettingTheDocumentOpensItAgain() {
        val recording = recording()
        recording.start()
        recording.resize(environment)
        state.stringState("label").value = "Next"
        state.reset()
        assertEquals(1, entries.count { it is LogEntry.Payload })
        assertEquals(2, entries.count { it is LogEntry.Opened })
        assertIs<LogEntry.Opened>(entries.last())
    }

    @Test
    fun sensitiveTextAndItsCopiesAreMasked() {
        val password = InputOptions(keyboard = 7, ime = 0, flags = 0, limit = 0, filter = 0, hintId = 0, contentType = 0)
        val name = password.copy(keyboard = 0)
        val recording = recording()
        recording.start()
        recording.resize(environment)
        recording.changed(label, "s3cret", password)
        recording.changed(label.copy(id = 2), "Password: s3cret")
        recording.changed(label.copy(id = 3), "Ada", name)
        assertEquals(
            listOf("••••••", "•".repeat(16), "Ada"),
            states.map { assertIs<LogValue.TextValue>(it.value).value }
        )
        for (type in listOf(7, 8, 9, 12, 13, 14)) assertTrue(name.copy(contentType = type).sensitive)
    }

    @Test
    fun maskTextHidesAllStringsAndPluginLists() {
        val recording = recording(publicFixture.copy(maskText = true))
        recording.start()
        recording.resize(environment)
        val field = InputOptions(keyboard = 0, ime = 0, flags = 0, limit = 0, filter = 0, hintId = 0, contentType = 0)
        recording.changed(label, "Ada", field)
        recording.changed(label.copy(id = 2), "Oslo")
        assertEquals(listOf("•••", "••••"), states.map { assertIs<LogValue.TextValue>(it.value).value })
        recording.changed(StateTarget(StateKind.Plugin, 2, "values"), listOf("Ada", "Oslo"))
        assertEquals(LogValue.TextListValue(listOf("•••", "••••")), states.last().value)
    }

    @Test
    fun callbacksRunOnlyAfterTheOutermostEditCommits() {
        val events = mutableListOf<Int>()
        val callbacks = Callbacks({ id, _ -> events.add(id) }, { _, _, _ -> })
        fun dispatch(id: Int) = state.player.dispatch(listOf(Action.Host(id, null)), callbacks)
        assertFailsWith<IllegalStateException> {
            state.edit {
                edit { dispatch(1) }
                error("rollback")
            }
        }
        state.edit {
            dispatch(2)
            edit { dispatch(3) }
            assertTrue(events.isEmpty())
        }
        assertEquals(listOf(2, 3), events)
    }

    @Test
    fun aFailingLoggerStopsTheRecordingAndNothingElse() {
        var calls = 0
        val recording = recording(logger = {
            calls++
            error("Disk full")
        })
        recording.start()
        recording.resize(environment)
        state.stringState("label").value = "Next"
        assertEquals("Next", state.stringState("label").value)
        assertEquals(1, calls)
    }
}
