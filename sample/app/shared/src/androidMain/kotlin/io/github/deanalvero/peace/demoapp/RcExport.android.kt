package io.github.deanalvero.peace.demoapp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

private fun sampleNamed(file: String): Sample? = Sample.entries.firstOrNull { "${it.name}.rc" == file }

@Composable
internal actual fun rememberRcExporter(onFailure: () -> Unit): (SampleFile) -> Unit {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val failure by rememberUpdatedState(onFailure)
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf<SampleFile?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val name = pending
        val file = source
        pending = null
        source = null
        if (uri != null && name != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bytes = checkNotNull(file?.bytes ?: sampleNamed(name)?.generate())
                        val output = checkNotNull(resolver.openOutputStream(uri, "wt"))
                        output.use { it.write(bytes) }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failure()
                }
            }
        }
    }
    return { file ->
        if (pending == null) {
            pending = file.name
            source = file
            try {
                launcher.launch(file.name)
            } catch (_: Exception) {
                pending = null
                source = null
                failure()
            }
        }
    }
}
