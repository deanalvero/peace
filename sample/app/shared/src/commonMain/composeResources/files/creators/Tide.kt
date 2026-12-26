package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun tide() = peaceCanvasDocument("A changing tide with lettering along the moving waterline") {
    val phase = 60
    val surface = 63
    expression(phase, ref(30), 1.4f.f, math(3), math(18), 1.f, math(1), 0.5f.f, math(3))
    bind(phase, 1, "phase")

    fun wave(id: Int, crest: Int, trough: Int) {
        val path = intArrayOf(
            ref(14), 0.f, 135.f, 114.f, crest.f, 230.f, trough.f, 344.f, 135.f,
            ref(11), 344.f, 135.f, 344.f, 250.f,
            ref(11), 344.f, 250.f, 0.f, 250.f,
            ref(15), ref(16)
        )
        op(Op.PathCreate, id, 0.f, 135.f)
        op(Op.PathAppend, id, path.size, *path)
    }
    wave(61, 42, 211)
    wave(62, 212, 44)
    op(Op.PathTween, surface, 61, 62, ref(phase))

    paper(0xfff8dbb8)
    color(0xffef844f)
    circle(254, 75, 38)
    color(0xfffff5dd)
    pill(43, 49, 64, 7)
    pill(81, 65, 55, 5)
    color(0xff27877d)
    op(Op.DrawPath, surface)
    op(Op.Save)
    op(Op.ClipPath, surface)
    color(0xff78c8ad)
    repeat(6) { i -> pill(214 + i % 2 * 18, 106 + 11 * i, 70 - 8 * i, 4) }
    op(Op.Translate, 0.f, 46.f)
    color(0xff145668)
    op(Op.DrawTweenPath, 62, 61, ref(phase), 0.f, 1.f)
    op(Op.Restore)
    font(16, ink, 3, 700)
    op(Op.PathText, text("L O F O T E N    /    T I D E S"), surface, (-9).f, 23.f)
}
