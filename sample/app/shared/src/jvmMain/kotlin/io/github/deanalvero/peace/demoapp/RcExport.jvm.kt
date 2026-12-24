package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.EventQueue
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

internal fun File.withExtension(extension: String): File =
    if (name.endsWith(".$extension", ignoreCase = true)) this else File(parentFile, "$name.$extension")

private fun destination(name: String): File? {
    val extension = name.substringAfterLast('.')
    val chooser = JFileChooser().apply {
        dialogTitle = "Save $name"
        fileFilter = FileNameExtensionFilter("*.$extension", extension)
        isAcceptAllFileFilterUsed = false
        selectedFile = File(name)
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return null
    val file = chooser.selectedFile.withExtension(extension)
    if (file.exists()) {
        val answer = JOptionPane.showConfirmDialog(
            null, "Replace ${file.name}?", "Save $name", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE
        )
        if (answer != JOptionPane.YES_OPTION) return null
    }
    return file
}

@Composable
internal actual fun rememberRcExporter(onFailure: () -> Unit): (SampleFile) -> Unit {
    val failure by rememberUpdatedState(onFailure)
    val scope = rememberCoroutineScope()
    return { source ->
        EventQueue.invokeLater {
            val file = try {
                destination(source.name)
            } catch (_: Exception) {
                scope.launch { failure() }
                null
            }
            if (file != null) scope.launch {
                try {
                    withContext(Dispatchers.IO) { file.writeBytes(source.bytes) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failure()
                }
            }
        }
    }
}
