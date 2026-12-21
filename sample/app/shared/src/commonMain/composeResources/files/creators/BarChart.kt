package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.RemotePlayerState

internal val weeks = listOf(
    floatArrayOf(48f, 64f, 56f, 72f, 88f, 96f, 68f),
    floatArrayOf(62f, 52f, 78f, 84f, 94f, 73f, 58f),
)

internal fun RemotePlayerState.selectWeek(index: Int) {
    if (index !in weeks.indices) return
    edit {
        floatArrayState("riders").value = weeks[index]
        intState("week").value = index
    }
}

internal fun barChart() = document("Daily passengers on the Flåm railway. Select a week to compare totals.") {
    val riders = 0x200040
    val week = 60
    op(Rc.FloatList, riders, weeks.first().size, *weeks.first().map { it.f }.toIntArray())
    bind(riders, 6, "riders")
    op(Rc.IntData, week, 0)
    bind(week, 4, "week")
    expression(61, ref(riders), math(35))
    number(62, 61, " riders")
    bind(62, 0, "total")

    paper(0xfff8f3e7)
    font(11, ink, 3)
    drawText(text("FLÅM   /   DAILY"), 19, 25)
    font(23, ink, weight = 700)
    drawText(62, 18, 52)
    color(0xffe3e6d8)
    pill(177, 18, 150, 36)
    expression(64, ref(week), 72.f, math(3), 180.f, math(1))
    op(Rc.Save)
    op(Rc.Translate, ref(64), 21.f)
    color(0xfffcaa4d)
    pill(0, 0, 72, 30)
    op(Rc.Restore)
    font(12, ink)
    for (i in weeks.indices) {
        val label = "Week ${i + 1}"
        drawText(text(label), 216 + 72 * i, 40, centered = true)
        area(i, label, 180 + 72 * i, 12, 72, 48)
    }

    for (level in listOf(100, 50, 0)) {
        val y = 202 - level * 6 / 5
        color(0xffd6daca)
        rect(44, y, 328, y + 1)
        font(10, 0xff526660.toInt(), 3, 500)
        drawText(text(level.toString()), 24, y + 4, centered = true)
    }
    val days = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    days.forEachIndexed { i, day ->
        val center = 66 + 40 * i
        val value = 70 + i
        val top = 80 + i
        expression(value, ref(riders), i.f, math(32))
        expression(top, 202.f, ref(value), 1.2f.f, math(3), math(2))
        expression(90 + i, ref(top), 6.f, math(2))
        op(Rc.TextFromFloat, 100 + i, ref(value), 3 shl 16, 5)
        color(if (i < 5) 0xff247367 else 0xffe88745)
        op(Rc.RoundRect, (center - 12).f, ref(top), (center + 12).f, 202.f, 5.f, 5.f)
        font(11, ink, 3)
        op(Rc.AnchoredText, 100 + i, center.f, ref(90 + i), 0.f, Float.NaN.toBits(), 0)
        drawText(text(day), center, 224, centered = true)
    }
}
