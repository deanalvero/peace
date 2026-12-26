package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.NavigationBar
import io.github.deanalvero.peace.components.creator.NavigationItem
import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument

internal fun bottomBar() = peaceDocument(
    description = "Choose a stop",
    target = Targets.Peace8WithComponentsV1,
    height = 80
) {
    val stops = listOf("Oslo", "Voss", "Bergen")
    val selected = namedText("stop", stops.first())
    NavigationBar(selectedRoute = selected) {
        for (stop in stops) {
            NavigationItem(
                route = stop,
                label = stop,
                modifier = Modifier.semantics { contentDescription(stop) }.onClick { setText(selected, stop) }
            )
        }
    }
}
