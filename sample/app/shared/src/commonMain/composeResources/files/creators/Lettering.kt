package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun lettering() = peaceCanvasDocument("Three font families with measured highlights") {
    paper(0xfff9e8cf)
    listOf("Bergen", "Flåm", "Voss").forEachIndexed { index, name ->
        val station = text(name)
        val y = 73 + index * 68
        font(45, ink, family = index + 1)
        op(Op.MeasureText, 60 + index, station, 0)
        expression(70 + index, ref(60 + index), 30.f, math(1))
        color(0xfff5b76e)
        op(Op.RoundRect, 30.f, (y - 8).f, ref(70 + index), (y + 4).f, 5.f, 5.f)
        color(0xff153d39)
        drawText(station, 30, y)
        font(13, ink, 3)
        drawText(text(listOf("SANS", "SERIF", "MONO")[index]), 264, y)
    }
}
