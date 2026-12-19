package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DocumentException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

internal const val MaxRcSize = 4 * 1024 * 1024
internal const val SizeError = "Choose a file no larger than 4 MiB."
internal const val ReadError = "The file could not be read. Try a different .rc file."

internal sealed interface GalleryItem {
    val title: String
    val feature: String
}

internal class ImportedDocument(
    override val title: String,
    val document: CoreDocument,
) : GalleryItem {
    override val feature = "Imported document"
}

internal class ImportFailure(message: String) : Exception(message)

internal typealias ReadDocument = suspend () -> ImportedDocument

@Composable
internal expect fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit

internal fun readRcBytes(read: (ByteArray, Int, Int) -> Int): ByteArray {
    var buffer = ByteArray(8192)
    var size = 0
    while (true) {
        if (size == buffer.size) buffer = buffer.copyOf(minOf(buffer.size * 2, MaxRcSize + 1))
        val count = read(buffer, size, buffer.size - size)
        if (count < 0) return buffer.copyOf(size)
        if (count == 0) throw ImportFailure(ReadError)
        size += count
        if (size > MaxRcSize) throw ImportFailure(SizeError)
    }
}

internal fun decodeImport(name: String?, read: () -> ByteArray): ImportedDocument {
    val title = name?.takeIf { it.isNotBlank() } ?: "Document.rc"
    if (!title.endsWith(".rc", ignoreCase = true)) throw ImportFailure("Choose a Remote Compose file ending in .rc.")
    val bytes = read()
    if (bytes.isEmpty()) throw ImportFailure("The selected file is empty.")
    if (bytes.size > MaxRcSize) throw ImportFailure(SizeError)
    val document = CoreDocument.decode(bytes)
    if (document.width < 0 || document.height < 0) throw ImportFailure("Invalid document dimensions.")
    return ImportedDocument(title, document)
}

internal class GalleryModel : ViewModel() {
    var selected by mutableStateOf<GalleryItem>(Sample.Pass)
        private set
    var imported by mutableStateOf<ImportedDocument?>(null)
        private set
    var showingDetail by mutableStateOf(false)
        private set
    var importing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun show(item: GalleryItem) {
        selected = item
        showingDetail = true
    }

    fun showList() {
        showingDetail = false
    }

    fun dismissError() {
        error = null
    }

    fun open(read: ReadDocument) {
        if (importing) return
        importing = true
        error = null
        viewModelScope.launch {
            try {
                val item = withContext(Dispatchers.Default) { read() }
                imported = item
                show(item)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ImportFailure) {
                error = failure.message
            } catch (failure: DocumentException) {
                error = failure.message
            } catch (_: Exception) {
                error = ReadError
            } finally {
                importing = false
            }
        }
    }
}
