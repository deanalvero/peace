package io.github.deanalvero.peace.demoapp

import io.github.deanalvero.peace.session.MemoryLogger
import io.github.deanalvero.peace.session.toLogFile

internal val Sample.slug: String get() = title.lowercase().replace(' ', '-')

internal val Sample.isRecorded: Boolean get() = section == GallerySection.Apps

internal class SampleLogs(val logger: MemoryLogger, private val save: (SampleFile) -> Unit) {
    fun download(sample: Sample) {
        val sessions = logger.sessions().filter { sample.slug in it.screens }
        if (sessions.isEmpty()) return
        save(SampleFile(sample, sessions.toLogFile().encodeToByteArray(), "${sample.slug}-log.json"))
    }
}
