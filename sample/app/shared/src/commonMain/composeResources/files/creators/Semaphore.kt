package io.github.deanalvero.peace.demoapp

internal fun semaphore() = document("Railway signal with a movable arm and three positions", layout = true) {
    val angle = 60
    val warning = 61
    val status = text("Stop")
    val stop = text("Stop")
    val caution = text("Caution")
    val clear = text("Clear")
    op(Rc.FloatData, angle, 0.f)
    op(Rc.IntData, warning, 1)
    bind(angle, 1, "angle")
    bind(status, 0, "signal")

    fun change(degrees: Int, message: Int) {
        op(Rc.SetFloat, angle, degrees.f)
        op(Rc.SetText, status, message)
        op(Rc.SetInt, warning, if (message == stop) 1 else 0)
    }
    fun arrow(key: Int, degrees: Int, message: Int) {
        op(Rc.EventHandler, 0, 2, 0x101, 1, 1, 75, 6, 1.f, ref(75), key.f, math(2), math(10), math(44))
        change(degrees, message)
        end()
    }
    root {
        container(Rc.Column, vertical = 6, modifiers = {
            fill()
            height(248)
            background(0xffcbe5ef.toInt())
            padding(12, 14)
            op(Rc.Ripple)
            click(text("Raise signal")) { change(-45, clear) }
            op(Rc.MultiClick, 2)
            change(45, caution)
            end()
            op(Rc.MultiClick, 1)
            change(0, stop)
            end()
            arrow(21, 0, stop)
            arrow(22, -45, clear)
        }) {
            label(text("SIGNAL   /   04"), 12, 700, ink, 3)
            container(Rc.Box, modifiers = { height(130) }) {
                container(Rc.Box, vertical = 5, modifiers = { height(130) }) {
                    container(Rc.Box, modifiers = {
                        width(10)
                        height(75)
                        background(ink)
                    }) {}
                }
                container(Rc.Row, gap = 0, modifiers = {
                    op(Rc.Graphics, 3, 1028, ref(angle), 1029, 0.5f.f, 1030, 0.5f.f)
                    corners(6)
                }) {
                    for ((size, paint) in listOf(88 to 0, 56 to 0xffd44329.toInt(), 16 to cream, 16 to 0xffd44329.toInt())) {
                        container(Rc.Box, modifiers = {
                            width(size)
                            height(20)
                            if (paint != 0) background(paint)
                        }) {}
                    }
                }
                container(Rc.Box, modifiers = {
                    width(30)
                    height(30)
                    corners(15)
                    background(ink)
                    op(Rc.ZIndex, 1.f)
                }) {
                    container(Rc.Box, modifiers = {
                        width(14)
                        height(14)
                        corners(7)
                        background(amber)
                        op(Rc.Visibility, warning)
                    }) {}
                }
            }
            label(status, 22, 700, ink)
            label(text("Tap  /  Double tap  /  Hold"), 12, 500, ink, 3)
        }
    }
}
