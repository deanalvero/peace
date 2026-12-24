package io.github.deanalvero.peace.analytics

import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.TouchPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SessionReplayStateTest {
    private val log = session(
        0L to payload,
        0L to opened(),
        0L to label("A"),
        1_000L to touch(TouchPhase.Down, 10f, 10f),
        1_050L to touch(TouchPhase.Up, 10f, 10f),
        1_050L to tap("/Area[0]"),
        1_060L to label("B"),
        2_000L to scroll(10),
        2_100L to scroll(30),
        3_000L to stack("home", "seat"),
        9_000L to label("C"),
        10_000L to LogEntry.Closed
    )
    private val state = SessionReplayState(log)

    private val label: String get() = state.segment.replay.state.stringState("label", "USER").value

    private fun run(millis: Int, frame: Int = 20) = repeat(millis / frame) { state.advance(frame.toDouble()) }

    private fun at(millis: Int) = assertEquals(millis.milliseconds, state.position)

    @Test
    fun playPauseAndTheEnd() {
        assertEquals(10.seconds, state.duration)
        assertEquals("A", label)
        run(500)
        at(0)
        state.play()
        run(1_100)
        at(1_100)
        assertEquals("B", label)
        state.pause()
        run(500)
        at(1_100)
        state.play()
        run(20_000)
        at(10_000)
        assertEquals(ReplayStatus.Ended, state.status)
        assertEquals("C", label)
        state.play()
        at(0)
        assertEquals("A", label)
        assertEquals(ReplayStatus.Playing, state.status)
        state.stop()
        assertEquals(ReplayStatus.Paused, state.status)
    }

    @Test
    fun rewindAndFastForwardRunAtTheirRate() {
        state.fastForward(8f)
        run(1_000)
        at(8_000)
        assertEquals("B", label)
        state.rewind(4f)
        run(1_500)
        at(2_000)
        state.rewind(2f)
        run(500)
        at(1_000)
        assertEquals("A", label)
        run(1_000)
        at(0)
        assertEquals(ReplayStatus.Paused, state.status)
    }

    @Test
    fun speedAppliesToNormalPlayOnly() {
        state.speed = 2f
        state.play()
        run(1_000)
        at(2_000)
        state.fastForward(4f)
        run(1_000)
        at(6_000)
        state.play()
        run(1_000)
        at(8_000)
        assertFailsWith<IllegalArgumentException> { state.speed = 0f }
        assertFailsWith<IllegalArgumentException> { state.rewind(-1f) }
    }

    @Test
    fun skippingAndSeekingStayInsideTheSession() {
        state.skip(10.seconds)
        at(10_000)
        state.skip((-4).seconds)
        at(6_000)
        state.seekTo((-5).seconds)
        at(0)
        state.seekTo(Duration.INFINITE)
        at(10_000)
        assertEquals("C", label)
    }

    @Test
    fun eventsAreTapsScrollsAndNavigation() {
        assertEquals(
            listOf(
                ReplayMarker(0.milliseconds, ReplayMarkerKind.Opened),
                ReplayMarker(1_050.milliseconds, ReplayMarkerKind.Tap),
                ReplayMarker(2_000.milliseconds, ReplayMarkerKind.Scroll),
                ReplayMarker(3_000.milliseconds, ReplayMarkerKind.Navigation)
            ),
            state.markers
        )
        state.play()
        state.nextEvent()
        at(1_050)
        assertEquals(ReplayStatus.Paused, state.status)
        state.nextEvent()
        state.nextEvent()
        at(3_000)
        state.nextEvent()
        at(3_000)
        state.previousEvent()
        at(2_000)
    }

    @Test
    fun idleTimeIsShortenedInBothDirections() {
        state.skipIdle = true
        state.seekTo(3.seconds)
        state.play()
        run(500)
        assertTrue(state.position in 8_980.milliseconds..9_020.milliseconds, "${state.position}")
        state.rewind(1f)
        run(500)
        assertTrue(state.position in 2_980.milliseconds..3_040.milliseconds, "${state.position}")
    }

    @Test
    fun loopStartsAgain() {
        state.loop = true
        state.play()
        run(10_500)
        at(500)
        assertEquals(ReplayStatus.Playing, state.status)
    }

    @Test
    fun touchesMoveSmoothlyAndFade() {
        val drag = SessionReplayState(
            session(
                0L to payload,
                0L to opened(),
                100L to touch(TouchPhase.Down, 0f, 0f),
                200L to touch(TouchPhase.Move, 100f, 0f),
                300L to touch(TouchPhase.Up, 100f, 50f),
                2_000L to LogEntry.Closed
            )
        )
        fun touchAt(millis: Int) = drag.run {
            seekTo(millis.milliseconds)
            touches.singleOrNull()?.let { Triple(it.x, it.y, it.fade) }
        }
        assertEquals(null, touchAt(99))
        assertEquals(Triple(50f, 0f, 1f), touchAt(150))
        assertEquals(Triple(100f, 25f, 1f), touchAt(250))
        assertEquals(Triple(100f, 50f, 0.5f), touchAt(500))
        assertEquals(null, touchAt(800))
    }

    @Test
    fun theMostRecentlyUsedPlayerIsShown() {
        val views = mutableMapOf<LogEntry, Int>()
        fun LogEntry.on(view: Int) = also { views[it] = view }
        val second = opened(screen = "second").on(1)
        val state = SessionReplayState(
            session(
                0L to payload,
                0L to opened(),
                100L to second,
                200L to touch(TouchPhase.Down, 1f, 1f),
                300L to touch(TouchPhase.Up, 1f, 1f),
                400L to label("Two").on(1),
                500L to LogEntry.Closed,
                view = { views[it] ?: 0 }
            )
        )
        val first = state.segment
        state.seekTo(150.milliseconds)
        assertEquals(100, state.segment.start)
        state.seekTo(250.milliseconds)
        assertEquals(first, state.segment)
        state.seekTo(500.milliseconds)
        assertEquals("Two", label(state))
    }

    private fun label(state: SessionReplayState) = state.segment.replay.state.stringState("label", "USER").value
}
