package io.github.deanalvero.peace.demoapp

import kotlin.math.abs

object LookoutComponents {
    const val Photo = "peace:lookout:photo"
    const val Picture = 1
    const val Caption = 2
    const val Frame = 3
    const val Like = "peace:lookout:like"
    const val Count = 1
    const val Tint = 2
}

private const val viewWidth = 104
private const val viewHeight = 44

private fun fjord(night: Boolean) = IntArray(viewWidth * viewHeight) { offset ->
    val x = offset % viewWidth
    val y = offset / viewWidth
    val near = 14 + minOf(abs(x - 14), abs(x - 96)) / 2
    val far = 8 + minOf(abs(x - 38), abs(x - 72) + 3) / 2
    val light = (x - 55) * (x - 55) + (y - 9) * (y - 9) <= 25
    val lamp = y == 29 && x in 82..98 step 4
    when {
        y >= 31 && abs(x - 55) < 6 && y % 3 == 0 -> if (night) 0xffd8dcc4 else 0xfffff2ca
        y >= 31 -> if (night) 0xff1b3f57 else 0xff629e99
        y >= near -> if (night && lamp) 0xfffcaa4d else if (night) 0xff0a1f2b else 0xff153d39
        y >= far -> if (night) 0xff17364a else 0xff367571
        light -> if (night) 0xfff1efd8 else 0xfffff2ca
        night -> if ((x * 7 + y * 13) % 61 == 0) 0xffd2ece0 else 0xff0e2536
        y < 10 -> 0xffa9d5d0
        else -> 0xffd2ece0
    }.toInt()
}

internal fun lookout() = document("A photo and a like button drawn by the app", layout = true) {
    val pictures = 60
    val view = 70
    val nextView = 71
    val picture = 72
    val likes = 73
    val moreLikes = 74
    val captions = 75
    val caption = 76
    val accent = 77
    for (index in 0..1) {
        val pixels = fjord(night = index == 1)
        op(Rc.Bitmap, pictures + index, (3 shl 16) or viewWidth, viewHeight, pixels.size * 4, *pixels)
    }
    op(Rc.IntData, view, 0)
    bind(view, 4, "view")
    op(Rc.IntData, likes, 12)
    bind(likes, 4, "likes")
    op(Rc.Color, accent, amber)
    op(Rc.IntegerExpression, nextView, 0b110, 3, 1, view, 0x10002)
    op(Rc.IntegerExpression, picture, 0b110, 3, pictures, view, 0x10001)
    op(Rc.IntegerExpression, moreLikes, 0b101, 3, likes, 1, 0x10001)
    strings(captions, listOf("Aurlandsfjord at noon", "Aurlandsfjord at midnight"))
    op(Rc.TextLookupInt, caption, captions, view)
    val photo = text(LookoutComponents.Photo)
    val like = text(LookoutComponents.Like)

    root {
        container(Rc.Column, vertical = 2, gap = 10, modifiers = {
            fill()
            height(248)
            background(cream)
            padding(16, 14)
        }) {
            op(Rc.Custom, 100, -1, photo, 3)
            opProperty(LookoutComponents.Picture, 9, picture)
            opProperty(LookoutComponents.Caption, 2, caption)
            opProperty(LookoutComponents.Frame, 8, ink)
            fill()
            height(168)
            click(text("Change the view")) { op(Rc.SetIntExpression, 0, view, 0, nextView) }
            op(Rc.Content, 101)
            end()
            end()
            container(Rc.Row, 6, modifiers = {
                fill()
                height(42)
            }) {
                label(text("Tap the view"), 16, 600, ink)
                op(Rc.Custom, 102, -1, like, 2)
                opProperty(LookoutComponents.Count, 9, likes)
                opProperty(LookoutComponents.Tint, 7, accent)
                width(104)
                height(42)
                click(text("Like this view")) { op(Rc.SetIntExpression, 0, likes, 0, moreLikes) }
                op(Rc.Content, 103)
                end()
                end()
            }
        }
    }
}
