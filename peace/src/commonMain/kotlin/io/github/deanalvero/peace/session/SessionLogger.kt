package io.github.deanalvero.peace.session

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

public fun interface SessionLogger {
    public fun log(record: LogRecord)
}

public class BufferedSessionLogger(
    scope: CoroutineScope,
    sink: SessionLogger,
    capacity: Int = 4,
    onFailure: (Throwable) -> Unit
) : SessionLogger {
    private val queue = Channel<LogRecord>(capacity.also { require(it in 1..64) })
    private val writer: Job = scope.launch {
        try {
            for (record in queue) sink.log(record)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            queue.close(failure)
            onFailure(failure)
        } finally {
            queue.cancel()
        }
    }.also { job -> job.invokeOnCompletion { queue.cancel() } }

    override fun log(record: LogRecord) {
        check(queue.trySend(record).isSuccess) { "Session log writer is unavailable or full" }
    }

    public suspend fun close() {
        queue.close()
        writer.join()
    }
}

public class MemoryLogger(
    private val maxRecords: Int = 50_000,
    private val maxBytes: Long = 16L * 1024 * 1024,
    private val maxSessionBytes: Long = maxBytes
) : SessionLogger {
    private class Session(val startedMillis: Long) {
        val records = mutableListOf<LogRecord>()
        var cutShort = false
        var bytes = 0L
        var opened = false
    }

    private val sessions = linkedMapOf<String, Session>()
    private var size = 0
    private var bytes = 0L
    public var droppedRecords: Long = 0L
        private set

    init {
        require(maxRecords >= 2) { "A payload and opening event must fit" }
        require(maxSessionBytes in 1L..maxBytes)
    }

    override fun log(record: LogRecord) {
        val session = sessions[record.session] ?: start(record)
        if (session == null || session.cutShort) {
            droppedRecords++
            return
        }
        val cost = record.estimatedBytes()
        if (cost > maxSessionBytes - session.bytes || session.records.size >= maxRecords) {
            droppedRecords++
            session.cutShort = true
            if (session.records.isEmpty()) sessions.remove(record.session)
            return
        }
        while (size >= maxRecords || cost > maxBytes - bytes) {
            if (!evictOldest(except = record.session)) {
                droppedRecords++
                session.cutShort = true
                return
            }
        }
        if (record.entry is LogEntry.Opened) session.opened = true
        session.bytes += cost
        bytes += cost
        session.records += record
        size++
    }

    public fun sessions(): List<SessionLog> = sessions.mapNotNull { (id, session) ->
        if (!session.opened && session.records.firstOrNull()?.entry is LogEntry.Payload) return@mapNotNull null
        SessionLog(id, session.startedMillis, session.records.toList(), session.cutShort)
    }

    public fun clear() {
        sessions.clear()
        size = 0
        bytes = 0L
        droppedRecords = 0L
    }

    private fun start(first: LogRecord): Session? {
        if (first.sequence != 0L) return null
        return Session(first.timestampMillis - first.elapsedMillis).also { sessions[first.session] = it }
    }

    private fun evictOldest(except: String): Boolean {
        val oldest = sessions.keys.firstOrNull { it != except } ?: return false
        val removed = sessions.remove(oldest) ?: return false
        droppedRecords += removed.records.size
        size -= removed.records.size
        bytes -= removed.bytes
        return true
    }
}

private fun LogRecord.estimatedBytes(): Long {
    fun string(text: String?): Long = 2L * (text?.length ?: 0)
    val body = when (val event = entry) {
        is LogEntry.Payload -> event.size.toLong() + string(event.hash) + string(event.structure)
        is LogEntry.Action -> string(event.name)
        is LogEntry.Opened -> string(event.screen) + string(event.payload)
        is LogEntry.Tap -> with(event.component) {
            string(type) + string(path) + string(role) + string(part) + string(scope)
        }
        is LogEntry.State -> string(event.target.key) + string(event.target.scope) + when (val item = event.value) {
            is LogValue.TextValue -> string(item.value)
            is LogValue.TextListValue -> item.items.sumOf { 32L + string(it) }
            is LogValue.FloatListValue -> 24L * item.items.size
            is LogValue.Skipped -> string(item.reason)
            else -> 0L
        }
        else -> 0L
    }
    return 160L + string(session) + body
}
