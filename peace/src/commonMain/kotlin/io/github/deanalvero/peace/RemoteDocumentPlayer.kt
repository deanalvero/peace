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
    RemoteDocumentPlayer(
        state = rememberRemotePlayerState(document),
        modifier = modifier,
        debugMode = debugMode,
        init = init,
        update = update,
        onAction = onAction,
        onNamedAction = onNamedAction,
        bitmapLoader = bitmapLoader,
        typefaceResolver = typefaceResolver,
        customSupport = customSupport,
        rcResolver = rcResolver,
        documentWidth = documentWidth,
        documentHeight = documentHeight,
    )
}

@Composable
public fun RemoteDocumentPlayer(
    document: CoreDocument,
    features: RcPlayerFeatureSet,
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
    RemoteDocumentPlayer(
        state = rememberRemotePlayerState(document),
        features = features,
        modifier = modifier,
        debugMode = debugMode,
        init = init,
        update = update,
        onAction = onAction,
        onNamedAction = onNamedAction,
        bitmapLoader = bitmapLoader,
        typefaceResolver = typefaceResolver,
        customSupport = customSupport,
        rcResolver = rcResolver,
        documentWidth = documentWidth,
        documentHeight = documentHeight,
    )
}

@Composable
public fun RemoteDocumentPlayer(
    state: RemotePlayerState,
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
    documentWidth: Int = state.document.width,
    documentHeight: Int = state.document.height,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    Player(
        state, null, modifier, debugMode, init, update, onAction, onNamedAction,
        bitmapLoader, typefaceResolver, customSupport, rcResolver, documentWidth, documentHeight, darkTheme,
    )
}

@Composable
public fun RemoteDocumentPlayer(
    state: RemotePlayerState,
    features: RcPlayerFeatureSet,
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
    documentWidth: Int = state.document.width,
    documentHeight: Int = state.document.height,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    Player(
        state, features, modifier, debugMode, init, update, onAction, onNamedAction,
        bitmapLoader, typefaceResolver, customSupport, rcResolver, documentWidth, documentHeight, darkTheme,
    )
}

@Composable
private fun Player(
    state: RemotePlayerState,
    features: RcPlayerFeatureSet?,
    modifier: Modifier,
    debugMode: Int,
    init: (RemoteComposePlayer) -> Unit,
    update: (RemoteComposePlayer) -> Unit,
    onAction: (actionId: Int, value: String?) -> Unit,
    onNamedAction: (name: String, value: Any?, stateUpdater: StateUpdater) -> Unit,
    bitmapLoader: BitmapLoader?,
    typefaceResolver: TypefaceResolver?,
    customSupport: ComposeCustomSupport?,
    rcResolver: RcResolver?,
    documentWidth: Int,
    documentHeight: Int,
    darkTheme: Boolean,
) {
    require(documentWidth >= 0 && documentHeight >= 0) { "Player size must be nonnegative" }
    val playback = state.player
    val controller = remember(playback) { RemoteComposePlayer(playback) }
    val callbacks = rememberUpdatedState(Callbacks(onAction, onNamedAction))
    DisposableEffect(controller) {
        playback.properties.callbacks = callbacks.value
        controller.debugMode = debugMode
        init(controller)
        onDispose { playback.properties.callbacks = null }
    }
    SideEffect {
        playback.properties.callbacks = callbacks.value
        controller.debugMode = debugMode
        update(controller)
    }

    val density = LocalDensity.current
    val dark = darkTheme
    val host = LocalRemotePlayerHost.current
    val pool = remember(playback, rcResolver) { DocumentPool(rcResolver, state.document.allowTextOnCircle) }
    val renderer = remember(
        playback, density, dark, debugMode, bitmapLoader, typefaceResolver, customSupport, pool, host, features,
    ) {
        Renderer(
            playback, density, dark, debugMode != 0, callbacks,
            bitmapLoader, typefaceResolver, customSupport, pool, host, featureOverride = features,
        )
    }
    key(playback) {
        renderer.Document(modifier.size(documentWidth.dp, documentHeight.dp))
    }
}
