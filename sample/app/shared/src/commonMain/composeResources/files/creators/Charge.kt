package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun charge() = peaceLayoutDocument("Charging a battery in twenty percent steps") {
    val level = 60
    val less = 61
    val more = 62
    val readout = 63
    val fillWidth = 65
    val bounds = 0x200040
    op(Op.FloatData, level, 60.f)
    bind(level, 1, "charge")
    expression(less, ref(level), 20.f, math(2), 0.f, math(7))
    expression(more, ref(level), 20.f, math(1), 100.f, math(6))
    number(readout, level, "%")
    val gaugeWidth = 67
    val gaugeHeight = 68

    fun step(label: String, target: Int) {
        Box(modifiers = {
            width(121)
            height(46)
            corners(12)
            background(ink)
            ripple()
            click(text(label)) {
                setFloatExpression(level, target)
                haptic(1)
            }
        }) { Text(label, 15, 700, cream) }
    }

    root {
        Column(vertical = 6, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(0, 20)
        }) {
            Text("BATTERY LEVEL", 13, 700, ink, 3)
            Box(1, modifiers = {
                op(Op.Constraints)
                byte(0)
                word(260.f)
                word(260.f)
                height(84)
                corners(18)
                background(mint)
            }) {
                Box(modifiers = {
                    fill()
                    height(84)
                    op(Op.ContentDrawing)
                    op(Op.CanvasOperations)
                    op(Op.ComponentValue, 0, -1, gaugeWidth)
                    op(Op.ComponentValue, 1, -1, gaugeHeight)
                    expression(fillWidth, ref(gaugeWidth), ref(level), math(3), 100.f, math(4))
                    color(0xfffcaa4d)
                    op(Op.Rect, 0.f, 0.f, ref(fillWidth), ref(gaugeHeight))
                    op(Op.DrawContent)
                    end()
                }) { Text(readout, 28, 700, ink, 3) }
                Box(modifiers = {
                    op(Op.Compute, 1, bounds)
                    byte(0)
                    expression(66, ref(level), 2.56f.f, math(3), ref(27), math(3))
                    op(Op.ListUpdate, bounds, 0.f, ref(66))
                    end()
                    offset(0, -34)
                    width(4)
                    height(16)
                    background(ink)
                }) {}
            }
            Row(gap = 18) {
                step("Drain 20%", less)
                step("Add 20%", more)
            }
        }
    }
}
