package io.github.deanalvero.peace.demoapp

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TicketOfficeTest {
    private val path = "/v1/ui/ticket-office.rc"

    @Test
    fun negotiatesBinaryDocuments() = testApplication {
        application { module() }
        for (version in listOf(null, "1", "2")) {
            val response = client.get(path) {
                if (version != null) header("X-Peace-Components", version)
            }
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(ContentType.Application.OctetStream, response.contentType())
            assertEquals("private, no-store", response.headers[HttpHeaders.CacheControl])
            assertTrue(response.headers[HttpHeaders.Vary].orEmpty().contains("X-Peace-Components"))
            val bytes = response.bodyAsBytes()
            assertContentEquals(ticketOffice("Seat 12 A", version == "1"), bytes)
            assertEquals(version == "1", "peace:nav-controller" in bytes.decodeToString())
        }
        val old = client.get(path) { header("X-Peace-Api", "7") }
        assertEquals(HttpStatusCode.NotAcceptable, old.status)
    }

    @Test
    fun concurrentBuildsHaveIndependentResources() {
        val executor = Executors.newFixedThreadPool(4)
        try {
            val requests = List(40) { index ->
                executor.submit<ByteArray> { ticketOffice("Seat $index.", index % 2 == 0) }
            }
            for ((index, request) in requests.withIndex()) {
                val bytes = request.get()
                assertContentEquals(ticketOffice("Seat $index.", index % 2 == 0), bytes)
                assertTrue("Seat $index." in bytes.decodeToString())
                assertFalse("Seat ${index + 1}." in bytes.decodeToString())
            }
        } finally {
            executor.shutdownNow()
        }
    }
}
