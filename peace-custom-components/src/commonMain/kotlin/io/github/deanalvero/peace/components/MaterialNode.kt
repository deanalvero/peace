package io.github.deanalvero.peace.components

import androidx.compose.runtime.Composable
import io.github.deanalvero.peace.CustomComponentScope

public interface MaterialNode {
    public val config: String
    public val componentId: Int
    public val enabled: Boolean
    public val childCount: Int
    public fun customChild(index: Int): MaterialNode?
    @Composable public fun Child(index: Int)
    @Composable public fun Children()
    @Composable public fun text(key: Int): String?
    public fun returnText(key: Int, value: String)
    public fun click()
}

internal fun MaterialNode.slot(config: String): MaterialNode? {
    for (index in 0 until childCount) {
        val child = customChild(index)
        if (child?.config == config) return child
    }
    return null
}

internal class PeaceNode(private val scope: CustomComponentScope) : MaterialNode {
    override val config get() = scope.config
    override val componentId get() = scope.componentId
    override val enabled get() = scope.enabled
    override val childCount get() = scope.childCount
    override fun customChild(index: Int) = scope.customChild(index)?.let(::PeaceNode)
    @Composable override fun Child(index: Int) = scope.Child(index)
    @Composable override fun Children() = scope.Children()
    @Composable override fun text(key: Int) = scope.text(key)
    override fun returnText(key: Int, value: String) = scope.returnText(key, value)
    override fun click() = scope.click()
}
