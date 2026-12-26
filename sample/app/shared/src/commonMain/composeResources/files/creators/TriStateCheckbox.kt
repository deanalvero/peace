package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.peaceLayoutDocument

internal fun triStateCheckboxDemo() = peaceLayoutDocument("Choose train alerts") {
    val platform = choice("platform", initial = 1)
    val delay = choice("delay")
    val total = sum(listOf(platform, delay))
    val description = lookup(total, listOf("Off", "Mixed", "On"))
    panel(gap = 8) {
        StateLayout(state = total, modifiers = { fill() }) {
            repeat(3) { count ->
                checkboxRow("All alerts", total, description, mixed = true) {
                    val target = if (count == 2) 0 else 1
                    setInt(platform.id, target)
                    setInt(delay.id, target)
                }
            }
        }
        checkboxRow("Platform changes", platform)
        checkboxRow("Delays", delay)
    }
}
