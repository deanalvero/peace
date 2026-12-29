package io.github.deanalvero.peace

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import io.github.deanalvero.peace.internal.Playback

public fun interface BitmapLoader {
    public suspend fun loadBitmap(url: String): ImageBitmap?

    public suspend fun loadFile(path: String): ImageBitmap? = null

    public suspend fun decodeBitmap(bytes: ByteArray): ImageBitmap? = null
}

public fun interface TypefaceResolver {
    public fun resolve(fontName: String?, weight: Int, italic: Boolean): FontFamily?
}

public interface ReplayBitmapLoader : BitmapLoader

public fun interface ReplayRcResolver : RcResolver {
    override suspend fun resolve(url: String): ByteArray?
}

public fun interface RcResolver {
    public suspend fun resolve(url: String): ByteArray?
}

public data class CustomProperty(val key: Int, val type: Int, val bits: Int)

public fun interface ComposeCustomSupport {
    @Composable
    public fun Content(
        config: String,
        properties: List<CustomProperty>,
        modifier: Modifier,
        children: @Composable () -> Unit
    )
}

public interface StateUpdater {
    public fun setNamedLong(name: String, value: Long?)
    public fun setUserLocalFloat(floatName: String, value: Float?)
    public fun setUserLocalInt(integerName: String, value: Int?)
    public fun setUserLocalColor(name: String, value: Int?)
    public fun setUserLocalBitmap(name: String, content: ImageBitmap?)
    public fun setUserLocalString(stringName: String, value: String?)
}

public class RemoteComposePlayer internal constructor(
    internal var playback: Playback
) {
    public val document: CoreDocument get() = playback.document
    public val stateUpdater: StateUpdater get() = playback

    public var debugMode: Int = 0
        internal set

    public fun reset() {
        playback.clear()
    }
}
