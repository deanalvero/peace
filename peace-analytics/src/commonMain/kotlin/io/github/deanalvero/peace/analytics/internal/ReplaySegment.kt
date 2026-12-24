package io.github.deanalvero.peace.analytics.internal

import io.github.deanalvero.peace.session.DocumentReplay
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogValue
import io.github.deanalvero.peace.session.PlayerEnvironment
import io.github.deanalvero.peace.session.StateTarget
import io.github.deanalvero.peace.session.TouchPhase

internal class ReplayTouch(val x: Float, val y: Float, val fade: Float)

internal class ReplaySegment(
    private val payload: LogEntry.Payload,
    private val opened: LogEntry.Opened,
    val start: Long
) {
    private class Step(val at: Long, val target: StateTarget, val value: LogValue, val previous: LogValue)
    private class Point(val at: Long, val x: Float, val y: Float)
    private class Gesture(val pointer: Int) {
        val points = mutableListOf<Point>()
        var ended = false
        val start: Long get() = points.first().at
        val end: Long get() = points.last().at
    }

    var end = Long.MAX_VALUE
        private set
    private val steps = mutableListOf<Step>()
    private val latest = mutableMapOf<StateTarget, LogValue>()
    private val gestures = mutableListOf<Gesture>()
    private val environments = mutableListOf(start to opened.environment)
    private val replayed = lazy { DocumentReplay(payload, opened) }
    private var cursor = 0

    val replay: DocumentReplay by replayed

    fun add(at: Long, entry: LogEntry) {
        when (entry) {
            is LogEntry.State -> if (entry.value !is LogValue.Skipped) {
                val previous = latest.put(entry.target, entry.value) ?: LogValue.Cleared
                steps += Step(at, entry.target, entry.value, previous)
            }
            is LogEntry.Touch -> touch(at, entry)
            is LogEntry.Resized -> environments += at to entry.environment
            else -> Unit
        }
    }

    fun close(at: Long) {
        end = at
        for (gesture in gestures) gesture.ended = true
    }

    fun isOpen(at: Long): Boolean = at in start..<end

    fun lastActivity(at: Long): Long = gestures.lastOrNull { it.start <= at }?.start ?: start

    fun environment(at: Long): PlayerEnvironment = (environments.lastOrNull { it.first <= at } ?: environments.first()).second

    fun seek(position: Long) {
        val target = position.coerceAtLeast(start)
        val changes = mutableListOf<LogEntry.State>()
        while (cursor < steps.size && steps[cursor].at <= target) {
            changes += LogEntry.State(steps[cursor].target, steps[cursor].value)
            cursor++
        }
        while (cursor > 0 && steps[cursor - 1].at > target) {
            cursor--
            changes += LogEntry.State(steps[cursor].target, steps[cursor].previous)
        }
        replay.update(target - start, changes)
    }

    fun touches(at: Double): List<ReplayTouch> = gestures.mapNotNull { gesture ->
        val since = at - gesture.end
        if (at < gesture.start || gesture.ended && since > FadeMillis) return@mapNotNull null
        val fade = if (gesture.ended && since > 0) 1f - (since / FadeMillis).toFloat() else 1f
        gesture.at(at, fade)
    }

    private fun Gesture.at(at: Double, fade: Float): ReplayTouch {
        val next = points.indexOfFirst { it.at > at }
        if (next <= 0) return points.last().let { ReplayTouch(it.x, it.y, fade) }
        val from = points[next - 1]
        val to = points[next]
        val fraction = ((at - from.at) / (to.at - from.at)).toFloat()
        return ReplayTouch(from.x + (to.x - from.x) * fraction, from.y + (to.y - from.y) * fraction, fade)
    }

    private fun touch(at: Long, entry: LogEntry.Touch) {
        val point = Point(at, entry.x, entry.y)
        if (entry.phase == TouchPhase.Down) {
            gestures += Gesture(entry.pointer).apply { points += point }
            return
        }
        val gesture = gestures.lastOrNull { it.pointer == entry.pointer && !it.ended } ?: return
        gesture.points += point
        gesture.ended = entry.phase != TouchPhase.Move
    }

    private companion object {
        const val FadeMillis = 400.0
    }
}
