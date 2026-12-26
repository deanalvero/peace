package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.NavHost
import io.github.deanalvero.peace.components.creator.NavigationSuiteScaffold
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.components.creator.Scaffold
import io.github.deanalvero.peace.components.creator.TopAppBar
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument

internal fun islandGuide() = peaceDocument(
    description = "Island field guide",
    target = Targets.Peace8WithComponentsV1,
    width = 720,
    height = 512
) {
    val route = namedText("route", "walks")
    NavController("walks", route) {
        NavigationSuiteScaffold {
            tab("walks", "Walks") {
                line(2, 19, 12, 4)
                line(12, 4, 22, 19)
                line(22, 19, 2, 19)
                line(8, 11, 16, 11)
            }
            tab("water", "Water") {
                for (y in 7..17 step 5) {
                    line(3, y, 9, y - 2)
                    line(9, y - 2, 15, y + 2)
                    line(15, y + 2, 21, y)
                }
            }
            tab("ferries", "Ferries") {
                rect(7, 5, 17, 12)
                line(3, 12, 21, 12)
                line(3, 12, 7, 19)
                line(21, 12, 17, 19)
                line(7, 19, 17, 19)
            }
            Scaffold(topBar = { TopAppBar() }) { NavHost() }
        }
        Destination("walks", "Island walks") {
            guidePage("01", "Beacon trail", "4.8 km round trip", "Follow the blue markers", mint)
        }
        Destination("water", "Swimming spots") {
            guidePage("02", "Shell beach", "12 min from the pier", "Lifeguard on duty until 17:00", 0xffc1d7fc.toInt())
        }
        Destination("ferries", "Return crossings") {
            guidePage("03", "West quay", "16:10   /   17:30   /   19:00", "Board at gate 2", amber)
        }
    }
}

private fun PeaceScope.guidePage(number: String, name: String, detail: String, note: String, tint: Int) {
    Column(Modifier.page(tint).padding(22.dp, 32.dp), horizontal = 1, vertical = 4, gap = 14.dp) {
        Text("ISLAND NOTES   /   $number", 13, 700, ink, 3)
        Text(name, 32, 800, ink)
        Column(
            Modifier.fillMaxWidth().corners(16.dp).background(cream).padding(18.dp, 22.dp),
            horizontal = 1,
            gap = 10.dp
        ) {
            Text(detail, 18, 700, ink)
            Text(note, 15, 500, ink)
        }
        Canvas(248.dp, 94.dp) {
            color(0xfff5f1de)
            circle(190, 30, 24)
            color(0xff598b7e)
            oval(60, 42, 212, 88)
            color(0xff153d39)
            oval(0, 32, 134, 92)
            rect(56, 12, 66, 42)
            rect(53, 10, 69, 14)
            color(0xfffcaa4d)
            circle(61, 20, 3)
            color(0xff367571)
            rect(0, 62, 248, 94)
            color(0xffd2ece0)
            for (x in listOf(28, 94, 167, 193)) rect(x, 71, x + 16, 73)
            for (x in listOf(63, 139, 182)) rect(x, 82, x + 24, 84)
        }
    }
}
