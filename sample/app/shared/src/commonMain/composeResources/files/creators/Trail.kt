package io.github.deanalvero.peace.demoapp

internal fun trail() = document("Scrollable stations from Oslo to Bergen", layout = true) {
    val stops = listOf("Oslo", "Drammen", "Hønefoss", "Nesbyen", "Gol", "Ål", "Geilo", "Finse", "Myrdal", "Voss", "Bergen")
    root {
        container(Rc.Column, 1, 4, gap = 8, modifiers = {
            fill()
            height(248)
            background(ink)
            op(Rc.Scroll, 0, ref(60), ref(61), ref(62))
            end()
            padding(18, 16)
        }) {
            stops.forEachIndexed { index, station ->
                container(Rc.Row, 1, gap = 14, modifiers = {
                    fill()
                    height(48)
                    corners(12)
                    background(0xff285552.toInt())
                    padding(16, 0)
                }) {
                    label(text((index + 1).toString().padStart(2, '0')), 15, 600, amber, 3)
                    label(text(station), 18, 600, cream)
                }
            }
        }
    }
}
