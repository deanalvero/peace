package io.github.deanalvero.peace.analytics

import androidx.compose.runtime.Immutable
import io.github.deanalvero.peace.session.ComponentKey
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.NavigationStateKey
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind
import io.github.deanalvero.peace.session.StateTarget

public enum class HeatmapTaps { All, Responding, NotResponding }

@Immutable
public data class HeatmapQuery(
    val screen: String? = null,
    val route: String? = null,
    val taps: HeatmapTaps = HeatmapTaps.All,
    val mergeRows: Boolean = false,
    val revision: String? = null,
    val navigationTarget: StateTarget? = null,
    val mergeRevisions: Boolean = false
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
    internal val navigation: LogEntry.State?,
    internal val layout: List<LogEntry.State>,
    public val excludedTaps: Int
) {
    public val notResponding: Int get() = taps.count { !it.responds }
}

public fun List<SessionLog>.heatmapScreens(): List<HeatmapScreen> = visits()
    .groupBy { it.opened.screen }
    .map { (screen, visits) -> HeatmapScreen(screen, visits.mapNotNull { it.route }.distinct()) }

public fun List<SessionLog>.heatmap(query: HeatmapQuery = HeatmapQuery()): HeatmapData? {
    val visits = visits(query.navigationTarget).filter { visit ->
        (query.screen == null || visit.opened.screen == query.screen) &&
            (query.route == null || visit.route == query.route) &&
            (query.revision == null || visit.payload.revision == query.revision)
    }
    val groups = visits.groupBy { it.layoutKey(query.mergeRevisions) }
    val alike = groups.values.maxWithOrNull(
        compareBy<List<Visit>> { group -> group.count { it.taps.isNotEmpty() } }.thenBy { it.size }
    ) ?: return null
    val environment = alike.mostCommon { it.opened.environment } ?: return null
    val backdrop = alike.last { it.opened.environment == environment }
    val taps = alike.flatMap { it.taps }.filter { tap ->
        when (query.taps) {
            HeatmapTaps.All -> true
            HeatmapTaps.Responding -> tap.responds
            HeatmapTaps.NotResponding -> !tap.responds
        }
    }
    return HeatmapData(
        query, alike.distinctBy { it.session }.size, taps, backdrop.payload, backdrop.opened, backdrop.navigation,
        backdrop.layout.map { (target, value) -> LogEntry.State(target, value) },
        visits.sumOf { it.taps.size } - alike.sumOf { it.taps.size }
    )
}

private data class LayoutKey(
    val screen: String?,
    val route: String?,
    val controller: StateTarget?,
    val structure: String,
    val revision: String?,
    val wide: Boolean,
    val landscape: Boolean,
    val rtl: Boolean,
    val fontScale: Float,
    val layout: Map<StateTarget, LogValue>
)

private class Visit(
    val session: String,
    val payload: LogEntry.Payload,
    val opened: LogEntry.Opened,
    val navigation: LogEntry.State? = null,
    val layout: Map<StateTarget, LogValue> = emptyMap()
) {
    val taps = mutableListOf<LogEntry.Tap>()
    val route: String? get() = (navigation?.value as? LogValue.TextListValue)?.items?.lastOrNull()

    fun layoutKey(mergeRevisions: Boolean): LayoutKey = with(opened.environment) {
        LayoutKey(
            opened.screen, route, navigation?.target, payload.structure, if (mergeRevisions) null else payload.revision,
            width / density >= 600f && height / density >= 480f, width > height, rtl, fontScale, layout
        )
    }
}

private fun List<SessionLog>.visits(navigationTarget: StateTarget? = null): List<Visit> = flatMap { log ->
    val payloads = mutableMapOf<String, LogEntry.Payload>()
    val current = mutableMapOf<Int, Visit>()
    val visits = linkedSetOf<Visit>()
    for (record in log.records) {
        val view = record.view
        val previous = current[view]
        val next = when (val entry = record.entry) {
            is LogEntry.Payload -> {
                payloads[entry.hash] = entry
                continue
            }
            is LogEntry.Opened -> Visit(log.id, payloads[entry.payload] ?: continue, entry)
            is LogEntry.Resized -> {
                val visit = previous ?: continue
                Visit(log.id, visit.payload, visit.opened.copy(environment = entry.environment), visit.navigation, visit.layout)
            }
            is LogEntry.State -> {
                val visit = previous ?: continue
                val target = entry.target
                if (target.kind == StateKind.Plugin && target.key == NavigationStateKey) {
                    val expected = navigationTarget ?: visit.navigation?.target
                    if (expected != null && expected != target || expected == null && target.scope.isNotEmpty()) continue
                    Visit(log.id, visit.payload, visit.opened, entry, visit.layout)
                } else {
                    if (target.kind != StateKind.Variable || target.scope.isNotEmpty() || target.key != null) continue
                    val value = entry.value
                    if (value !is LogValue.IntValue && value != LogValue.Cleared) continue
                    if (target.id !in visit.payload.layoutVariables) continue
                    if ((visit.layout[target] ?: LogValue.Cleared) == value) continue
                    val layout = if (value == LogValue.Cleared) visit.layout - target else visit.layout + (target to value)
                    Visit(log.id, visit.payload, visit.opened, visit.navigation, layout)
                }
            }
            is LogEntry.Action, is LogEntry.Touch -> continue
            is LogEntry.Tap -> {
                previous?.taps?.add(entry)
                continue
            }
            LogEntry.Closed -> {
                current.remove(view)
                continue
            }
        }
        if (previous != null && previous.taps.isEmpty() && entryIsContinuation(record.entry, previous, next)) {
            visits.remove(previous)
        }
        current[view] = next
        visits += next
    }
    visits.toList()
}

private fun entryIsContinuation(entry: LogEntry, previous: Visit, next: Visit): Boolean =
    entry !is LogEntry.Opened && (previous.navigation == null || previous.route == next.route)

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
