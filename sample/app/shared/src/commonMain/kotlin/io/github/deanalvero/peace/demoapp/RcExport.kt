package io.github.deanalvero.peace.demoapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.CoreDocument

fun interface OfficialRenderer {
    fun open(bytes: ByteArray, client: ExampleClient, resolve: (String) -> ByteArray?): @Composable (Modifier, Boolean) -> Unit
}

internal class SampleFile(val sample: Sample, val bytes: ByteArray, val name: String = "${sample.name}.rc") {
    fun decode(): CoreDocument = CoreDocument.decode(bytes, allowTextOnCircle = sample == Sample.Postmark)
}

internal suspend fun Sample.file() = SampleFile(this, generate())

@Composable
internal expect fun rememberRcExporter(onFailure: () -> Unit): (SampleFile) -> Unit
