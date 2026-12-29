package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.MaxDocumentBytes
import io.github.deanalvero.peace.analytics.internal.JsonObject
import io.github.deanalvero.peace.analytics.internal.JsonParser
import io.github.deanalvero.peace.session.ActionPhase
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
    if (text.length > 32 * 1024 * 1024) throw LogFileException("Log size limit exceeded.")
    val file = JsonParser(text).parse() as? JsonObject
    if (file?.textOrNull("format") != LogFileFormat) throw LogFileException("This isn't a Peace log.")
    if (file.int("version") > LogFileVersion) throw LogFileException("This log needs a newer version of Peace.")
    val budget = ImportBudget()
    return file.objects("sessions").map { it.session(budget) }
}

private class ImportBudget {
    var records = 100_000
    var payloadBytes = 16 * 1024 * 1024
}

private fun JsonObject.session(budget: ImportBudget): SessionLog {
    val id = text("id")
    val started = long("started")
    val payloads = mutableSetOf<String>()
    var elapsed = 0L
    val records = objects("events").mapIndexedNotNull { index, event ->
        if (--budget.records < 0) throw LogFileException("Too many log events.")
        val entry = event.entry(budget) ?: return@mapIndexedNotNull null
        if (entry is LogEntry.Payload && !payloads.add(entry.hash)) event.missing("hash")
        if (index == 0 && entry !is LogEntry.Payload) {
            throw LogFileException("The session on line $line doesn't start with its payload.")
        }
        if (entry is LogEntry.Opened && entry.payload !in payloads) event.missing("payload")
        val time = event.long("t")
        if (time !in 0L..2_592_000_000L || started > Long.MAX_VALUE - time) event.missing("t")
        elapsed = maxOf(elapsed, time)
        LogRecord(id, index.toLong(), started + elapsed, elapsed, event.intOrNull("view") ?: 0, entry)
    }
    if (records.none { it.entry is LogEntry.Opened }) {
        throw LogFileException("The session on line $line never opened a document.")
    }
    return SessionLog(id, started, records, flag("cutShort"))
}

private fun JsonObject.entry(budget: ImportBudget): LogEntry? = when (text("type")) {
    "payload" -> payload(budget)
    "opened" -> LogEntry.Opened(
        payload = text("payload"),
        screen = textOrNull("screen"),
        environment = environment(),
        clockMillis = long("clock"),
        loadedMillis = longOrNull("loaded") ?: long("clock"),
        utcOffsetSeconds = (intOrNull("utcOffset") ?: 0).also { if (it !in -64800..64800) missing("utcOffset") }
    )
    "state" -> state()
    "touch" -> named<TouchPhase>("phase")?.let { phase ->
        LogEntry.Touch(phase, intOrNull("pointer") ?: 0, coordinate("x"), coordinate("y"))
    }
    "tap" -> LogEntry.Tap(
        child("component").component(), fraction("u"), fraction("v"), flag("responds"), flag("long")
    )
    "action" -> named<ActionPhase>("phase")?.let { phase ->
        val name = text("name")
        if (name.isBlank() || name.length > 128) missing("name")
        LogEntry.Action(long("correlation"), name, phase)
    }
    "resized" -> LogEntry.Resized(environment())
    "closed" -> LogEntry.Closed
    else -> null
}

private fun JsonObject.coordinate(name: String): Float = float(name).also {
    if (!it.isFinite()) missing(name)
}

private fun JsonObject.fraction(name: String): Float = coordinate(name).also {
    if (it !in 0f..1f) missing(name)
}

private fun JsonObject.payload(budget: ImportBudget): LogEntry.Payload {
    val textOnCircle = flag("textOnCircle")
    val bytes = try {
        val encoded = text("bytes")
        val limit = minOf(budget.payloadBytes, MaxDocumentBytes)
        if (encoded.length > (limit + 2) / 3 * 4) missing("bytes")
        Base64.decode(encoded).also {
            if (it.size > limit) missing("bytes")
            budget.payloadBytes -= it.size
            CoreDocument.decode(it, textOnCircle)
        }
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
    if (environment.width !in 1..PlayerEnvironment.MaxAxis) missing("width")
    if (environment.height !in 1..environment.maximumHeight) missing("height")
    if (environment.density !in 0.25f..8f) missing("density")
    if (!environment.isRenderable) missing("fontScale")
    return environment
}

private fun JsonObject.state(): LogEntry.State? {
    val kind = named<StateKind>("kind") ?: return null
    val value = value() ?: return null
    val key = textOrNull("key")
    val scope = textOrNull("scope").orEmpty()
    if (scope.length > 1024 || (key?.length ?: 0) > 1024) missing("scope")
    if (kind == StateKind.Property && key?.toIntOrNull() == null) missing("key")
    if (kind == StateKind.Plugin && key.isNullOrBlank()) missing("key")
    if (value !is LogValue.Skipped && value != LogValue.Cleared) {
        val valid = when (kind) {
            StateKind.Scroll -> value is LogValue.IntValue && value.value >= 0
            StateKind.Plugin -> value is LogValue.TextListValue
            StateKind.Property -> value is LogValue.IntValue
            StateKind.Drag -> value is LogValue.FloatValue && value.value.isFinite() || value is LogValue.IntValue
            StateKind.Variable -> true
        }
        if (!valid) missing("value")
    }
    return LogEntry.State(StateTarget(kind, int("id"), key, scope), value)
}

private fun JsonObject.value(): LogValue? = when {
    "int" in this -> LogValue.IntValue(int("int"))
    "float" in this -> LogValue.FloatValue(float("float"))
    "long" in this -> LogValue.LongValue(text("long").toLongOrNull() ?: missing("long"))
    "text" in this -> LogValue.TextValue(text("text"))
    "floats" in this -> LogValue.FloatListValue(list("floats").map { item ->
        when (item) {
            is Number -> FloatItem.Number(item.toFloat())
            is JsonObject -> {
                val id = item.int("ref")
                if (id !in 1..FloatItem.Reference.MaxId) item.missing("ref")
                FloatItem.Reference(id)
            }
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
