package io.github.deanalvero.peace.session

public class LogRecord(
    public val session: String,
    public val sequence: Long,
    public val timestampMillis: Long,
    public val elapsedMillis: Long,
    public val view: Int,
    public val entry: LogEntry
)

public class SessionLog(
    public val id: String,
    public val startedMillis: Long,
    public val records: List<LogRecord>,
    public val cutShort: Boolean = false
) {
    public val screens: Set<String> by lazy {
        records.mapNotNullTo(linkedSetOf()) { (it.entry as? LogEntry.Opened)?.screen }
    }
}
