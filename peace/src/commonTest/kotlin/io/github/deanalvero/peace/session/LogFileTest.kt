package io.github.deanalvero.peace.session

import kotlin.test.Test
import kotlin.test.assertEquals

class LogFileTest {
    private fun events(vararg entries: LogEntry): List<String> {
        val records = entries.mapIndexed { index, entry -> LogRecord("s", index.toLong(), 100L + index, index.toLong(), 0, entry) }
        return listOf(SessionLog("s", 100, records)).toLogFile().lines().drop(2).dropLast(3).map { it.removeSuffix(",") }
    }

    private fun value(value: LogValue): String =
        events(LogEntry.State(StateTarget(StateKind.Variable, 7), value)).single().substringAfter("\"id\":7,").removeSuffix("}")

    @Test
    fun sessionsAndEventsShareOneDocument() {
        assertEquals("{\"format\":\"peace-log\",\"version\":1,\"sessions\":[\n]}\n", emptyList<SessionLog>().toLogFile())
        val record = LogRecord("a", 0, 5, 0, 2, LogEntry.Closed)
        assertEquals(
            """
            {"format":"peace-log","version":1,"sessions":[
            {"id":"a","started":5,"events":[
            {"t":0,"view":2,"type":"closed"}
            ]},
            {"id":"b","started":6,"cutShort":true,"events":[
            ]}
            ]}

            """.trimIndent(),
            listOf(SessionLog("a", 5, listOf(record)), SessionLog("b", 6, emptyList(), cutShort = true)).toLogFile()
        )
    }

    @Test
    fun everyEntryKeepsItsFields() {
        val environment = PlayerEnvironment(344, 640, 2.625f, 1.25f, dark = true, rtl = true)
        val key = ComponentKey("Row", 1018, "/Root[0]/Row[0]", role = "Checkbox", part = "back", scope = "12:3")
        assertEquals(
            listOf(
                """{"t":0,"type":"payload","hash":"h","structure":"s","textOnCircle":true,"bytes":"AQI="}""",
                """{"t":1,"type":"opened","payload":"h","screen":"packing","width":344,"height":640,"density":2.625,"fontScale":1.25,"dark":true,"rtl":true,"clock":9,"loaded":4,"utcOffset":3600}""",
                """{"t":2,"type":"touch","phase":"down","x":1.5,"y":2.5}""",
                """{"t":3,"type":"tap","component":{"type":"Row","role":"Checkbox","id":1018,"path":"/Root[0]/Row[0]","part":"back","scope":"12:3"},"u":0.5,"v":0.25,"responds":true,"long":true}""",
                """{"t":4,"type":"state","kind":"plugin","scope":"5","id":1,"key":"stack","list":["a","b"]}"""
            ),
            events(
                LogEntry.Payload("h", "s", byteArrayOf(1, 2), allowTextOnCircle = true),
                LogEntry.Opened("h", "packing", environment, clockMillis = 9, loadedMillis = 4, utcOffsetSeconds = 3600),
                LogEntry.Touch(TouchPhase.Down, 0, 1.5f, 2.5f),
                LogEntry.Tap(key, 0.5f, 0.25f, responds = true, longPress = true),
                LogEntry.State(StateTarget(StateKind.Plugin, 1, "stack", "5"), LogValue.TextListValue(listOf("a", "b")))
            )
        )
    }

    @Test
    fun valuesCarryTheirTypeInTheFieldName() {
        assertEquals("\"int\":-3", value(LogValue.IntValue(-3)))
        assertEquals("\"float\":0.5", value(LogValue.FloatValue(0.5f)))
        assertEquals("\"float\":\"NaN\"", value(LogValue.FloatValue(Float.NaN)))
        assertEquals("\"long\":\"9007199254740993\"", value(LogValue.LongValue(9007199254740993)))
        assertEquals("\"text\":\"Grâce \\\"G\\\" \\\\ 日本\\n\\u0001\"", value(LogValue.TextValue("Grâce \"G\" \\ 日本\n\u0001")))
        assertEquals(
            "\"floats\":[1.5,{\"ref\":42}]",
            value(LogValue.FloatListValue(listOf(FloatItem.Number(1.5f), FloatItem.Reference(42))))
        )
        assertEquals("\"cleared\":true", value(LogValue.Cleared))
        assertEquals("\"skipped\":\"image\"", value(LogValue.Skipped("image")))
    }
}
