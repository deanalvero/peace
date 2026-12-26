package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceCanvasDocument
import io.github.deanalvero.peace.creator.ref
import peace.sample.app.shared.generated.resources.Res

internal suspend fun light(): ByteArray {
    val day = Res.readBytes("files/Day.png")
    val night = Res.readBytes("files/Night.png")
    return lightDocument(day, night)
}

internal fun lightDocument(day: ByteArray, night: ByteArray) =
    peaceCanvasDocument("Drag sideways to compare daylight and moonlight") {
        op(Op.Bitmap, 80, 688, 496)
        data(day)
        op(Op.Bitmap, 81, 688, 496)
        data(night)

        op(Op.FloatExpression, 90, (3 shl 16) or 1, 180.f, 1.2.f, 0x201, 299.f)
        op(Op.TouchExpression, 91, ref(90), 29.f, 315.f, Float.NaN.toBits(), 0, 1, ref(13), 1 shl 16, 0)
        bind(91, 1, "divider")
        val divider = ref(91)
        expression(92, divider, 344.f, math(4))
        expression(93, ref(92), 100.f, math(3), math(17))
        number(96, 93, "% daylight")

        bitmap(81)
        op(Op.Save)
        op(Op.ClipRect, 0.f, 0.f, divider, 248.f)
        bitmap(80)
        op(Op.Restore)

        op(Op.Paint, 10, 11, 2, 0x00121b2b, 0xe8102030.toInt(), 0, 0.f, 178.f, 0.f, 248.f, 0)
        rect(0, 178, 344, 248)
        op(Op.Paint, 2, 9, 0)
        font(15, cream)
        drawText(96, 20, 226)
        op(Op.Save)
        op(Op.Translate, divider, 0.f)
        rect(-1, 0, 1, 192)
        circle(0, 116, 19)
        color(0xff153d39)
        circle(0, 116, 16)
        font(15, cream)
        drawText(text("‹ ›"), 0, 121, centered = true)
        op(Op.Restore)
    }
