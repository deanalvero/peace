package io.github.deanalvero.peace.demoapp

internal fun peaks() = document("Overlapping mountain paths and a rising sun") {
    paper(0xfff9e7c3)
    color(0xffef845e)
    circle(223, 91, 53)

    fun peak(id: Int, x: Int, y: Int, w: Int) {
        val path = intArrayOf(
            ref(10), (x - w).f, 200.f,
            ref(11), (x - w).f, 200.f, x.f, y.f,
            ref(11), x.f, y.f, (x + w).f, 200.f,
            ref(15), ref(16),
        )
        op(Rc.PathData, id, path.size, *path)
    }

    peak(60, 129, 57, 112)
    peak(61, 218, 94, 108)
    op(Rc.CombinePath, 62, 60, 61)
    byte(1)
    color(0xff47998b)
    op(Rc.DrawPath, 60)
    color(0xff22706b)
    op(Rc.DrawPath, 61)
    color(0xff123e44)
    op(Rc.DrawPath, 62)
    color(0xfffff5de)
    pill(43, 79, 58, 6)
    pill(264, 61, 39, 5)
}
