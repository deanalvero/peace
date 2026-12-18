package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.DocumentDecoder
import io.github.deanalvero.peace.internal.Scene

public class CoreDocument internal constructor(internal val scene: Scene) {
    public val width: Int get() = scene.header.width
    public val height: Int get() = scene.header.height
    public val apiLevel: Int get() = scene.header.api
    public val profiles: Int get() = scene.header.profiles

    public companion object {
        public fun decode(bytes: ByteArray): CoreDocument = CoreDocument(DocumentDecoder(bytes).decode())

        public fun decode(bytes: ByteArray, diagnostic: (PlayerDiagnostic) -> Unit): CoreDocument = try {
            decode(bytes)
        } catch (failure: DocumentException) {
            diagnostic(PlayerDiagnostic(DiagnosticKind.Decode, failure.message.orEmpty(), failure.offset))
            throw failure
        }
    }
}

public class RemoteDocument(public val document: CoreDocument) {
    public constructor(bytes: ByteArray) : this(CoreDocument.decode(bytes))

    public val width: Int get() = document.width
    public val height: Int get() = document.height
}

public class DocumentException internal constructor(
    public val offset: Int,
    reason: String,
) : IllegalArgumentException("Remote Compose at byte $offset — $reason")
