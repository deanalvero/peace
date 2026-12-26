package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun packing() = peaceLayoutDocument("Weigh three pieces of luggage before departure") {
    val weights = 0x200040
    val total = 60
    val summary = 61
    val send = text("weigh")
    val bags = listOf("Bag" to 3, "Case" to 9, "Skis" to 5)
    op(Op.DynamicList, weights, bags.size.f)
    bind(weights, 6, "weights")
    expression(total, ref(weights), math(35))
    number(summary, total, " kg")
    bind(summary, 0, "weight")
    root {
        Column(vertical = 6, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(16, 16)
        }) {
            Row(6, modifiers = { fill() }) {
                Text("LUGGAGE   /   TOTAL", 12, 700, ink, 3)
                Text(summary, 24, 700, ink, 3)
            }
            Row(gap = 8) {
                bags.forEachIndexed { index, (name, kg) ->
                    val current = 70 + index
                    val next = 80 + index
                    val display = 90 + 2 * index
                    expression(current, ref(weights), index.f, math(32))
                    expression(next, kg.f, ref(current), math(2))
                    number(display, current, " kg")
                    Column(gap = 6, modifiers = {
                        width(88)
                        height(92)
                        corners(14)
                        background(mint)
                        ripple()
                        click(text("Add or remove $name, $kg kg")) {
                            op(Op.ListUpdate, weights, index.f, ref(next))
                            hostAction(9010 + index)
                        }
                    }) {
                        Text(name, 14, 500, ink)
                        Text(display, 17, 700, ink, 3)
                    }
                }
            }
            Box(modifiers = {
                fill()
                height(48)
                corners(14)
                background(ink)
                ripple()
                click(text("Send luggage weights to the app")) { op(Op.HostNamed, send, 3, weights) }
            }) { Text("Weigh luggage", 15, 700, cream) }
        }
    }
}
