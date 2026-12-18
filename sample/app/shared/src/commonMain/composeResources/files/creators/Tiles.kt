package io.github.deanalvero.peace.demoapp

internal fun tiles() = document("A patchwork of reusable geometric motifs") {
    paper(0xffebe8d6)
    val petal = Creator().apply {
        op(Rc.Circle, ref(60), ref(61), 24.f)
        color(0xffffeab9)
        op(Rc.Circle, ref(60), ref(61), 12.f)
    }
    op(Rc.Define, 70, 2, 60, 61)
    data(petal.bytes())
    end()

    val palette = listOf(0xff163f3e, 0xffe47650, 0xff459787)
    repeat(24) { index ->
        val x = 80 + index * 2
        val y = x + 1
        op(Rc.FloatData, x, (42 + index % 6 * 52).f)
        op(Rc.FloatData, y, (46 + index / 6 * 52).f)
        color(palette[(index + index / 6) % 3])
        op(Rc.Expand, 70, 2, x, y)
        end()
    }
}
