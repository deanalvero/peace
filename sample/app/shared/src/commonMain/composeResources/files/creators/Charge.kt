package io.github.deanalvero.peace.demoapp

internal fun charge() = document("Charging a battery in twenty percent steps", layout = true) {
    val level = 60
    val less = 61
    val more = 62
    val readout = 63
    val fillWidth = 65
    val bounds = 0x200040
    op(Rc.FloatData, level, 60.f)
    bind(level, 1, "charge")
    expression(less, ref(level), 20.f, math(2), 0.f, math(7))
    expression(more, ref(level), 20.f, math(1), 100.f, math(6))
    number(readout, level, "%")
    val gaugeWidth = 67
    val gaugeHeight = 68

    fun step(label: String, target: Int) {
        container(Rc.Box, modifiers = {
            width(121)
            height(46)
            corners(12)
            background(ink)
            op(Rc.Ripple)
            click(text(label)) {
                op(Rc.SetFloatExpression, level, target)
                op(Rc.Haptic, 1)
            }
        }) { label(text(label), 15, 700, cream) }
    }

    root {
        container(Rc.Column, vertical = 6, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(0, 20)
        }) {
            label(text("BATTERY LEVEL"), 13, 700, ink, 3)
            container(Rc.Box, 1, modifiers = {
                op(Rc.Constraints)
                byte(0)
                word(260.f)
                word(260.f)
                height(84)
                corners(18)
                background(mint)
            }) {
                container(Rc.Box, modifiers = {
                    fill()
                    height(84)
                    op(Rc.ContentDrawing)
                    op(Rc.CanvasOperations)
                    op(Rc.ComponentValue, 0, -1, gaugeWidth)
                    op(Rc.ComponentValue, 1, -1, gaugeHeight)
                    expression(fillWidth, ref(gaugeWidth), ref(level), math(3), 100.f, math(4))
                    color(0xfffcaa4d)
                    op(Rc.Rect, 0.f, 0.f, ref(fillWidth), ref(gaugeHeight))
                    op(Rc.DrawContent)
                    end()
                }) { label(readout, 28, 700, ink, 3) }
                container(Rc.Box, modifiers = {
                    op(Rc.Compute, 1, bounds)
                    byte(0)
                    expression(66, ref(level), 2.56f.f, math(3), ref(27), math(3))
                    op(Rc.ListUpdate, bounds, 0.f, ref(66))
                    end()
                    op(Rc.Offset, 0.f, (-34).f)
                    width(4)
                    height(16)
                    background(ink)
                }) {}
            }
            container(Rc.Row, gap = 18) {
                step("Drain 20%", less)
                step("Add 20%", more)
            }
        }
    }
}
