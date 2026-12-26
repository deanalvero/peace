package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.creator.f
import io.github.deanalvero.peace.creator.math
import io.github.deanalvero.peace.creator.peaceLayoutDocument
import io.github.deanalvero.peace.creator.ref
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun loadingIndicatorDemo() = peaceLayoutDocument("Loading train times") {
    val angle = valueId()
    expression(angle, ref(30), 180.f, math(3))
    panel(ink) {
        drawing(96, 96) {
            op(Op.Rotate, ref(angle), 48.f, 48.f)
            repeat(8) { index ->
                val radians = index * PI / 4
                color(if (index == 7) 0xfffcaa4d else 0xffd2ece0)
                circle(48 + (33 * cos(radians)).toInt(), 48 + (33 * sin(radians)).toInt(), index + 2)
            }
        }
        Text("Finding departures…", 17, 600, paperWhite)
    }
}
