package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref

internal fun luggageTag() = peaceLayoutDocument("Personalise a luggage tag with a station name") {
    val destination = text("Bergen")
    val empty = text("")
    val hint = text("Station name")
    bind(destination, 0, "destination")
    op(Op.TextTransform, 60, destination, 0.f, (-1).f, 2)
    op(Op.TextLength, 62, destination)
    expression(65, ref(62), 3.f, math(6))
    op(Op.Subtext, 61, 60, 0.f, ref(65))
    number(63, 62, " / 12")
    bind(61, 0, "code")
    bind(63, 0, "length")
    root {
        Column(1, 6, modifiers = {
            fill()
            height(248)
            background(ink)
            padding(20, 16)
        }) {
            Row(6, modifiers = { fill() }) {
                Text("LUGGAGE   /   017", 12, 700, mint, 3)
                Text(63, 12, 500, mint, 3)
            }
            Row(1, gap = 8, modifiers = { fill() }) {
                TextInput(destination, hint, maxLength = 12, color = ink) {
                    width(222)
                    height(48)
                    corners(10)
                    background(cream)
                    padding(12, 11)
                }
                Box(modifiers = {
                    width(74)
                    height(48)
                    corners(10)
                    background(mint)
                    click(text("Clear destination")) { setText(destination, empty) }
                }) { Text("Clear", 14, 600, ink) }
            }
            Row(6, modifiers = {
                fill()
                height(110)
                corners(14)
                background(amber)
                padding(16, 8)
            }) {
                Column(1, gap = 4) {
                    Text(61, 36, 700, ink, 3)
                    Text(60, 14, 700, ink, 3)
                }
                Row(1, gap = 3) {
                    for (bar in listOf(2, 5, 1, 3, 4, 2, 6, 1, 4, 2)) {
                        Box(modifiers = {
                            width(bar)
                            height(59)
                            background(ink)
                        }) {}
                    }
                }
            }
        }
    }
}
