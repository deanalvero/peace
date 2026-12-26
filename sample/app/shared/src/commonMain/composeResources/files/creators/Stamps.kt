package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceCanvasDocument

internal fun stamps() = peaceCanvasDocument("One offscreen tile repeated in a grid") {
    paper(0xff154540)
    val tile = 60
    op(Op.Bitmap, tile, 64, (3 shl 16) or 64)
    data(byteArrayOf())
    op(Op.Offscreen, tile, 0, 0)
    color(0xffa0ddbc)
    pill(0, 0, 64, 64)
    color(0xff22706b)
    repeat(4) {
        oval(23, 3, 41, 32)
        op(Op.Rotate, 90.f, 32.f, 32.f)
    }
    color(0xffffb755)
    circle(32, 32, 9)
    op(Op.Offscreen, 0, 0, 0)

    repeat(15) { i ->
        bitmap(tile, 24 + (i % 5) * 60, 36 + (i / 5) * 60, 56, 56)
    }
}
