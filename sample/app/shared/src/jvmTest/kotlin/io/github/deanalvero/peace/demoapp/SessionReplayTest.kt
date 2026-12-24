package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.RemotePlayerState
import io.github.deanalvero.peace.analytics.ReplayStatus
import io.github.deanalvero.peace.analytics.SessionPlayer
import io.github.deanalvero.peace.analytics.SessionReplayState
import io.github.deanalvero.peace.analytics.readLogFile
import io.github.deanalvero.peace.analytics.rememberSessionReplayState
import io.github.deanalvero.peace.components.peaceComponents
import io.github.deanalvero.peace.session.LogEntry
import io.github.deanalvero.peace.session.LogRecord
import io.github.deanalvero.peace.session.SessionLog
import io.github.deanalvero.peace.session.toLogFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import org.jetbrains.skia.Bitmap
import org.junit.Rule

class SessionReplayTest {
    @get:Rule
    val uiThread = UiThreadRule()

    private class Mark(val millis: Long, val pixels: IntArray)

    private class Viewer(
        log: SessionLog,
        width: Int,
        height: Int,
        touchColor: Color = Color.Transparent
    ) : AutoCloseable {
        lateinit var state: SessionReplayState
        private var millis = 0L
        private val scene = ImageComposeScene(width, height) {
            state = rememberSessionReplayState(log)
            SessionPlayer(
                state,
                customSupport = lookoutComponents + peaceComponents(),
                rcResolver = fareDocuments,
                touchColor = touchColor
            )
        }

        init {
            frames(10)
        }

        fun frames(count: Int = 40) = repeat(count) {
            millis += FrameMillis
            scene.render(millis * 1_000_000).close()
        }

        val isIdle: Boolean get() = !scene.hasInvalidations()

        fun tap(at: Offset) {
            for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(type, at, timeMillis = millis, type = PointerType.Touch)
                frames(2)
            }
        }

        fun runTo(target: Long) {
            val rate = if (state.status == ReplayStatus.Playing) state.speed else state.rate
            val margin = (FrameMillis * rate * 2).toLong()
            val forwards = state.status != ReplayStatus.Rewinding
            while (state.isMoving) {
                val left = target - state.position.toLong(DurationUnit.MILLISECONDS)
                if (if (forwards) left <= margin else left >= -margin) break
                frames(1)
            }
            state.pause()
            state.seekTo(target.milliseconds)
        }

        fun pixels(): IntArray = scene.render(millis * 1_000_000).use { image ->
            Bitmap.makeFromImage(image).use { bitmap ->
                IntArray(bitmap.width * bitmap.height) { bitmap.getColor(it % bitmap.width, it / bitmap.width) }
            }
        }

        fun differences(mark: Mark): Int {
            frames(24)
            val actual = pixels()
            assertEquals(mark.pixels.size, actual.size)
            return actual.indices.count { actual[it] != mark.pixels[it] }
        }

