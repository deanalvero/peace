package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun pickLogs(multiple: Boolean, limit: Int, selected: (Int, String, Int, String) -> Unit): Unit = js(
    """
    {
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = '.json,application/json';
        input.multiple = multiple;
        input.onchange = function() {
            const files = Array.from(input.files);
            files.forEach(function(file) {
                if (file.size > limit) {
                    selected(files.length, file.name, 1, '');
                    return;
                }
                const reader = new FileReader();
                reader.onload = function() { selected(files.length, file.name, 0, reader.result); };
                reader.onerror = function() { selected(files.length, file.name, 2, ''); };
                reader.readAsText(file);
            });
        };
        input.click();
    }
    """
)

@Composable
internal actual fun rememberLogPicker(onPicked: (List<LogSource>) -> Unit): (multiple: Boolean) -> Unit {
    val current = rememberUpdatedState(onPicked)
    return { multiple ->
        val sources = mutableListOf<LogSource>()
        pickLogs(multiple, MaxLogSize) { count, name, status, text ->
            sources += LogSource(name) {
                when (status) {
                    0 -> text
                    1 -> throw ImportFailure(LogSizeError)
                    else -> throw ImportFailure(LogReadError)
                }
            }
            if (sources.size == count) current.value(sources)
        }
    }
}
