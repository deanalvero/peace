package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.DocumentException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RcImportTest {
    @Test
    fun selectedDocumentRetainsNameAndDimensions() {
        val item = decodeImport("night.train.RC") { sunset() }
        assertEquals("night.train.RC", item.title)
        assertEquals(344, item.document.width)
        assertEquals(248, item.document.height)
    }

    @Test
    fun invalidExtensionIsRejectedBeforeReading() {
        assertFailsWith<ImportFailure> {
            decodeImport("ticket.rc.txt") { error("Unexpected read") }
        }
    }

    @Test
    fun emptyTruncatedAndOversizedDocumentsFail() {
        assertFailsWith<ImportFailure> { decodeImport("empty.rc") { byteArrayOf() } }
        assertFailsWith<DocumentException> { decodeImport("broken.rc") { byteArrayOf(0, 1) } }
        assertFailsWith<ImportFailure> { decodeImport("large.rc") { ByteArray(MaxRcSize + 1) } }
    }

    @Test
    fun shortReadsDoNotTruncateDocuments() {
        val original = ByteArray(24_500) { (it % 173).toByte() }
        var position = 0
        val data = readRcBytes { chunk, offset, available ->
            if (position == original.size) return@readRcBytes -1
            val count = minOf(19, available, original.size - position)
            original.copyInto(chunk, offset, position, position + count)
            position += count
            count
        }
        assertContentEquals(original, data)
    }

    @Test
    fun streamReadsAtMostOneBytePastTheLimit() {
        var remaining = MaxRcSize
        val data = readRcBytes { _, _, available ->
            if (remaining == 0) return@readRcBytes -1
            minOf(remaining, available).also { remaining -= it }
        }
        assertEquals(MaxRcSize, data.size)
        var consumed = 0
        assertFailsWith<ImportFailure> {
            readRcBytes { _, _, available -> available.also { consumed += it } }
        }
        assertEquals(MaxRcSize + 1, consumed)
        assertFailsWith<ImportFailure> { readRcBytes { _, _, _ -> 0 } }
    }
}