        override fun close() = scene.close()
    }

    private fun SessionStage.mark() = Mark(now, pixels()).also { frames(1) }

    private fun reread(log: SessionLog): SessionLog = readLogFile(listOf(log).toLogFile()).single()

    private fun verify(bytes: ByteArray, vararg actions: SessionStage.() -> Unit) {
        val marks = mutableListOf<Mark>()
        val stage = SessionStage(bytes)
        stage.use {
            it.settle()
            marks += it.mark()
            for (action in actions) {
                it.action()
                marks += it.mark()
            }
        }
        assertTrue(marks.zipWithNext().any { (a, b) -> !a.pixels.contentEquals(b.pixels) }, "Nothing changed")
        val last = stage.log.records.last()
        val ending = LogRecord(last.session, last.sequence + 1, 0, marks.last().millis, 0, LogEntry.Closed)
        val log = SessionLog(stage.log.id, stage.log.startedMillis, stage.log.records + ending)
        val size = stage.state.document.width to stage.state.document.height
        Viewer(reread(log), size.first, size.second).use { viewer ->
            val state = viewer.state
            fun pass(name: String, order: List<Mark>, move: () -> Unit) = order.forEach { mark ->
                move()
                viewer.runTo(mark.millis)
                assertEquals(0, viewer.differences(mark), "$name at ${mark.millis}")
            }
            pass("play", marks) { state.play() }
            pass("rewind", marks.reversed()) { state.rewind(2f) }
            pass("fast forward", marks) { state.fastForward(8f) }
            pass("fast rewind", marks.reversed()) { state.rewind(8f) }
            pass("jump", listOf(marks.last(), marks.first(), marks[marks.size / 2], marks.last(), marks.first())) {}
        }
    }

    @Test
    fun railTimetable() = verify(timetable(), { tap("Arrivals") }, { tap("Back") }, { tap("Platforms") })

    @Test
    fun islandGuideApp() = verify(islandGuide(), { tap("Water") }, { tap("Shell beach") })

    @Test
    fun ticketOfficeApp() = verify(ticketOffice(), { tap("View seat") }, { tap("Back") }, { tap("View seat") })

    @Test
    fun packingAssistantApp() = verify(
        packingAssistant(),
        { tap("Passport") },
        { tap("Wallet") },
        { drag(Offset(170f, 480f), Offset(170f, 240f)) },
        { tap("Book") },
        { tap("Reset list") }
    )

    @Test
    fun drawingAndDragging() = verify(
        runLight(),
        { drag(Offset(180f, 100f), Offset(80f, 100f)) },
        { drag(Offset(80f, 100f), Offset(300f, 100f)) }
    )

    @Test
    fun freeScrolling() = verify(
        trail(),
        { drag(Offset(170f, 200f), Offset(170f, 60f)) },
        { drag(Offset(170f, 100f), Offset(170f, 200f)) }
    )

    @Test
    fun nestedDocuments() = verify(fares(), { tap("First class") }, { tap("Standard") })

    @Test
    fun clockDrivenAnimation() = verify(orbit(), { frames(60) }, { frames(90) })

    private fun runLight(): ByteArray = kotlinx.coroutines.runBlocking { Sample.Light.generate() }

    @Test
    fun aDocumentOpenedLateReplaysFromItsCurrentState() {
        val state = RemotePlayerState(CoreDocument.decode(packingAssistant()), StageClock()) { 0 }
        SessionStage(packingAssistant(), recorded = false, state = state).use {
            it.settle()
            it.tap("Passport")
        }
        val stage = SessionStage(packingAssistant(), state = state)
        val mark = stage.use {
            it.settle()
            it.mark()
        }
        Viewer(reread(stage.log), 344, 640).use { viewer -> assertEquals(0, viewer.differences(mark)) }
    }

    @Test
    fun replayIgnoresInputAndNeverCallsTheHost() {
        val stage = SessionStage(packingAssistant())
        stage.use {
            it.settle()
            it.tap("Passport")
        }
        Viewer(reread(stage.log), 344, 640).use { viewer ->
            val before = viewer.pixels()
            viewer.tap(Offset(170f, 300f))
            viewer.frames(24)
            assertTrue(before.contentEquals(viewer.pixels()))
            assertEquals(ReplayStatus.Paused, viewer.state.status)
            assertTrue(viewer.isIdle, "A paused replay should not keep drawing")
        }
    }

    @Test
    fun theFingerFollowsTheTouchAndFadesAway() {
        val stage = SessionStage(packingAssistant())
        stage.use {
            it.settle()
            it.drag(Offset(170f, 480f), Offset(170f, 240f))
        }
        val touches = stage.log.records.filter { it.entry is LogEntry.Touch }
        Viewer(reread(stage.log), 344, 640, touchColor = Color.Magenta).use { viewer ->
            fun finger(at: Long): Int? {
                viewer.state.seekTo(at.milliseconds)
                viewer.frames(4)
                val pixels = viewer.pixels()
                val marked = pixels.indices.filter { (pixels[it] shr 8 and 0xff) == 0 && (pixels[it] and 0xff00ff) == 0xff00ff }
                return marked.takeIf { it.isNotEmpty() }?.map { it / 344 }?.average()?.toInt()
            }
            assertNull(finger(touches.first().elapsedMillis - 1))
            assertTrue(finger(touches.first().elapsedMillis) in 479..480)
            val middle = finger((touches.first().elapsedMillis + touches.last().elapsedMillis) / 2)
            assertTrue(checkNotNull(middle) in 300..420, "$middle")
            assertTrue(finger(touches.last().elapsedMillis) in 239..240)
            assertNull(finger(touches.last().elapsedMillis + 500))
        }
    }

    @Test
    fun aPhoneSessionScalesToFitTheViewer() {
        val stage = SessionStage(packingAssistant(), density = 2f)
        stage.use {
            it.settle()
            it.tap("Passport")
        }
        Viewer(reread(stage.log), 172, 640).use { viewer ->
            viewer.state.seekTo(viewer.state.duration)
            viewer.frames()
            val pixels = viewer.pixels()
            val painted = pixels.indices.filter { pixels[it] ushr 24 != 0 }
            assertEquals(171, painted.maxOf { it % 172 })
            assertEquals(319, painted.maxOf { it / 172 })
        }
    }
}
