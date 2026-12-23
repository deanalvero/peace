@file:Suppress("RestrictedApi")
@file:OptIn(ExperimentalRemotePlayerApi::class)

package io.github.deanalvero.peace.demoapp

import androidx.activity.compose.BackHandler
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RemoteContext
import androidx.compose.remote.core.operations.layout.ClickModifierOperation
import androidx.compose.remote.core.operations.layout.MultiClickModifier
import androidx.compose.remote.core.operations.layout.managers.Custom
import androidx.compose.remote.core.semantics.CoreSemantics
import androidx.compose.remote.player.compose.ExperimentalRemotePlayerApi
import androidx.compose.remote.player.compose.embedded.CustomComposablePlugin
import androidx.compose.remote.player.compose.embedded.CustomPluginRegistry
import androidx.compose.remote.player.compose.embedded.LocalRemoteContext
import androidx.compose.remote.player.compose.embedded.RcCustomComponent
import androidx.compose.remote.player.compose.embedded.RcPlayer
import androidx.compose.remote.player.compose.embedded.StringProperty
import androidx.compose.remote.player.compose.embedded.TextReturnProperty
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.components.MaterialNode
import io.github.deanalvero.peace.components.MaterialPlugin
import io.github.deanalvero.peace.components.materialPlugins

private val officialPlugins = CustomPluginRegistry(
    materialPlugins { controller ->
        BackHandler(enabled = controller.canPop) { controller.popBackStack() }
    }.map(::OfficialPlugin)
)

@Composable
internal fun OfficialEmbeddedPlayer(document: CoreDocument, modifier: Modifier, useMaterialPlugins: Boolean) {
    RcPlayer(document = document, modifier = modifier, customPlugins = if (useMaterialPlugins) officialPlugins else null)
}

private class OfficialPlugin(private val plugin: MaterialPlugin) : CustomComposablePlugin<Unit> {
    override val name = plugin.name
    override val handlesClick = plugin.handlesClick

    @Composable
    override fun extract(component: RcCustomComponent) = Unit

    @Composable
    override fun Content(data: Unit, component: RcCustomComponent, modifier: Modifier) {
        plugin.Render(OfficialNode(component, LocalRemoteContext.current), modifier)
    }
}

private class OfficialNode(
    private val node: RcCustomComponent,
    private val context: RemoteContext
) : MaterialNode {
    override val config get() = node.config
    override val componentId get() = node.componentId
    private val modifiers by lazy {
        (context.document?.getComponent(componentId) as? Custom)?.componentModifiers?.list.orEmpty()
    }
    override val enabled get() = modifiers.none { it is CoreSemantics && !it.mEnabled }
    override val childCount get() = node.childCount
    override fun customChild(index: Int) = node.customChild(index)?.let { OfficialNode(it, context) }
    @Composable override fun Child(index: Int) = node.Child(index)
    @Composable override fun Children() = node.Children()

    @Composable
    override fun text(key: Int): String? {
        val property = StringProperty(key)
        if (node.findProperty(property)?.mDataType != Custom.CustomProperty.STRING_PROP) return null
        return node.textState(property).value
    }

    override fun returnText(key: Int, value: String) = node.returnTextHandler(TextReturnProperty(key))(value)

    override fun click() {
        if (!enabled) return
        val delegated = node.onClick
        if (delegated != null) {
            delegated()
        } else if (modifiers.any { it is ClickModifierOperation || it is MultiClickModifier }) {
            context.document?.performClick(context, componentId, "")
        }
    }
}
