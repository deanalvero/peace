package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.components.PeaceComponents as Ui

internal fun topBar() = document("Save a rail route", layout = true, height = 64) {
    val saved = 60
    val toggle = 61
    op(Rc.IntData, saved, 0)
    bind(saved, 4, "saved")
    op(Rc.IntegerExpression, toggle, 0b110, 3, 1, saved, 0x10002)
    strings(62, listOf("Bergen line", "Saved route"))
    strings(63, listOf("Save", "Remove"))
    op(Rc.TextLookupInt, 64, 62, saved)
    op(Rc.TextLookupInt, 65, 63, saved)
    root {
        component(Ui.TopAppBar) {
            component(Ui.TitleSlot) { label(64, 21, 700, ink) }
            component(Ui.Actions) {
                container(Rc.Box, modifiers = {
                    width(96)
                    height(48)
                    corners(24)
                    background(mint)
                    op(Rc.Ripple)
                    click(65) { op(Rc.SetIntExpression, 0, saved, 0, toggle) }
                }) { label(65, 15, 600, ink) }
            }
        }
    }
}
