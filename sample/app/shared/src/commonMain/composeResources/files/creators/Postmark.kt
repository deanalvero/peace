package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.Targets
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceCanvasDocument

internal fun postmark() = peaceCanvasDocument("Arctic Circle postmark with text facing both ways around a seal", target = Targets.Peace8CircularText) {
    paper(0xfff5e6c9)
    color(0xff8f342d)
    stroke(3)
    for (r in listOf(98, 91, 62)) {
        op(Op.Circle, 172.f, 124.f, r.f)
    }
    for (start in listOf(168, -12)) {
        op(Op.Arc, 65.f, 17.f, 279.f, 231.f, start.f, 24.f)
    }
    solid()
    fun curved(label: String, radius: Int, angle: Int, inside: Boolean) {
        op(Op.CircleText, text(label), 172.f, 124.f, radius.f, angle.f, 0.f)
        byte(1)
        byte(if (inside) 1 else 0)
    }
    font(15, 0xff8f342d.toInt(), 3, 700)
    curved("N O R D L A N D   •   P O S T", 71, 270, false)
    curved("A R C T I C   C I R C L E", 82, 90, true)
    circle(95, 124, 4)
    circle(249, 124, 4)
    color(0xffdb7041)
    op(Op.Sector, 140.f, 80.f, 204.f, 144.f, 180.f, 180.f)
    color(0xff8f342d)
    for (i in 0..2) pill(128 + 6 * i, 117 + i * 6, 88 - 12 * i, 3)
    font(17, 0xff8f342d.toInt(), 3, 700)
    drawText(text("66°33′ N"), 172, 158, centered = true)
}
