package io.github.deanalvero.peace

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontFamily

public enum class RemoteSensor {
    AccelerationX, AccelerationY, AccelerationZ,
    RotationX, RotationY, RotationZ,
    MagneticX, MagneticY, MagneticZ, Light,
}

public enum class DiagnosticKind {
    Decode, Resource, Unsupported, Limit, Message,
}

public data class PlayerDiagnostic(
    val kind: DiagnosticKind,
    val message: String,
    val offset: Int? = null,
    val id: Int? = null,
)

public interface RemotePlayerHost {
    public fun diagnostic(event: PlayerDiagnostic) {}
    public fun haptic(type: Int) {}
    public fun sound(id: Int, data: ByteArray, left: Float, right: Float, rate: Float, parameters: List<Float>) {}
    public fun font(id: Int, type: Int, data: ByteArray): FontFamily? = null
    public fun variableFont(id: Int, axes: Map<String, Float>): FontFamily? = null
    public val observeTransforms: Boolean get() = false
    public fun transform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float, state: StateUpdater) {}
    public fun themeColor(group: Int, index: Int, dark: Boolean): Int? = null
    public fun sensor(sensor: RemoteSensor): Float? = null
}

internal object EmptyHost : RemotePlayerHost

public val LocalRemotePlayerHost = staticCompositionLocalOf<RemotePlayerHost> { EmptyHost }
