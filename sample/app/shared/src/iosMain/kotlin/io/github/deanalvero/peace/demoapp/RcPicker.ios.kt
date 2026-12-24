package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.NSInputStream
import platform.Foundation.NSURL
import platform.Foundation.inputStreamWithURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
internal fun NSURL.readDocument(
    collect: (read: (ByteArray, Int, Int) -> Int) -> ByteArray = ::readRcBytes
): ByteArray {
    val stream = NSInputStream.inputStreamWithURL(this) ?: throw ImportFailure(ReadError)
    stream.open()
    try {
        return collect { buffer, offset, length ->
            val count = buffer.usePinned {
                stream.read(it.addressOf(offset).reinterpret(), length.convert()).toInt()
            }
            if (count < 0) throw ImportFailure(ReadError)
            if (count == 0) -1 else count
        }
    } finally {
        stream.close()
    }
}

@Composable
internal actual fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit {
    val presenter = LocalUIViewController.current
    val current = rememberUpdatedState(onPicked)
    val pickerDelegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
                current.value { decodeImport(url.lastPathComponent) { url.readDocument() } }
            }
        }
    }
    return {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true)
        picker.delegate = pickerDelegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }
}
