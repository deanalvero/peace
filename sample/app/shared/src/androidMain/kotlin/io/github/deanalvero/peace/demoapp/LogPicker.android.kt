package io.github.deanalvero.peace.demoapp

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberLogPicker(onPicked: (List<LogSource>) -> Unit): (multiple: Boolean) -> Unit {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onPicked(listOfNotNull(uri).map(resolver::logSource))
    }
    val several = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onPicked(uris.map(resolver::logSource))
    }
    return { multiple -> (if (multiple) several else single).launch(arrayOf("*/*")) }
}

private fun ContentResolver.logSource(uri: Uri) = LogSource(displayName(uri) ?: "Log") {
    withContext(Dispatchers.IO) {
        val bytes = openInputStream(uri)?.use { readLogBytes(it::read) } ?: throw ImportFailure(LogReadError)
        bytes.decodeToString()
    }
}
