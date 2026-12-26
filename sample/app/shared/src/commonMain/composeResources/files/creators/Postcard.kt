package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import kotlin.math.abs

internal fun postcard() = peaceLayoutDocument("A mountain postcard with an expandable image caption") {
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
    op(Op.Bitmap, image, (3 shl 16) or w, h, pixels.size * 4, *pixels)
    op(Op.ImageAttribute, pictureWidth, image, 0)
    op(Op.ImageAttribute, pictureHeight, image, 1 shl 16)
    number(68, pictureWidth, " x ")
    number(70, pictureHeight, " px")
    op(Op.TextMerge, caption, 68, 70)
    op(Op.Color, border, ink)
    op(Op.IntData, expanded, 1)
    bind(expanded, 4, "expanded")
    bind(caption, 0, "dimensions")
    op(Op.IntegerExpression, toggle, 0b110, 3, 1, expanded, 0x10002)

    root {
        Column(vertical = 2, gap = 10, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(16, 12)
        }) {
            StateLayout(state = expanded, modifiers = {
                fill()
                height(168)
            }) {
                repeat(2) { details ->
                    CollapsibleColumn(gap = 6, modifiers = {
                        op(Op.HeightIn, 0.f, if (details == 1) 168.f else 112.f)
                        op(Op.WidthIn, 0.f, 296.f)
                        op(Op.Clip)
                    }) {
                        op(Op.Image, 80 + details, -1, image, 5, 1.f)
                        fill()
                        height(112)
                        corners(12)
                        end()
                        if (details == 1) Row(6, modifiers = {
                            op(Op.Priority, 1, 1.f)
                            fill()
                            height(38)
                        }) {
                            Text("Midnight sun", 17, 700, ink)
                            Text(caption, 13, 500, ink, 3)
                        }
                    }
                }
            }
            Box(modifiers = {
                width(192)
                height(46)
                corners(14)
                op(Op.Border, 2, border, 0, 0, 2.f, 14.f, 0, 0, 0, 0, 2)
                ripple()
                click(text("Toggle postcard details")) { setIntExpression(expanded, toggle) }
            }) { Text("Toggle details", 14, 700, ink) }
        }
    }
}
