package io.github.deanalvero.peace

actual fun platform() = "Web"

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun browserOffset(epochMillis: Double): Int = js("(-new Date(epochMillis).getTimezoneOffset() * 60) | 0")

internal actual fun localOffsetSeconds(epochMillis: Long): Int = browserOffset(epochMillis.toDouble())