package io.github.deanalvero.peace.demoapp

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class RcExportTest {
    @Test
    fun clientRequirementsAndComparisonDataStayWithTheExample() {
        assertTrue(Sample.entries.all { it.integration.requirement.isNotBlank() })
        assertEquals(Integration.Fare, Sample.Fares.integration)
        assertEquals(Integration.None, Sample.Charge.integration)
        val client = ExampleClient(Sample.BarChart.integration)
        client.riders(0)!![0] = 0f
        assertEquals(492f, client.riders(0)!!.sum())
        assertEquals(501f, client.riders(1)!!.sum())
        assertNull(client.riders(2))
        assertEquals("392 Hz   /   right   /   2044 B", noteDescription(62, 2044))
        assertNull(noteDescription(0, 2044))
        val packing = ExampleClient(Sample.Packing.integration)
        packing.showWeights(floatArrayOf(3f, 0f, 5f))
        assertEquals("Last weighing · 2 of 3 packed · 8 kg", packing.status)
    }

    @Test
    fun savedDocumentsRetainTheirWireBytes() = runBlocking {
        for (sample in listOf(Sample.BarChart, Sample.LineChart, Sample.FareTable, Sample.Fares, Sample.Postmark)) {
            val source = sample.file()
            assertEquals("${sample.name}.rc", source.name)
            assertContentEquals(sample.generate(), source.bytes)
            assertContentEquals(source.bytes, source.decode().toByteArray())
        }
    }

    @Test
    fun desktopAddsTheExtensionOnlyWhenNeeded() {
        assertEquals(File("folder/test.rc"), File("folder/test").withExtension("rc"))
        assertEquals(File("test.rc"), File("test.rc").withExtension("rc"))
        assertEquals(File("test.RC"), File("test.RC").withExtension("rc"))
    }

    @Test
    fun exportAndComparisonUseTheSameDocument() {
        var exported: SampleFile? = null
        var opened: ByteArray? = null
        val renderer = OfficialRenderer { data, client, _ ->
            assertEquals(Integration.Week, client.integration)
            opened = data
            return@OfficialRenderer { modifier, _ -> Box(modifier) }
        }
        val scene = ImageComposeScene(348, 650) {
            MaterialTheme {
                Detail(Sample.BarChart, false, {}, { exported = it }, renderer)
            }
        }
        var time = 0L
        fun render() {
            repeat(6) {
                time += 100_000_000L
                scene.render(time).close()
            }
        }
        fun tap(x: Int, y: Int) {
            val point = Offset(x.toFloat(), y.toFloat())
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            render()
        }
        try {
            render()
            assertNull(opened)
            tap(280, 24)
            val source = checkNotNull(exported)
            assertEquals("BarChart.rc", source.name)
            tap(155, 140)
            assertSame(source.bytes, opened)
            exported = null
            tap(280, 24)
            assertSame(source, exported)
        } finally {
            scene.close()
        }
    }
}
