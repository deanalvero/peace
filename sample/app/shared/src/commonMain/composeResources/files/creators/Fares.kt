package io.github.deanalvero.peace.demoapp

internal fun travellersDocument() = document("Passenger counter", true, 304, 48) {
    op(Rc.IntData, 60, 1)
    bind(60, 4, "count")
    val name = text("travellers")
    root {
        op(Rc.Custom, 11, -1, name, 4)
        opProperty(1, 9, 60)
        opProperty(2, 5, 60)
        opProperty(3, 0, 6)
        opProperty(4, 8, mint)
        fill()
        height(48)
        op(Rc.Content, 12)
        label(text("Travellers"), 17, 500, cream)
        end()
        end()
    }
}

private fun Creator.opProperty(key: Int, type: Int, value: Int) {
    short(key)
    short(type)
    word(value)
}

internal fun coachDocument() = document("Ticket class", true, 304, 48) {
    val tickets = listOf(text("Standard"), text("First class"))
    val totals = listOf(text("Standard total"), text("First class total"))
    val dark = 0xff0a2e2a.toInt()
    op(Rc.IntData, 60, 0)
    bind(60, 4, "coach")
    root {
        container(Rc.State, state = 60, modifiers = {
            fill()
            height(48)
            op(Rc.Animation, -1, 320.f, 1, 320.f, 1, 1, 1)
        }) {
            repeat(2) { selected ->
                container(Rc.Row, 1, gap = 4, modifiers = {
                    fill()
                    height(48)
                    corners(15)
                    background(dark)
                    padding(4, 4)
                }) {
                    tickets.forEachIndexed { index, name ->
                        val active = index == selected
                        container(Rc.Box, animation = if (active) 31 else -1, modifiers = {
                            op(Rc.Width, 3, 1.f)
                            height(40)
                            corners(11)
                            if (active) background(amber)
                            click(name) {
                                op(Rc.SetInt, 60, index)
                                op(Rc.HostMetadata, 8, totals[index])
                            }
                        }) {
                            label(name, 15, if (active) 700 else 500, if (active) dark else mint)
                        }
                    }
                }
            }
        }
    }
}

internal fun fares() = document("Fare calculator", layout = true) {
    op(Rc.Binary, 100, 1, 0)
    data(travellersDocument())
    text("sample:coach", 101)
    text("USER:count", 102)
    text("USER:coach", 103)
    text("Standard total", 104)
    op(Rc.IntData, 105, 2)
    bind(105, 4, "count")
    op(Rc.IntData, 106, 0)
    expression(107, ref(106), 200.f, math(3), 449.f, math(1), ref(105), math(3))
    number(110, 107, " NOK")

    fun link(child: Int, mode: Int, parent: Int, source: Int) {
        op(Rc.MapVariable, child)
        byte(mode)
        word(parent)
        word(source)
    }

    link(80, 2, 105, 102)
    link(81, 2, 106, 103)
    link(81, 3, 104, 8)
    root {
        container(Rc.Column, 1, 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(20, 16)
        }) {
            container(Rc.FitBox, 1, modifiers = { fill() }) {
                label(text("Oslo to Bergen"), 25, 700, cream)
                label(text("OSL to BGO"), 20, 700, cream)
            }
            repeat(2) {
                op(Rc.Nested, 80 + it, -1, 100 + it)
                fill()
                height(48)
                end()
            }
            container(Rc.CollapsibleRow, 6, gap = 10, modifiers = { fill() }) {
                container(Rc.Box, modifiers = { op(Rc.Priority, 0, 1.f) }) {
                    label(104, 16, 500, mint)
                }
                label(110, 23, 700, cream, 3)
            }
        }
    }
}
