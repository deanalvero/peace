package io.github.deanalvero.peace.demoapp

internal fun packingAssistant() = document("Packing assistant", layout = true, height = 640) {
    val sections = listOf(
        "ESSENTIALS" to listOf("Passport", "Train tickets", "Wallet", "Phone charger"),
        "CLOTHING" to listOf("Rain jacket", "Walking shoes", "Warm layers"),
        "ON THE TRAIN" to listOf("Water bottle", "Headphones", "Book")
    )
    val items = sections.flatMap { it.second }
    val checks = items.associateWith { choice(it.replace(" ", ""), listOf("Not packed", "Packed")) }
    val total = sum(checks.values.toList())
    val progress = lookup(total, (0..items.size).map { "$it of ${items.size} packed" })
    val remaining = lookup(total, (items.size downTo 0).map { if (it == 0) "All packed" else "$it remaining" })
    val message = lookup(total, List(items.size) { "Bergen weekend" } + "Ready to go!")
    bind(progress, 0, "progress")
    root {
        container(Rc.Box, vertical = 4, modifiers = {
            screen()
            background(mist)
        }) {
            container(Rc.Column, vertical = 4, modifiers = {
                op(Rc.WidthIn, 0.f, 600.f)
                screen()
                background(mist)
            }) {
                container(Rc.Column, horizontal = 1, gap = 6, modifiers = {
                    fill()
                    background(ink)
                    padding(20, 20)
                }) {
                    caption("PACKING ASSISTANT", amber)
                    label(message, 24, 700, paperWhite)
                    label(progress, 16, 600, mint)
                    linearProgress(total, items.size, color = amber, track = sea)
                }
                container(Rc.Column, horizontal = 1, vertical = 4, gap = 8, modifiers = {
                    fill()
                    op(Rc.Height, 3, 1.f)
                    op(Rc.Scroll, 0, 0.f, ref(valueId()), ref(valueId()))
                    end()
                    padding(16, 14)
                }) {
                    for ((section, names) in sections) {
                        container(Rc.Box, horizontal = 1, modifiers = { height(32) }) {
                            caption(section)
                        }
                        for (name in names) checkboxRow(name, checks.getValue(name))
                    }
                }
                container(Rc.Row, horizontal = 6, modifiers = {
                    fill()
                    background(paperWhite)
                    padding(16, 10)
                }) {
                    label(remaining, 16, 700, ink)
                    actionButton(text("Reset list")) {
                        for (item in checks.values) op(Rc.SetInt, item.id, 0)
                    }
                }
            }
        }
    }
}
