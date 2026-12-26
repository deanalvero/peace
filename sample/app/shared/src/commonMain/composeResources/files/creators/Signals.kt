package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun signals() = peaceCanvasDocument("Animated, colour-coded audio levels") {
    paper(0xff163837)
    font(13, mint, 3)
    drawText(text("LIVE    /    NORD RADIO"), 29, 40)
    color(0xff92d9b8)
    pill(29, 204, 286, 2)

    val index = 60
    val bar = 61
    val x = 62
    val top = 63
    function(bar, x) {
        op(Op.RoundRect, ref(x), ref(top), ref(64), 195.f, 5.f, 5.f)
    }
    loop(index, from = 0, until = 15) {
        expression(65, ref(index), 19.f, math(3), 32.f, math(1))
        expression(64, ref(65), 12.f, math(1))
        expression(top, ref(index), ref(30), 3.f, math(3), math(1), math(18), 53.f, math(3), 118.f, math(1))
        color(0xff92d9b8)
        whenLessThan(ref(top), 96.f) { color(0xffffa858) }
        call(bar, ref(65))
    }
}
