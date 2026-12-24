package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.EventQueue
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberLogPicker(onPicked: (List<LogSource>) -> Unit): (multiple: Boolean) -> Unit {
    val current = rememberUpdatedState(onPicked)
    val scope = rememberCoroutineScope()
    return { multiple ->
        EventQueue.invokeLater {
            val chooser = JFileChooser().apply {
                dialogTitle = if (multiple) "Open Peace logs" else "Open a Peace log"
                fileFilter = FileNameExtensionFilter("Peace logs (*.json)", "json")
                isAcceptAllFileFilterUsed = false
                isMultiSelectionEnabled = multiple
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                val files = if (multiple) chooser.selectedFiles.toList() else listOf(chooser.selectedFile)
                scope.launch { current.value(files.map { it.logSource() }) }
            }
        }
    }
}

internal fun File.logSource() = LogSource(name) {
    withContext(Dispatchers.IO) { inputStream().use { readLogBytes(it::read) }.decodeToString() }
}
