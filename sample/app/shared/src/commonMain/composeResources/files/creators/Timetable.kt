package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.Destination
import io.github.deanalvero.peace.components.creator.NavController
import io.github.deanalvero.peace.components.creator.NavHost
import io.github.deanalvero.peace.components.creator.NavigationBar
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.components.creator.Scaffold
import io.github.deanalvero.peace.components.creator.TopAppBar
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument

internal fun timetable() = peaceDocument(
    description = "Bergen rail timetable",
    target = Targets.Peace8WithComponentsV1,
    height = 496
) {
    val route = namedText("route", "departures")
    NavController("departures", route) {
        Scaffold {
            TopAppBar()
            NavHost()
            NavigationBar {
                tab("departures", "Departures") {
                    line(5, 19, 19, 5)
                    line(5, 5, 19, 5)
                    line(19, 5, 19, 19)
                }
                tab("arrivals", "Arrivals") {
                    line(5, 19, 19, 5)
                    line(5, 5, 5, 19)
                    line(5, 19, 19, 19)
                }
                tab("platforms", "Platforms") {
                    for (y in 6..18 step 6) {
                        line(4, y, 5, y)
                        line(10, y, 20, y)
                    }
                }
            }
        }
        Destination("departures", "Leaving Bergen") {
            trains("TO", listOf("08:25" to "Oslo S", "08:41" to "Voss", "09:17" to "Myrdal"))
        }
        Destination("arrivals", "Arriving in Bergen") {
            trains("FROM", listOf("08:12" to "Arna", "08:38" to "Voss", "09:05" to "Oslo S"))
        }
        Destination("platforms", "Station guide") {
            trains("PLATFORM", listOf("01" to "Oslo services", "02" to "Local trains", "03" to "Mountain line"))
        }
    }
}

private fun PeaceScope.trains(heading: String, rows: List<Pair<String, String>>) {
    Column(Modifier.page(ink).padding(18.dp, 24.dp), horizontal = 1, vertical = 4, gap = 12.dp) {
        Text(heading, 13, 700, amber, 3)
        for ((time, place) in rows) {
            Row(
                Modifier.fillMaxWidth().height(62.dp).corners(12.dp)
                    .background(0xff285552.toInt()).padding(16.dp, 0.dp),
                horizontal = 1,
                gap = 20.dp
            ) {
                Text(time, 18, 700, amber, 3)
                Text(place, 17, 600, cream)
            }
        }
    }
}
