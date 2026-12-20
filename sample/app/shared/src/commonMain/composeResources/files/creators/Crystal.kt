package io.github.deanalvero.peace.demoapp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun crystal() = document("Rotating quartz crystal lit by ambient and directional light") {
    val turn = 60
    val quartz = 61
    expression(turn, ref(30), 0.8f.f, math(3))
    bind(turn, 1, "turn")
    val vertices = mutableListOf(0.f, 0.79f.f, 0.f, 0.f, (-0.79f).f, 0.f)
    val triangles = mutableListOf<Int>()
    repeat(6) { i ->
        val a = i * PI / 3
        vertices.addAll(listOf((0.55 * cos(a)).f, 0.f, (0.55 * sin(a)).f))
        val current = 2 + i
        val next = 2 + (i + 1) % 6
        triangles.addAll(listOf(0, next, current, 1, current, next))
    }
    op(Rc.Mesh3D, quartz, triangles.size, *triangles.toIntArray(), vertices.size, *vertices.toIntArray(), 0, 0)
    op(Rc.Camera, 1, 6, (-1.387f).f, 1.387f.f, (-1).f, 1.f, 0.f, 10.f,
        9, 0.f, 0.f, 4.f, 0.f, 0.f, 0.f, 0.f, 1.f, 0.f,
    )
    op(Rc.Matrix3D, 3, 4, 0.26f.f, 0.f, 0.f, 1.f)
    op(Rc.Matrix3D, 3, 4, ref(turn), 0.f, 1.f, 0.f)
    op(Rc.Lights, 2, 2, 0xff8ca1ff.toInt(), 0, 0xffe3ffef.toInt(),
        8, 0.f, 0.f, 0.f, 0.55f.f, (-1).f, 1.f, 1.f, 0.85f.f,
    )
    op(Rc.Paint3D, 1, 2, 0.35f.f, 9.f)
    paper(0xff10233c)
    color(0xff193456)
    circle(172, 124, 111)
    color(0xff98f2ea)
    op(Rc.Draw3D, quartz, 0)
    font(11, mint, 3)
    drawText(text("QUARTZ"), 18, 26)
    drawText(text("12 FACES"), 263, 230)
}
