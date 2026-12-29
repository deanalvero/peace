package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.FontResource
import io.github.deanalvero.peace.internal.Group
import io.github.deanalvero.peace.internal.ImageSource
import io.github.deanalvero.peace.internal.Layout
import io.github.deanalvero.peace.internal.Op
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.SoundResource

public enum class PlayerCapability {
    EmbeddedImages, ExternalImages, FileImages, NestedDocuments, CustomComponents, Fonts,
    Sound, Haptics, Sensors, Shaders, Meshes, Graphics3D
}

public data class RemoteComponentInfo(
    val id: Int,
    val layout: String,
    val parent: Int?,
    val contentIds: List<Int>,
    val childCount: Int,
    val config: String? = null
)

public data class RemoteVariableInfo(val name: String, val id: Int, val type: Int)

public class DocumentInspection internal constructor(
    public val document: CoreDocument,
    public val operations: Map<Int, Int>,
    public val components: List<RemoteComponentInfo>,
    public val variables: List<RemoteVariableInfo>,
    public val headerProperties: Map<Int, Any>,
    public val capabilities: Set<PlayerCapability>,
    public val diagnostics: List<PlayerDiagnostic>
) {
    public val operationCount: Int get() = operations.values.sum()
    public val namedColors: List<String> get() = variables.filter { it.type == 2 }.map { it.name }.distinct()
    public fun component(id: Int): RemoteComponentInfo? = components.firstOrNull { it.id == id || id in it.contentIds }
}

public fun CoreDocument.inspect(): DocumentInspection {
    val components = mutableListOf<RemoteComponentInfo>()
    fun collect(group: Group, parent: Int?) {
        for (node in group.children) {
            val config = if (node.layout == Layout.Custom) scene.defaults[node.dataId] as? String else null
            components += RemoteComponentInfo(
                node.id, node.layout.name, parent, node.content.contentIds.toList(), node.content.children.size, config
            )
            collect(node.content, node.id)
        }
    }
    collect(scene.root, null)
    val capabilities = buildSet {
        for (value in scene.definitions.values) when (value) {
            is ImageSource -> when {
                value.file -> add(PlayerCapability.FileImages)
                value.url != null -> add(PlayerCapability.ExternalImages)
                value.rawType == 0 -> add(PlayerCapability.EmbeddedImages)
            }
            is FontResource -> add(PlayerCapability.Fonts)
            is SoundResource -> add(PlayerCapability.Sound)
        }
        val codes = scene.operations.keys
        if (Op.Custom.code in codes) add(PlayerCapability.CustomComponents)
        if (Op.Nested.code in codes) add(PlayerCapability.NestedDocuments)
        if (Op.Haptic.code in codes) add(PlayerCapability.Haptics)
        if (scene.systemIds.any { it in 17..26 }) add(PlayerCapability.Sensors)
        if (45 in codes) add(PlayerCapability.Shaders)
        if (codes.any { it in 104..106 }) add(PlayerCapability.Meshes)
        if (codes.any { it in 110..115 || it in 117..118 || it == 120 }) add(PlayerCapability.Graphics3D)
    }
    val variables = scene.names.flatMap { (name, bindings) ->
        bindings.map { RemoteVariableInfo(name, it.id, it.type) }
    }
    val fields = scene.header.fields.mapValues { (_, value) ->
        if (value is Scalar) Float.fromBits(value.bits) else value
    }
    return DocumentInspection(this, scene.operations.toMap(), components, variables, fields, capabilities, scene.notices.toList())
}

public data class CompatibilityReport(
    val inspection: DocumentInspection?,
    val missing: Set<PlayerCapability>,
    val diagnostics: List<PlayerDiagnostic>
) {
    public val canPlay: Boolean get() = inspection != null && missing.isEmpty()
    public val hasFallbacks: Boolean get() = diagnostics.any { it.kind == DiagnosticKind.Unsupported }
}

public fun CoreDocument.Companion.preflight(
    bytes: ByteArray,
    available: Set<PlayerCapability> = setOf(PlayerCapability.Meshes, PlayerCapability.Graphics3D)
): CompatibilityReport = preflight(bytes, false, available)

public fun CoreDocument.Companion.preflight(
    bytes: ByteArray,
    allowTextOnCircle: Boolean,
    available: Set<PlayerCapability> = setOf(PlayerCapability.Meshes, PlayerCapability.Graphics3D)
): CompatibilityReport = try {
    val info = decode(bytes, allowTextOnCircle).inspect()
    val missing = info.capabilities - available - PlayerCapability.EmbeddedImages
    CompatibilityReport(info, missing, info.diagnostics + missing.map {
        PlayerDiagnostic(DiagnosticKind.Resource, "Host capability unavailable: $it")
    })
} catch (error: DocumentException) {
    CompatibilityReport(null, emptySet(), listOf(PlayerDiagnostic(DiagnosticKind.Decode, error.message.orEmpty(), error.offset)))
}

public fun CoreDocument.Companion.preflight(
    bytes: ByteArray,
    requiredComponents: Map<String, Int>,
    installedComponents: Map<String, Int>,
    available: Set<PlayerCapability> = setOf(PlayerCapability.Meshes, PlayerCapability.Graphics3D),
    allowTextOnCircle: Boolean = false
): CompatibilityReport {
    val report = preflight(bytes, allowTextOnCircle, available + PlayerCapability.CustomComponents)
    val info = report.inspection ?: return report
    val custom = info.components.filter { it.layout == Layout.Custom.name }
    val actual = custom.mapNotNull { it.config }.toSet()
    val missing = requiredComponents.filter { (name, version) ->
        name.isBlank() || version <= 0 || installedComponents[name] != version
    }
    if (actual == requiredComponents.keys && custom.none { it.config == null } && missing.isEmpty()) return report
    return report.copy(
        missing = report.missing + PlayerCapability.CustomComponents,
        diagnostics = report.diagnostics + PlayerDiagnostic(
            DiagnosticKind.Resource, "Missing or incompatible custom component contract"
        )
    )
}

public const val MaxDocumentBytes: Int = io.github.deanalvero.peace.core.Protocol.MaxBytes

public fun CoreDocument.Companion.read(readBytes: (ByteArray, Int, Int) -> Int): CoreDocument =
    decode(readDocumentBytes(readBytes))

public fun readDocumentBytes(read: (ByteArray, Int, Int) -> Int): ByteArray {
    var data = ByteArray(8192)
    var used = 0
    while (true) {
        if (used == data.size) data = data.copyOf(minOf(data.size * 2, MaxDocumentBytes + 1))
        val count = read(data, used, data.size - used)
        if (count == -1) return data.copyOf(used)
        if (count !in 1..data.size - used) throw DocumentException(used, "Invalid stream read")
        used += count
        if (used > MaxDocumentBytes) throw DocumentException(MaxDocumentBytes, "Document exceeds 4 MiB")
    }
}
