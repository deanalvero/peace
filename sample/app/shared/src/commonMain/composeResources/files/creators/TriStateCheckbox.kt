package io.github.deanalvero.peace.demoapp

internal fun triStateCheckboxDemo() = document("Choose train alerts", layout = true) {
    val platform = choice("platform", initial = 1)
    val delay = choice("delay")
    val total = sum(listOf(platform, delay))
    val description = lookup(total, listOf("Off", "Mixed", "On"))
    panel(gap = 8) {
        container(Rc.State, state = total, modifiers = { fill() }) {
            repeat(3) { count ->
                checkboxRow("All alerts", total, description, mixed = true) {
                    val target = if (count == 2) 0 else 1
                    op(Rc.SetInt, platform.id, target)
                    op(Rc.SetInt, delay.id, target)
                }
            }
        }
        checkboxRow("Platform changes", platform)
        checkboxRow("Delays", delay)
    }
}
