package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.DocumentDecoder
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Scene

public class CoreDocument private constructor(
    internal val scene: Scene,
    private val source: ByteArray,
    internal val allowTextOnCircle: Boolean,
) {
    public fun toByteArray(): ByteArray = source.copyOf()

    public val width: Int get() = scene.header.width
    public val height: Int get() = scene.header.height
    public val apiLevel: Int get() = scene.header.api
    public val profiles: Int get() = scene.header.profiles
    public val hasHorizontalScroll: Boolean get() = scene.scrollDirections and 1 != 0
    public val hasVerticalScroll: Boolean get() = scene.scrollDirections and 2 != 0

    public val capabilities: Long get() = scene.header.capabilities
    public val contentDescription: String? get() = scene.header.description
    public val generationDensity: Float? get() = (scene.header.fields[7] as? Scalar)
        ?.let { Float.fromBits(it.bits) }?.takeIf { it.isFinite() && it > 0f }
    public val desiredFramesPerSecond: Int? get() = when (val rate = scene.header.fields[8]) {
        is Int -> rate
        is Scalar -> Float.fromBits(rate.bits).toInt()
        else -> null
    }?.takeIf { it > 0 }

    public companion object {
        public fun decode(bytes: ByteArray): CoreDocument = decode(bytes, allowTextOnCircle = false)

        public fun decode(bytes: ByteArray, allowTextOnCircle: Boolean): CoreDocument {
            if (bytes.size > MaxDocumentBytes) throw DocumentException(0, "Document exceeds 4 MiB")
            val source = bytes.copyOf()
            return CoreDocument(DocumentDecoder(source, allowTextOnCircle).decode(), source, allowTextOnCircle)
        }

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
