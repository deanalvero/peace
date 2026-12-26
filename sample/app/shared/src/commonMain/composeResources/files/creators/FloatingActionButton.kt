package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun floatingActionButtonDemo() = peaceLayoutDocument("Add stops to a journey") {
    val stops = listOf("Oslo", "Drammen", "Voss", "Bergen")
    val count = choice("stops", stops.map { "Last stop · $it" })
    val action = lookup(count.id, stops.dropLast(1).map { "Add stop" } + "Start over")
    root {
        Box(horizontal = 3, vertical = 5, modifiers = {
            screen()
            background(mist)
        }) {
            Column(horizontal = 1, vertical = 4, gap = 10, modifiers = {
                screen()
                padding(22, 18)
            }) {
                caption("MY ITINERARY")
                StateLayout(horizontal = 1, vertical = 4, state = count.id) {
                    for (last in stops.indices) {
                        Column(horizontal = 1, gap = 6) {
                            for (stop in stops.take(last + 1)) {
                                Text(stop, 19, 600, ink)
                            }
                        }
                    }
                }
            }
            Box(modifiers = {
                offset(-20, -20)
                op(Op.ZIndex, 1.f)
                width(60)
                height(60)
                surface(ink, 18)
                ripple()
                click(action, state = count.description) { advance(count) }
            }) {
                StateLayout(state = count.id) {
                    for (last in stops.indices) {
                        strokeIcon(color = paperWhite) {
                            if (last < stops.lastIndex) {
                                line(3, 12, 21, 12)
                                line(12, 3, 12, 21)
                            } else {
                                line(5, 5, 19, 19)
                                line(19, 5, 5, 19)
                            }
                        }
                    }
                }
            }
        }
    }
}
