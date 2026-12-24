package io.github.deanalvero.peace.session

public fun interface SessionLogger {
    public fun log(record: LogRecord)
}

public class MemoryLogger(private val maxRecords: Int = 50_000) : SessionLogger {
    private class Session(val startedMillis: Long) {
        val records = mutableListOf<LogRecord>()
        var cutShort = false
    }

    private val sessions = linkedMapOf<String, Session>()
    private var size = 0

    init {
        require(maxRecords > 0) { "maxRecords must be positive" }
    }

    override fun log(record: LogRecord) {
        val session = sessions[record.session] ?: start(record) ?: return
        if (session.cutShort) return
        while (size >= maxRecords) {
            if (!evictOldest(except = record.session)) {
                session.cutShort = true
                return
            }
        }
        session.records += record
        size++
    }

    public fun sessions(): List<SessionLog> = sessions.map { (id, session) ->
        SessionLog(id, session.startedMillis, session.records.toList(), session.cutShort)
    }

    public fun clear() {
        sessions.clear()
        size = 0
    }

    private fun start(first: LogRecord): Session? {
        if (first.sequence != 0L) return null
        return Session(first.timestampMillis - first.elapsedMillis).also { sessions[first.session] = it }
    }

    private fun evictOldest(except: String): Boolean {
        val oldest = sessions.keys.firstOrNull { it != except } ?: return false
        size -= sessions.remove(oldest)?.records?.size ?: 0
        return true
    }
}
