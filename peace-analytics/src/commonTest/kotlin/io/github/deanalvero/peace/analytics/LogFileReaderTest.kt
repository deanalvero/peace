package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.FloatItem
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import io.github.deanalvero.peace.session.TouchPhase
import io.github.deanalvero.peace.session.toLogFile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LogFileReaderTest {
    private val values = listOf(
        LogValue.IntValue(-3),
        LogValue.FloatValue(0.1f),
        LogValue.FloatValue(Float.NaN),
        LogValue.FloatValue(Float.NEGATIVE_INFINITY),
        LogValue.LongValue(9007199254740993),
        LogValue.TextValue("Grâce \"G\" \\ 日本 🚆\n\t\u0001\u2028"),
        LogValue.FloatListValue(listOf(FloatItem.Number(1.5f), FloatItem.Reference(42), FloatItem.Number(Float.NaN))),
        LogValue.TextListValue(listOf("home", "seat")),
        LogValue.Cleared,
        LogValue.Skipped("image")
    )

    private fun error(text: String): String? = assertFailsWith<LogFileException> { readLogFile(text) }.message

    @Test
    fun everythingWrittenIsReadBack() {
        val key = ComponentKey("Row", 9, "/Row[0]", role = "Checkbox", part = "back", scope = "4:1")
        val environment = phone.copy(density = 2.625f, dark = true, rtl = true)
        val entries = listOf(
            opened().copy(environment = environment, loadedMillis = 5, utcOffsetSeconds = -3600),
            opened(screen = null),
            LogEntry.Touch(TouchPhase.Cancel, 2, 1.25f, 8f),
            LogEntry.Tap(key, 0.25f, 0.75f, responds = true, longPress = true),
            LogEntry.Resized(phone.copy(width = 300)),
            LogEntry.State(StateTarget(StateKind.Property, 3, "7", "80"), LogValue.IntValue(1))
        ) + values.map { LogEntry.State(StateTarget(StateKind.Variable, 1), it) } + LogEntry.Closed
        val log = session(0L to payload, *entries.mapIndexed { index, entry -> index * 10L to entry }.toTypedArray())
        val copy = readLogFile(listOf(log, SessionLog("cut", 7, log.records, cutShort = true)).toLogFile())
        assertEquals(listOf("s", "cut"), copy.map { it.id })
        assertTrue(copy.last().cutShort)
        assertContentEquals(ticket, assertIs<LogEntry.Payload>(copy.first().records.first().entry).bytes)
        assertEquals(entries, copy.first().records.drop(1).map { it.entry })
        assertEquals(log.records.map { it.elapsedMillis }, copy.first().records.map { it.elapsedMillis })
        assertEquals(log.records.map { it.timestampMillis }, copy.first().records.map { it.timestampMillis })
    }

    @Test
    fun badFilesExplainWhatIsWrong() {
        val good = listOf(session(0L to payload, 0L to opened(), 9L to LogEntry.Closed)).toLogFile()
        assertEquals("This file is empty or incomplete.", error(""))
        assertEquals("This file is empty or incomplete.", error(good.dropLast(30)))
        assertEquals("This isn't valid JSON (line 1).", error("RC\u0000"))
        assertEquals("This isn't valid JSON (line 4).", error(good.replace("\"type\":\"opened\"", "\"type\"\"opened\"")))
        assertEquals("This isn't valid JSON (line 1).", error("[".repeat(100)))
        assertEquals("This isn't a Peace log.", error("{\"a\":1}"))
        assertEquals("This isn't a Peace log.", error("[1]"))
        assertEquals("This log needs a newer version of Peace.", error(good.replace("\"version\":1", "\"version\":2")))
        assertEquals("\"width\" is missing or invalid on line 4.", error(good.replace("\"width\":160", "\"width\":0")))
        assertEquals("\"bytes\" is missing or invalid on line 3.", error(good.replace("\"bytes\":\"AASM", "\"bytes\":\"BBBB")))
        assertEquals("\"payload\" is missing or invalid on line 4.", error(good.replace("\"payload\":\"ticket\"", "\"payload\":\"x\"")))
        assertEquals(
            "The session on line 2 doesn't start with its payload.",
            error(listOf(session(0L to LogEntry.Closed)).toLogFile())
        )
    }

    @Test
    fun unknownEventsAndFieldsAreIgnored() {
        val text = listOf(session(0L to payload, 0L to opened(), 5L to LogEntry.Closed)).toLogFile()
            .replace("\"type\":\"closed\"", "\"type\":\"future\",\"extra\":[null,true,{}]")
        assertEquals(2, readLogFile(text).single().records.size)
    }

    @Test
    fun timeNeverRunsBackwards() {
        val log = readLogFile(listOf(session(0L to payload, 50L to opened(), 20L to label("A"))).toLogFile()).single()
        assertEquals(listOf(0L, 50L, 50L), log.records.map { it.elapsedMillis })
    }
}
