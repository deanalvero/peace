package io.github.deanalvero.peace.session

import kotlin.io.encoding.Base64

public const val LogFileFormat: String = "peace-log"
public const val LogFileVersion: Int = 1

public fun List<SessionLog>.toLogFile(): String {
    val sessions = this
    return buildString {
        append("{\"format\":").json(LogFileFormat).append(",\"version\":").append(LogFileVersion).append(",\"sessions\":[")
        sessions.forEachIndexed { index, session ->
            if (index > 0) append(',')
            append("\n{\"id\":").json(session.id).append(",\"started\":").append(session.startedMillis)
            if (session.cutShort) append(",\"cutShort\":true")
            append(",\"events\":[")
            session.records.forEachIndexed { line, record ->
                append(if (line > 0) ",\n" else "\n")
                record(record)
            }
            append("\n]}")
        }
        append("\n]}\n")
    }
}

private fun StringBuilder.record(record: LogRecord) {
    append("{\"t\":").append(record.elapsedMillis)
    if (record.view != 0) field("view", record.view)
    when (val entry = record.entry) {
        is LogEntry.Payload -> {
            field("type", "payload")
            field("hash", entry.hash)
            field("structure", entry.structure)
            if (entry.allowTextOnCircle) field("textOnCircle", true)
            field("bytes", Base64.encode(entry.bytes))
        }
        is LogEntry.Opened -> {
            field("type", "opened")
            field("payload", entry.payload)
            entry.screen?.let { field("screen", it) }
            environment(entry.environment)
            field("clock", entry.clockMillis)
            if (entry.loadedMillis != entry.clockMillis) field("loaded", entry.loadedMillis)
            field("utcOffset", entry.utcOffsetSeconds)
        }
        is LogEntry.State -> {
            field("type", "state")
            field("kind", entry.target.kind.name.lowercase())
            if (entry.target.scope.isNotEmpty()) field("scope", entry.target.scope)
            field("id", entry.target.id)
            entry.target.key?.let { field("key", it) }
            value(entry.value)
        }
        is LogEntry.Touch -> {
            field("type", "touch")
            field("phase", entry.phase.name.lowercase())
            if (entry.pointer != 0) field("pointer", entry.pointer)
            field("x", entry.x)
            field("y", entry.y)
        }
        is LogEntry.Tap -> {
            field("type", "tap")
            component(entry.component)
            field("u", entry.u)
            field("v", entry.v)
            field("responds", entry.responds)
            if (entry.longPress) field("long", true)
        }
        is LogEntry.Action -> {
            field("type", "action")
            field("correlation", entry.correlation)
            field("name", entry.name)
            field("phase", entry.phase.name.lowercase())
        }
        is LogEntry.Resized -> {
            field("type", "resized")
            environment(entry.environment)
        }
        LogEntry.Closed -> field("type", "closed")
    }
    append('}')
}

private fun StringBuilder.environment(environment: PlayerEnvironment) {
    field("width", environment.width)
    field("height", environment.height)
    field("density", environment.density)
    field("fontScale", environment.fontScale)
    field("dark", environment.dark)
    if (environment.rtl) field("rtl", true)
}

private fun StringBuilder.component(component: ComponentKey) {
    append(",\"component\":{\"type\":").json(component.type)
    component.role?.let { field("role", it) }
    field("id", component.id)
    field("path", component.path)
    component.part?.let { field("part", it) }
    if (component.scope.isNotEmpty()) field("scope", component.scope)
    append('}')
}

private fun StringBuilder.value(value: LogValue) {
    when (value) {
        is LogValue.IntValue -> field("int", value.value)
        is LogValue.FloatValue -> field("float", value.value)
        is LogValue.LongValue -> field("long", value.value.toString())
        is LogValue.TextValue -> field("text", value.value)
        is LogValue.FloatListValue -> {
            append(",\"floats\":")
            list(value.items) { item ->
                when (item) {
                    is FloatItem.Number -> json(item.value)
                    is FloatItem.Reference -> append("{\"ref\":").append(item.id).append('}')
                }
            }
        }
        is LogValue.TextListValue -> {
            append(",\"list\":")
            list(value.items) { json(it) }
        }
        LogValue.Cleared -> field("cleared", true)
        is LogValue.Skipped -> field("skipped", value.reason)
    }
}

private fun <T> StringBuilder.list(items: List<T>, item: StringBuilder.(T) -> Unit) {
    append('[')
    items.forEachIndexed { index, value ->
        if (index > 0) append(',')
        item(value)
    }
    append(']')
}

private fun StringBuilder.field(name: String, value: Any) {
    append(",\"").append(name).append("\":")
    when (value) {
        is String -> json(value)
        is Float -> json(value)
        else -> append(value.toString())
    }
}

private fun StringBuilder.json(value: Float): StringBuilder =
    if (value.isFinite()) append(value.toString()) else json(value.toString())

private fun StringBuilder.json(value: String): StringBuilder {
    append('"')
    for (char in value) when {
        char == '"' -> append("\\\"")
        char == '\\' -> append("\\\\")
        char == '\n' -> append("\\n")
        char == '\r' -> append("\\r")
        char == '\t' -> append("\\t")
        char < ' ' || char == '\u2028' || char == '\u2029' -> {
            append("\\u").append(char.code.toString(16).padStart(4, '0'))
        }
        else -> append(char)
    }
    return append('"')
}
