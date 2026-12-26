package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun snowfall() = peaceCanvasDocument("Snowfall over a cabin under a mesh of northern lights") {
    val sky = 60
    val snow = 70
    val x = 71
    val y = 72
    val radius = 73
    val grid = intArrayOf(
        0.f, 0.f, 110.f, 0.f, 235.f, 0.f, 344.f, 0.f,
        0.f, 112.f, 110.f, 61.f, 235.f, 114.f, 344.f, 45.f,
        0.f, 248.f, 110.f, 248.f, 235.f, 248.f, 344.f, 248.f
    )
    val colours = listOf(
        0xff19263f, 0xff273a6b, 0xff332952, 0xff121b3f,
        0xff377c86, 0xff4cd7ae, 0xff5477bc, 0xff54c8bd,
        0xffb0e1d9, 0xff376693, 0xff244573, 0xff213357
    ).map { it.toInt() }.toIntArray()
    op(Op.AddMesh, sky, 1, 0, 4, 3, 0, 0, 0, grid.size, 0, colours.size, *grid, *colours)
    op(Op.DrawMesh, sky, 0, 0)

    color(0xfffdf4d9)
    circle(266, 53, 21)
    color(0xffc1dde9)
    oval(-140, 163, 383, 337)
    color(0xff173044)
    rect(67, 144, 141, 195)
    stroke(12)
    line(57, 151, 104, 116)
    line(104, 116, 151, 151)
    solid()
    op(Op.PathData, 61, 15,
        ref(10), 60.f, 152.f,
        ref(11), 60.f, 152.f, 104.f, 116.f,
        ref(11), 104.f, 116.f, 148.f, 152.f,
        ref(15), ref(16)
    )
    op(Op.DrawPath, 61)
    color(0xffffbc62)
    for (left in listOf(80, 109)) rect(left, 157, left + 16, 173)
    color(0xffe7f3fa)
    oval(-54, 183, 493, 305)

    op(Op.Particles, snow, 54, 3,
        x, 5, math(70), 97.f, math(3), 344.f, math(5),
        y, 5, math(70), 43.f, math(3), 248.f, math(5),
        radius, 5, math(70), 3.f, math(5), 1.f, math(1)
    )
    color(0xfaffffff)
    op(Op.ParticleLoop, snow, 0, 2,
        1, ref(x),
        9, ref(y), ref(31), ref(radius), math(3), 18.f, math(3), math(1), 248.f, math(5)
    )
    op(Op.Circle, ref(x), ref(y), ref(radius))
    end()
}
