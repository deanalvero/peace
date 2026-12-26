package io.github.deanalvero.peace.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PeaceNavControllerTest {
    private val routes = setOf("home", "trains", "seat", "guide")
    private val controller = PeaceNavController(routes, "home")

    @Test
    fun onlyDeclaredRoutesEnterTheStack() {
        assertFalse(controller.navigate("unknown"))
        assertFalse(controller.select(""))
        assertFalse(controller.popBackStack())
        assertTrue(controller.navigate("trains"))
        assertFalse(controller.navigate("trains"))
        assertTrue(controller.navigate("seat"))
        assertTrue(controller.navigate("trains"))
        assertTrue(controller.popBackStack())
        assertEquals("home", controller.currentRoute)
        assertFalse(controller.canPop)
    }

    @Test
    fun choosingTabsReplacesThePreviousTabAndItsDetails() {
        controller.select("trains")
        controller.navigate("seat")
        assertTrue(controller.select("guide"))
        assertFalse(controller.select("guide"))
        assertTrue(controller.popBackStack())
        assertEquals("home", controller.currentRoute)
        controller.select("trains")
        controller.select("home")
        assertFalse(controller.canPop)
    }

    @Test
    fun restorationRejectsStaleGraphs() {
        val saver = PeaceNavController.saver(routes, "home")
        val restored = checkNotNull(saver.restore(listOf("home", "trains", "seat")))
        assertEquals("seat", restored.currentRoute)
        assertTrue(restored.popBackStack())
        assertEquals("trains", restored.currentRoute)
        for (saved in listOf(listOf("guide"), listOf("home", "missing"))) {
            assertEquals("home", saver.restore(saved)?.currentRoute)
        }
    }
}
