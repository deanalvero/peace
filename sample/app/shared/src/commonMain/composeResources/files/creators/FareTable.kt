package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument

private data class Route(val station: String, val minutes: Int, val fare: Int)

internal fun fareTable() = peaceLayoutDocument("Direct trains from Oslo. Sort by station, travel time or price.") {
    val routes = listOf(
        Route("Drammen", 32, 124),
        Route("Lillehammer", 128, 349),
        Route("Moss", 41, 149),
        Route("Hamar", 76, 279),
        Route("Kongsberg", 74, 229)
    )
    val columns = listOf("Station", "Min", "NOK")
    val widths = listOf(150, 73, 85)
    val sort = 60
    op(Op.IntData, sort, 0)
    bind(sort, 4, "sort")
    root {
        StateLayout(state = sort, modifiers = {
            fill()
            height(248)
            op(Op.Animation, 0, 0.f, 1, 0.f, 1, 0, 1)
        }) {
            repeat(6) { order ->
                val column = order / 2
                val ascending = order % 2 == 0
                val sorted = when (column) {
                    0 -> routes.sortedBy { it.station }
                    1 -> routes.sortedBy { it.minutes }
                    else -> routes.sortedBy { it.fare }
                }
                Column(1, 4, modifiers = {
                    fill()
                    height(248)
                    background(cream)
                    padding(18, 10)
                }) {
                    Text("DIRECT FROM OSLO", 12, 700, ink, 3)
                    Row(1, modifiers = { height(48) }) {
                        columns.forEachIndexed { i, title ->
                            val next = if (i == column && ascending) 2 * i + 1 else 2 * i
                            val orderLabel = if (i != column) "" else if (ascending) " asc" else " desc"
                            Box(modifiers = {
                                width(widths[i])
                                height(44)
                                corners(9)
                                if (i == column) background(ink)
                                ripple()
                                click(text("Sort $title " + if (next % 2 == 0) "ascending" else "descending")) {
                                    setInt(sort, next)
                                }
                            }) { Text(title + orderLabel, 13, 600, if (i == column) cream else ink) }
                        }
                    }
                    val visible = if (ascending) sorted else sorted.asReversed()
                    visible.forEachIndexed { index, route ->
                        Row(1, modifiers = {
                            fill()
                            height(32)
                            if (index % 2 == 0) background(0xffe2e9d9.toInt())
                        }) {
                            val cells = listOf(route.station, route.minutes.toString(), route.fare.toString())
                            cells.forEachIndexed { i, value ->
                                Box(if (i == 0) 1 else 3, modifiers = {
                                    width(widths[i])
                                    padding(10, 0)
                                }) { Text(value, 14, if (i == 2) 700 else 500, ink, if (i == 0) 1 else 3) }
                            }
                        }
                    }
                }
            }
        }
    }
}
