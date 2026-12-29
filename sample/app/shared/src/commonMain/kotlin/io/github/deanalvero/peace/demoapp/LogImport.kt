package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.deanalvero.peace.analytics.LogFileException
import io.github.deanalvero.peace.analytics.readLogFile
import io.github.deanalvero.peace.session.MemoryLogger
import io.github.deanalvero.peace.session.SessionLog
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val MaxLogSize = 32 * 1024 * 1024
internal const val LogSizeError = "Choose a log no larger than 32 MiB."
internal const val LogReadError = "The file could not be read. Try a different log."

internal class LogSource(val name: String, val read: suspend () -> String)

@Composable
internal expect fun rememberLogPicker(onPicked: (List<LogSource>) -> Unit): (multiple: Boolean) -> Unit

internal fun readLogBytes(read: (ByteArray, Int, Int) -> Int): ByteArray {
    var data = ByteArray(64 * 1024)
    var used = 0
    while (true) {
        if (used == data.size) data = data.copyOf(minOf(data.size * 2, MaxLogSize + 1))
        val count = read(data, used, data.size - used)
        if (count == -1) return data.copyOf(used)
        used += count
        if (used > MaxLogSize) throw ImportFailure(LogSizeError)
    }
}

internal enum class AnalyticsTool(val title: String, val description: String, val several: Boolean) {
    Replay("Replay", "Watch a recorded session again and move through it step by step.", several = false),
    Heatmaps("Heatmaps", "See where people tapped, combined from one or more logs.", several = true)
}

internal class AnalyticsModel(private val recordings: MemoryLogger, private val scope: CoroutineScope) {
    var tool by mutableStateOf<AnalyticsTool?>(null)
        private set
    var sessions by mutableStateOf<List<SessionLog>>(emptyList())
        private set
    var selected by mutableStateOf<SessionLog?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val hasRecordings: Boolean get() = recordings.sessions().isNotEmpty()

    fun choose(tool: AnalyticsTool) {
        clear()
        this.tool = tool
    }

    fun useRecordings() = show(recordings.sessions())

    fun select(session: SessionLog) {
        selected = session
    }

    fun back(): Boolean {
        when {
            selected != null && sessions.size > 1 -> selected = null
            sessions.isNotEmpty() -> clear()
            tool != null -> tool = null
            else -> return false
        }
        return true
    }

    fun open(sources: List<LogSource>) {
        if (loading || sources.isEmpty()) return
        loading = true
        error = null
        scope.launch {
            try {
                show(withContext(Dispatchers.Default) {
                    var remaining = MaxLogSize
                    sources.flatMap { source ->
                        val text = source.read()
                        if (text.length > remaining) throw ImportFailure(LogSizeError)
                        remaining -= text.length
                        source.sessions(text)
                    }
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ImportFailure) {
                error = failure.message
            } catch (_: Exception) {
                error = LogReadError
            } finally {
                loading = false
            }
        }
    }

    private fun show(sessions: List<SessionLog>) {
        clear()
        this.sessions = sessions
        selected = sessions.singleOrNull()?.takeIf { tool == AnalyticsTool.Replay }
    }

    private fun clear() {
        sessions = emptyList()
        selected = null
        error = null
    }

    private fun LogSource.sessions(text: String): List<SessionLog> = try {
        readLogFile(text)
    } catch (failure: LogFileException) {
        throw ImportFailure("$name: ${failure.message}")
    }
}
