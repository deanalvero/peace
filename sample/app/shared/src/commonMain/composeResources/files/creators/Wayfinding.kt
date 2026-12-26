package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun wayfinding() = peaceLayoutDocument("Station facilities and scrolling service announcement") {
    val paper = 60
    val lettering = 61
    val tile = 62
    val style = 63
    op(Op.ThemeColor, paper, 1, 0, cream, ink)
    op(Op.ThemeColor, lettering, 2, 0, ink, cream)
    op(Op.ThemeColor, tile, 3, 0, mint, 0xff28645c.toInt())
    op(Op.TextStyle)
    short(6)
    field(1, style)
    field(4, lettering)
    field(5, 14.f)
    field(7, 600.f)
    field(9, 3)
    field(11, 1)

    fun surface(id: Int) = op(Op.Background, 2, id, 0, 0, 0, 0, 0, 0, 0)
    fun styled(id: Int, value: String, autoSize: Boolean = false, modifiers: OperationScope.() -> Unit = {}) {
        op(Op.CoreText, text(value))
        short(if (autoSize) 3 else 2)
        field(1, id)
        field(24, style)
        if (autoSize) {
            byte(22)
            byte(1)
        }
        modifiers()
        end()
    }

    root {
        Column(1, 6, modifiers = {
            fill()
            height(248)
            surface(paper)
            padding(18, 14)
        }) {
            Row(6, modifiers = { fill() }) {
                styled(70, "Bergen station", autoSize = true) {
                    width(178)
                    height(42)
                }
                Box(modifiers = {
                    width(98)
                    height(44)
                    corners(14)
                    background(amber)
                    ripple()
                    click(text("Toggle day and night colours")) { hostAction(9001) }
                }) { Text("Day / Night", 13, 700, ink) }
            }
            op(Op.Flow, 80, -1, 1, 2, 7.f, 3, 3)
            fill()
            op(Op.Content, 81)
            val facilities = listOf("Tickets", "Lockers", "Buses", "Café", "Platforms", "Taxis")
            facilities.forEachIndexed { index, name ->
                Box(modifiers = {
                    width(90)
                    padding(0, 3)
                    height(38)
                    corners(9)
                    surface(tile)
                }) { styled(71 + index, name) }
            }
            end()
            end()
            styled(77, "Service update   /   The 14.20 to Voss will depart from platform 3.   /   Allow five minutes to change trains.") {
                fill()
                op(Op.Marquee, -1, 0, 700.f, 1000.f, 30.f, 38.f)
            }
        }
    }
}
