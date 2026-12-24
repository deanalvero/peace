package io.github.deanalvero.peace.demoapp

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun ContentResolver.displayName(uri: Uri): String? {
    val column = OpenableColumns.DISPLAY_NAME
    return query(uri, arrayOf(column), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(column)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}

@Composable
internal actual fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked {
            withContext(Dispatchers.IO) {
                decodeImport(resolver.displayName(uri)) {
                    resolver.openInputStream(uri)?.use { readRcBytes(it::read) } ?: throw ImportFailure(ReadError)
                }
            }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}
