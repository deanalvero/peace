package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class ExportDelegate : NSObject(), UIDocumentPickerDelegateProtocol {
    private var directory: String? = null

    fun prepare(file: SampleFile): NSURL {
        val folder = NSTemporaryDirectory() + NSUUID().UUIDString
        check(NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null))
        directory = folder
        val url = NSURL.fileURLWithPath("$folder/${file.name}")
        val data = file.bytes.usePinned {
            NSData.create(bytes = it.addressOf(0), length = file.bytes.size.convert())
        }
        check(data.writeToURL(url, atomically = true))
        return url
    }

    fun cleanup() {
        directory?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
        directory = null
    }

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        cleanup()
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        cleanup()
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberRcExporter(onFailure: () -> Unit): (SampleFile) -> Unit {
    val presenter = LocalUIViewController.current
    val delegate = remember { ExportDelegate() }
    return { file ->
        try {
            val url = delegate.prepare(file)
            val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        } catch (_: Exception) {
            delegate.cleanup()
            onFailure()
        }
    }
}
