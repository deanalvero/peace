package io.github.deanalvero.peace.analytics.internal

import io.github.deanalvero.peace.analytics.ReplayMarker
import io.github.deanalvero.peace.analytics.ReplayMarkerKind
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.NavigationStateKey
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.StateKind
import kotlin.time.Duration.Companion.milliseconds

internal class ReplayTimeline(log: SessionLog) {
    val duration: Long = log.records.last().elapsedMillis
    val segments: List<ReplaySegment>
    val markers: List<ReplayMarker>
    private val gaps: List<LongRange>

    init {
        val payloads = mutableMapOf<String, LogEntry.Payload>()
        val open = mutableMapOf<Int, ReplaySegment>()
        val segments = mutableListOf<ReplaySegment>()
        val markers = mutableListOf<ReplayMarker>()
        var lastScroll = -ScrollBurstMillis
        fun mark(at: Long, kind: ReplayMarkerKind) {
            markers += ReplayMarker(at.milliseconds, kind)
        }
        for (record in log.records) {
            val at = record.elapsedMillis
            val segment = open[record.view]
            when (val entry = record.entry) {
                is LogEntry.Payload -> payloads[entry.hash] = entry
                is LogEntry.Opened -> {
                    segment?.close(at)
                    val payload = payloads[entry.payload] ?: continue
                    segments += ReplaySegment(payload, entry, at).also { open[record.view] = it }
                    mark(at, ReplayMarkerKind.Opened)
                }
                LogEntry.Closed -> open.remove(record.view)?.close(at)
                else -> segment?.add(at, entry)
            }
            if (segment == null || at == segment.start) continue
            when (val entry = record.entry) {
                is LogEntry.Tap -> mark(at, ReplayMarkerKind.Tap)
                is LogEntry.State -> when (entry.target.kind) {
                    StateKind.Plugin -> if (entry.target.key == NavigationStateKey) mark(at, ReplayMarkerKind.Navigation)
                    StateKind.Scroll -> {
                        if (at - lastScroll > ScrollBurstMillis) mark(at, ReplayMarkerKind.Scroll)
                        lastScroll = at
                    }
                    else -> Unit
                }
                else -> Unit
            }
        }
        require(segments.isNotEmpty()) { "This session never opened a document." }
        this.segments = segments
        this.markers = markers
        gaps = log.records.zipWithNext { a, b -> a.elapsedMillis..b.elapsedMillis }
            .filter { it.last - it.first > IdleMillis }
    }

    fun segment(at: Long): ReplaySegment {
        val started = segments.filter { it.start <= at }
        return started.filter { it.isOpen(at) }.maxByOrNull { it.lastActivity(at) }
            ?: started.maxByOrNull { it.end }
            ?: segments.first()
    }

    fun skipIdle(position: Double, forwards: Boolean): Double {
        val gap = gaps.firstOrNull { position > it.first && position < it.last } ?: return position
        val near = gap.first + IdleEdgeMillis
        val far = gap.last - IdleEdgeMillis
        return when {
            forwards && position in near..far -> far
            !forwards && position in near..far -> near
            else -> position
        }
    }

    private companion object {
        const val ScrollBurstMillis = 500L
        const val IdleMillis = 3_000L
        const val IdleEdgeMillis = 250.0
    }
}
