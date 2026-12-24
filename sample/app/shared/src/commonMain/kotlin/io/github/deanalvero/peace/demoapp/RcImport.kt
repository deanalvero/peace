package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.deanalvero.peace.CoreDocument
import io.github.deanalvero.peace.DocumentException
import io.github.deanalvero.peace.MaxDocumentBytes
import io.github.deanalvero.peace.readDocumentBytes
import io.github.deanalvero.peace.session.MemoryLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

internal const val MaxRcSize = MaxDocumentBytes
internal const val SizeError = "Choose a file no larger than 4 MiB."
internal const val ReadError = "The file could not be read. Try a different .rc file."

internal sealed interface GalleryItem {
    val title: String
    val feature: String
}

internal class ImportedDocument(
    override val title: String,
    val document: CoreDocument
) : GalleryItem {
    override val feature = "Imported document"
}

internal class ImportFailure(message: String) : Exception(message)

internal typealias ReadDocument = suspend () -> ImportedDocument

@Composable
internal expect fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit

internal fun readRcBytes(read: (ByteArray, Int, Int) -> Int): ByteArray = try {
    readDocumentBytes(read)
} catch (error: DocumentException) {
    throw ImportFailure(if (error.offset == MaxRcSize) SizeError else ReadError)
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

internal sealed interface GalleryScreen {
    data object Home : GalleryScreen
    data class Catalogue(val sample: Sample) : GalleryScreen
    data class Detail(val item: GalleryItem) : GalleryScreen
    data class FullScreen(val sample: Sample) : GalleryScreen
    data object Analytics : GalleryScreen
}

internal class GalleryModel(scope: CoroutineScope? = null) : ViewModel() {
    var screen by mutableStateOf<GalleryScreen>(GalleryScreen.Home)
        private set
    var imported by mutableStateOf<ImportedDocument?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    val recordings = MemoryLogger()
    val analytics = AnalyticsModel(recordings, scope ?: viewModelScope)

    fun browse(section: GallerySection) {
        screen = GalleryScreen.Catalogue(section.samples.first())
    }

    fun show(item: GalleryItem) {
        screen = if (item is Sample && item.section == GallerySection.Apps) {
            GalleryScreen.FullScreen(item)
        } else {
            GalleryScreen.Detail(item)
        }
    }

    fun analyse() {
        screen = GalleryScreen.Analytics
    }

    fun home() {
        screen = GalleryScreen.Home
    }

    fun back(dual: Boolean) {
        screen = when (val current = screen) {
            is GalleryScreen.FullScreen -> GalleryScreen.Detail(current.sample)
            is GalleryScreen.Detail -> {
                val sample = current.item as? Sample
                if (!dual && sample != null) GalleryScreen.Catalogue(sample) else GalleryScreen.Home
            }
            GalleryScreen.Analytics -> if (analytics.back()) current else GalleryScreen.Home
            is GalleryScreen.Catalogue, GalleryScreen.Home -> GalleryScreen.Home
        }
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
