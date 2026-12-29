package io.github.deanalvero.peace.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.deanalvero.peace.CustomComponentScope

public interface MaterialNode {
    public val config: String
    public val componentId: Int
    public val isReplay: Boolean get() = false
    public val enabled: Boolean
    public val childCount: Int
    public fun customChild(index: Int): MaterialNode?
    @Composable public fun Child(index: Int)
    @Composable public fun Children()
    @Composable public fun text(key: Int): String?
    public fun returnText(key: Int, value: String)
    public fun click()
    @Composable public fun slotModifier(): Modifier = Modifier
    public fun tracked(part: String = "", enabled: Boolean = true): Modifier = Modifier
    @Composable public fun RecordedState(key: String, read: () -> List<String>, restore: (List<String>) -> Unit) {}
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
    override val isReplay get() = scope.isReplay
    override val enabled get() = scope.enabled
    override val childCount get() = scope.childCount
    @Composable override fun slotModifier() = scope.slotModifier()
    override fun tracked(part: String, enabled: Boolean) = scope.tracked(part, enabled)

    @Composable
    override fun RecordedState(key: String, read: () -> List<String>, restore: (List<String>) -> Unit) =
        scope.RecordedState(key, read, restore)

    override fun customChild(index: Int) = scope.customChild(index)?.let(::PeaceNode)
    @Composable override fun Child(index: Int) = scope.Child(index)
    @Composable override fun Children() = scope.Children()
    @Composable override fun text(key: Int) = scope.text(key)
    override fun returnText(key: Int, value: String) = scope.returnText(key, value)
    override fun click() = scope.click()
}
