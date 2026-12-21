package io.github.deanalvero.peace.demoapp

import kotlin.math.abs

internal fun postcard() = document("A mountain postcard with an expandable image caption", layout = true) {
    val image = 60
    val expanded = 61
    val toggle = 62
    val border = 64
    val pictureWidth = 65
    val pictureHeight = 66
    val caption = 67
    val w = 120
    val h = 46
    val pixels = IntArray(w * h) { offset ->
        val x = offset % w
        val y = offset / w
        val sun = (x - 80) * (x - 80) + (y - 15) * (y - 15) <= 100
        when {
            y >= 32 && abs(x - 80) < 8 && y % 3 == 0 -> 0xfffce6aa
            y >= 32 -> 0xff629e99
            y >= 18 + abs(x - 10) / 3 || y >= 16 + abs(x - 109) / 3 -> 0xff153d39
            y >= 10 + abs(x - 40) / 2 -> 0xff367571
            y >= 14 + abs(x - 57) / 2 -> 0xff87abaa
            sun -> 0xfffff2ca
            else -> 0xfff0ab72
        }.toInt()
    }
    op(Rc.Bitmap, image, (3 shl 16) or w, h, pixels.size * 4, *pixels)
    op(Rc.ImageAttribute, pictureWidth, image, 0)
    op(Rc.ImageAttribute, pictureHeight, image, 1 shl 16)
    number(68, pictureWidth, " x ")
    number(70, pictureHeight, " px")
    op(Rc.TextMerge, caption, 68, 70)
    op(Rc.Color, border, ink)
    op(Rc.IntData, expanded, 1)
    bind(expanded, 4, "expanded")
    bind(caption, 0, "dimensions")
    op(Rc.IntegerExpression, toggle, 0b110, 3, 1, expanded, 0x10002)

    root {
        container(Rc.Column, vertical = 2, gap = 10, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(16, 12)
        }) {
            container(Rc.State, state = expanded, modifiers = {
                fill()
                height(168)
            }) {
                repeat(2) { details ->
                    container(Rc.CollapsibleColumn, gap = 6, modifiers = {
                        op(Rc.HeightIn, 0.f, if (details == 1) 168.f else 112.f)
                        op(Rc.WidthIn, 0.f, 296.f)
                        op(Rc.Clip)
                    }) {
                        op(Rc.Image, 80 + details, -1, image, 5, 1.f)
                        fill()
                        height(112)
                        corners(12)
                        end()
                        if (details == 1) container(Rc.Row, 6, modifiers = {
                            op(Rc.Priority, 1, 1.f)
                            fill()
                            height(38)
                        }) {
                            label(text("Midnight sun"), 17, 700, ink)
                            label(caption, 13, 500, ink, 3)
                        }
                    }
                }
            }
            container(Rc.Box, modifiers = {
                width(192)
                height(46)
                corners(14)
                op(Rc.Border, 2, border, 0, 0, 2.f, 14.f, 0, 0, 0, 0, 2)
                op(Rc.Ripple)
                click(text("Toggle postcard details")) { op(Rc.SetIntExpression, 0, expanded, 0, toggle) }
            }) { label(text("Toggle details"), 14, 700, ink) }
        }
    }
}
