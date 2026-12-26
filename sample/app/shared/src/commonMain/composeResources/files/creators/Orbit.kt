package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun orbit() = peaceCanvasDocument("A planet orbiting a bright sun") {
    paper(0xff101f3a)
    color(0xffa6beeb)
    repeat(26) { circle((it * 123) % 344, (it * 59) % 248, 1) }
    color(0xff435779)
    circle(172, 124, 89)
    color(0xff101f3a)
    circle(172, 124, 88)
    color(0xfffd9c46)
    circle(172, 124, 43)
    color(0xffffdf86)
    circle(172, 124, 36)

    val elapsed = ref(30)
    expression(60, elapsed, 45.f, math(3))
    val translate = ref(0x320008)
    val rotateZ = ref(0x320004)
    op(Op.MatrixExpression, 61, 0, 5, 172.f, 124.f, translate, ref(60), rotateZ)
    transformPoint(matrix = 61, x = 88, y = 0, outX = 62, outY = 63)
    color(0xff7bd8ce)
    op(Op.Circle, ref(62), ref(63), 14.f)
}
