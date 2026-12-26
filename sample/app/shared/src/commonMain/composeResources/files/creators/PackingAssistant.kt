package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.creator.Modifier
import io.github.deanalvero.peace.creator.dp
import io.github.deanalvero.peace.creator.exposeText
import io.github.deanalvero.peace.creator.lookup
import io.github.deanalvero.peace.creator.namedInt
import io.github.deanalvero.peace.creator.peaceDocument
import io.github.deanalvero.peace.creator.sum

internal fun packingAssistant() = peaceDocument("Packing assistant", height = 640) {
    val sections = listOf(
        "ESSENTIALS" to listOf("Passport", "Train tickets", "Wallet", "Phone charger"),
        "CLOTHING" to listOf("Rain jacket", "Walking shoes", "Warm layers"),
        "ON THE TRAIN" to listOf("Water bottle", "Headphones", "Book")
    )
    val items = sections.flatMap { it.second }
    val checks = items.associateWith { namedInt(it.replace(" ", ""), 0) }
    val total = sum(checks.values)
    val progress = lookup(total, (0..items.size).map { "$it of ${items.size} packed" })
    val remaining = lookup(total, (items.size downTo 0).map { if (it == 0) "All packed" else "$it remaining" })
    val message = lookup(total, List(items.size) { "Bergen weekend" } + "Ready to go!")
    exposeText("progress", progress)
    Box(Modifier.fillMaxSize().background(mist), vertical = 4) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().background(mist), vertical = 4) {
            Column(Modifier.fillMaxWidth().background(ink).padding(20.dp), horizontal = 1, gap = 6.dp) {
                Text("PACKING ASSISTANT", 13, 700, amber, 3)
                Text(message, 24, 700, paperWhite)
                Text(progress, 16, 600, mint)
                linearProgress(total, items.size, color = amber, track = sea)
            }
            Column(
                Modifier.fillMaxWidth().weightHeight().verticalScroll().padding(16.dp, 14.dp),
                horizontal = 1,
                vertical = 4,
                gap = 8.dp
            ) {
                for ((section, names) in sections) {
                    Box(Modifier.height(32.dp), horizontal = 1) {
                        Text(section, 13, 700, sea, 3)
                    }
                    for (name in names) checkboxRow(name, checks.getValue(name))
                }
            }
            Row(Modifier.fillMaxWidth().background(paperWhite).padding(16.dp, 10.dp), horizontal = 6) {
                Text(remaining, 16, 700, ink)
                Box(
                    Modifier.height(48.dp).corners(24.dp).background(ink).ripple()
                        .semantics { contentDescription("Reset list") }
                        .onClick { for (item in checks.values) setInt(item, 0) }
                        .padding(24.dp, 0.dp)
                ) { Text("Reset list", 16, 600, paperWhite) }
            }
        }
    }
}
