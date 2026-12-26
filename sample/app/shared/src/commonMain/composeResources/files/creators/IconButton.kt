package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun iconButtonDemo() = peaceLayoutDocument("Bookmark a journey") {
    val saved = choice("saved", listOf("Save journey", "Journey saved"))
    panel {
        Box(modifiers = {
            width(60)
            height(60)
            surface(ink, 30)
            ripple()
            click(text("Bookmark"), state = saved.description) { advance(saved) }
        }) {
            StateLayout(state = saved.id) {
                for (selected in listOf(false, true)) {
                    strokeIcon(color = if (selected) amber else paperWhite) {
                        line(5, 3, 19, 3)
                        line(5, 2, 5, 21)
                        line(19, 2, 19, 21)
                        line(5, 21, 12, 16)
                        line(12, 16, 19, 21)
                        if (selected) {
                            solid()
                            rect(5, 3, 19, 16)
                            for (i in 0..4) line(5, 16 + i, 11 - i, 16 + i)
                            for (i in 0..4) line(13 + i, 16 + i, 19, 16 + i)
                        }
                    }
                }
            }
        }
        Text(saved.description, 18, 600, ink)
    }
}
