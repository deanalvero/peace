package io.github.deanalvero.peace.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MemoryLoggerTest {
    private fun MemoryLogger.fill(session: String, count: Int, from: Int = 0) {
        for (index in from until from + count) {
            log(LogRecord(session, index.toLong(), 1_000L + index, index.toLong(), 0, LogEntry.Closed))
        }
    }

    @Test
    fun recordsAreGroupedBySessionInOrder() {
        val logger = MemoryLogger()
        logger.fill("a", 2)
        logger.fill("b", 1)
        logger.fill("a", 1, from = 2)
        val (first, second) = logger.sessions()
        assertEquals("a", first.id)
        assertEquals(1_000L, first.startedMillis)
        assertEquals(listOf(0L, 1L, 2L), first.records.map { it.sequence })
        assertEquals("b", second.id)
        logger.clear()
        assertTrue(logger.sessions().isEmpty())
    }

    @Test
    fun theLimitRemovesWholeSessionsAndKeepsEveryPayload() {
        val logger = MemoryLogger(maxRecords = 5)
        logger.fill("old", 3)
        logger.fill("new", 4)
        assertEquals(listOf("new"), logger.sessions().map { it.id })
        assertFalse(logger.sessions().single().cutShort)
        logger.fill("old", 1, from = 3)
        assertEquals(listOf("new"), logger.sessions().map { it.id })
    }

    @Test
    fun aSessionThatFillsTheLoggerIsCutShort() {
        val logger = MemoryLogger(maxRecords = 3)
        logger.fill("long", 5)
        val session = logger.sessions().single()
        assertTrue(session.cutShort)
        assertEquals(listOf(0L, 1L, 2L), session.records.map { it.sequence })
    }
}
