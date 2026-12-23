package io.github.deanalvero.peace.demoapp

internal fun circularProgressIndicatorDemo() = document("Track download progress", layout = true) {
    val progress = choice("step", List(6) { (it * 20).toString() + "%" }, initial = 2)
    val sweep = valueId()
    expression(sweep, ref(progress.id), 72.f, math(3))
    panel(lavender) {
        container(Rc.Box) {
            drawing(112, 112) {
                stroke(10)
                color(0xffc9c4e5)
                circle(56, 56, 48)
                color(0xff286b60)
                op(Rc.Arc, 8.f, 8.f, 104.f, 104.f, (-90).f, ref(sweep))
            }
            label(progress.description, 21, 700, ink)
        }
        actionButton(text("Next step")) { advance(progress) }
    }
}
