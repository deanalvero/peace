package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.analytics.internal.JsonObject
import io.github.deanalvero.peace.analytics.internal.JsonParser
import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.FloatItem
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogFileFormat
import io.github.deanalvero.peace.session.LogFileVersion
import io.github.deanalvero.peace.session.LogRecord
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import io.github.deanalvero.peace.session.TouchPhase
import kotlin.io.encoding.Base64

public class LogFileException(message: String) : IllegalArgumentException(message)

public fun readLogFile(text: String): List<SessionLog> {
    val file = JsonParser(text).parse() as? JsonObject
    if (file?.textOrNull("format") != LogFileFormat) throw LogFileException("This isn't a Peace log.")
    if (file.int("version") > LogFileVersion) throw LogFileException("This log needs a newer version of Peace.")
    return file.objects("sessions").map { it.session() }
}

private fun JsonObject.session(): SessionLog {
    val id = text("id")
    val started = long("started")
    val payloads = mutableSetOf<String>()
    var elapsed = 0L
    val records = objects("events").mapIndexedNotNull { index, event ->
        val entry = event.entry() ?: return@mapIndexedNotNull null
        if (entry is LogEntry.Payload) payloads += entry.hash
        if (index == 0 && entry !is LogEntry.Payload) {
            throw LogFileException("The session on line $line doesn't start with its payload.")
        }
        if (entry is LogEntry.Opened && entry.payload !in payloads) event.missing("payload")
        elapsed = maxOf(elapsed, event.long("t"))
        LogRecord(id, index.toLong(), started + elapsed, elapsed, event.longOrNull("view")?.toInt() ?: 0, entry)
    }
    if (records.none { it.entry is LogEntry.Opened }) {
        throw LogFileException("The session on line $line never opened a document.")
    }
    return SessionLog(id, started, records, flag("cutShort"))
}

private fun JsonObject.entry(): LogEntry? = when (text("type")) {
    "payload" -> payload()
    "opened" -> LogEntry.Opened(
        payload = text("payload"),
        screen = textOrNull("screen"),
        environment = environment(),
        clockMillis = long("clock"),
        loadedMillis = longOrNull("loaded") ?: long("clock"),
        utcOffsetSeconds = longOrNull("utcOffset")?.toInt() ?: 0
    )
    "state" -> state()
    "touch" -> named<TouchPhase>("phase")?.let { phase ->
        LogEntry.Touch(phase, longOrNull("pointer")?.toInt() ?: 0, float("x"), float("y"))
    }
    "tap" -> LogEntry.Tap(child("component").component(), float("u"), float("v"), flag("responds"), flag("long"))
    "resized" -> LogEntry.Resized(environment())
    "closed" -> LogEntry.Closed
    else -> null
}

private fun JsonObject.payload(): LogEntry.Payload {
    val textOnCircle = flag("textOnCircle")
    val bytes = try {
        Base64.decode(text("bytes")).also { CoreDocument.decode(it, textOnCircle) }
    } catch (_: DocumentException) {
        missing("bytes")
    } catch (error: LogFileException) {
        throw error
    } catch (_: IllegalArgumentException) {
        missing("bytes")
    }
    return LogEntry.Payload(text("hash"), text("structure"), bytes, textOnCircle)
}

private fun JsonObject.environment(): PlayerEnvironment {
    val environment = PlayerEnvironment(
        width = int("width"),
        height = int("height"),
        density = float("density"),
        fontScale = float("fontScale"),
        dark = flag("dark"),
        rtl = flag("rtl")
    )
    if (environment.width !in 1..MaxPlayerSize) missing("width")
    if (environment.height !in 1..MaxPlayerSize) missing("height")
    if (!(environment.density > 0f && environment.density.isFinite())) missing("density")
    if (!(environment.fontScale > 0f && environment.fontScale.isFinite())) missing("fontScale")
    return environment
}

private fun JsonObject.state(): LogEntry.State? {
    val kind = named<StateKind>("kind") ?: return null
    val value = value() ?: return null
    return LogEntry.State(StateTarget(kind, int("id"), textOrNull("key"), textOrNull("scope").orEmpty()), value)
}

private fun JsonObject.value(): LogValue? = when {
    "int" in this -> LogValue.IntValue(int("int"))
    "float" in this -> LogValue.FloatValue(float("float"))
    "long" in this -> LogValue.LongValue(text("long").toLongOrNull() ?: missing("long"))
    "text" in this -> LogValue.TextValue(text("text"))
    "floats" in this -> LogValue.FloatListValue(list("floats").map { item ->
        when (item) {
            is Number -> FloatItem.Number(item.toFloat())
            is JsonObject -> FloatItem.Reference(item.int("ref"))
            is String -> FloatItem.Number(item.toFloatOrNull() ?: missing("floats"))
            else -> missing("floats")
        }
    })
    "list" in this -> LogValue.TextListValue(list("list").map { it as? String ?: missing("list") })
    "cleared" in this -> LogValue.Cleared
    "skipped" in this -> LogValue.Skipped(text("skipped"))
    else -> null
}

private fun JsonObject.component() = ComponentKey(
    type = text("type"),
    id = int("id"),
    path = text("path"),
    role = textOrNull("role"),
    part = textOrNull("part"),
    scope = textOrNull("scope").orEmpty()
)

private inline fun <reified T : Enum<T>> JsonObject.named(field: String): T? {
    val name = text(field)
    return enumValues<T>().firstOrNull { it.name.equals(name, ignoreCase = true) }
}

private const val MaxPlayerSize = 32_768
