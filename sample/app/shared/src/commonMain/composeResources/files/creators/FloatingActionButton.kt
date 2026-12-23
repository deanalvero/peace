package io.github.deanalvero.peace.demoapp

internal fun floatingActionButtonDemo() = document("Add stops to a journey", layout = true) {
    val stops = listOf("Oslo", "Drammen", "Voss", "Bergen")
    val count = choice("stops", stops.map { "Last stop · $it" })
    val action = lookup(count.id, stops.dropLast(1).map { "Add stop" } + "Start over")
    root {
        container(Rc.Box, horizontal = 3, vertical = 5, modifiers = {
            screen()
            background(mist)
        }) {
            container(Rc.Column, horizontal = 1, vertical = 4, gap = 10, modifiers = {
                screen()
                padding(22, 18)
            }) {
                caption("MY ITINERARY")
                container(Rc.State, horizontal = 1, vertical = 4, state = count.id) {
                    for (last in stops.indices) {
                        container(Rc.Column, horizontal = 1, gap = 6) {
                            for (stop in stops.take(last + 1)) {
                                label(text(stop), 19, 600, ink)
                            }
                        }
                    }
                }
            }
            container(Rc.Box, modifiers = {
                op(Rc.Offset, (-20).f, (-20).f)
                op(Rc.ZIndex, 1.f)
                width(60)
                height(60)
                surface(ink, 18)
                op(Rc.Ripple)
                click(action, state = count.description) { advance(count) }
            }) {
                container(Rc.State, state = count.id) {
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
