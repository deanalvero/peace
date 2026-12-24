package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogRecord
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget
import io.github.deanalvero.peace.session.TouchPhase
import kotlin.io.encoding.Base64

internal const val LabelId = 1_048_618

internal val ticket: ByteArray = Base64.decode(
    "AASMAAEAAAABAAAAAAAAAAIABQAEAAAAoAAGAAQAAABQZgAQACoAAAADVGFwiQAQACoAAAAA" +
        "AAAAClVTRVI6bGFiZWxmABAAKwAAAAdjb25maXJtyP////7QAAAACv////8AEAAq/yVj60Hg" +
        "AAAAAAAAQ8gAAP////8AAAAAAAAAAAAAAAE70QAAAAfSABAAK///////////1tbW"
)

internal val phone = PlayerEnvironment(160, 80, 1f, 1f)

internal val payload = LogEntry.Payload("ticket", "structure", ticket)

internal fun opened(screen: String? = "ticket", environment: PlayerEnvironment = phone) =
    LogEntry.Opened(payload.hash, screen, environment, clockMillis = 1_000)

internal fun label(text: String) = LogEntry.State(StateTarget(StateKind.Variable, LabelId), LogValue.TextValue(text))

internal fun stack(vararg routes: String) =
    LogEntry.State(StateTarget(StateKind.Plugin, 1, "stack"), LogValue.TextListValue(routes.toList()))

internal fun scroll(position: Int) = LogEntry.State(StateTarget(StateKind.Scroll, 0), LogValue.IntValue(position))

internal fun touch(phase: TouchPhase, x: Float, y: Float) = LogEntry.Touch(phase, 0, x, y)

internal fun tap(path: String, u: Float = 0.5f, v: Float = 0.5f, responds: Boolean = true) =
    LogEntry.Tap(ComponentKey("Area", 7, path), u, v, responds)

internal fun session(vararg events: Pair<Long, LogEntry>, id: String = "s", view: (LogEntry) -> Int = { 0 }) = SessionLog(
    id, 1_000,
    events.mapIndexed { index, (at, entry) -> LogRecord(id, index.toLong(), 1_000 + at, at, view(entry), entry) }
)
