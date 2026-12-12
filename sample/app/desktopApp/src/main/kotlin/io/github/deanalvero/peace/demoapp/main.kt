package io.github.deanalvero.peace.demoapp

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Peace",
    ) {
        App()
    }
}
