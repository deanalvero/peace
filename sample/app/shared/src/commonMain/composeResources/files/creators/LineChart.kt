package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun lineChart() = peaceCanvasDocument("Bergen line elevation in metres. Drag across the chart to inspect a stop.") {
    val stops = listOf("Oslo", "Hønefoss", "Nesbyen", "Geilo", "Finse", "Myrdal", "Voss", "Bergen")
    val metres = listOf(4, 96, 168, 794, 1222, 866, 56, 4)
    val heights = 0x200040
    val names = 0x200041
    val touchX = 60
    val selected = 61
    val x = 62
    val y = 63
    op(Op.FloatList, heights, metres.size, *metres.map { it.f }.toIntArray())
    strings(names, stops)
    op(Op.FloatData, touchX, 202.f)
    bind(touchX, 1, "cursor")
    for (filter in listOf(2, 10)) {
        op(Op.EventHandler, 0, 1, filter, 0x00010001, 2, 0, touchX)
        end()
    }
    expression(selected, ref(touchX), 42.f, math(2), 40.f, math(4), math(17), 7.f, 0.f, math(27))
    expression(x, ref(selected), 40.f, math(3), 42.f, math(1))
    expression(64, ref(heights), ref(selected), math(32))
    expression(y, 198.f, ref(64), 0.1f.f, math(3), math(2))
    op(Op.TextLookup, 65, names, ref(selected))
    bind(65, 0, "stop")
    number(66, 64, " m")
    bind(66, 0, "elevation")

    paper(0xff102f3b)
    font(11, 0xffa6cec8.toInt(), 3)
    drawText(text("BERGEN LINE   /   ELEVATION"), 19, 24)
    font(22, cream, weight = 700)
    drawText(65, 18, 53)
    font(20, amber, 3)
    op(Op.AnchoredText, 66, 324.f, 53.f, 1.f, Float.NaN.toBits(), 0)

    for (level in listOf(1200, 600, 0)) {
        val row = 198 - level / 10
        color(0xff31505b)
        rect(42, row, 323, row + 1)
        font(10, 0xffabcecc.toInt(), 3, 500)
        op(Op.AnchoredText, text(level.toString()), 35.f, (row + 4).f, 1.f, Float.NaN.toBits(), 0)
    }
    fun px(i: Int) = 42 + 40 * i
    fun py(i: Int) = 198f - metres[i] * 0.1f
    color(0xff70d6bd)
    stroke(3)
    for (i in 1..metres.lastIndex) {
        op(Op.Line, px(i - 1).f, py(i - 1).f, px(i).f, py(i).f)
    }
    solid()
    for (i in metres.indices) op(Op.Circle, px(i).f, py(i).f, 3.f)
    color(0xfffcaa4d)
    expression(68, ref(x), 1.f, math(1))
    op(Op.Rect, ref(x), 67.f, ref(68), 206.f)
    op(Op.Circle, ref(x), ref(y), 7.f)
    color(0xff102f3b)
    op(Op.Circle, ref(x), ref(y), 3.f)
    font(11, mint, 3)
    drawText(text("OSLO"), 42, 227)
    drawText(text("BERGEN"), 282, 227)
}
