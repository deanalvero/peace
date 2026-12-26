package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.PeaceScope
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.namedText
import io.github.deanalvero.peace.creator.peaceDocument

internal fun railPass() = peaceDocument("Oslo to Bergen rail pass") {
    val caption = namedText("label", "Check in")
    Column(
        modifier = Modifier.fillMaxWidth().height(248.dp).background(ink).padding(22.dp, 20.dp),
        horizontal = 1,
        vertical = 6
    ) {
        Row(Modifier.fillMaxWidth(), horizontal = 6) {
            Text("NORD  /  RAIL", 13, 700, amber, 3)
            Text("F4  ·  014", 13, 500, mint, 3)
        }
        Text("Oslo to Bergen", 27, 600, cream)
        Row(Modifier.fillMaxWidth(), horizontal = 6) {
            detail("Departs", "08:25")
            detail("Coach", "04")
            detail("Seat", "12A")
        }
        Box(
            Modifier.fillMaxWidth().height(48.dp).corners(12.dp).background(amber)
                .semantics { contentDescription("Toggle check-in") }
                .onClick {
                    hostAction(7, metadata = "F4")
                    hostAction("checkIn", value = "F4")
                    haptic(1)
                }
        ) {
            Text(caption, 16, 700, ink)
        }
    }
}

private fun PeaceScope.detail(name: String, value: String) {
    Column(horizontal = 1, vertical = 4, gap = 4.dp) {
        Text(name, 12, 400, mint)
        Text(value, 18, 600, cream, 3)
    }
}
