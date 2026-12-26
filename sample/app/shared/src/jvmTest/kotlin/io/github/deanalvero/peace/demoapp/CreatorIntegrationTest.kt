package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.PlayerCapability
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.NavHost
import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.createPeaceDocument
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.inspect
import io.github.deanalvero.peace.preflight
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CreatorIntegrationTest {
    @Test
    fun apiSevenFixturesPreserveTheirPublicBindingsAndCapabilities() {
        val fixtures = mapOf(
            "Pass" to ::railPass,
            "Sunset" to ::sunset,
            "BottomBar" to ::bottomBar,
            "TicketOffice" to ::ticketOffice,
            "IslandGuide" to ::islandGuide,
            "Travellers" to ::travellersDocument,
            "Lookout" to ::lookout
        )
        for ((name, generate) in fixtures) {
            val source = checkNotNull(javaClass.getResource("/creator-api7/$name.rc"))
            val previous = CoreDocument.decode(source.readBytes())
            val bytes = generate()
            val current = CoreDocument.decode(bytes)
            assertEquals(7, previous.apiLevel)
            assertEquals(8, current.apiLevel)
            assertEquals(previous.contentDescription, current.contentDescription, name)
            assertEquals(previous.width to previous.height, current.width to current.height, name)
            assertEquals(previous.inspect().capabilities, current.inspect().capabilities, name)
            assertEquals(
                previous.inspect().variables.map { it.name to it.type }.toSet(),
                current.inspect().variables.map { it.name to it.type }.toSet(),
                name
            )
            assertContentEquals(bytes, generate(), name)
            assertContentEquals(bytes, current.toByteArray(), name)
        }
    }

    @Test
    fun preflightChecksCapabilitiesAndIdsAreDistinct() {
        val result = createPeaceDocument("Route", target = Targets.Peace8WithComponentsV1) {
            val route = namedText("route", "first")
            NavController("first", route, key = 40) {
                NavHost()
                Destination("first") { Text("Welcome", key = 37) }
            }
        }
        val inspection = CoreDocument.decode(result.bytes).inspect()
        val ids = inspection.components.flatMap { listOf(it.id) + it.contentIds }
        assertEquals(ids.distinct(), ids)
        assertTrue(37 in ids && 40 in ids)
        assertFalse(inspection.variables.any { it.id in ids })
        assertEquals(inspection.operationCount, result.operationCount)
        assertFalse(CoreDocument.preflight(result.bytes).canPlay)
        assertTrue(CoreDocument.preflight(result.bytes, setOf(PlayerCapability.CustomComponents)).canPlay)
    }

    @Test
    fun galleryRetainsOneDecodedDocumentPerFile() = runBlocking {
        for (sample in Sample.entries) {
            val file = sample.file()
            val document = file.decode()
            assertSame(document, file.decode())
            assertEquals(8, document.apiLevel)
            assertContentEquals(file.bytes, document.toByteArray())
        }
    }
}
