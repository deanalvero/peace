package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun journey() = peaceLayoutDocument("Step through the stops on a coastal railway") {
    val stations = listOf("Harbour", "Old town", "Gardens", "North pier", "Beacon", "Headland")
    val names = 0x200040
    val index = 60
    val next = 61
    val station = 62
    val depart = 63
    val arrive = 64
    val duration = 65
    val progress = 66
    val minutes = 67
    val remaining = 68
    val track = 70
    val trackWidth = 71
    val trainX = 72
    val trainY = 73
    strings(names, stations)
    op(Op.IntData, index, 0)
    bind(index, 4, "step")
    op(Op.IntegerExpression, next, 0b1011, 4, index, 0x10011, stations.size, 0x10005)
    op(Op.TextLookupInt, station, names, index)
    bind(station, 0, "station")

    fun timestamp(id: Int, millis: Long) = op(Op.LongData, id, (millis ushr 32).toInt(), millis.toInt())
    timestamp(depart, 1_800_000_000_000L)
    timestamp(arrive, 1_800_004_500_000L)
    op(Op.TimeAttribute, duration, arrive)
    short(4)
    short(1)
    word(depart)
    expression(progress, ref(index), stations.lastIndex.f, math(4))
    expression(minutes, 1.f, ref(progress), math(2), ref(duration), math(3), math(17))
    number(remaining, minutes, " min left")
    bind(remaining, 0, "remaining")
    val trackHeight = 77
    expression(trainX, 26.f, 248.f, ref(progress), math(3), math(1))
    expression(trainY, 66.f, 40.f, ref(progress), math(3), math(2))

    root {
        Column(vertical = 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(20, 16)
        }) {
            Row(6, modifiers = { fill() }) {
                Text(station, 21, 700, cream)
                Text(remaining, 14, 600, mint, 3)
            }
            op(Op.Canvas, track, -1)
            fill()
            height(92)
            corners(14)
            background(mint)
            op(Op.ComponentValue, 0, track, trackWidth)
            op(Op.ComponentValue, 1, track, trackHeight)
            op(Op.Content, 78)
            op(Op.CanvasContent, 74)
            expression(75, ref(trackWidth), 300.f, math(4))
            expression(76, ref(trackHeight), 92.f, math(4))
            op(Op.Scale, ref(75), ref(76), 0.f, 0.f)
            color(0xff598b7e)
            stroke(4)
            line(26, 66, 274, 26)
            solid()
            color(0xff153d39)
            for (i in stations.indices) {
                val t = i.toFloat() / stations.lastIndex
                op(Op.Circle, (26 + 248 * t).f, (66 - 40 * t).f, 6.f)
            }
            op(Op.Circle, ref(trainX), ref(trainY), 13.f)
            color(0xfffcaa4d)
            op(Op.Circle, ref(trainX), ref(trainY), 9.f)
            end()
            end()
            end()
            Row(6, modifiers = { fill() }) {
                for ((i, action) in listOf("Start over", "Next stop").withIndex()) {
                    Box(modifiers = {
                        width(132)
                        height(48)
                        corners(12)
                        background(if (i == 0) mint else amber)
                        ripple()
                        click(text(action)) {
                            if (i == 0) setInt(index, 0)
                            else setIntExpression(index, next)
                        }
                    }) { Text(action, 14, 700, ink) }
                }
            }
        }
    }
}
