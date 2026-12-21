package io.github.deanalvero.peace.demoapp

internal fun packing() = document("Weigh three pieces of luggage before departure", layout = true) {
    val weights = 0x200040
    val total = 60
    val summary = 61
    val send = text("weigh")
    val bags = listOf("Bag" to 3, "Case" to 9, "Skis" to 5)
    op(Rc.DynamicList, weights, bags.size.f)
    bind(weights, 6, "weights")
    expression(total, ref(weights), math(35))
    number(summary, total, " kg")
    bind(summary, 0, "weight")
    root {
        container(Rc.Column, vertical = 6, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(16, 16)
        }) {
            container(Rc.Row, 6, modifiers = { fill() }) {
                label(text("LUGGAGE   /   TOTAL"), 12, 700, ink, 3)
                label(summary, 24, 700, ink, 3)
            }
            container(Rc.Row, gap = 8) {
                bags.forEachIndexed { index, (name, kg) ->
                    val current = 70 + index
                    val next = 80 + index
                    val display = 90 + 2 * index
                    expression(current, ref(weights), index.f, math(32))
                    expression(next, kg.f, ref(current), math(2))
                    number(display, current, " kg")
                    container(Rc.Column, gap = 6, modifiers = {
                        width(88)
                        height(92)
                        corners(14)
                        background(mint)
                        op(Rc.Ripple)
                        click(text("Add or remove $name, $kg kg")) {
                            op(Rc.ListUpdate, weights, index.f, ref(next))
                            op(Rc.Host, 9010 + index)
                        }
                    }) {
                        label(text(name), 14, 500, ink)
                        label(display, 17, 700, ink, 3)
                    }
                }
            }
            container(Rc.Box, modifiers = {
                fill()
                height(48)
                corners(14)
                background(ink)
                op(Rc.Ripple)
                click(text("Send luggage weights to the app")) { op(Rc.HostNamed, send, 3, weights) }
            }) { label(text("Weigh luggage"), 15, 700, cream) }
        }
    }
}
