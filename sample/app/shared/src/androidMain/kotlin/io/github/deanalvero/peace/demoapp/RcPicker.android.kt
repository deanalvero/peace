package io.github.deanalvero.peace.demoapp

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked {
            withContext(Dispatchers.IO) {
                val column = OpenableColumns.DISPLAY_NAME
                val name = resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(column)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
                decodeImport(name) {
                    resolver.openInputStream(uri)?.use { readRcBytes(it::read) } ?: throw ImportFailure(ReadError)
                }
            }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}
