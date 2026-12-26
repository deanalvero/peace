package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.peaceDocument

internal fun trail() = peaceDocument("Scrollable stations from Oslo to Bergen") {
    val stops = listOf("Oslo", "Drammen", "Hønefoss", "Nesbyen", "Gol", "Ål", "Geilo", "Finse", "Myrdal", "Voss", "Bergen")
    Column(
        Modifier.fillMaxWidth().height(248.dp).background(ink).verticalScroll().padding(18.dp, 16.dp),
        horizontal = 1,
        vertical = 4,
        gap = 8.dp
    ) {
        stops.forEachIndexed { index, station ->
            Row(
                Modifier.fillMaxWidth().height(48.dp).corners(12.dp)
                    .background(0xff285552.toInt()).padding(16.dp, 0.dp),
                horizontal = 1,
                gap = 14.dp
            ) {
                Text((index + 1).toString().padStart(2, '0'), 15, 600, amber, 3)
                Text(station, 18, 600, cream)
            }
        }
    }
}
