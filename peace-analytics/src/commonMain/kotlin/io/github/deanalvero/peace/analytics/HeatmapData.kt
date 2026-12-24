package io.github.deanalvero.peace.analytics

import androidx.compose.runtime.Immutable
import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.NavigationStateKey
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind

public enum class HeatmapTaps { All, Responding, NotResponding }

@Immutable
public data class HeatmapQuery(
    val screen: String? = null,
    val route: String? = null,
    val taps: HeatmapTaps = HeatmapTaps.All,
    val mergeRows: Boolean = false
)

@Immutable
public data class HeatmapScreen(val name: String?, val routes: List<String>)

@Immutable
public class HeatmapData internal constructor(
    public val query: HeatmapQuery,
    public val sessions: Int,
    public val taps: List<LogEntry.Tap>,
    internal val payload: LogEntry.Payload,
    internal val opened: LogEntry.Opened,
    internal val navigation: LogEntry.State?
) {
    public val notResponding: Int get() = taps.count { !it.responds }
}

public fun List<SessionLog>.heatmapScreens(): List<HeatmapScreen> = visits()
    .groupBy { it.opened.screen }
    .map { (screen, visits) -> HeatmapScreen(screen, visits.mapNotNull { it.route }.distinct()) }

public fun List<SessionLog>.heatmap(query: HeatmapQuery = HeatmapQuery()): HeatmapData? {
    val visits = visits().filter { visit ->
        (query.screen == null || visit.opened.screen == query.screen) && (query.route == null || visit.route == query.route)
    }
    val structure = visits.mostCommon { it.payload.structure } ?: return null
    val alike = visits.filter { it.payload.structure == structure }
    val environment = alike.mostCommon { it.opened.environment } ?: return null
    val backdrop = alike.last { it.opened.environment == environment }
    val taps = visits.flatMap { it.taps }.filter { tap ->
        when (query.taps) {
            HeatmapTaps.All -> true
            HeatmapTaps.Responding -> tap.responds
            HeatmapTaps.NotResponding -> !tap.responds
        }
    }
    return HeatmapData(
        query, visits.distinctBy { it.session }.size, taps, backdrop.payload, backdrop.opened, backdrop.navigation
    )
}

private class Visit(
    val session: String,
    val payload: LogEntry.Payload,
    val opened: LogEntry.Opened,
    val navigation: LogEntry.State?
) {
    val taps = mutableListOf<LogEntry.Tap>()
    val route: String? get() = (navigation?.value as? LogValue.TextListValue)?.items?.lastOrNull()
}

private fun List<SessionLog>.visits(): List<Visit> = flatMap { log ->
    val payloads = mutableMapOf<String, LogEntry.Payload>()
    val current = mutableMapOf<Int, Visit>()
    val visits = mutableListOf<Visit>()
    for (record in log.records) {
        when (val entry = record.entry) {
            is LogEntry.Payload -> payloads[entry.hash] = entry
            is LogEntry.Opened -> {
                val payload = payloads[entry.payload] ?: continue
                current[record.view] = Visit(log.id, payload, entry, null).also { visits += it }
            }
            is LogEntry.State -> {
                val visit = current[record.view] ?: continue
                if (entry.target.kind != StateKind.Plugin || entry.target.key != NavigationStateKey) continue
                if (visit.navigation == null && visit.taps.isEmpty()) visits -= visit
                current[record.view] = Visit(log.id, visit.payload, visit.opened, entry).also { visits += it }
            }
            is LogEntry.Tap -> current[record.view]?.taps?.add(entry)
            LogEntry.Closed -> current -= record.view
            else -> Unit
        }
    }
    visits
}

private fun <T, K> List<T>.mostCommon(key: (T) -> K): K? =
    groupingBy(key).eachCount().maxByOrNull { it.value }?.key

internal fun ComponentKey.matcher(anyRow: Boolean): (ComponentKey) -> Boolean {
    if (!anyRow) return { it.type == type && it.role == role && it.part == part && it.path == path && it.scope == scope }
    val path = path.withoutRows()
    val scope = scope.withoutRows()
    return {
        it.type == type && it.role == role && it.part == part &&
            it.path.withoutRows() == path && it.scope.withoutRows() == scope
    }
}

private fun String.withoutRows(): String {
    val segments = split('/')
    return segments.mapIndexed { index, segment ->
        val inColumn = index > 0 && segments[index - 1].startsWith("Column[") && !segment.startsWith("Column[")
        when {
            inColumn -> segment.substringBefore('[')
            ':' in segment && '[' !in segment -> segment.substringBefore(':')
            else -> segment
        }
    }.joinToString("/")
}
