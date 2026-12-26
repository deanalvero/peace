package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun circularProgressIndicatorDemo() = peaceLayoutDocument("Track download progress") {
    val progress = choice("step", List(6) { (it * 20).toString() + "%" }, initial = 2)
    val sweep = valueId()
    expression(sweep, ref(progress.id), 72.f, math(3))
    panel(lavender) {
        Box() {
            drawing(112, 112) {
                stroke(10)
                color(0xffc9c4e5)
                circle(56, 56, 48)
                color(0xff286b60)
                op(Op.Arc, 8.f, 8.f, 104.f, 104.f, (-90).f, ref(sweep))
            }
            Text(progress.description, 21, 700, ink)
        }
        actionButton(text("Next step")) { advance(progress) }
    }
}
