package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.OperationScope
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun switchDemo() = peaceLayoutDocument("Quiet mode") {
    val checked = choice("quietMode")
    val title = text("Quiet mode")
    panel(lavender) {
        Row(horizontal = 6, modifiers = {
            fill()
            height(88)
            surface(paperWhite)
            ripple()
            click(title, role = ControlRole.Switch, state = checked.description) { advance(checked) }
            padding(20, 0)
        }) {
            Column(horizontal = 1, gap = 4) {
                Text(title, 19, 700, ink)
                Text(checked.description, 15, 500, sea)
            }
            StateLayout(state = checked.id, modifiers = {
                width(56)
                height(32)
                op(Op.Animation, -1, 180.f, 1, 180.f, 1, 1, 1)
            }) {
                switchTrack(on = false)
                switchTrack(on = true)
            }
        }
    }
}

private fun OperationScope.switchTrack(on: Boolean) {
    Box(horizontal = if (on) 3 else 1, modifiers = {
        width(56)
        height(32)
        surface(if (on) ink else 0xff69807c.toInt(), 16)
        padding(4, 4)
    }) {
        Box(animation = 31, modifiers = {
            width(24)
            height(24)
            surface(paperWhite, 12)
        }) {}
    }
}
