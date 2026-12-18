package io.github.deanalvero.peace

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.deanalvero.peace.internal.Callbacks
import io.github.deanalvero.peace.internal.DocumentPool
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Renderer

@Composable
public fun RemoteDocumentPlayer(
    document: CoreDocument,
    documentWidth: Int,
    documentHeight: Int,
    modifier: Modifier = Modifier,
    debugMode: Int = 0,
    init: (RemoteComposePlayer) -> Unit = {},
    update: (RemoteComposePlayer) -> Unit = {},
    onAction: (actionId: Int, value: String?) -> Unit = { _, _ -> },
    onNamedAction: (name: String, value: Any?, stateUpdater: StateUpdater) -> Unit = { _, _, _ -> },
    bitmapLoader: BitmapLoader? = null,
    typefaceResolver: TypefaceResolver? = null,
    customSupport: ComposeCustomSupport? = null,
    rcResolver: RcResolver? = null,
) {
    require(documentWidth >= 0 && documentHeight >= 0) { "Player size must be nonnegative" }
    val playback = remember(document) { Playback(document) }
    val controller = remember { RemoteComposePlayer(playback) }
    val callbacks = rememberUpdatedState(Callbacks(onAction, onNamedAction))
    DisposableEffect(controller) {
        controller.debugMode = debugMode
        init(controller)
        onDispose { controller.reset() }
    }
    SideEffect {
        controller.playback = playback
        controller.debugMode = debugMode
        update(controller)
    }

    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    val host = LocalRemotePlayerHost.current
    val pool = remember(playback, rcResolver) { DocumentPool(rcResolver) }
    val renderer = remember(
        playback, density, dark, debugMode, bitmapLoader, typefaceResolver, customSupport, pool, host,
    ) {
        Renderer(
            playback, density, dark, debugMode != 0, callbacks,
            bitmapLoader, typefaceResolver, customSupport, pool, host,
        )
    }
    key(document) {
        renderer.Document(modifier.size(documentWidth.dp, documentHeight.dp))
    }
}
