package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.peaceCanvasDocument

internal fun board() = peaceCanvasDocument("A departure board populated from a data map") {
    paper(0xff152a35)
    val stops = linkedMapOf("09:05" to text("Voss"), "09:35" to text("Myrdal"), "10:10" to text("Finse"))
    op(Op.DataMap, 60, stops.size)
    stops.forEach { (time, station) ->
        data(time.encodeToByteArray())
        byte(0)
        word(station)
    }
    font(14, amber, 3)
    drawText(text("DEPARTURES"), 24, 38)
    drawText(text("TRACK"), 270, 38)
    stops.keys.forEachIndexed { index, departure ->
        val id = 70 + index
        val time = text(departure)
        op(Op.MapLookup, id, 60, time)
        val y = 91 + index * 58
        color(0xff36505c)
        rect(24, y - 35, 319, y - 34)
        font(19, mint, 3)
        drawText(time, 24, y)
        font(23, cream)
        drawText(id, 122, y)
        font(19, amber, 3)
        drawText(text((index + 2).toString()), 290, y)
    }
}
