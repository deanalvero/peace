package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import kotlin.io.encoding.Base64

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun downloadRc(name: String, encoded: String): Boolean = js(
    """
    {
        try {
            const binary = atob(encoded);
            const bytes = new Uint8Array(binary.length);
            for (let i = 0; i < bytes.length; i++) bytes[i] = binary.charCodeAt(i);
            const blob = new Blob([bytes], {type: 'application/octet-stream'});
            const link = document.createElement('a');
            const url = URL.createObjectURL(blob);
            try {
                link.href = url;
                link.download = name;
                document.body.appendChild(link);
                link.click();
            } finally {
                link.remove();
                setTimeout(function() { URL.revokeObjectURL(url); }, 60000);
            }
            return true;
        } catch (error) {
            return false;
        }
    }
    """,
)

@Composable
internal actual fun rememberRcExporter(onFailure: () -> Unit): (SampleFile) -> Unit = { file ->
    if (!downloadRc(file.name, Base64.encode(file.bytes))) onFailure()
}
