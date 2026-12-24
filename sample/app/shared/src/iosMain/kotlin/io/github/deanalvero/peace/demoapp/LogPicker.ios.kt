package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject

@Composable
internal actual fun rememberLogPicker(onPicked: (List<LogSource>) -> Unit): (multiple: Boolean) -> Unit {
    val presenter = LocalUIViewController.current
    val current = rememberUpdatedState(onPicked)
    val pickerDelegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                current.value(didPickDocumentsAtURLs.filterIsInstance<NSURL>().map { it.logSource() })
            }
        }
    }
    return { multiple ->
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true)
        picker.allowsMultipleSelection = multiple
        picker.delegate = pickerDelegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }
}

private fun NSURL.logSource() = LogSource(lastPathComponent ?: "Log") { readDocument(::readLogBytes).decodeToString() }
