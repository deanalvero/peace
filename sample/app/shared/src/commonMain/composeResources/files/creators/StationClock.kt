package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun stationClock() = peaceCanvasDocument("Analogue and digital station clock using local device time") {
    val hours = 4
    val minutes = 60
    val seconds = 61
    expression(minutes, ref(3), 60.f, math(5))
    expression(seconds, ref(2), 60.f, math(5))
    for ((index, id) in listOf(hours, minutes, seconds).withIndex()) {
        op(Op.TextFromFloat, 62 + index, ref(id), 2 shl 16, 13)
    }
    val colon = text(":")
    op(Op.TextMerge, 65, 62, colon)
    op(Op.TextMerge, 66, 65, 63)
    op(Op.TextMerge, 67, 66, colon)
    op(Op.TextMerge, 68, 67, 64)
    bind(68, 0, "time")
    expression(70, ref(hours), 30.f, math(3), ref(minutes), 0.5f.f, math(3), math(1))
    expression(71, ref(2), 10.f, math(4))
    expression(72, ref(seconds), 6.f, math(3))

    paper(0xff163c3c)
    color(0xfff5f1de)
    circle(102, 124, 85)
    color(0xff153d39)
    repeat(60) { mark ->
        op(Op.Save)
        op(Op.Rotate, (mark * 6).f, 102.f, 124.f)
        if (mark % 5 == 0) rect(100, 46, 104, 57) else rect(101, 46, 103, 50)
        op(Op.Restore)
    }
    fun hand(angle: Int, length: Int, width: Int) {
        op(Op.Save)
        op(Op.Rotate, ref(angle), 102.f, 124.f)
        stroke(width)
        line(102, 131, 102, 124 - length)
        solid()
        op(Op.Restore)
    }
    hand(70, 39, 7)
    hand(71, 55, 5)
    color(0xffd96136)
    hand(72, 64, 2)
    circle(102, 124, 5)
    font(11, mint, 3)
    drawText(text("LOCAL TIME"), 262, 81, centered = true)
    font(23, cream, 3)
    drawText(68, 262, 119, centered = true)
    val button = text("Pause")
    bind(button, 0, "button")
    color(0xfffcaa4d)
    pill(210, 142, 104, 40)
    font(15, ink)
    drawText(button, 262, 167, centered = true)
    area(1, "Pause or resume clock", 206, 138, 112, 48)
}
