package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Argb
import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.namedInt
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun travellersDocument() = peaceDocument(
    description = "Passenger counter",
    width = 304,
    height = 48,
    target = Targets.Peace8WithCustomComponents(Travellers)
) {
    val count = namedInt("count", 1)
    CustomComponent(
        spec = Travellers,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        properties = {
            input(Travellers.Count, count)
            bindReturn(Travellers.Changed, count)
            input(Travellers.Limit, 6)
            input(Travellers.Tint, Argb(mint))
        }
    ) {
        Text("Travellers", 17, 500, cream)
    }
}

internal fun coachDocument() = peaceLayoutDocument("Ticket class", 304, 48) {
    val tickets = listOf(text("Standard"), text("First class"))
    val totals = listOf(text("Standard total"), text("First class total"))
    val dark = 0xff0a2e2a.toInt()
    op(Op.IntData, 60, 0)
    bind(60, 4, "coach")
    root {
        StateLayout(state = 60, modifiers = {
            fill()
            height(48)
            op(Op.Animation, -1, 320.f, 1, 320.f, 1, 1, 1)
        }) {
            repeat(2) { selected ->
                Row(1, gap = 4, modifiers = {
                    fill()
                    height(48)
                    corners(15)
                    background(dark)
                    padding(4, 4)
                }) {
                    tickets.forEachIndexed { index, name ->
                        val active = index == selected
                        Box(animation = if (active) 31 else -1, modifiers = {
                            weightWidth()
                            height(40)
                            corners(11)
                            if (active) background(amber)
                            click(name) {
                                setInt(60, index)
                                hostAction(8, totals[index])
                            }
                        }) {
                            Text(name, 15, if (active) 700 else 500, if (active) dark else mint)
                        }
                    }
                }
            }
        }
    }
}

internal fun fares() = peaceLayoutDocument("Fare calculator") {
    op(Op.Binary, 100, 1, 0)
    data(travellersDocument())
    text("sample:coach", 101)
    text("USER:count", 102)
    text("USER:coach", 103)
    text("Standard total", 104)
    op(Op.IntData, 105, 2)
    bind(105, 4, "count")
    op(Op.IntData, 106, 0)
    expression(107, ref(106), 200.f, math(3), 449.f, math(1), ref(105), math(3))
    number(110, 107, " NOK")

    fun link(child: Int, mode: Int, parent: Int, source: Int) {
        op(Op.MapVariable, child)
        byte(mode)
        word(parent)
        word(source)
    }

    link(80, 2, 105, 102)
    link(81, 2, 106, 103)
    link(81, 3, 104, 8)
    root {
        Column(1, 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(20, 16)
        }) {
            FitBox(1, modifiers = { fill() }) {
                Text("Oslo to Bergen", 25, 700, cream)
                Text("OSL to BGO", 20, 700, cream)
            }
            repeat(2) {
                op(Op.Nested, 80 + it, -1, 100 + it)
                fill()
                height(48)
                end()
            }
            CollapsibleRow(6, gap = 10, modifiers = { fill() }) {
                Box(modifiers = { op(Op.Priority, 0, 1.f) }) {
                    Text(104, 16, 500, mint)
                }
                Text(110, 23, 700, cream, 3)
            }
        }
    }
}
