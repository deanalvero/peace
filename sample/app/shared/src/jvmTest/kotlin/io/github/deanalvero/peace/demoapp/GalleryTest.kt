package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.CoreDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import peace.sample.app.shared.generated.resources.Res

class GalleryTest {
    @Test
    fun allExamplesHaveSourceAndDecode() = runBlocking {
        for (sample in Sample.entries) {
            val file = "files/creators/${sample.name}.kt"
            val source = Res.readBytes(file).decodeToString()
            assertTrue(source.contains("fun "), file)
            val document = CoreDocument.decode(sample.generate())
            assertEquals(344, document.width, sample.title)
            assertEquals(248, document.height, sample.title)
        }
        assertEquals(304, CoreDocument.decode(coachDocument()).width)
        assertEquals(48, CoreDocument.decode(travellersDocument()).height)
    }

    @Test
    fun previousReleaseExamplesStillDecode() {
        for (file in listOf("pass", "light", "sunset", "coach", "fares")) {
            val url = checkNotNull(javaClass.getResource("/compatibility/$file.rc"))
            val document = CoreDocument.decode(url.readBytes())
            assertTrue(document.width > 0 && document.height > 0, file)
        }
    }
}
