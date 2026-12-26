package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.creator.Peace8WithComponentsV1
import io.github.deanalvero.peace.components.creator.TopAppBar
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.lookup
import io.github.deanalvero.peace.creator.namedInt
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.toggle

internal fun topBar() = peaceDocument(
    description = "Save a rail route",
    target = Targets.Peace8WithComponentsV1,
    height = 64
) {
    val saved = namedInt("saved", 0)
    val next = toggle(saved)
    val title = lookup(saved, listOf("Bergen line", "Saved route"))
    val action = lookup(saved, listOf("Save", "Remove"))
    TopAppBar(
        titleSlot = { Text(title, 21, 700, ink) },
        actions = {
            Box(
                modifier = Modifier.width(96.dp).height(48.dp).corners(24.dp).background(mint)
                    .ripple().semantics { contentDescription(action) }.onClick { setInt(saved, next) }
            ) {
                Text(action, 15, 600, ink)
            }
        }
    )
}
