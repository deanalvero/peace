package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import kotlin.io.encoding.Base64

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun pickDocument(limit: Int, selected: (String, Int, String) -> Unit): Unit = js(
    """
    {
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = '.rc';
        input.onchange = function() {
            const file = input.files[0];
            if (!file) return;
            if (file.size > limit) {
                selected(file.name, 1, '');
                return;
            }
            const reader = new FileReader();
            reader.onload = function() {
                const data = reader.result;
                selected(file.name, 0, data.slice(data.indexOf(',') + 1));
            };
            reader.onerror = function() { selected(file.name, 2, ''); };
            reader.readAsDataURL(file);
        };
        input.click();
    }
    """,
)

@Composable
internal actual fun rememberRcPicker(onPicked: (ReadDocument) -> Unit): () -> Unit {
    val current = rememberUpdatedState(onPicked)
    return {
        pickDocument(MaxRcSize) { name, status, encoded ->
            current.value {
                decodeImport(name) {
                    when (status) {
                        0 -> Base64.decode(encoded)
                        1 -> throw ImportFailure(SizeError)
                        else -> throw ImportFailure(ReadError)
                    }
                }
            }
        }
    }
}
