package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.EventQueue
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit {
    val current = rememberUpdatedState(onPicked)
    val scope = rememberCoroutineScope()
    return {
        EventQueue.invokeLater {
            val chooser = JFileChooser().apply {
                dialogTitle = "Import Remote Compose document"
                fileFilter = FileNameExtensionFilter("Remote Compose (*.rc)", "rc")
                isAcceptAllFileFilterUsed = false
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                val file = chooser.selectedFile
                scope.launch {
                    current.value {
                        withContext(Dispatchers.IO) {
                            decodeImport(file.name) { file.inputStream().use { readRcBytes(it::read) } }
                        }
                    }
                }
            }
        }
    }
}
