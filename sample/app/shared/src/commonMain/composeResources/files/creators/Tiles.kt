package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref

internal fun tiles() = peaceCanvasDocument("A patchwork of reusable geometric motifs") {
    paper(0xffebe8d6)
    macro(70, 60, 61) {
        op(Op.Circle, ref(60), ref(61), 24.f)
        color(0xffffeab9)
        op(Op.Circle, ref(60), ref(61), 12.f)
    }

    val palette = listOf(0xff163f3e, 0xffe47650, 0xff459787)
    repeat(24) { index ->
        val x = 80 + index * 2
        val y = x + 1
        op(Op.FloatData, x, (42 + index % 6 * 52).f)
        op(Op.FloatData, y, (46 + index / 6 * 52).f)
        color(palette[(index + index / 6) % 3])
        expand(70, x, y)
    }
}
